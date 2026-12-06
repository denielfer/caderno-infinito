package br.caderno.tela

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import br.caderno.dados.Anexos
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Imagem
import br.caderno.modelo.Retangulo
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Bitmaps das imagens e páginas de PDF de um caderno aberto (uma instância por sessão, como a
 * tinta). Decodifica e renderiza numa thread de fundo e avisa [aoChegar] na principal; a
 * camada então regrava os blocos da imagem. Ver [NivelImagem] para o que é carregado.
 *
 * Tudo aqui, menos o que roda em [fila], é da thread principal.
 */
class CacheImagens(
    private val anexos: Anexos?,
    /** Um bitmap novo de [IdElemento] está pronto (regravar os blocos dela). */
    private val aoChegar: (IdElemento) -> Unit,
    /** Os bitmaps de [IdElemento] foram soltos (descartar os blocos que ainda os usam). */
    private val aoDescartar: (IdElemento) -> Unit,
) {
    private class Estado(val im: Imagem) {
        var base: Bitmap? = null
        var recorteBase: Recorte? = null
        var detalhe: Bitmap? = null
        var recorteDetalhe: Recorte? = null
        var pedindoBase = false
        var pedindoDetalhe: Recorte? = null
        var falhou = false
        var usoEm = 0L
        val bytes get() = (base?.allocationByteCount ?: 0).toLong() + (detalhe?.allocationByteCount ?: 0)
    }

    /** O que se sabe da fonte de uma imagem (lido na thread de fundo). */
    private class InfoFonte(val larguraPx: Int?, val alturaPx: Int?)

    private val estados = HashMap<IdElemento, Estado>()
    private val infos = HashMap<String, InfoFonte>()
    private val principal = Handler(Looper.getMainLooper())
    private val fila: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "imagens").apply { priority = Thread.NORM_PRIORITY - 1 } }
    @Volatile private var fechado = false
    private var relogio = 0L

    // Só da thread de fundo.
    private val pdfs = LinkedHashMap<String, Pair<ParcelFileDescriptor, PdfRenderer>>(4, 0.75f, true)

    private val pintura = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pinturaVazia = Paint().apply { color = 0xFFEDEFF2.toInt() }
    private val pinturaBranca = Paint().apply { color = Color.WHITE }
    private val pinturaBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFC9CED6.toInt() }
    private val rectF = RectF()

    /**
     * Desenha [im] nas coordenadas locais dela (quem chama já aplicou a transformação): a base
     * esticada, o detalhe por cima. Sem nada carregado, um retângulo cinza.
     */
    fun desenhar(canvas: Canvas, im: Imagem) {
        // Visualizador que trocou de página: o estado guardado é da página anterior.
        val e = estados[im.id]?.takeIf { it.im.fonte == im.fonte }
        val base = e?.base
        if (base == null && im.fonte.ehPdf && estados[im.id] != null) {
            // Página nova ainda chegando: papel branco com a borda, sem piscar o cinza.
            rectF.set(0f, 0f, im.largura, im.altura)
            canvas.drawRect(rectF, pinturaBranca)
            pinturaBorda.strokeWidth = 0.75f
            canvas.drawRect(rectF, pinturaBorda)
            return
        }
        if (base == null) {
            rectF.set(0f, 0f, im.largura, im.altura)
            canvas.drawRect(rectF, pinturaVazia)
            pinturaBorda.strokeWidth = max(im.largura, im.altura) / 400f
            canvas.drawRect(rectF, pinturaBorda)
            return
        }
        rectF.set(0f, 0f, im.largura, im.altura)
        canvas.drawBitmap(base, null, rectF, pintura)
        val d = e.detalhe
        val r = e.recorteDetalhe
        if (d != null && r != null) {
            rectF.set(r.regiao.esq, r.regiao.topo, r.regiao.dir, r.regiao.base)
            canvas.drawBitmap(d, null, rectF, pintura)
        }
        if (im.fonte.ehPdf) {
            // Página branca no fundo branco: uma borda fina mostra onde ela acaba.
            rectF.set(0f, 0f, im.largura, im.altura)
            pinturaBorda.strokeWidth = 0.75f
            canvas.drawRect(rectF, pinturaBorda)
        }
    }

    /**
     * O bitmap base já carregado de [im] (ou null), para desenhar fora da thread principal: o
     * cache só solta a referência, nunca recicla o bitmap, então quem o guardou pode usá-lo.
     */
    fun baseDe(im: Imagem): Bitmap? = estados[im.id]?.takeIf { it.im.fonte == im.fonte }?.base

    /**
     * Chamado a cada quadro para as imagens perto da tela: pede a base e, se não estiver
     * [navegando], o detalhe para a área visível [visivelMundo] na escala da tela [escala]
     * (pixels por unidade do mundo).
     */
    fun atualizar(im: Imagem, visivelMundo: Retangulo, escala: Float, navegando: Boolean) {
        if (fechado || anexos == null) return
        var e = estados.getOrPut(im.id) { Estado(im) }
        if (e.im.fonte != im.fonte || e.im.largura != im.largura || e.im.altura != im.altura) {
            // Visualizador que trocou de página (ou foi redimensionado): começa do zero.
            e.pedindoDetalhe = null
            e = Estado(im)
            estados[im.id] = e
        }
        e.usoEm = ++relogio
        if (e.falhou) return
        val info = infos[im.fonte.anexo]
        if (e.base == null) {
            if (!e.pedindoBase) pedirBase(e)
            return
        }
        if (navegando || info == null) return
        val tr = im.props.transformacao
        val inv = tr.inversa() ?: return
        val visLocal = inv.aplicar(visivelMundo)
        val necessario = escala * tr.escalaMedia
        val fontePpu = info.larguraPx?.let { it / im.largura }
        val atual = e.recorteDetalhe
        if (atual != null && NivelImagem.serve(atual, im.largura, im.altura, fontePpu, visLocal, necessario)) return
        val novo = NivelImagem.detalhe(im.largura, im.altura, fontePpu, visLocal, necessario, e.recorteBase!!)
        if (novo == null) {
            if (e.detalhe != null) {
                e.detalhe = null; e.recorteDetalhe = null
                aoChegar(im.id)
            }
            return
        }
        val pedido = e.pedindoDetalhe
        if (pedido != null && NivelImagem.serve(pedido, im.largura, im.altura, fontePpu, visLocal, necessario)) return
        e.pedindoDetalhe = novo
        fila.execute { carregarDetalhe(e, novo) }
    }

    /** Quantas imagens perto da tela ainda esperam a primeira versão (diagnóstico). */
    fun esperando(): Int = estados.values.count { it.pedindoBase }

    /** Solta o que não foi usado há mais tempo até caber em [ORCAMENTO_BYTES]. [visiveis]: não soltar. */
    fun aparar(visiveis: Set<IdElemento>) {
        var total = estados.values.sumOf { it.bytes }
        if (total <= ORCAMENTO_BYTES) return
        for (e in estados.values.sortedBy { it.usoEm }) {
            if (total <= ORCAMENTO_BYTES) break
            if (e.im.id in visiveis || e.bytes == 0L) continue
            total -= e.bytes
            e.base = null; e.recorteBase = null; e.detalhe = null; e.recorteDetalhe = null
            e.pedindoDetalhe = null
            aoDescartar(e.im.id)
        }
    }

    fun fechar() {
        fechado = true
        estados.clear()
        fila.execute {
            for ((fd, r) in pdfs.values) runCatching { r.close(); fd.close() }
            pdfs.clear()
        }
        fila.shutdown()
    }

    // ------------------------------------------------------------------ fundo

    private fun pedirBase(e: Estado) {
        e.pedindoBase = true
        fila.execute {
            if (fechado) return@execute
            val im = e.im
            val res = runCatching {
                val arq = anexos!!.arquivo(im.fonte.anexo) ?: error("anexo inválido")
                val info = info(arq, im)
                val rec = NivelImagem.base(im.largura, im.altura, info.larguraPx)
                info to renderizar(arq, im, info, rec)
            }
            principal.post {
                e.pedindoBase = false
                if (fechado) return@post
                res.onSuccess { (info, par) ->
                    infos[im.fonte.anexo] = info
                    e.base = par.first; e.recorteBase = par.second
                    aoChegar(im.id)
                }.onFailure { e.falhou = true }
            }
        }
    }

    private fun carregarDetalhe(e: Estado, rec: Recorte) {
        if (fechado || e.pedindoDetalhe !== rec) return
        val im = e.im
        val res = runCatching {
            val arq = anexos!!.arquivo(im.fonte.anexo) ?: error("anexo inválido")
            renderizar(arq, im, info(arq, im), rec)
        }
        principal.post {
            if (fechado || e.pedindoDetalhe !== rec) return@post
            e.pedindoDetalhe = null
            res.onSuccess { (bmp, r) ->
                e.detalhe = bmp; e.recorteDetalhe = r
                aoChegar(im.id)
            }
        }
    }

    private fun info(arq: File, im: Imagem): InfoFonte {
        if (im.fonte.ehPdf) return InfoFonte(null, null)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(arq.path, o)
        if (o.outWidth <= 0) error("imagem ilegível")
        return InfoFonte(o.outWidth, o.outHeight)
    }

    /** Renderiza [rec] da imagem. Devolve o bitmap e o recorte que ele realmente cobre. */
    private fun renderizar(arq: File, im: Imagem, info: InfoFonte, rec: Recorte): Pair<Bitmap, Recorte> {
        if (im.fonte.ehPdf) {
            val r = pdf(arq)
            val pagina = r.openPage(im.fonte.pagina.coerceIn(0, r.pageCount - 1))
            try {
                val bmp = Bitmap.createBitmap(rec.larguraPx, rec.alturaPx, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                val s = rec.pxPorUnidade
                val m = Matrix()
                m.setScale(im.largura / pagina.width * s, im.altura / pagina.height * (rec.alturaPx / rec.regiao.altura))
                m.postTranslate(-rec.regiao.esq * s, -rec.regiao.topo * (rec.alturaPx / rec.regiao.altura))
                pagina.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp to rec
            } finally {
                pagina.close()
            }
        }
        val lf = info.larguraPx!!; val af = info.alturaPx!!
        // Região na fonte, em pixels.
        val sx = lf / im.largura; val sy = af / im.altura
        val fonte = Rect(
            (rec.regiao.esq * sx).toInt().coerceIn(0, lf - 1), (rec.regiao.topo * sy).toInt().coerceIn(0, af - 1),
            (rec.regiao.dir * sx).toInt().coerceIn(1, lf), (rec.regiao.base * sy).toInt().coerceIn(1, af),
        )
        var amostra = 1
        while (fonte.width() / (amostra * 2) >= rec.larguraPx && fonte.height() / (amostra * 2) >= rec.alturaPx) amostra *= 2
        val o = BitmapFactory.Options().apply { inSampleSize = amostra }
        val bmp = @Suppress("DEPRECATION") BitmapRegionDecoder.newInstance(arq.path, false).let { d ->
            try { d.decodeRegion(fonte, o) } finally { d.recycle() }
        } ?: error("não decodificou")
        // O recorte coberto de fato (a região foi arredondada para pixels da fonte).
        val real = Retangulo(fonte.left / sx, fonte.top / sy, fonte.right / sx, fonte.bottom / sy)
        return bmp to Recorte(real, bmp.width, bmp.height)
    }

    private fun pdf(arq: File): PdfRenderer {
        pdfs[arq.name]?.let { return it.second }
        val fd = ParcelFileDescriptor.open(arq, ParcelFileDescriptor.MODE_READ_ONLY)
        val r = try { PdfRenderer(fd) } catch (t: Throwable) { fd.close(); throw t }
        pdfs[arq.name] = fd to r
        while (pdfs.size > 3) {
            val (k, v) = pdfs.entries.first()
            runCatching { v.second.close(); v.first.close() }
            pdfs.remove(k)
        }
        return r
    }

    companion object {
        /** Memória para bitmaps de imagens (fora da heap do Java). */
        const val ORCAMENTO_BYTES = 256L * 1024 * 1024
    }
}

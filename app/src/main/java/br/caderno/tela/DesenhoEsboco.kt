package br.caderno.tela

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import br.caderno.modelo.Afim
import br.caderno.modelo.Esboco
import br.caderno.modelo.Geo
import kotlin.math.max

/**
 * Um elemento pronto para desenhar fora da thread principal (zoom muito afastado e miniaturas
 * das camadas): só dados que não mudam depois de copiados da cena.
 */
sealed class ItemEsboco(
    val camada: String,
    /** Coordenadas locais -> mundo. */
    val tr: Afim,
    /** A página que corta o item (4 cantos no mundo, x e y alternados), ou null. */
    val corte: FloatArray?,
) {
    /** Traço: a linha das amostras com a espessura e a cor médias (ver [Esboco]). */
    class Linha(
        camada: String, tr: Afim, corte: FloatArray?,
        val xs: FloatArray, val ys: FloatArray, val n: Int, val largura: Float, val cor: Int,
    ) : ItemEsboco(camada, tr, corte)

    /** Imagem ou página de PDF; sem [bitmap] carregado, um retângulo no lugar. */
    class Figura(
        camada: String, tr: Afim, corte: FloatArray?,
        val bitmap: Bitmap?, val largura: Float, val altura: Float, val pdf: Boolean,
    ) : ItemEsboco(camada, tr, corte)

    /** Caixa de texto: uma barra por linha (esq, topo, dir, base em sequência), na cor do texto. */
    class Texto(
        camada: String, tr: Afim, corte: FloatArray?,
        val barras: FloatArray, val cor: Int,
    ) : ItemEsboco(camada, tr, corte)

    /** Cartão de link (pequeno demais para ler: só a forma e as cores). */
    class Cartao(
        camada: String, tr: Afim, corte: FloatArray?,
        val largura: Float, val altura: Float, val fundo: Int, val borda: Int,
    ) : ItemEsboco(camada, tr, corte)
}

/**
 * Recorta [canvas] no quadrilátero de cantos [k] (nas coordenadas do canvas). Página sem rotação
 * vira clipRect: um clipPath gera uma máscara de software na GPU para cada elemento recortado.
 * [caminho] é reaproveitado para o caso girado.
 */
fun recortar(canvas: Canvas, k: FloatArray, caminho: Path) {
    val r = Geo.retanguloAlinhado(k)
    if (r != null) {
        canvas.clipRect(r.esq, r.topo, r.dir, r.base)
        return
    }
    caminho.rewind()
    caminho.moveTo(k[0], k[1])
    for (j in 1 until 4) caminho.lineTo(k[2 * j], k[2 * j + 1])
    caminho.close()
    canvas.clipPath(caminho)
}

/**
 * Desenha [ItemEsboco]s num Canvas de software. Uma instância por thread (guarda Paint e Path
 * reaproveitados).
 */
class DesenhoEsboco {
    private val linha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pontoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val figura = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val vazio = Paint().apply { color = 0xFFEDEFF2.toInt() }
    private val branco = Paint().apply { color = Color.WHITE }
    private val borda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFC9CED6.toInt() }
    private val cartaoFundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textoPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cartaoBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val caminho = Path()
    private val corte = Path()
    private val matriz = Matrix()
    private val rect = RectF()
    private var indices = IntArray(256)

    /**
     * Desenha [itens] (na ordem de desenho) num canvas já posto em coordenadas do mundo, com
     * [pxPorUnidade] pixels por unidade. Com [opacidades], cada camada é composta com a dela.
     */
    fun desenhar(canvas: Canvas, itens: List<ItemEsboco>, pxPorUnidade: Float, opacidades: Map<String, Float>?) {
        var camadaAtual: String? = null
        var salvoCamada = -1
        var pular = false
        for (it in itens) {
            if (it.camada != camadaAtual) {
                if (salvoCamada >= 0) { canvas.restoreToCount(salvoCamada); salvoCamada = -1 }
                camadaAtual = it.camada
                val alfa = opacidades?.get(it.camada) ?: 1f
                pular = alfa <= 0f
                if (!pular && alfa < 1f) salvoCamada = canvas.saveLayerAlpha(null, (alfa * 255f + 0.5f).toInt().coerceIn(0, 255))
            }
            if (pular) continue
            desenharItem(canvas, it, pxPorUnidade)
        }
        if (salvoCamada >= 0) canvas.restoreToCount(salvoCamada)
    }

    private fun desenharItem(canvas: Canvas, it: ItemEsboco, px: Float) {
        val salvo = canvas.save()
        it.corte?.let { k -> recortar(canvas, k, corte) }
        val tr = it.tr
        if (!tr.identidade) {
            matriz.setValues(floatArrayOf(tr.a, tr.c, tr.e, tr.b, tr.d, tr.f, 0f, 0f, 1f))
            canvas.concat(matriz)
        }
        // Pixels por unidade local deste item.
        val pxLocal = px * (if (tr.identidade) 1f else max(tr.escalaMedia, 1e-6f))
        when (it) {
            is ItemEsboco.Linha -> desenharLinha(canvas, it, pxLocal)
            is ItemEsboco.Figura -> {
                rect.set(0f, 0f, it.largura, it.altura)
                val b = it.bitmap
                when {
                    b != null -> canvas.drawBitmap(b, null, rect, figura)
                    it.pdf -> canvas.drawRect(rect, branco)
                    else -> canvas.drawRect(rect, vazio)
                }
                if (it.pdf || b == null) {
                    borda.strokeWidth = 1f / pxLocal
                    canvas.drawRect(rect, borda)
                }
            }
            is ItemEsboco.Texto -> {
                textoPaint.color = it.cor
                textoPaint.alpha = 0x80
                var k = 0
                while (k + 3 < it.barras.size) {
                    rect.set(it.barras[k], it.barras[k + 1], it.barras[k + 2], it.barras[k + 3])
                    val r = rect.height() / 2f
                    canvas.drawRoundRect(rect, r, r, textoPaint)
                    k += 4
                }
            }
            is ItemEsboco.Cartao -> {
                rect.set(0f, 0f, it.largura, it.altura)
                val raio = it.altura * 0.18f
                cartaoFundo.color = it.fundo
                cartaoBorda.color = it.borda
                cartaoBorda.strokeWidth = max(it.altura * 0.032f, 1f / pxLocal)
                canvas.drawRoundRect(rect, raio, raio, cartaoFundo)
                canvas.drawRoundRect(rect, raio, raio, cartaoBorda)
            }
        }
        canvas.restoreToCount(salvo)
    }

    private fun desenharLinha(canvas: Canvas, l: ItemEsboco.Linha, pxLocal: Float) {
        if (l.n <= 0) return
        // Nada mais fino que ~0,6 px (some), e amostras a menos de ~0,6 px umas das outras somem.
        val largura = max(l.largura, 0.6f / pxLocal)
        if (indices.size < l.n) indices = IntArray(l.n)
        val k = Esboco.decimar(l.xs, l.ys, l.n, 0.6f / pxLocal, indices)
        if (k == 1 || (k == 2 && l.xs[indices[0]] == l.xs[indices[1]] && l.ys[indices[0]] == l.ys[indices[1]])) {
            pontoPaint.color = l.cor
            canvas.drawCircle(l.xs[indices[0]], l.ys[indices[0]], largura / 2f, pontoPaint)
            return
        }
        caminho.rewind()
        caminho.moveTo(l.xs[indices[0]], l.ys[indices[0]])
        for (i in 1 until k) caminho.lineTo(l.xs[indices[i]], l.ys[indices[i]])
        linha.color = l.cor
        linha.strokeWidth = largura
        canvas.drawPath(caminho, linha)
    }
}

package br.caderno.tela

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderNode
import android.view.View
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import br.caderno.Viewport
import br.caderno.dados.Anexos
import br.caderno.modelo.Cena
import br.caderno.modelo.Afim
import br.caderno.modelo.Elemento
import br.caderno.modelo.FonteImagem
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Imagem
import br.caderno.modelo.Visor
import br.caderno.modelo.Link
import br.caderno.modelo.CartaoLink
import br.caderno.modelo.Retangulo
import br.caderno.modelo.Traco
import br.caderno.ui.Fundo
import br.caderno.ui.PapelFundo
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Traços terminados, desenhados por blocos (tiles) de [TAM_BLOCO] unidades do mundo.
 * Cada bloco é uma lista de desenho (RenderNode) gravada uma vez e reaproveitada no pan e no
 * zoom; só é regravada quando um traço dele muda. Blocos fora da tela não são desenhados
 * (culling), e o índice espacial diz quais traços entram em cada bloco.
 */
@SuppressLint("ViewConstructor")
class CamadaTracos(context: Context, private val viewport: Viewport) : View(context) {
    private val renderizador = CanvasStrokeRenderer.create()
    /** As malhas do Ink do caderno aberto; cada sessão tem a sua (os ids se repetem entre cadernos). */
    var tinta = CacheTinta()
        private set
    private var cena: Cena? = null

    /** Chegou bitmap novo de uma imagem (a seleção, desenhada por outra View, também precisa redesenhar). */
    var aoChegarImagem: () -> Unit = {}

    /** O que o cartão de um link mostra (o nome do destino vem da árvore, que muda sem o caderno mudar). */
    var cartaoDe: (Link) -> CartaoLink = { CartaoLink(CartaoLink.Icone.QUEBRADO, "", "", false) }
    private val desenhoLink = DesenhoLink()
    private val desenhoVisor = DesenhoVisor()
    private val corte = Path()

    /**
     * A página aberta de cada visualizador, como uma imagem (para o [CacheImagens]): mesmo id do
     * visualizador, refeita quando a página ou a posição dele mudam.
     */
    private val paginasVisor = HashMap<IdElemento, Imagem>()

    /** A árvore mudou (renomear, mover para a Lixeira...): regrava os blocos que têm links. */
    fun invalidarLinks() {
        val c = cena ?: return
        for (el in c.todos) if (el is Link && el.visivel) invalidarArea(el.limitesMundo)
    }

    /** Bitmaps das imagens do caderno aberto; cada sessão tem o seu. */
    private var imagens = CacheImagens(null, {}, {})

    private class Bloco(val node: RenderNode) {
        var sujo = true
        var escalaGravada = 0f
        var vazio = false
    }

    private val blocos = HashMap<Long, Bloco>()
    private val mundoParaTela = Matrix()
    private val tmp = Matrix()

    /** Traços escondidos aqui porque a seleção os desenha por cima enquanto são arrastados. */
    private val ocultos = HashSet<IdElemento>()

    var fundo = Fundo.LISO
        set(v) { field = v; invalidate() }

    var papel = PapelFundo.BRANCO
        set(v) {
            field = v
            setBackgroundColor(v.corPapel)
            tracoFundo.color = v.corPonto
            tracoLinha.color = v.corLinha
            if (desenhoLink.escuro != v.escuro) {
                desenhoLink.escuro = v.escuro
                desenhoVisor.escuro = v.escuro
                invalidarLinks()
                invalidarVisores()
            }
            invalidate()
        }

    /** Cor de destaque do estilo visual, usada nos cartões de link. */
    fun definirAcentoLinks(cor: Int) {
        if (desenhoLink.acento == cor) return
        desenhoLink.acento = cor
        desenhoVisor.acento = cor
        invalidarLinks()
        invalidarVisores()
    }

    private fun invalidarVisores() {
        val c = cena ?: return
        for (v in c.visores) if (v.visivel) invalidarArea(v.limitesMundo)
    }

    /** true durante pan/pinça: não regrava blocos por causa do zoom (só no fim do gesto). */
    var navegando = false
        set(v) {
            field = v
            if (!v) invalidate()
        }

    fun fechar() = imagens.fechar()

    // Diagnóstico
    var blocosDesenhados = 0; private set
    var tracosNaTela = 0; private set
    var msUltimoQuadro = 0f; private set

    private val tracoFundo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = papel.corPonto; strokeWidth = 1f }
    private val tracoLinha = Paint().apply { color = papel.corLinha; strokeWidth = 1f }

    init {
        setBackgroundColor(papel.corPapel)
    }

    /** Troca o caderno desenhado; [novaTinta] vem já com as malhas preparadas no carregamento. */
    fun definirCena(c: Cena?, novaTinta: CacheTinta = CacheTinta(), anexos: Anexos? = null) {
        imagens.fechar()
        cena = c
        tinta = novaTinta
        imagens = CacheImagens(
            anexos,
            aoChegar = { id ->
                c?.elemento(id)?.let { invalidarArea(it.limitesMundo) }
                aoChegarImagem()
            },
            aoDescartar = { id -> c?.elemento(id)?.let { descartarArea(it.limitesMundo) } },
        )
        ocultos.clear()
        paginasVisor.clear()
        for (b in blocos.values) b.node.discardDisplayList()
        blocos.clear()
        invalidate()
    }

    fun definirMatriz(m: Matrix) {
        mundoParaTela.set(m)
        invalidate()
    }

    /** Marca para regravar os blocos que tocam [r] (no mundo). */
    fun invalidarArea(r: Retangulo?) {
        if (r == null || r.vazio) return
        val tx0 = bloco(r.esq); val tx1 = bloco(r.dir)
        val ty0 = bloco(r.topo); val ty1 = bloco(r.base)
        if ((tx1 - tx0 + 1).toLong() * (ty1 - ty0 + 1) > 10_000) {
            invalidarTudo(); return
        }
        for (ty in ty0..ty1) for (tx in tx0..tx1) blocos[chave(tx, ty)]?.sujo = true
        invalidate()
    }

    /** Como [invalidarArea], mas também solta já as listas gravadas (para liberar bitmaps de imagens). */
    private fun descartarArea(r: Retangulo) {
        if (r.vazio) return
        for (ty in bloco(r.topo)..bloco(r.base)) for (tx in bloco(r.esq)..bloco(r.dir)) {
            val b = blocos[chave(tx, ty)] ?: continue
            b.node.discardDisplayList()
            b.sujo = true
        }
        invalidate()
    }

    fun invalidarTudo() {
        for (b in blocos.values) b.sujo = true
        invalidate()
    }

    fun ocultar(ids: Collection<IdElemento>) {
        ocultos += ids
        invalidarIds(ids)
    }

    fun mostrar(ids: Collection<IdElemento>) {
        ocultos -= ids.toSet()
        invalidarIds(ids)
    }

    private fun invalidarIds(ids: Collection<IdElemento>) {
        val c = cena ?: return
        for (id in ids) c.elemento(id)?.let { invalidarArea(it.limitesMundo) }
    }

    /**
     * Desenha um elemento avulso (seleção sendo arrastada) com uma transformação extra no mundo.
     * O que é de uma página fica cortado nela; se o visualizador também está sendo arrastado
     * (escondido aqui), o corte anda junto.
     */
    fun desenharElemento(canvas: Canvas, el: Elemento, extraMundo: Matrix?) {
        val alfa = ((cena?.opacidade(el) ?: 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        if (alfa < 255) {
            val salvo = canvas.saveLayerAlpha(null, alfa)
            desenharElementoOpaco(canvas, el, extraMundo)
            canvas.restoreToCount(salvo)
        } else {
            desenharElementoOpaco(canvas, el, extraMundo)
        }
    }

    private fun desenharElementoOpaco(canvas: Canvas, el: Elemento, extraMundo: Matrix?) {
        val c = cena
        val v = c?.visorQueCorta(el)
        val cortou = v != null
        if (v != null) {
            canvas.save()
            caminhoPagina(v, c.dono(el.id)!!.pagina)
            if (extraMundo != null && v.id in ocultos) corte.transform(extraMundo)
            corte.transform(mundoParaTela)
            canvas.clipPath(corte)
        }
        when (el) {
            is Traco -> desenharTraco(canvas, el, extraMundo)
            is Imagem, is Link, is Visor -> {
                matrizDe(el)
                if (extraMundo != null) tmp.postConcat(extraMundo)
                tmp.postConcat(mundoParaTela)
                canvas.save()
                canvas.concat(tmp)
                when (el) {
                    is Imagem -> imagens.desenhar(canvas, el)
                    is Link -> desenhoLink.desenhar(canvas, el, cartaoDe(el))
                    is Visor -> desenharVisorLocal(canvas, el)
                    else -> Unit
                }
                canvas.restore()
            }
        }
        if (cortou) canvas.restore()
    }

    /** [corte] = a página [pagina] de [v], no mundo. */
    private fun caminhoPagina(v: Visor, pagina: Int) {
        val k = v.cantosPagina(pagina)
        corte.reset()
        corte.moveTo(k[0], k[1])
        for (j in 1 until 4) corte.lineTo(k[2 * j], k[2 * j + 1])
        corte.close()
    }

    /** A página aberta de [v] como imagem, posta no mundo onde ela aparece. */
    private fun paginaComoImagem(v: Visor): Imagem {
        val c = cena!!
        val p = c.paginaAtual(v)
        val r = v.pagina(p)
        val tr = v.props.transformacao.apos(Afim.translacao(r.esq, r.topo))
        val atual = paginasVisor[v.id]
        if (atual != null && atual.fonte.pagina == p && atual.props.transformacao == tr &&
            atual.largura == r.largura && atual.altura == r.altura
        ) return atual
        return Imagem(
            v.id, v.z, FonteImagem(v.anexo, p), r.largura, r.altura,
            v.props.copy(transformacao = tr), v.versaoProps, v.versaoCria,
        ).also { paginasVisor[v.id] = it }
    }

    /** Desenha o visualizador nas coordenadas locais dele: a página aberta e a faixa embaixo. */
    private fun desenharVisorLocal(canvas: Canvas, v: Visor) {
        val c = cena ?: return
        val p = c.paginaAtual(v)
        val r = v.pagina(p)
        canvas.save()
        canvas.translate(r.esq, r.topo)
        imagens.desenhar(canvas, paginaComoImagem(v))
        canvas.restore()
        desenhoVisor.desenharFaixa(canvas, v, p)
    }

    private fun matrizDe(el: Elemento) {
        val tr = el.props.transformacao
        tmp.setValues(floatArrayOf(tr.a, tr.c, tr.e, tr.b, tr.d, tr.f, 0f, 0f, 1f))
    }

    /** Desenha um traço avulso (seleção sendo arrastada) com uma transformação extra no mundo. */
    fun desenharTraco(canvas: Canvas, t: Traco, extraMundo: Matrix?) {
        val s = tinta[t] ?: return
        tmp.reset()
        val tr = t.props.transformacao
        tmp.setValues(floatArrayOf(tr.a, tr.c, tr.e, tr.b, tr.d, tr.f, 0f, 0f, 1f))
        if (extraMundo != null) tmp.postConcat(extraMundo)
        tmp.postConcat(mundoParaTela)
        canvas.save()
        canvas.concat(tmp)
        renderizador.draw(canvas, s, tmp)
        canvas.restore()
    }

    override fun onDraw(canvas: Canvas) {
        val inicio = System.nanoTime()
        desenharFundo(canvas)
        val c = cena ?: return
        val visivel = Retangulo(
            viewport.paraMundoX(0f), viewport.paraMundoY(0f),
            viewport.paraMundoX(width.toFloat()), viewport.paraMundoY(height.toFloat()),
        )
        val tx0 = bloco(visivel.esq); val tx1 = bloco(visivel.dir)
        val ty0 = bloco(visivel.topo); val ty1 = bloco(visivel.base)
        var desenhados = 0
        var tracos = 0
        val hw = canvas.isHardwareAccelerated
        atualizarImagens(c, visivel)
        canvas.save()
        canvas.concat(mundoParaTela)
        for (ty in ty0..ty1) for (tx in tx0..tx1) {
            val area = areaBloco(tx, ty)
            if (!hw) {
                // Sem aceleração (não deve acontecer no tablet): desenha direto, sem cache.
                canvas.save(); canvas.clipRect(area.esq, area.topo, area.dir, area.base)
                desenharPorCamada(canvas, c, c.visiveisEm(area).filter { it.id !in ocultos }, area)
                canvas.restore()
                continue
            }
            val k = chave(tx, ty)
            var b = blocos[k]
            if (b == null) {
                // Bloco nunca visto: só cria se tiver algum traço.
                if (c.indice.consultar(area).isEmpty()) continue
                b = Bloco(RenderNode("bloco").apply {
                    setPosition(area.esq.toInt(), area.topo.toInt(), area.dir.toInt(), area.base.toInt())
                    clipToBounds = true
                })
                blocos[k] = b
            }
            val mudouZoom = b.escalaGravada > 0f &&
                (viewport.escala / b.escalaGravada > 1.6f || b.escalaGravada / viewport.escala > 1.6f)
            // O sistema solta a lista de um RenderNode que ficou um quadro sem ser desenhado (bloco
            // que saiu da tela): ao voltar, ele precisa ser gravado de novo.
            val perdeuLista = !b.vazio && !b.node.hasDisplayList()
            if (b.sujo || perdeuLista || (mudouZoom && !navegando)) gravar(b, area, c)
            if (b.vazio) continue
            canvas.drawRenderNode(b.node)
            desenhados++
            tracos += c.indice.consultar(area).size
        }
        canvas.restore()
        blocosDesenhados = desenhados
        tracosNaTela = tracos
        msUltimoQuadro = (System.nanoTime() - inicio) / 1e6f
    }

    private fun gravar(b: Bloco, area: Retangulo, c: Cena) {
        val lista = c.visiveisEm(area).filter { it.id !in ocultos }
        b.sujo = false
        b.escalaGravada = viewport.escala
        b.vazio = lista.isEmpty()
        if (b.vazio) {
            b.node.discardDisplayList(); return
        }
        val rc = b.node.beginRecording()
        try {
            rc.translate(-area.esq, -area.topo)
            desenharPorCamada(rc, c, lista, area)
        } finally {
            b.node.endRecording()
        }
    }

    /**
     * Desenha [lista] (já na ordem de desenho, então cada camada vem junta) e compõe cada camada
     * com a opacidade dela. Camada a 0% nem é desenhada.
     */
    private fun desenharPorCamada(canvas: Canvas, c: Cena, lista: List<Elemento>, area: Retangulo) {
        var i = 0
        while (i < lista.size) {
            val camada = c.camadaDe(lista[i].id)
            var j = i
            while (j < lista.size && c.camadaDe(lista[j].id) == camada) j++
            val alfa = (c.opacidade(lista[i]) * 255f + 0.5f).toInt().coerceIn(0, 255)
            if (alfa > 0) {
                val camadaSalva = if (alfa < 255) canvas.saveLayerAlpha(area.esq, area.topo, area.dir, area.base, alfa) else -1
                for (k in i until j) desenharDireto(canvas, lista[k])
                if (camadaSalva >= 0) canvas.restoreToCount(camadaSalva)
            }
            i = j
        }
    }

    /**
     * Miniatura da camada [camadaId] no pedaço [area] do mundo, encaixada (sem distorcer) num
     * bitmap [largura] x [altura] de fundo transparente. Desenha em software (o Ink cai no
     * desenho por Path), mesmo com a camada oculta e sem a opacidade dela.
     */
    fun miniatura(c: Cena, camadaId: String, area: Retangulo, largura: Int, altura: Int): Bitmap? {
        if (largura <= 0 || altura <= 0 || area.vazio) return null
        val bmp = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val esc = min(largura / area.largura, altura / area.altura)
        cv.translate((largura - area.largura * esc) / 2f, (altura - area.altura * esc) / 2f)
        cv.scale(esc, esc)
        cv.translate(-area.esq, -area.topo)
        cv.clipRect(area.esq, area.topo, area.dir, area.base)
        val lista = c.elementosDaCamada(camadaId)
            .filter { c.visivelSeMostrada(it) && it.limitesMundo.intersecta(area) }
            .sortedBy { c.chaveDesenho(it) }
        for (el in lista) desenharDireto(cv, el)
        return bmp
    }

    /** Pede às imagens perto da tela a resolução certa e solta as que estão longe, se faltar memória. */
    private fun atualizarImagens(c: Cena, visivel: Retangulo) {
        val perto = visivel.expandir(maxOf(visivel.largura, visivel.altura) * 0.5f)
        if (c.imagens.isEmpty() && c.visores.isEmpty()) return
        val ids = HashSet<IdElemento>()
        for (im in c.imagens) {
            if (!c.naTela(im) || !im.limitesMundo.intersecta(perto)) continue
            imagens.atualizar(im, visivel, viewport.escala, navegando)
            ids += im.id
        }
        for (v in c.visores) {
            if (!v.visivel || !v.limitesMundo.intersecta(perto)) continue
            imagens.atualizar(paginaComoImagem(v), visivel, viewport.escala, navegando)
            ids += v.id
        }
        imagens.aparar(ids)
    }

    private fun desenharDireto(canvas: Canvas, el: Elemento) {
        val v = cena?.visorQueCorta(el)
        if (v == null) {
            desenharSemCorte(canvas, el)
            return
        }
        canvas.save()
        caminhoPagina(v, cena!!.dono(el.id)!!.pagina)
        canvas.clipPath(corte)
        desenharSemCorte(canvas, el)
        canvas.restore()
    }

    private fun desenharSemCorte(canvas: Canvas, el: Elemento) {
        val t = when (el) {
            is Traco -> el
            is Imagem -> {
                matrizDe(el)
                canvas.save()
                canvas.concat(tmp)
                imagens.desenhar(canvas, el)
                canvas.restore()
                return
            }
            is Link -> {
                matrizDe(el)
                canvas.save()
                canvas.concat(tmp)
                desenhoLink.desenhar(canvas, el, cartaoDe(el))
                canvas.restore()
                return
            }
            is Visor -> {
                matrizDe(el)
                canvas.save()
                canvas.concat(tmp)
                desenharVisorLocal(canvas, el)
                canvas.restore()
                return
            }
        }
        val s = tinta[t] ?: return
        val tr = t.props.transformacao
        if (tr.identidade) {
            renderizador.draw(canvas, s, mundoParaTela)
            return
        }
        tmp.setValues(floatArrayOf(tr.a, tr.c, tr.e, tr.b, tr.d, tr.f, 0f, 0f, 1f))
        canvas.save()
        canvas.concat(tmp)
        tmp.postConcat(mundoParaTela)
        renderizador.draw(canvas, s, tmp)
        canvas.restore()
    }

    private fun desenharFundo(canvas: Canvas) {
        if (fundo == Fundo.LISO) return
        val passoBase = if (fundo == Fundo.PONTOS) 40f else 32f
        val minimoTela = if (fundo == Fundo.PONTOS) 24f else 14f
        var passo = passoBase
        while (passo * viewport.escala < minimoTela) passo *= 2f
        val x0 = floor(viewport.paraMundoX(0f) / passo) * passo
        val y0 = floor(viewport.paraMundoY(0f) / passo) * passo
        val x1 = viewport.paraMundoX(width.toFloat())
        val y1 = viewport.paraMundoY(height.toFloat())
        when (fundo) {
            Fundo.PONTOS -> {
                val r = max(1.5f, 1f * resources.displayMetrics.density)
                var y = y0
                while (y <= y1) {
                    var x = x0
                    while (x <= x1) {
                        canvas.drawCircle(viewport.paraTelaX(x), viewport.paraTelaY(y), r, tracoFundo)
                        x += passo
                    }
                    y += passo
                }
            }
            Fundo.LINHAS, Fundo.QUADRICULADO -> {
                tracoLinha.strokeWidth = max(1f, resources.displayMetrics.density * 0.75f)
                var y = y0
                while (y <= y1) {
                    val sy = viewport.paraTelaY(y)
                    canvas.drawLine(0f, sy, width.toFloat(), sy, tracoLinha)
                    y += passo
                }
                if (fundo == Fundo.QUADRICULADO) {
                    var x = x0
                    while (x <= x1) {
                        val sx = viewport.paraTelaX(x)
                        canvas.drawLine(sx, 0f, sx, height.toFloat(), tracoLinha)
                        x += passo
                    }
                }
            }
            Fundo.LISO -> Unit
        }
    }

    private fun bloco(v: Float) = floor(v / TAM_BLOCO).toDouble().coerceIn(-1e8, 1e8).toInt()
    private fun chave(tx: Int, ty: Int) = (tx.toLong() shl 32) or (ty.toLong() and 0xffffffffL)
    private fun areaBloco(tx: Int, ty: Int) =
        Retangulo(tx * TAM_BLOCO, ty * TAM_BLOCO, (tx + 1) * TAM_BLOCO, (ty + 1) * TAM_BLOCO)

    companion object {
        const val TAM_BLOCO = 1024f
    }
}

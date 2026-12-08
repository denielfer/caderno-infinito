package br.caderno.tela

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderNode
import android.os.Handler
import android.os.Looper
import android.os.Trace
import android.view.View
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import br.caderno.Viewport
import br.caderno.dados.Diagnostico
import br.caderno.dados.Anexos
import br.caderno.modelo.CaixaTexto
import br.caderno.modelo.Cena
import br.caderno.modelo.Afim
import br.caderno.modelo.Elemento
import br.caderno.modelo.Esboco
import br.caderno.modelo.FonteImagem
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Imagem
import br.caderno.modelo.Visor
import br.caderno.modelo.Link
import br.caderno.dados.MiniaturasDestino
import br.caderno.modelo.CartaoLink
import br.caderno.modelo.NivelDetalhe
import br.caderno.modelo.OrdemRegravacao
import br.caderno.modelo.Retangulo
import br.caderno.modelo.Traco
import br.caderno.ui.Fundo
import br.caderno.ui.PapelFundo
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * O que já está no caderno (traços terminados, imagens, links, PDFs), desenhado por blocos
 * (tiles) de [TAM_BLOCO] unidades do mundo.
 *
 * Com zoom normal, cada bloco tem uma lista de desenho (RenderNode) por camada, gravada uma vez e
 * reaproveitada no pan e no zoom: camadas translúcidas são compostas com `saveLayerAlpha` no
 * canvas já escalado (mudar a opacidade não regrava nada) e só a camada que mudou é regravada.
 * Depois de um zoom grande, os blocos são regravados aos poucos (um orçamento por quadro, do
 * centro para fora), para não travar um quadro inteiro.
 *
 * Com o zoom muito afastado ([NivelDetalhe]), os blocos viram imagens desenhadas em segundo plano
 * com o traço simplificado ([DesenhoEsboco]): o custo deixa de crescer com o número de traços.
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

    /** Layouts das caixas de texto (refeitos quando o conteúdo muda). */
    val textos = CacheLayoutsTexto()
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
        for (el in c.links) if (el.visivel) invalidarArea(el.limitesMundo, c.camadaDe(el.id))
    }

    /** Bitmaps das imagens do caderno aberto; cada sessão tem o seu. */
    private var imagens = CacheImagens(null, {}, {})

    /** Imagens e ícones das prévias dos links da web do caderno aberto e fotos dos destinos. */
    private var miniaturas = CacheMiniaturas(null) {}

    /** Onde estão as fotos dos destinos dos links internos (definir antes de [definirCena]). */
    var miniaturasDestino: MiniaturasDestino? = null

    /** A foto de [chave] mudou: os cartões que a mostram são redesenhados. */
    fun miniaturaMudou(chave: String) {
        miniaturas.esquecer(chave)
        invalidarLinks()
    }

    /** O pedaço de uma camada num bloco, gravado numa lista de desenho. */
    private class No(val node: RenderNode) {
        var sujo = true
        var escalaGravada = 0f
        var vazio = true
    }

    /** Um bloco da tela: um [No] por camada que tem algo nele. [sujo]: rever quais camadas estão nele. */
    private class Bloco {
        val nos = HashMap<String, No>()
        var sujo = true
    }

    private val blocos = HashMap<Long, Bloco>()

    /** Um bloco do modo de imagens (zoom afastado). */
    private class BlocoImagem(val chave: Long, val nivel: Int, val area: Retangulo) {
        var bitmap: Bitmap? = null
        /** Sobe a cada mudança no que está no bloco. */
        var versaoConteudo = 0
        var conteudoDesenhado = -1
        var aparenciaDesenhada = -1L
        /** Desenhado e sem nada dentro. */
        var vazio = false
        var pedindo = false
        var usoEm = 0L
        @Volatile var descartado = false
        val bytes get() = bitmap?.allocationByteCount ?: 0
    }

    private val blocosImagem = HashMap<Long, BlocoImagem>()
    /** Os níveis que têm blocos em [blocosImagem] (para invalidar sem varrer todos). */
    private val niveisComImagens = HashSet<Int>()
    private var usandoImagens = false
    @Volatile private var nivelAtual = 0
    private var quadro = 0L
    private var ultimoQuadroComImagens = 0L
    private val pinturaBloco = Paint(Paint.FILTER_BITMAP_FLAG)
    private val rectBloco = RectF()
    private val rectFonte = android.graphics.Rect()

    /**
     * Threads dos esboços (blocos do zoom afastado e miniaturas das camadas). Mais de uma: ao
     * abrir um caderno já afastado, a tela inteira espera por elas.
     */
    private val trabalhador: ExecutorService = Executors.newFixedThreadPool(THREADS_ESBOCO) { r ->
        Thread(r, "esbocos").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    /** Um por thread de [trabalhador] (guarda caminhos e tintas reaproveitados). */
    private val desenhoEsboco = ThreadLocal.withInitial { DesenhoEsboco() }
    private val principal = Handler(Looper.getMainLooper())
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
        for (v in c.visores) if (v.visivel) invalidarArea(v.limitesMundo, c.camadaDe(v.id))
    }

    /** true durante pan/pinça: não regrava blocos por causa do zoom (só no fim do gesto). */
    var navegando = false
        set(v) {
            field = v
            if (!v) invalidate()
        }

    fun fechar() {
        imagens.fechar()
        miniaturas.fechar()
        descartarImagens()
        trabalhador.shutdown()
    }

    /** A ordem ou a opacidade de alguma camada mudou ([Cena.versaoAparencia]): só recompor. */
    fun aparenciaMudou() = invalidate()

    // Diagnóstico
    var blocosDesenhados = 0; private set
    var msUltimoQuadro = 0f; private set

    /** Elementos na tela agora (conta só quando o diagnóstico pede, não a cada quadro). */
    fun contarNaTela(): Int = cena?.indice?.consultar(areaVisivel())?.size ?: 0

    /** O modo de desenho, para o diagnóstico. */
    fun descreverModo(): String =
        if (!usandoImagens) "vetores"
        else "imagens n$nivelAtual (${blocosImagem.size} blocos, ${blocosImagem.values.sumOf { it.bytes } / (1024 * 1024)} MB)"

    private val tracoFundo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = papel.corPonto; strokeWidth = 1f; strokeCap = Paint.Cap.ROUND
    }
    private var pontosFundo = FloatArray(0)
    private val tracoLinha = Paint().apply { color = papel.corLinha; strokeWidth = 1f }

    init {
        setBackgroundColor(papel.corPapel)
    }

    /** Troca o caderno desenhado; [novaTinta] vem já com as malhas preparadas no carregamento. */
    fun definirCena(c: Cena?, novaTinta: CacheTinta = CacheTinta(), anexos: Anexos? = null) {
        imagens.fechar()
        textos.limpar()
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
        miniaturas.fechar()
        val destinos = miniaturasDestino
        miniaturas = CacheMiniaturas({ k -> destinos?.arquivo(k) ?: anexos?.arquivo(k) }) {
            invalidarLinks()
            aoChegarImagem()
        }
        val m = miniaturas
        desenhoLink.miniatura = { m.obter(it) }
        ocultos.clear()
        abertoEmNs = if (c != null) System.nanoTime() else 0L
        paginasVisor.clear()
        for (b in blocos.values) for (no in b.nos.values) no.node.discardDisplayList()
        blocos.clear()
        descartarImagens()
        invalidate()
    }

    fun definirMatriz(m: Matrix) {
        mundoParaTela.set(m)
        invalidate()
    }

    /**
     * Marca para regravar o que toca [r] (no mundo): só a [camada], se dada; senão todas.
     */
    fun invalidarArea(r: Retangulo?, camada: String? = null) {
        if (r == null || r.vazio) return
        val tx0 = bloco(r.esq); val tx1 = bloco(r.dir)
        val ty0 = bloco(r.topo); val ty1 = bloco(r.base)
        if ((tx1 - tx0 + 1).toLong() * (ty1 - ty0 + 1) > 10_000) {
            invalidarTudo(); return
        }
        for (ty in ty0..ty1) for (tx in tx0..tx1) {
            val b = blocos[chave(tx, ty)] ?: continue
            b.sujo = true
            if (camada == null) for (no in b.nos.values) no.sujo = true else b.nos[camada]?.sujo = true
        }
        invalidarImagens(r)
        invalidate()
    }

    /** O conteúdo dos blocos de imagem que tocam [r] mudou (a imagem atual fica até a nova chegar). */
    private fun invalidarImagens(r: Retangulo) {
        for (n in niveisComImagens) {
            val tx0 = NivelDetalhe.bloco(r.esq, n); val tx1 = NivelDetalhe.bloco(r.dir, n)
            val ty0 = NivelDetalhe.bloco(r.topo, n); val ty1 = NivelDetalhe.bloco(r.base, n)
            if ((tx1 - tx0 + 1).toLong() * (ty1 - ty0 + 1) > blocosImagem.size) {
                for (e in blocosImagem.values) if (e.nivel == n && e.area.intersecta(r)) e.versaoConteudo++
            } else {
                for (ty in ty0..ty1) for (tx in tx0..tx1) blocosImagem[NivelDetalhe.chave(n, tx, ty)]?.let { it.versaoConteudo++ }
            }
        }
    }

    /** Como [invalidarArea], mas também solta já as listas gravadas (para liberar bitmaps de imagens). */
    private fun descartarArea(r: Retangulo) {
        if (r.vazio) return
        for (ty in bloco(r.topo)..bloco(r.base)) for (tx in bloco(r.esq)..bloco(r.dir)) {
            val b = blocos[chave(tx, ty)] ?: continue
            b.sujo = true
            for (no in b.nos.values) {
                no.node.discardDisplayList()
                no.sujo = true
            }
        }
        invalidate()
    }

    fun invalidarTudo() {
        for (b in blocos.values) {
            b.sujo = true
            for (no in b.nos.values) no.sujo = true
        }
        for (e in blocosImagem.values) e.versaoConteudo++
        invalidate()
    }

    private fun descartarImagens() {
        for (e in blocosImagem.values) { e.descartado = true; e.bitmap = null }
        blocosImagem.clear()
        niveisComImagens.clear()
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
        for (id in ids) c.elemento(id)?.let { invalidarArea(it.limitesMundo, c.camadaDe(id)) }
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
            val k = v.cantosPagina(c.dono(el.id)!!.pagina)
            if (extraMundo != null && v.id in ocultos) extraMundo.mapPoints(k)
            mundoParaTela.mapPoints(k)
            recortar(canvas, k, corte)
        }
        when (el) {
            is Traco -> desenharTraco(canvas, el, extraMundo)
            is Imagem, is Link, is Visor, is CaixaTexto -> {
                matrizDe(el)
                if (extraMundo != null) tmp.postConcat(extraMundo)
                tmp.postConcat(mundoParaTela)
                canvas.save()
                canvas.concat(tmp)
                when (el) {
                    is Imagem -> imagens.desenhar(canvas, el)
                    is Link -> desenhoLink.desenhar(canvas, el, cartaoDe(el), proporcaoDe(tmp))
                    is Visor -> desenharVisorLocal(canvas, el)
                    is CaixaTexto -> textos.de(el).draw(canvas)
                    else -> Unit
                }
                canvas.restore()
            }
        }
        if (cortou) canvas.restore()
    }

    private val pincelDestaqueTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    /**
     * Desenha uma caixa de texto com prévia de exclusão parcial (retângulos de destaque nos
     * caracteres marcados + [layout] já esmaecido/riscado), respeitando opacidade da camada e
     * recorte de página.
     */
    fun desenharTextoMarcado(
        canvas: Canvas,
        el: CaixaTexto,
        layout: android.text.Layout,
        retangulos: List<RectF>,
        corDestaque: Int,
    ) {
        val alfa = ((cena?.opacidade(el) ?: 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val salvoAlfa = if (alfa < 255) canvas.saveLayerAlpha(null, alfa) else -1
        val c = cena
        val v = c?.visorQueCorta(el)
        if (v != null) {
            canvas.save()
            val k = v.cantosPagina(c.dono(el.id)!!.pagina)
            mundoParaTela.mapPoints(k)
            recortar(canvas, k, corte)
        }
        matrizDe(el)
        tmp.postConcat(mundoParaTela)
        canvas.save()
        canvas.concat(tmp)
        pincelDestaqueTexto.color = (corDestaque and 0x00FFFFFF) or (0x24 shl 24)
        val raio = el.conteudo.tamanhoFonte * 0.14f
        for (r in retangulos) canvas.drawRoundRect(r, raio, raio, pincelDestaqueTexto)
        layout.draw(canvas)
        canvas.restore()
        if (v != null) canvas.restore()
        if (salvoAlfa >= 0) canvas.restoreToCount(salvoAlfa)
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

    private val valoresMatriz = FloatArray(9)

    /** Quanto [m] estica na largura em relação à altura (1: igual nos dois eixos). */
    private fun proporcaoDe(m: Matrix): Float {
        m.getValues(valoresMatriz)
        val sx = kotlin.math.hypot(valoresMatriz[Matrix.MSCALE_X], valoresMatriz[Matrix.MSKEW_Y])
        val sy = kotlin.math.hypot(valoresMatriz[Matrix.MSKEW_X], valoresMatriz[Matrix.MSCALE_Y])
        return if (sy > 0f) sx / sy else 1f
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

    private fun areaVisivel() = Retangulo(
        viewport.paraMundoX(0f), viewport.paraMundoY(0f),
        viewport.paraMundoX(width.toFloat()), viewport.paraMundoY(height.toFloat()),
    )

    override fun onDraw(canvas: Canvas) {
        val inicio = System.nanoTime()
        quadro++
        desenharFundo(canvas)
        val c = cena ?: return
        val visivel = areaVisivel()
        atualizarImagens(c, visivel)
        val hw = canvas.isHardwareAccelerated
        usandoImagens = hw && NivelDetalhe.usarImagens(viewport.escala, usandoImagens)
        canvas.save()
        canvas.concat(mundoParaTela)
        when {
            !hw -> desenharSemAceleracao(canvas, c, visivel)
            usandoImagens -> desenharImagens(canvas, c, visivel)
            else -> desenharVetores(canvas, c, visivel)
        }
        canvas.restore()
        // Saiu do zoom afastado faz um tempo: solta as imagens dos blocos.
        if (!usandoImagens && blocosImagem.isNotEmpty() && quadro - ultimoQuadroComImagens > 240) descartarImagens()
        msUltimoQuadro = (System.nanoTime() - inicio) / 1e6f
        if (abertoEmNs != 0L) medirAbertura(c)
    }

    /** Diagnóstico da abertura: quando o 1º quadro saiu e quando a tela ficou completa. */
    private var abertoEmNs = 0L
    private var primeiroQuadroMs = -1L

    private fun medirAbertura(c: Cena) {
        val ms = (System.nanoTime() - abertoEmNs) / 1_000_000
        if (primeiroQuadroMs < 0) {
            primeiroQuadroMs = ms
            Diagnostico.registrar("tela: 1º quadro ${ms} ms depois de conectar (gastou ${msUltimoQuadro.toInt()} ms, ${if (usandoImagens) "imagens" else "vetores"})")
        }
        val faltam = if (usandoImagens) blocosImagem.values.count { it.usoEm == quadro && it.bitmap == null && !it.vazio } else 0
        val imagensFaltando = imagens.esperando()
        if (faltam == 0 && imagensFaltando == 0) {
            val n = if (usandoImagens) blocosImagem.values.count { it.usoEm == quadro } else blocosDesenhados
            Diagnostico.registrar("tela: completa ${ms} ms depois de conectar ($n blocos)")
            abertoEmNs = 0L
            primeiroQuadroMs = -1L
        }
    }

    /** Um nó que só precisa ser regravado porque o zoom mudou (a qualidade da malha). */
    private class PedidoZoom(val no: No, val area: Retangulo, val camada: String)

    private val pedidosZoom = ArrayList<PedidoZoom>()
    private val nosCamada = ArrayList<RenderNode>()

    private fun desenharVetores(canvas: Canvas, c: Cena, visivel: Retangulo) {
        val camadas = c.camadas
        val tx0 = bloco(visivel.esq); val tx1 = bloco(visivel.dir)
        val ty0 = bloco(visivel.topo); val ty1 = bloco(visivel.base)
        pedidosZoom.clear()
        // Camada a 0% não é desenhada: não adianta manter a lista dela gravada.
        val desenhaveis = HashSet<String>()
        for (cam in camadas) if (!cam.oculta && cam.opacidade > 0f) desenhaveis += cam.id
        // 1) O que precisa estar certo já neste quadro: blocos novos ou mudados e listas perdidas.
        for (ty in ty0..ty1) for (tx in tx0..tx1) {
            val area = areaBloco(tx, ty)
            val b = blocos.getOrPut(chave(tx, ty)) { Bloco() }
            if (b.sujo) prepararBloco(b, area, c)
            for ((id, no) in b.nos) {
                if (no.vazio || id !in desenhaveis) continue
                // O sistema solta a lista de um RenderNode que ficou um quadro sem ser desenhado
                // (bloco que saiu da tela, camada oculta): ao voltar, ele precisa ser gravado de novo.
                if (no.sujo || !no.node.hasDisplayList()) gravar(no, area, c, id)
                else if (!navegando && mudouZoom(no)) pedidosZoom += PedidoZoom(no, area, id)
            }
        }
        // 2) A qualidade depois de um zoom: do centro para fora, até o orçamento do quadro.
        if (pedidosZoom.isNotEmpty()) {
            val ordem = OrdemRegravacao.porDistancia(pedidosZoom.map { it.area.centroX to it.area.centroY }, visivel.centroX, visivel.centroY)
            val limite = System.nanoTime() + ORCAMENTO_ZOOM_NS
            var feitos = 0
            for (i in ordem) {
                if (feitos > 0 && System.nanoTime() > limite) break
                val p = pedidosZoom[i]
                gravar(p.no, p.area, c, p.camada)
                feitos++
            }
            if (feitos < pedidosZoom.size) postInvalidateOnAnimation()
            pedidosZoom.clear()
        }
        // 3) Compõe: camada por camada. Sem usar node.alpha porque o HWUI promove RenderNode com
        // alpha < 1 (e sobreposição) para um RenderLayer no tamanho em unidades do mundo
        // (1024x1024 px, ignorando mundoParaTela), rasterizando em 1 px/dp e esticando na tela.
        // saveLayerAlpha no canvas já escalado aloca o buffer na resolução física da tela, sem
        // regravar nenhum nó e sem costuras entre blocos.
        var desenhados = 0
        for (cam in camadas) {
            if (cam.oculta || cam.opacidade <= 0f) continue
            val alfa = (cam.opacidade * 255f + 0.5f).toInt().coerceIn(0, 255)
            if (alfa <= 0) continue
            if (alfa == 255) {
                for (ty in ty0..ty1) for (tx in tx0..tx1) {
                    val no = blocos[chave(tx, ty)]?.nos?.get(cam.id) ?: continue
                    if (no.vazio) continue
                    canvas.drawRenderNode(no.node)
                    desenhados++
                }
            } else {
                nosCamada.clear()
                var esq = Float.POSITIVE_INFINITY
                var topo = Float.POSITIVE_INFINITY
                var dir = Float.NEGATIVE_INFINITY
                var base = Float.NEGATIVE_INFINITY
                for (ty in ty0..ty1) for (tx in tx0..tx1) {
                    val no = blocos[chave(tx, ty)]?.nos?.get(cam.id) ?: continue
                    if (no.vazio) continue
                    nosCamada += no.node
                    esq = min(esq, tx * TAM_BLOCO)
                    topo = min(topo, ty * TAM_BLOCO)
                    dir = max(dir, (tx + 1) * TAM_BLOCO)
                    base = max(base, (ty + 1) * TAM_BLOCO)
                }
                if (nosCamada.isNotEmpty()) {
                    val l = max(esq, visivel.esq)
                    val t = max(topo, visivel.topo)
                    val r = min(dir, visivel.dir)
                    val b = min(base, visivel.base)
                    if (l < r && t < b) {
                        val salvo = canvas.saveLayerAlpha(l, t, r, b, alfa)
                        for (node in nosCamada) canvas.drawRenderNode(node)
                        canvas.restoreToCount(salvo)
                        desenhados += nosCamada.size
                    }
                    nosCamada.clear()
                }
            }
        }
        blocosDesenhados = desenhados
    }

    private fun mudouZoom(no: No) = no.escalaGravada > 0f &&
        (viewport.escala / no.escalaGravada > 1.6f || no.escalaGravada / viewport.escala > 1.6f)

    /** Revê quais camadas estão no bloco e grava as novas ou mudadas. */
    private fun prepararBloco(b: Bloco, area: Retangulo, c: Cena) {
        val porCamada = agruparPorCamada(c, c.visiveisEm(area))
        for ((id, no) in b.nos) {
            if (id !in porCamada && !no.vazio) {
                no.node.discardDisplayList()
                no.vazio = true
            }
            if (id !in porCamada) no.sujo = false
        }
        for ((id, lista) in porCamada) {
            val no = b.nos.getOrPut(id) {
                No(RenderNode("bloco").apply {
                    setPosition(area.esq.toInt(), area.topo.toInt(), area.dir.toInt(), area.base.toInt())
                    clipToBounds = true
                })
            }
            if (no.sujo || no.vazio || !no.node.hasDisplayList()) gravarLista(no, area, lista)
        }
        b.sujo = false
    }

    /** [lista] (na ordem de desenho, então cada camada vem junta) separada por camada, sem os [ocultos]. */
    private fun agruparPorCamada(c: Cena, lista: List<Elemento>): LinkedHashMap<String, MutableList<Elemento>> {
        val saida = LinkedHashMap<String, MutableList<Elemento>>()
        for (el in lista) {
            if (el.id in ocultos) continue
            saida.getOrPut(c.camadaDe(el.id)) { ArrayList() } += el
        }
        return saida
    }

    private fun gravar(no: No, area: Retangulo, c: Cena, camada: String) {
        val lista = c.visiveisEm(area).filter { it.id !in ocultos && c.camadaDe(it.id) == camada }
        gravarLista(no, area, lista)
    }

    private fun gravarLista(no: No, area: Retangulo, lista: List<Elemento>) {
        no.sujo = false
        no.escalaGravada = viewport.escala
        no.vazio = lista.isEmpty()
        if (no.vazio) {
            no.node.discardDisplayList(); return
        }
        Trace.beginSection("caderno:gravarBloco ${lista.size}")
        val rc = no.node.beginRecording()
        try {
            rc.translate(-area.esq, -area.topo)
            for (el in lista) desenharDireto(rc, el)
        } finally {
            no.node.endRecording()
            Trace.endSection()
        }
    }

    /** Sem aceleração (não deve acontecer no tablet): desenha direto, sem cache. */
    private fun desenharSemAceleracao(canvas: Canvas, c: Cena, visivel: Retangulo) {
        canvas.save()
        canvas.clipRect(visivel.esq, visivel.topo, visivel.dir, visivel.base)
        val lista = c.visiveisEm(visivel).filter { it.id !in ocultos }
        var i = 0
        while (i < lista.size) {
            val camada = c.camadaDe(lista[i].id)
            var j = i
            while (j < lista.size && c.camadaDe(lista[j].id) == camada) j++
            val alfa = (c.opacidade(lista[i]) * 255f + 0.5f).toInt().coerceIn(0, 255)
            if (alfa > 0) {
                val salvo = if (alfa < 255) canvas.saveLayerAlpha(null, alfa) else -1
                for (k in i until j) desenharDireto(canvas, lista[k])
                if (salvo >= 0) canvas.restoreToCount(salvo)
            }
            i = j
        }
        canvas.restore()
    }

    // ------------------------------------------------------------------ zoom afastado (imagens)

    private fun desenharImagens(canvas: Canvas, c: Cena, visivel: Retangulo) {
        val nivel = NivelDetalhe.nivel(viewport.escala)
        nivelAtual = nivel
        ultimoQuadroComImagens = quadro
        niveisComImagens += nivel
        val aparencia = c.versaoAparencia
        val tx0 = NivelDetalhe.bloco(visivel.esq, nivel); val tx1 = NivelDetalhe.bloco(visivel.dir, nivel)
        val ty0 = NivelDetalhe.bloco(visivel.topo, nivel); val ty1 = NivelDetalhe.bloco(visivel.base, nivel)
        var desenhados = 0
        // Pedidos do centro para fora: é o que aparece primeiro ao abrir já afastado.
        val pedir = ArrayList<BlocoImagem>()
        for (ty in ty0..ty1) for (tx in tx0..tx1) {
            val k = NivelDetalhe.chave(nivel, tx, ty)
            val e = blocosImagem.getOrPut(k) { BlocoImagem(k, nivel, NivelDetalhe.area(nivel, tx, ty)) }
            e.usoEm = quadro
            val desatualizado = e.conteudoDesenhado != e.versaoConteudo || (!e.vazio && e.aparenciaDesenhada != aparencia)
            if (desatualizado && !e.pedindo) pedir += e
        }
        if (pedir.isNotEmpty()) {
            val ordem = OrdemRegravacao.porDistancia(pedir.map { it.area.centroX to it.area.centroY }, visivel.centroX, visivel.centroY)
            for (i in ordem) pedirImagem(pedir[i], c, aparencia)
        }
        for (ty in ty0..ty1) for (tx in tx0..tx1) {
            val e = blocosImagem[NivelDetalhe.chave(nivel, tx, ty)] ?: continue
            val bmp = e.bitmap
            if (bmp != null) {
                rectBloco.set(e.area.esq, e.area.topo, e.area.dir, e.area.base)
                canvas.drawBitmap(bmp, null, rectBloco, pinturaBloco)
                desenhados++
            } else if (!e.vazio) {
                desenharSubstituto(canvas, c, nivel, tx, ty, e.area)
            }
        }
        blocosDesenhados = desenhados
        apararImagens()
    }

    /** Monta o esboço do bloco aqui e o desenha na thread [trabalhador]. */
    private fun pedirImagem(e: BlocoImagem, c: Cena, aparencia: Long) {
        val versao = e.versaoConteudo
        val itens = esbocar(c, c.visiveisEm(e.area).filter { it.id !in ocultos })
        if (itens.isEmpty()) {
            e.bitmap = null
            e.vazio = true
            e.conteudoDesenhado = versao
            e.aparenciaDesenhada = aparencia
            return
        }
        val opacidades = c.camadas.associate { it.id to it.opacidade }
        e.vazio = false
        e.pedindo = true
        try {
            trabalhador.execute {
                // Já não é o nível da tela (o zoom continuou): não gasta tempo com ele.
                val bmp = if (e.descartado || e.nivel != nivelAtual) null else desenharBloco(e, itens, opacidades)
                principal.post {
                    e.pedindo = false
                    if (e.descartado || bmp == null) return@post
                    e.bitmap = bmp
                    e.vazio = false
                    e.conteudoDesenhado = versao
                    e.aparenciaDesenhada = aparencia
                    invalidate()
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            e.pedindo = false
        }
    }

    /** Na thread [trabalhador]. */
    private fun desenharBloco(e: BlocoImagem, itens: List<ItemEsboco>, opacidades: Map<String, Float>): Bitmap {
        Trace.beginSection("caderno:esboco ${itens.size}")
        try {
            val lado = NivelDetalhe.LADO_PX
            val bmp = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val s = NivelDetalhe.pxPorUnidade(e.nivel)
            cv.scale(s, s)
            cv.translate(-e.area.esq, -e.area.topo)
            desenhoEsboco.get()!!.desenhar(cv, itens, s, opacidades)
            return bmp
        } finally {
            Trace.endSection()
        }
    }

    /**
     * Enquanto a imagem de um bloco não chega: o mesmo lugar num nível vizinho já pronto, ou os
     * blocos de vetores que ainda têm lista (estavam na tela agora há pouco).
     */
    private fun desenharSubstituto(canvas: Canvas, c: Cena, nivel: Int, tx: Int, ty: Int, area: Retangulo) {
        // Um nível acima (mais afastado): o pedaço da imagem dele que cobre este bloco.
        for (j in 1..2) {
            val pai = blocosImagem[NivelDetalhe.chave(nivel + j, tx shr j, ty shr j)] ?: continue
            val bmp = pai.bitmap ?: continue
            val s = bmp.width / pai.area.largura
            rectFonte.set(
                ((area.esq - pai.area.esq) * s).toInt(), ((area.topo - pai.area.topo) * s).toInt(),
                ((area.dir - pai.area.esq) * s).toInt(), ((area.base - pai.area.topo) * s).toInt(),
            )
            rectBloco.set(area.esq, area.topo, area.dir, area.base)
            canvas.drawBitmap(bmp, rectFonte, rectBloco, pinturaBloco)
            return
        }
        // Um nível abaixo (mais perto): as quatro imagens dele.
        if (nivel > 0) {
            var achou = 0
            for (dy in 0..1) for (dx in 0..1) {
                val f = blocosImagem[NivelDetalhe.chave(nivel - 1, 2 * tx + dx, 2 * ty + dy)] ?: continue
                val bmp = f.bitmap ?: continue
                rectBloco.set(f.area.esq, f.area.topo, f.area.dir, f.area.base)
                canvas.drawBitmap(bmp, null, rectBloco, pinturaBloco)
                achou++
            }
            if (achou > 0) return
        }
        // Os vetores que ainda estão gravados (a passagem do zoom normal para o afastado).
        if (nivel > 2) return
        val camadas = c.camadas
        val bx0 = bloco(area.esq); val bx1 = bloco(area.dir)
        val by0 = bloco(area.topo); val by1 = bloco(area.base)
        for (cam in camadas) {
            if (cam.oculta || cam.opacidade <= 0f) continue
            val alfa = (cam.opacidade * 255f + 0.5f).toInt().coerceIn(0, 255)
            if (alfa <= 0) continue
            var salvo = -1
            for (by in by0 until by1) for (bx in bx0 until bx1) {
                val no = blocos[chave(bx, by)]?.nos?.get(cam.id) ?: continue
                if (no.vazio || no.sujo || !no.node.hasDisplayList()) continue
                if (alfa < 255 && salvo < 0) salvo = canvas.saveLayerAlpha(area.esq, area.topo, area.dir, area.base, alfa)
                canvas.drawRenderNode(no.node)
            }
            if (salvo >= 0) canvas.restoreToCount(salvo)
        }
    }

    /** Solta as imagens que não estão na tela quando passam de [ORCAMENTO_IMAGENS]. */
    private fun apararImagens() {
        var total = 0L
        for (e in blocosImagem.values) total += e.bytes
        if (total <= ORCAMENTO_IMAGENS && blocosImagem.size < 4096) return
        val candidatos = blocosImagem.values.filter { it.usoEm < quadro }.sortedBy { it.usoEm }
        for (e in candidatos) {
            if (total <= ORCAMENTO_IMAGENS && blocosImagem.size < 4096) break
            total -= e.bytes
            e.descartado = true
            e.bitmap = null
            blocosImagem.remove(e.chave)
        }
        niveisComImagens.retainAll(blocosImagem.values.mapTo(HashSet()) { it.nivel })
        niveisComImagens += nivelAtual
    }

    // ------------------------------------------------------------------ esboços

    /** Copia da cena o que é preciso para desenhar [lista] fora da thread principal. */
    private fun esbocar(c: Cena, lista: List<Elemento>): List<ItemEsboco> {
        val saida = ArrayList<ItemEsboco>(lista.size)
        for (el in lista) {
            val camada = c.camadaDe(el.id)
            val corte = c.visorQueCorta(el)?.let { v -> c.dono(el.id)?.let { v.cantosPagina(it.pagina) } }
            saida += when (el) {
                is Traco -> ItemEsboco.Linha(
                    camada, el.props.transformacao, corte,
                    el.entradas.xs, el.entradas.ys, el.entradas.tamanho, Esboco.largura(el), Esboco.cor(el),
                )
                is Imagem -> ItemEsboco.Figura(camada, el.props.transformacao, corte, imagens.baseDe(el), el.largura, el.altura, el.fonte.ehPdf)
                is Link -> {
                    val cores = CoresCartaoLink.de(desenhoLink.acento, desenhoLink.escuro, cartaoDe(el).valido)
                    ItemEsboco.Cartao(camada, el.props.transformacao, corte, el.largura, el.altura, cores.fundo, cores.borda)
                }
                is Visor -> {
                    val pagina = paginaComoImagem(el)
                    ItemEsboco.Figura(camada, pagina.props.transformacao, null, imagens.baseDe(pagina), pagina.largura, pagina.altura, true)
                }
                is CaixaTexto -> ItemEsboco.Texto(camada, el.props.transformacao, corte, DesenhoTexto.barras(textos.de(el)), el.props.cor)
            }
        }
        return saida
    }

    /**
     * Miniatura da camada [camadaId] no pedaço [area] do mundo, encaixada (sem distorcer) num
     * bitmap [largura] x [altura] de fundo transparente, desenhada em segundo plano com o traço
     * simplificado; [pronto] recebe o bitmap na thread principal. Mostra o conteúdo mesmo com a
     * camada oculta e sem a opacidade dela.
     */
    fun pedirMiniatura(c: Cena, camadaId: String, area: Retangulo, largura: Int, altura: Int, pronto: (Bitmap?) -> Unit) {
        if (largura <= 0 || altura <= 0 || area.vazio) { pronto(null); return }
        val camada = c.camada(camadaId)
        // Camada à mostra: o índice já tem só o que está na tela; oculta: fora do índice.
        val lista = if (camada != null && !camada.oculta) {
            c.indice.consultar(area).mapNotNull { c.elemento(it) }.filter { c.camadaDe(it.id) == camadaId }
        } else {
            c.elementosDaCamada(camadaId).filter { c.visivelSeMostrada(it) && it.limitesMundo.intersecta(area) }
        }.sortedBy { c.chaveDesenho(it) }
        val itens = esbocar(c, lista)
        try {
            trabalhador.execute {
                Trace.beginSection("caderno:miniatura ${itens.size}")
                val bmp = try {
                    Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).also { b ->
                        if (itens.isNotEmpty()) {
                            val cv = Canvas(b)
                            val esc = min(largura / area.largura, altura / area.altura)
                            cv.translate((largura - area.largura * esc) / 2f, (altura - area.altura * esc) / 2f)
                            cv.scale(esc, esc)
                            cv.translate(-area.esq, -area.topo)
                            cv.clipRect(area.esq, area.topo, area.dir, area.base)
                            desenhoEsboco.get()!!.desenhar(cv, itens, esc, null)
                        }
                    }
                } finally {
                    Trace.endSection()
                }
                principal.post { pronto(bmp) }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            pronto(null)
        }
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
        recortar(canvas, v.cantosPagina(cena!!.dono(el.id)!!.pagina), corte)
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
                desenhoLink.desenhar(canvas, el, cartaoDe(el), proporcaoDe(tmp))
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
            is CaixaTexto -> {
                matrizDe(el)
                canvas.save()
                canvas.concat(tmp)
                textos.de(el).draw(canvas)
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
                // Todos os pontos numa chamada só (pontas redondas = círculos).
                val r = max(1.5f, 1f * resources.displayMetrics.density)
                val nx = ((x1 - x0) / passo).toInt() + 1
                val ny = ((y1 - y0) / passo).toInt() + 1
                val total = 2 * nx.coerceAtLeast(0) * ny.coerceAtLeast(0)
                if (pontosFundo.size < total) pontosFundo = FloatArray(total)
                var k = 0
                for (j in 0 until ny) {
                    val sy = viewport.paraTelaY(y0 + j * passo)
                    for (i in 0 until nx) {
                        pontosFundo[k++] = viewport.paraTelaX(x0 + i * passo)
                        pontosFundo[k++] = sy
                    }
                }
                tracoFundo.strokeWidth = 2f * r
                canvas.drawPoints(pontosFundo, 0, k, tracoFundo)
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
        const val TAM_BLOCO = NivelDetalhe.TAM_BASE

        /** Tempo por quadro para regravar blocos só pela qualidade depois de um zoom. */
        private const val ORCAMENTO_ZOOM_NS = 4_000_000L
        private val THREADS_ESBOCO = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 3)

        /** Memória para as imagens dos blocos do zoom afastado. */
        private const val ORCAMENTO_IMAGENS = 96L * 1024 * 1024
    }
}

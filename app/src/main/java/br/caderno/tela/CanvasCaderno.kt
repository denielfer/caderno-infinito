package br.caderno.tela

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import android.view.inputmethod.InputMethodManager
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.compose.ui.graphics.toArgb
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor
import br.caderno.FiltroDeToque
import br.caderno.GestoNavegacao
import br.caderno.MedidorTaxa
import br.caderno.Papel
import br.caderno.Pinceis
import br.caderno.Ponto
import br.caderno.Viewport
import br.caderno.dados.Anexos
import br.caderno.dados.Codec
import br.caderno.dados.SessaoCaderno
import br.caderno.modelo.Afim
import br.caderno.modelo.Camada
import br.caderno.modelo.Camadas
import br.caderno.modelo.Alca
import br.caderno.modelo.Alteracao
import br.caderno.modelo.Borracha
import br.caderno.modelo.CaixaTexto
import br.caderno.modelo.ConteudoTexto
import br.caderno.modelo.TipoLista
import br.caderno.modelo.TipoTrecho
import br.caderno.modelo.Editor
import br.caderno.modelo.Entradas
import br.caderno.modelo.Estilo
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Laco
import br.caderno.modelo.NovaImagem
import br.caderno.modelo.Destino
import br.caderno.modelo.Dono
import br.caderno.modelo.Link
import br.caderno.modelo.ExibicaoLink
import br.caderno.modelo.Visor
import br.caderno.modelo.ZonaVisor
import br.caderno.modelo.Posicionamento
import br.caderno.modelo.Geo
import br.caderno.modelo.Retangulo
import br.caderno.modelo.Selecao
import br.caderno.modelo.TipoPincel
import br.caderno.ui.EstadoApp
import br.caderno.ui.EstadoEdicaoTexto
import br.caderno.ui.Ferramenta
import br.caderno.ui.Fundo
import br.caderno.ui.ModoBorracha
import br.caderno.ui.PapelFundo
import br.caderno.ui.TokensVisual
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * O canvas do caderno. Caneta (e mouse, no emulador) usa a ferramenta atual; dedo faz pan e
 * pinça; dedo perto da caneta é palma. O traço em andamento fica no InProgressStrokesView
 * (front-buffer, a menor latência do Ink) e os terminados na [CamadaTracos], por blocos.
 */
@SuppressLint("ViewConstructor")
class CanvasCaderno(context: Context, private val estado: EstadoApp) : FrameLayout(context) {
    private val densidade = resources.displayMetrics.density
    private val viewport = Viewport(escala = densidade, base = densidade)
    private val mundoParaTela = Matrix()
    private val telaParaMundo = Matrix()
    private val identidade = Matrix()

    private val filtro = FiltroDeToque()
    private val gesto = GestoNavegacao()
    private val taxa = MedidorTaxa()

    val camada = CamadaTracos(context, viewport)
    private val emAndamento = InProgressStrokesView(context)
    private val sobreposicao = Sobreposicao(context)
    private val preditor = MotionEventPredictor.newInstance(this)

    private var sessao: SessaoCaderno? = null
    private val editor: Editor? get() = sessao?.editor

    /** Abre o anel de cores: (x, y na janela, botão da caneta ou 0, para recolorir a seleção?). */
    /** (x, y na janela, bit do botão em buttonState ou 0, para a seleção, aberto pela caneta). */
    var abrirAnel: (Float, Float, Int, Boolean, Boolean) -> Unit = { _, _, _, _, _ -> }

    /** O botão de cores, vindo como tecla, foi solto. */
    var soltarBotaoCores: () -> Unit = {}

    /** Chamado quando o estado de desfazer/refazer muda. */
    var aoMudarHistorico: () -> Unit = {}

    /** As camadas (ou quem está nelas, ou a ativa) mudaram. */
    var aoMudarCamadas: () -> Unit = {}

    /** O que está desenhado nas camadas dadas mudou (para refazer as miniaturas delas). */
    var aoMudarConteudo: (Set<String>) -> Unit = {}

    /** Recado curto para o usuário (ex.: a camada ativa está travada). */
    var aoAvisar: (String) -> Unit = {}

    /** O botão "Camada" do menu da seleção foi tocado: escolher para onde levar a seleção. */
    var aoEscolherCamadaDaSelecao: () -> Unit = {}

    /** "Exibir" no menu da seleção: escolher como os links selecionados (ids) mostram o destino. */
    var aoEscolherExibicaoDaSelecao: (List<IdElemento>) -> Unit = {}

    /** A caixa de texto em edição mudou (formato no cursor, tamanho ou lugar), ou a edição acabou. */
    var aoMudarEdicaoTexto: () -> Unit = {}

    // --- Caixa de texto ---
    /** A caixa de texto sendo editada (o campo do Android fica por cima do canvas). */
    private var edicao: EdicaoTexto? = null
    /** Onde a caneta encostou com a ferramenta Texto (tela): onde nasce a caixa se ela escrever. */
    private var textoX0 = 0f
    private var textoY0 = 0f
    /** O gesto atual começou dentro do campo de texto: vai para ele, não para o canvas. */
    private var gestoNoCampo = false
    /** Arrasto de um lado de uma caixa de texto selecionada: muda a largura da linha. */
    private var alcaLargura = false
    private var previaTexto: CaixaTexto? = null

    // --- Gesto em andamento ---
    private enum class Acao { NENHUMA, TRACO, BORRACHA, LACO, ALCA, ENGOLIR, TEXTO }
    private var acao = Acao.NENHUMA
    private var ponteiroCaneta = -1
    private var tracoAtual: InProgressStrokeId? = null
    private val estilosEmAndamento = HashMap<InProgressStrokeId, Estilo>()
    private val ponteirosNavegacao = linkedSetOf<Int>()

    // Borracha
    private var borrachaX = Float.NaN
    private var borrachaY = Float.NaN
    private var cursorBorracha: Ponto? = null
    private val gesto3 = GestoBotaoTres(densidade)
    private var menuX = 0f
    private var menuY = 0f

    // Laço e seleção
    private val pontosLaco = ArrayList<Float>()
    private var selecao: Selecao? = null
    private var alcaAtiva: Alca? = null
    private var alcaInicial = Afim.IDENTIDADE
    private var alcaX0 = 0f
    private var alcaY0 = 0f
    private var deltaVivo = Afim.IDENTIDADE
    private val matrizDelta = Matrix()

    // Dedo: segurar parado sobre uma imagem a seleciona; com seleção, o dedo usa o menu e as alças.
    private var dedoId = -1
    private var dedoX0 = 0f
    private var dedoY0 = 0f
    private var dedoX = 0f
    private var dedoY = 0f
    private var dedoMexeu = false
    /** A ação em andamento (alça ou toque no menu) é de um dedo, não da caneta. */
    private var acaoPorDedo = false
    private val folgaToque = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val segurarDedo = Runnable { aoSegurarDedo() }

    // Botões da caneta
    private var botoesAntes = 0
    private var hoverX = Float.NaN
    private var hoverY = Float.NaN

    // Voo suave da câmera
    private var animCamera: ValueAnimator? = null
    private val interpCamera = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    private val interpEntrada = DecelerateInterpolator(1.6f)
    private var selecaoAbertaEmMs = 0L

    // Diagnóstico
    @Volatile private var ferramentaVista = "—"
    @Volatile private var pressao = 0f
    @Volatile private var pressaoMin = 0f
    @Volatile private var pressaoMax = 0f
    @Volatile private var taxaHz = 0
    @Volatile private var ignorados = 0
    private var ultimaTecla = "—"
    private var ultimosBotoes = 0

    init {
        // Sem fundo próprio: a camada pinta o papel (evita pintar a tela inteira duas vezes).
        addView(camada, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(emAndamento, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(sobreposicao, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        camada.aoChegarImagem = { sobreposicao.invalidate() }
        emAndamento.eagerInit()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Teclado abrindo ou fechando: a caixa em edição não pode ficar embaixo dele.
            setWindowInsetsAnimationCallback(object : WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onProgress(insets: WindowInsets, anims: MutableList<WindowInsetsAnimation>) = insets
                override fun onEnd(animation: WindowInsetsAnimation) { garantirEdicaoVisivel() }
            })
        }
        emAndamento.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
            override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) = aoTerminarTracos(strokes)
        })
        atualizarMatrizes()
    }

    // ------------------------------------------------------------------ sessão

    fun conectar(s: SessaoCaderno, tinta: CacheTinta) {
        encerrarSelecao(voltarParaCaneta = false)
        sessao = s
        s.editor.aoMudarHistorico = { aoMudarHistorico() }
        s.editor.aoMudarCamadas = {
            // Desfazer pode apagar a camada ativa: passa para uma que existe.
            s.editor.camadaAtiva = s.cena.camadaValida(s.editor.camadaAtiva)
            // Ordem e opacidade não geram alterações de elementos: a tela só recompõe.
            camada.aparenciaMudou()
            aoMudarCamadas()
        }
        s.editor.camadaAtiva = s.cena.camadaValida(null)
        camada.definirCena(s.cena, tinta, Anexos(s.pasta))
        estado.fundo = Fundo.doCodigo(s.cena.meta("fundo"))
        camada.fundo = estado.fundo
        estado.papel = PapelFundo.doCodigo(s.cena.meta("papel"))
        camada.papel = estado.papel
        estado.zoomPorcento = (viewport.zoomRelativo * 100).roundToInt()
        aoMudarHistorico()
        aoMudarCamadas()
    }

    /** Solta o caderno aberto (ao trocar de caderno): até o próximo [conectar], a caneta não desenha. */
    fun desconectar() {
        encerrarEdicaoTexto()
        fecharEspiada()
        cancelarAnimacaoCamera()
        encerrarSelecao(voltarParaCaneta = false)
        sessao = null
        camada.definirCena(null)
        aoMudarHistorico()
        aoMudarCamadas()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelarAnimacaoCamera()
    }

    /** Um dedo encostando agora navegaria (não é palma, com a caneta por perto)? */
    fun dedoNavegaria(agoraMs: Long) = filtro.papel(FiltroDeToque.FERRAMENTA_DEDO, agoraMs) == Papel.NAVEGACAO

    /** Repassa à camada o que mudou na cena (chamado pelo editor). */
    fun aoMudarCena(alteracoes: List<Alteracao>) {
        val c = editor?.cena ?: return
        val mudaram = HashSet<String>()
        for (a in alteracoes) {
            val agora = c.camadaDe(a.id)
            val antes = a.camadaAntes ?: agora
            camada.invalidarArea(a.antes, antes)
            camada.invalidarArea(a.depois, agora)
            mudaram += antes; mudaram += agora
            // Só solta a malha de quem foi apagado: o que sai da tela por troca de página volta já já.
            if (a.depois == null && c.elemento(a.id)?.visivel != true) camada.tinta.remover(a.id)
        }
        if (mudaram.isNotEmpty()) aoMudarConteudo(mudaram)
    }

    // ------------------------------------------------------------------ camadas

    /** As camadas do caderno aberto, de baixo para cima. */
    val camadas: List<Camada> get() = editor?.cena?.camadas.orEmpty()

    /** A camada em que se desenha agora. */
    val camadaAtiva: String get() = editor?.camadaAtiva ?: Camadas.BASE

    fun escolherCamada(id: String) {
        val ed = editor ?: return
        val nova = ed.cena.camadaValida(id)
        if (nova == ed.camadaAtiva) return
        encerrarSelecao(voltarParaCaneta = false)
        ed.camadaAtiva = nova
        aoMudarCamadas()
    }

    fun criarCamada() {
        val ed = editor ?: return
        encerrarSelecao(voltarParaCaneta = false)
        ed.criarCamada()
        aoMudarCamadas()
    }

    /** Apaga a camada e o que é dela (com desfazer). Devolve quantos elementos foram junto, -1 se não apagou. */
    fun apagarCamada(id: String): Int {
        val ed = editor ?: return -1
        encerrarSelecao(voltarParaCaneta = false)
        val n = ed.apagarCamada(id)
        aoMudarCamadas()
        return n
    }

    fun quantosNaCamada(id: String) = editor?.quantosNaCamada(id) ?: 0

    fun renomearCamada(id: String, nome: String) { editor?.renomearCamada(id, nome) }

    fun definirOculta(id: String, oculta: Boolean) {
        if (oculta && id == camadaAtiva) encerrarSelecao(voltarParaCaneta = false)
        editor?.definirOculta(id, oculta)
    }

    fun definirTravada(id: String, travada: Boolean) {
        if (travada && id == camadaAtiva) encerrarSelecao(voltarParaCaneta = false)
        editor?.definirTravada(id, travada)
    }

    fun definirOpacidade(id: String, opacidade: Float) { editor?.definirOpacidade(id, opacidade) }

    /** Põe a camada na posição [posicao] de baixo para cima. */
    fun reordenarCamada(id: String, posicao: Int) { editor?.reordenarCamada(id, posicao) }

    /** Leva o que está selecionado para a camada [id] (e encerra a seleção). */
    fun moverSelecaoParaCamada(id: String) {
        val sel = selecao ?: return
        val ed = editor ?: return
        val ids = sel.ids
        encerrarSelecao(voltarParaCaneta = false)
        ed.moverParaCamada(ids, id)
    }

    /**
     * A camada ativa aceita edição? Se não (oculta ou travada), avisa e devolve false: a caneta
     * não desenha, não apaga e não seleciona.
     */
    private fun camadaAtivaEditavel(): Boolean {
        val c = editor?.cena?.camada(camadaAtiva) ?: return true
        if (c.editavel) return true
        aoAvisar(if (c.oculta) "A camada \"${c.nome}\" está oculta" else "A camada \"${c.nome}\" está travada")
        return false
    }

    /**
     * Miniatura da camada [id] no que se vê agora: [largura] x [altura] px, fundo transparente,
     * feita em segundo plano ([pronto] na thread principal). Mostra o conteúdo mesmo com a camada
     * oculta (e sem a opacidade dela).
     */
    fun pedirMiniaturaCamada(id: String, largura: Int, altura: Int, pronto: (Bitmap?) -> Unit) {
        val c = editor?.cena ?: return pronto(null)
        camada.pedirMiniatura(c, id, areaVisivel(), largura, altura, pronto)
    }

    val podeDesfazer get() = editor?.podeDesfazer == true
    val podeRefazer get() = editor?.podeRefazer == true

    fun desfazer() {
        encerrarEdicaoTexto()
        encerrarSelecao(voltarParaCaneta = false)
        editor?.desfazer()
    }

    fun refazer() {
        encerrarEdicaoTexto()
        encerrarSelecao(voltarParaCaneta = false)
        editor?.refazer()
    }

    /** Traços visíveis no caderno aberto. */
    val quantidadeTracos get() = editor?.cena?.quantidadeVisivel ?: 0

    /** Apaga todos os traços do caderno (desfazível). */
    fun limparTudo() {
        encerrarSelecao(voltarParaCaneta = false)
        editor?.limparTudo()
    }

    fun definirFundo(f: Fundo) {
        estado.fundo = f
        camada.fundo = f
        editor?.definirMeta("fundo", f.codigo)
    }

    fun definirPapel(p: PapelFundo) {
        estado.papel = p
        camada.papel = p
        editor?.definirMeta("papel", p.codigo)
    }

    fun atualizarVisual(tokens: TokensVisual) {
        sobreposicao.atualizarVisual(tokens)
        camada.definirAcentoLinks(tokens.acento.toArgb())
    }

    fun centralizar(animar: Boolean = true) {
        if (!animar || width <= 0 || height <= 0) {
            cancelarAnimacaoCamera()
            viewport.reiniciar()
            atualizarMatrizes()
            registrarZoom()
        } else {
            animarViewportPara(densidade, 0f, 0f)
        }
    }

    fun estadoViewport() = floatArrayOf(viewport.escala / densidade, viewport.deslocX, viewport.deslocY)

    fun restaurarViewport(v: FloatArray) {
        if (v.size != 3) return
        cancelarAnimacaoCamera()
        viewport.definir(v[0] * densidade, v[1], v[2])
        atualizarMatrizes()
        estado.zoomPorcento = (viewport.zoomRelativo * 100).roundToInt()
    }

    private fun registrarZoom() {
        estado.zoomPorcento = (viewport.zoomRelativo * 100).roundToInt()
        // O indicador some 1,8 s depois do último aviso: avisar a cada quadro da pinça só
        // reiniciaria o efeito dele à toa.
        val agora = SystemClock.uptimeMillis()
        if (agora - estado.ultimoZoomMs > 250L) estado.ultimoZoomMs = agora
    }

    /** A área do mundo que está na tela. */
    fun areaVisivel() = Retangulo(xMundo(0f), yMundo(0f), xMundo(width.toFloat()), yMundo(height.toFloat()))

    /** O caderno aberto agora (para quem importa em segundo plano conferir que ainda é o mesmo). */
    val sessaoAtual: SessaoCaderno? get() = sessao

    /** Troca como os links [ids] mostram o destino (null: o padrão dos Ajustes), num passo de desfazer. */
    fun definirExibicao(ids: List<IdElemento>, modo: ExibicaoLink?) {
        editor?.definirExibicao(ids, modo)
        sobreposicao.invalidate()
    }

    /** Toque rápido do dedo num link (sem seleção aberta). */
    var aoAbrirLink: (Link) -> Unit = {}

    /**
     * A caneta pairou [ESPIAR_MS] sobre um link: mostrar a espiada dele, com a caixa do cartão na
     * tela (esq, topo, dir, base, nas coordenadas desta View). Null: fechar a espiada.
     */
    var aoEspiarLink: (Link?, RectF) -> Unit = { _, _ -> }
    private var linkPairado: IdElemento? = null
    private var espiando = false
    private val abrirEspiada = Runnable {
        val l = linkPairado?.let { editor?.cena?.elemento(it) as? Link }?.takeIf { it.visivel } ?: return@Runnable
        val r = l.limitesMundo
        espiando = true
        aoEspiarLink(l, RectF(viewport.paraTelaX(r.esq), viewport.paraTelaY(r.topo), viewport.paraTelaX(r.dir), viewport.paraTelaY(r.base)))
    }

    /** Acompanha a caneta pairando: parada num link, abre a espiada; saindo dele, fecha. */
    private fun acompanharEspiada(e: MotionEvent) {
        val sai = e.actionMasked == MotionEvent.ACTION_HOVER_EXIT
        val link = if (sai || selecao != null || gesto3.apertado) null
        else editor?.cena?.linkEm(xMundo(e.x), yMundo(e.y))
        if (link?.id == linkPairado) return
        fecharEspiada()
        linkPairado = link?.id
        if (link != null) postDelayed(abrirEspiada, ESPIAR_MS)
    }

    fun fecharEspiada() {
        removeCallbacks(abrirEspiada)
        linkPairado = null
        if (espiando) {
            espiando = false
            aoEspiarLink(null, RectF())
        }
    }

    /** A caixa do link [id] na tela (coordenadas desta View); null se ele não existe mais. */
    fun caixaDoLink(id: IdElemento): RectF? {
        val l = editor?.cena?.elemento(id) as? Link ?: return null
        if (!l.visivel) return null
        val r = l.limitesMundo
        return RectF(viewport.paraTelaX(r.esq), viewport.paraTelaY(r.topo), viewport.paraTelaX(r.dir), viewport.paraTelaY(r.base))
    }

    /** Quantos pixels da tela vale uma unidade do mundo agora. */
    val escalaTela: Float get() = viewport.escala

    /** O lugar que está na tela: o centro, no mundo, e o zoom (1 = 100%). */
    fun lugarAtual() = Destino.Lugar(xMundo(width / 2f), yMundo(height / 2f), viewport.escala / densidade)

    /** Leva a tela até [lugar]: o centro dele no centro da tela, com o zoom dele. */
    fun irPara(lugar: Destino.Lugar, animar: Boolean = true) {
        val escala = (lugar.escala * densidade).coerceIn(Viewport.ESCALA_MIN * densidade, Viewport.ESCALA_MAX * densidade)
        val dx = width / 2f - lugar.x * escala
        val dy = height / 2f - lugar.y * escala
        if (!animar || width <= 0 || height <= 0) {
            cancelarAnimacaoCamera()
            viewport.definir(escala, dx, dy)
            atualizarMatrizes()
        } else {
            animarViewportPara(escala, dx, dy)
        }
    }

    private fun cancelarAnimacaoCamera() {
        animCamera?.let {
            animCamera = null
            it.cancel()
            camada.navegando = false
        }
    }

    private fun animarViewportPara(escalaAlvo: Float, dxAlvo: Float, dyAlvo: Float) {
        cancelarAnimacaoCamera()
        val escala0 = viewport.escala
        val dx0 = viewport.deslocX
        val dy0 = viewport.deslocY
        val escala1 = escalaAlvo.coerceIn(Viewport.ESCALA_MIN * densidade, Viewport.ESCALA_MAX * densidade)
        if (kotlin.math.abs(escala1 - escala0) < 1e-4f && kotlin.math.abs(dxAlvo - dx0) < 0.5f && kotlin.math.abs(dyAlvo - dy0) < 0.5f) {
            viewport.definir(escala1, dxAlvo, dyAlvo)
            atualizarMatrizes()
            registrarZoom()
            return
        }
        camada.navegando = true
        animCamera = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280L
            interpolator = interpCamera
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                val esc = escala0 * (escala1 / escala0).pow(t)
                val dx = dx0 + (dxAlvo - dx0) * t
                val dy = dy0 + (dyAlvo - dy0) * t
                viewport.definir(esc, dx, dy)
                atualizarMatrizes()
                registrarZoom()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animCamera === animation) {
                        animCamera = null
                        camada.navegando = false
                    }
                }
                override fun onAnimationCancel(animation: Animator) {
                    if (animCamera === animation) {
                        animCamera = null
                        camada.navegando = false
                    }
                }
            })
            start()
        }
    }

    /**
     * Põe um cartão de link para [destino] no meio da tela, já selecionado; [grande]: o cartão
     * alto, para a prévia de uma página com imagem.
     */
    fun inserirLink(destino: Destino, grande: Boolean = false) {
        val ed = editor ?: return
        if (!camadaAtivaEditavel()) return
        val lugar = Posicionamento.link(areaVisivel(), viewport.escala / densidade, grande)
        val tr = lugar.transformacao
        val dono = ed.cena.paginaEm(tr.x(lugar.largura / 2f, lugar.altura / 2f), tr.y(lugar.largura / 2f, lugar.altura / 2f))
        val id = ed.adicionarLink(destino, lugar.largura, lugar.altura, tr, dono)
        selecionar(listOf(id))
    }

    /**
     * Insere imagens num só passo de desfazer; com [selecionarNovas], já ficam selecionadas. Com
     * [naPagina], cada uma pertence à página de visualizador em que o centro dela cair.
     */
    fun inserirImagens(novas: List<NovaImagem>, selecionarNovas: Boolean, naPagina: Boolean = true) {
        val ed = editor ?: return
        if (!camadaAtivaEditavel()) return
        val comDono = if (!naPagina) novas else novas.map { n ->
            val tr = n.transformacao
            n.copy(dono = ed.cena.paginaEm(tr.x(n.largura / 2f, n.altura / 2f), tr.y(n.largura / 2f, n.altura / 2f)))
        }
        val ids = ed.adicionarImagens(comDono)
        if (selecionarNovas) selecionar(ids) else encerrarSelecao(voltarParaCaneta = false)
    }

    /** Põe um visualizador do PDF [anexo] no meio da tela, aberto na primeira página. */
    fun inserirVisor(anexo: String, paginasPt: List<Pair<Float, Float>>) {
        val ed = editor ?: return
        if (!camadaAtivaEditavel()) return
        encerrarSelecao(voltarParaCaneta = false)
        val vis = areaVisivel()
        val lugar = Posicionamento.visor(paginasPt, vis.centroX, vis.centroY)
        ed.adicionarVisor(anexo, paginasPt, lugar.largura, lugar.altura, lugar.transformacao)
    }

    /** Pede para escolher uma página: (visualizador, página aberta, total de páginas). */
    var aoEscolherPagina: (IdElemento, Int, Int) -> Unit = { _, _, _ -> }

    /** Abre a página [pagina] (a partir de 0) do visualizador [visor]. */
    fun irParaPagina(visor: IdElemento, pagina: Int) {
        val ed = editor ?: return
        // O que estava selecionado pode ser da página que vai fechar.
        encerrarSelecao(voltarParaCaneta = false)
        ed.mudarPagina(visor, pagina)
    }

    /**
     * Toque em (x, y) do mundo sobre um visualizador: os botões da faixa (caneta ou dedo) e, só
     * com o dedo ([pelaBorda]), as bordas da página viram a página. Devolve true se tratou.
     */
    private fun tocarVisor(x: Float, y: Float, pelaBorda: Boolean): Boolean {
        val ed = editor ?: return false
        val v = ed.cena.visorEm(x, y) ?: return false
        val inv = v.props.transformacao.inversa() ?: return false
        val p = ed.cena.paginaAtual(v)
        when (v.zonaEm(inv.x(x, y), inv.y(x, y), p)) {
            ZonaVisor.FAIXA_ANTERIOR -> virarPagina(v, p - 1)
            ZonaVisor.FAIXA_PROXIMA -> virarPagina(v, p + 1)
            ZonaVisor.FAIXA_NUMERO -> aoEscolherPagina(v.id, p, v.numPaginas)
            ZonaVisor.BORDA_ANTERIOR -> if (pelaBorda) virarPagina(v, p - 1) else return false
            ZonaVisor.BORDA_PROXIMA -> if (pelaBorda) virarPagina(v, p + 1) else return false
            ZonaVisor.PAGINA, null -> return false
        }
        return true
    }

    private fun virarPagina(v: Visor, p: Int) {
        if (p !in 0 until v.numPaginas) return
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        irParaPagina(v.id, p)
    }

    /** [ids] mais o que está na tela nas páginas dos visualizadores entre eles (move junto). */
    private fun comFilhosNaTela(ids: List<IdElemento>): List<IdElemento> {
        val c = editor?.cena ?: return ids
        val saida = LinkedHashSet(ids)
        for (id in ids) if (c.elemento(id) is Visor) for (f in c.filhosDe(id)) if (c.naTela(f)) saida += f.id
        return saida.toList()
    }

    /** A ferramenta mudou pela barra: some com a seleção se não for mais o laço. */
    fun ferramentaMudou() {
        if (estado.ferramenta != Ferramenta.TEXTO) encerrarEdicaoTexto()
        if (Build.VERSION.SDK_INT >= 34) {
            // Com a ferramenta Texto, escrever com a caneta em qualquer ponto do canvas vira texto:
            // o Android avisa (delegação de escrita) e a caixa nasce onde a caneta encostou.
            setHandwritingDelegatorCallback(if (estado.ferramenta == Ferramenta.TEXTO) Runnable { escritaComecou() } else null)
        }
        if (estado.ferramenta != Ferramenta.LACO) encerrarSelecao(voltarParaCaneta = false)
        if (estado.ferramenta != Ferramenta.BORRACHA) cursorBorracha = null
        sobreposicao.invalidate()
    }

    val temSelecao get() = selecao != null

    fun recolorirSelecao(cor: Int) {
        val s = selecao ?: return
        editor?.recolorir(s.ids, cor)
        sobreposicao.invalidate()
    }

    // ------------------------------------------------------------------ matrizes

    private fun atualizarMatrizes() {
        mundoParaTela.setScale(viewport.escala, viewport.escala)
        mundoParaTela.postTranslate(viewport.deslocX, viewport.deslocY)
        mundoParaTela.invert(telaParaMundo)
        camada.definirMatriz(mundoParaTela)
        edicao?.let { it.posicionar(mundoParaTela); avisarEdicao() }
        sobreposicao.invalidate()
    }

    private fun xMundo(x: Float) = viewport.paraMundoX(x)
    private fun yMundo(y: Float) = viewport.paraMundoY(y)

    // ------------------------------------------------------------------ eventos

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // Toques dentro do campo de texto em edição vão para ele (cursor, seleção, escrita).
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            gestoNoCampo = edicao?.contem(ev.x, ev.y) == true && ev.getToolType(0) != MotionEvent.TOOL_TYPE_ERASER
        }
        return !gestoNoCampo
    }
    override fun onInterceptHoverEvent(event: MotionEvent) = true

    override fun onHoverEvent(e: MotionEvent): Boolean {
        val tipo = e.getToolType(0)
        if (tipo == MotionEvent.TOOL_TYPE_STYLUS || tipo == MotionEvent.TOOL_TYPE_ERASER) {
            filtro.canetaVista(e.eventTime)
            hoverX = e.x; hoverY = e.y
            verificarBotoes(e)
            if (gesto3.apertado && gesto3.mover(e.y)) aplicarTamanho(gesto3.valor)
            val sai = e.actionMasked == MotionEvent.ACTION_HOVER_EXIT
            cursorBorracha = if (!sai && usandoBorracha(tipo)) Ponto(e.x, e.y) else null
            sobreposicao.invalidate()
            acompanharEspiada(e)
        }
        return true
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        // Roda do mouse (emulador): zoom no ponteiro.
        if (e.actionMasked == MotionEvent.ACTION_SCROLL && e.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) {
            val v = e.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (v != 0f) {
                cancelarAnimacaoCamera()
                viewport.zoom(1.15f.pow(v), e.x, e.y)
                atualizarMatrizes()
                registrarZoom()
                return true
            }
        }
        if (e.actionMasked == MotionEvent.ACTION_BUTTON_PRESS || e.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE) {
            verificarBotoes(e)
            return true
        }
        return super.onGenericMotionEvent(e)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val agora = e.eventTime
        if (estado.ferramenta == Ferramenta.CANETA) preditor.record(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> { fecharEspiada(); aoEncostar(e, agora) }
            MotionEvent.ACTION_MOVE -> aoMover(e, agora)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> aoSoltar(e, agora)
            MotionEvent.ACTION_CANCEL -> cancelarTudo(e)
        }
        return true
    }

    private fun aoEncostar(e: MotionEvent, agora: Long) {
        cancelarAnimacaoCamera()
        val i = e.actionIndex
        val id = e.getPointerId(i)
        val tipo = e.getToolType(i)
        ferramentaVista = FiltroDeToque.nome(tipo)

        when (filtro.papel(tipo, agora)) {
            Papel.DESENHO -> {
                if (acao != Acao.NENHUMA) return
                requestUnbufferedDispatch(e)
                verificarBotoes(e)
                filtro.canetaEncostada = true
                filtro.canetaVista(agora)
                if (ponteirosNavegacao.isNotEmpty()) {
                    ponteirosNavegacao.clear()
                    gesto.reiniciar()
                    camada.navegando = false
                }
                ponteiroCaneta = id
                iniciarAcaoCaneta(e, i, tipo)
            }
            Papel.NAVEGACAO -> {
                if (acaoPorDedo) return // outro dedo durante um arrasto da seleção pelo dedo
                if (ponteirosNavegacao.isEmpty() && acao == Acao.NENHUMA) {
                    val x = e.getX(i); val y = e.getY(i)
                    if (selecao != null && tocarSelecao(x, y)) {
                        ponteiroCaneta = id
                        acaoPorDedo = true
                        if (acao == Acao.NENHUMA) acao = Acao.ENGOLIR
                        return
                    }
                    dedoId = id; dedoX0 = x; dedoY0 = y; dedoX = x; dedoY = y; dedoMexeu = false
                    removeCallbacks(segurarDedo)
                    postDelayed(segurarDedo, SEGURAR_DEDO_MS)
                } else {
                    cancelarSegurarDedo()
                }
                ponteirosNavegacao += id
                gesto.reiniciar()
                camada.navegando = true
            }
            Papel.IGNORADO -> ignorados++
        }
    }

    /**
     * Toque (caneta ou dedo) em (x, y) da tela com a seleção aberta: um botão do menu é executado
     * (true), uma alça começa a [Acao.ALCA] (true); fora de tudo, false.
     */
    private fun tocarSelecao(x: Float, y: Float): Boolean {
        val sel = selecao ?: return false
        when (sobreposicao.botaoEm(x, y)) {
            BotaoSelecao.APAGAR -> { editor?.apagar(sel.ids); encerrarSelecao(true); return true }
            BotaoSelecao.DUPLICAR -> { duplicarSelecao(); return true }
            BotaoSelecao.COR -> {
                val r = sobreposicao.retanguloBotao(BotaoSelecao.COR)
                abrirAnelNaTela(r.centerX(), r.centerY(), 0, paraSelecao = true)
                return true
            }
            BotaoSelecao.CAMADA -> { aoEscolherCamadaDaSelecao(); return true }
            BotaoSelecao.EXIBIR -> {
                val c = editor?.cena
                aoEscolherExibicaoDaSelecao(sel.ids.filter { c?.elemento(it) is Link })
                return true
            }
            null -> Unit
        }
        val tol = 22f * densidade / viewport.escala
        val alca = sel.alcaEm(xMundo(x), yMundo(y), tol, DIST_GIRO_DP * densidade / viewport.escala) ?: return false
        acao = Acao.ALCA
        alcaAtiva = alca
        alcaLargura = sel.soLargura && (alca == Alca.LADO_L || alca == Alca.LADO_O)
        previaTexto = null
        alcaInicial = sel.transformacao
        alcaX0 = xMundo(x); alcaY0 = yMundo(y)
        deltaVivo = Afim.IDENTIDADE
        return true
    }

    /** O dedo ficou parado [SEGURAR_DEDO_MS] sobre uma imagem ou link: seleciona e passa a arrastá-lo. */
    private fun aoSegurarDedo() {
        if (dedoId < 0 || dedoMexeu || ponteirosNavegacao.size != 1 || acao != Acao.NENHUMA) return
        val ed = editor ?: return
        if (ed.cena.camada(ed.camadaAtiva)?.editavel != true) return
        val im = ed.cena.retangularEm(xMundo(dedoX), yMundo(dedoY), ed.camadaAtiva) ?: return
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        selecionar(listOf(im.id))
        val sel = selecao ?: return
        ponteirosNavegacao.remove(dedoId)
        gesto.reiniciar()
        camada.navegando = false
        acao = Acao.ALCA
        acaoPorDedo = true
        ponteiroCaneta = dedoId
        alcaAtiva = Alca.MOVER
        alcaInicial = sel.transformacao
        alcaX0 = xMundo(dedoX); alcaY0 = yMundo(dedoY)
        deltaVivo = Afim.IDENTIDADE
        dedoId = -1
    }

    private fun cancelarSegurarDedo() {
        removeCallbacks(segurarDedo)
        dedoId = -1
    }

    /** Seleciona [ids] (vai para o Selecionar). */
    private fun selecionar(ids: List<IdElemento>) {
        encerrarEdicaoTexto()
        val ed = editor ?: return
        encerrarSelecao(voltarParaCaneta = false)
        val sel = Selecao.de(ed.cena, comFilhosNaTela(ids)) ?: return
        if (estado.ferramenta != Ferramenta.LACO) estado.ferramenta = Ferramenta.LACO
        cursorBorracha = null
        selecao = sel
        selecaoAbertaEmMs = SystemClock.uptimeMillis()
        camada.ocultar(sel.ids)
        sobreposicao.invalidate()
    }

    private fun usandoBorracha(tipo: Int) = tipo == MotionEvent.TOOL_TYPE_ERASER || estado.ferramenta == Ferramenta.BORRACHA

    private fun iniciarAcaoCaneta(e: MotionEvent, i: Int, tipo: Int) {
        val x = e.getX(i)
        val y = e.getY(i)
        if (gesto3.apertado) {
            acao = Acao.ENGOLIR
            return
        }
        if (selecao != null) {
            // Menu da seleção, alças, ou fora (encerra e volta para a caneta).
            if (tocarSelecao(x, y)) {
                if (acao == Acao.NENHUMA) acao = Acao.ENGOLIR
                return
            }
            encerrarSelecao(voltarParaCaneta = true)
            acao = Acao.ENGOLIR
            return
        }

        when {
            usandoBorracha(tipo) -> {
                if (!camadaAtivaEditavel()) { acao = Acao.ENGOLIR; return }
                encerrarEdicaoTexto()
                acao = Acao.BORRACHA
                limparTextosMarcados()
                editor?.abrirGrupo()
                borrachaX = Float.NaN
                pressaoBorracha = e.getPressure(i)
                apagarAte(xMundo(x), yMundo(y))
                cursorBorracha = Ponto(x, y)
                sobreposicao.invalidate()
            }
            estado.ferramenta == Ferramenta.TEXTO -> {
                if (sessao == null || !camadaAtivaEditavel()) { acao = Acao.ENGOLIR; return }
                // Toque: abre/cria a caixa ao soltar. Escrita: o Android tira o gesto do canvas
                // (cancela) e chama a delegação, que cria a caixa aqui.
                acao = Acao.TEXTO
                textoX0 = x; textoY0 = y
            }
            estado.ferramenta == Ferramenta.LACO -> {
                if (!camadaAtivaEditavel()) { acao = Acao.ENGOLIR; return }
                acao = Acao.LACO
                pontosLaco.clear()
                pontosLaco += xMundo(x); pontosLaco += yMundo(y)
                sobreposicao.invalidate()
            }
            else -> {
                if (sessao == null) { acao = Acao.ENGOLIR; return }
                if (tocarVisor(xMundo(x), yMundo(y), pelaBorda = false)) { acao = Acao.ENGOLIR; return }
                if (!camadaAtivaEditavel()) { acao = Acao.ENGOLIR; return }
                acao = Acao.TRACO
                val p = e.getPressure(i)
                pressao = p; pressaoMin = p; pressaoMax = p
                taxa.limpar()
                val estilo = estiloAtual()
                tracoAtual = emAndamento.startStroke(e, ponteiroCaneta, Pinceis.brush(estilo, estilo.cor), telaParaMundo, identidade)
                    .also { estilosEmAndamento[it] = estilo }
            }
        }
    }

    private fun estiloAtual(): Estilo {
        val p = estado.pincel
        return Estilo(
            tipo = p,
            cor = Editor.corParaPincel(p, estado.cor),
            tamanho = estado.tamanhoAtual,
            pressaoMaxima = estado.sensibilidade.pressaoMaxima,
        )
    }

    private fun aoMover(e: MotionEvent, agora: Long) {
        if (acao != Acao.NENHUMA) {
            val i = e.findPointerIndex(ponteiroCaneta)
            if (i < 0) return
            if (!acaoPorDedo) filtro.canetaVista(agora)
            when (acao) {
                Acao.TRACO -> {
                    val traco = tracoAtual ?: return
                    taxa.registrar(agora, e.historySize + 1)
                    taxaHz = taxa.hz(agora)
                    for (h in 0 until e.historySize) registrarPressao(e.getHistoricalPressure(i, h))
                    registrarPressao(e.getPressure(i))
                    val previsto = preditor.predict()
                    try {
                        emAndamento.addToStroke(e, ponteiroCaneta, traco, previsto)
                    } finally {
                        previsto?.recycle()
                    }
                }
                Acao.BORRACHA -> {
                    for (h in 0 until e.historySize) {
                        pressaoBorracha = e.getHistoricalPressure(i, h)
                        apagarAte(xMundo(e.getHistoricalX(i, h)), yMundo(e.getHistoricalY(i, h)))
                    }
                    pressaoBorracha = e.getPressure(i)
                    apagarAte(xMundo(e.getX(i)), yMundo(e.getY(i)))
                    cursorBorracha = Ponto(e.getX(i), e.getY(i))
                    sobreposicao.invalidate()
                }
                Acao.LACO -> {
                    for (h in 0 until e.historySize) {
                        pontosLaco += xMundo(e.getHistoricalX(i, h)); pontosLaco += yMundo(e.getHistoricalY(i, h))
                    }
                    pontosLaco += xMundo(e.getX(i)); pontosLaco += yMundo(e.getY(i))
                    sobreposicao.invalidate()
                }
                Acao.ALCA -> {
                    val sel = selecao ?: return
                    val alca = alcaAtiva ?: return
                    if (alcaLargura) {
                        previaTexto = previaLargura(alca, xMundo(e.getX(i)) - alcaX0, yMundo(e.getY(i)) - alcaY0)
                    } else {
                        deltaVivo = sel.delta(alca, alcaInicial, alcaX0, alcaY0, xMundo(e.getX(i)), yMundo(e.getY(i)))
                    }
                    sobreposicao.invalidate()
                }
                Acao.ENGOLIR -> if (gesto3.apertado) {
                    // Ponta encostada com o botão do tamanho deslizando segurado: não escreve, só ajusta o tamanho.
                    hoverX = e.getX(i); hoverY = e.getY(i)
                    if (gesto3.mover(e.getY(i))) aplicarTamanho(gesto3.valor)
                    if (estado.ferramenta == Ferramenta.BORRACHA) cursorBorracha = Ponto(hoverX, hoverY)
                    sobreposicao.invalidate()
                }
                else -> Unit
            }
            return
        }

        if (ponteirosNavegacao.isEmpty()) return
        if (dedoId >= 0) {
            val k = e.findPointerIndex(dedoId)
            if (k >= 0) {
                dedoX = e.getX(k); dedoY = e.getY(k)
                if (!dedoMexeu && hypot(dedoX - dedoX0, dedoY - dedoY0) > folgaToque) {
                    dedoMexeu = true
                    removeCallbacks(segurarDedo)
                }
            }
        }
        val pontos = ponteirosNavegacao.mapNotNull { id ->
            val i = e.findPointerIndex(id)
            if (i >= 0) Ponto(e.getX(i), e.getY(i)) else null
        }
        val m = gesto.atualizar(pontos) ?: return
        viewport.mover(m.dx, m.dy)
        if (m.fator != 1f) {
            viewport.zoom(m.fator, m.focoX, m.focoY)
            registrarZoom()
        }
        atualizarMatrizes()
    }

    private fun aoSoltar(e: MotionEvent, agora: Long) {
        val id = e.getPointerId(e.actionIndex)
        if (acao != Acao.NENHUMA && id == ponteiroCaneta) {
            val cancelado = e.flags and MotionEvent.FLAG_CANCELED != 0
            when (acao) {
                Acao.TRACO -> tracoAtual?.let {
                    if (cancelado) {
                        emAndamento.cancelStroke(it, e); estilosEmAndamento.remove(it)
                    } else {
                        emAndamento.finishStroke(e, id, it)
                    }
                }
                Acao.BORRACHA -> {
                    if (cancelado) limparTextosMarcados() else aplicarTextosMarcados()
                    editor?.fecharGrupo()
                    pressaoBorracha = Float.NaN
                    cursorBorracha = if (estado.ferramenta == Ferramenta.BORRACHA) Ponto(e.x, e.y) else null
                }
                Acao.LACO -> terminarLaco()
                Acao.ALCA -> terminarAlca()
                Acao.TEXTO -> if (!cancelado) tocarTexto(textoX0, textoY0, pelaCaneta = true)
                else -> Unit
            }
            acao = Acao.NENHUMA
            tracoAtual = null
            ponteiroCaneta = -1
            if (!acaoPorDedo) {
                filtro.canetaEncostada = false
                filtro.canetaVista(agora)
            }
            acaoPorDedo = false
            sobreposicao.invalidate()
        } else if (ponteirosNavegacao.remove(id)) {
            // Toque rápido de um dedo: com seleção aberta, encerra a seleção; senão, num link, abre.
            if (id == dedoId && !dedoMexeu && ponteirosNavegacao.isEmpty()) {
                if (estado.ferramenta == Ferramenta.TEXTO && sessao != null && (edicao != null || camadaAtivaEditavel())) {
                    cancelarSegurarDedo()
                    tocarTexto(dedoX, dedoY, pelaCaneta = false)
                } else if (selecao != null) {
                    encerrarSelecao(voltarParaCaneta = true)
                } else {
                    val link = editor?.cena?.linkEm(xMundo(dedoX), yMundo(dedoY))
                    if (link != null) {
                        cancelarSegurarDedo()
                        aoAbrirLink(link)
                    } else if (tocarVisor(xMundo(dedoX), yMundo(dedoY), pelaBorda = true)) {
                        cancelarSegurarDedo()
                    }
                }
            }
            if (id == dedoId) cancelarSegurarDedo()
            gesto.reiniciar()
            if (ponteirosNavegacao.isEmpty()) camada.navegando = false
        }
    }

    private fun cancelarTudo(e: MotionEvent?) {
        cancelarAnimacaoCamera()
        cancelarSegurarDedo()
        acaoPorDedo = false
        when (acao) {
            Acao.TRACO -> tracoAtual?.let { id ->
                if (e != null) emAndamento.cancelStroke(id, e)
                estilosEmAndamento.remove(id)
            }
            Acao.BORRACHA -> { limparTextosMarcados(); editor?.fecharGrupo(); pressaoBorracha = Float.NaN }
            Acao.ALCA -> { deltaVivo = Afim.IDENTIDADE; alcaAtiva = null; alcaLargura = false; previaTexto = null }
            Acao.LACO -> pontosLaco.clear()
            else -> Unit
        }
        acao = Acao.NENHUMA
        tracoAtual = null
        ponteiroCaneta = -1
        filtro.canetaEncostada = false
        ponteirosNavegacao.clear()
        gesto.reiniciar()
        camada.navegando = false
        sobreposicao.invalidate()
    }

    private fun registrarPressao(p: Float) {
        pressao = p
        if (p < pressaoMin) pressaoMin = p
        if (p > pressaoMax) pressaoMax = p
    }

    // ------------------------------------------------------------------ traços

    private fun aoTerminarTracos(strokes: Map<InProgressStrokeId, Stroke>) {
        val ed = editor
        for ((idAndamento, stroke) in strokes) {
            val estilo = estilosEmAndamento.remove(idAndamento) ?: continue
            if (ed == null || stroke.inputs.isEmpty()) continue
            val entradas = Codec.quantizar(Tinta.entradasDe(stroke.inputs))
            // O traço é da página de visualizador em que começou (se começou numa).
            val dono: Dono? = if (entradas.tamanho > 0) ed.cena.paginaEm(entradas.xs[0], entradas.ys[0]) else null
            val id = ed.adicionar(estilo, entradas, dono = dono)
            camada.tinta.colocar(id, stroke)
        }
        emAndamento.removeFinishedStrokes(strokes.keys)
    }

    // ------------------------------------------------------------------ borracha

    private class MarcacaoTexto(
        val caixa: CaixaTexto,
        val layoutBase: android.text.Layout,
        val marcados: BooleanArray,
        var layoutMarcado: android.text.StaticLayout,
        var retangulos: List<RectF>,
    )
    private val textosMarcados = LinkedHashMap<IdElemento, MarcacaoTexto>()

    /** Pressão do ponto da borracha sendo aplicado agora (para o tamanho pela pressão); NaN = pairando. */
    private var pressaoBorracha = Float.NaN
        set(v) { field = v; if (!v.isNaN()) registrarPressao(v) }

    /** Diâmetro da borracha na tela, em dp, já com a pressão se a opção estiver ligada. */
    private fun diametroBorrachaDp() =
        if (estado.borrachaPelaPressao) Borracha.diametroPelaPressao(estado.tamanhoBorracha, pressaoBorracha, estado.sensibilidade.pressaoMaxima)
        else estado.tamanhoBorracha

    private fun raioBorrachaMundo() = diametroBorrachaDp() / 2f * densidade / viewport.escala

    /** Apaga do último ponto até (x, y), em passos de meio raio, para não pular traços finos. */
    private fun apagarAte(x: Float, y: Float) {
        val ed = editor ?: return
        val r = raioBorrachaMundo()
        val passos = if (borrachaX.isNaN()) 1 else max(1, ceil(hypot(x - borrachaX, y - borrachaY) / (r / 2f)).toInt()).coerceAtMost(200)
        val x0 = if (borrachaX.isNaN()) x else borrachaX
        val y0 = if (borrachaY.isNaN()) y else borrachaY
        for (k in 1..passos) {
            val f = k.toFloat() / passos
            val px = x0 + (x - x0) * f
            val py = y0 + (y - y0) * f
            if (estado.modoBorracha == ModoBorracha.PARCIAL) {
                ed.apagarParcial(px, py, r, ed.camadaAtiva) { caixa, cx, cy, cr ->
                    marcarTextoParaApagar(caixa, cx, cy, cr)
                    null
                }
            } else {
                val ids = Borracha.atingidos(ed.cena, px, py, r, ed.camadaAtiva)
                if (ids.isNotEmpty()) ed.apagar(ids)
            }
        }
        borrachaX = x; borrachaY = y
    }

    private fun marcarTextoParaApagar(caixa: CaixaTexto, x: Float, y: Float, raio: Float) {
        val existente = textosMarcados[caixa.id]
        val layoutBase = existente?.layoutBase ?: camada.textos.de(caixa)
        val marcados = existente?.marcados ?: BooleanArray(caixa.conteudo.texto.length)
        if (!DesenhoTexto.marcarCaracteres(caixa, x, y, raio, layoutBase, marcados)) return
        val (layoutMarcado, retangulos) = DesenhoTexto.layoutMarcado(caixa, marcados, sobreposicao.corPerigoAtual)
        if (existente == null) {
            camada.ocultar(listOf(caixa.id))
            textosMarcados[caixa.id] = MarcacaoTexto(caixa, layoutBase, marcados, layoutMarcado, retangulos)
        } else {
            existente.layoutMarcado = layoutMarcado
            existente.retangulos = retangulos
        }
        sobreposicao.invalidate()
    }

    private fun aplicarTextosMarcados() {
        if (textosMarcados.isEmpty()) return
        val ed = editor
        val lista = textosMarcados.values.toList()
        textosMarcados.clear()
        val ids = lista.map { it.caixa.id }
        if (ed != null) {
            for (m in lista) {
                val intervalos = ConteudoTexto.intervalosMarcados(m.marcados)
                if (intervalos.isEmpty()) continue
                val reduzido = m.caixa.conteudo.removerIntervalos(intervalos)
                if (reduzido == m.caixa.conteudo) continue
                if (reduzido.vazio) ed.apagar(listOf(m.caixa.id))
                else ed.editarTexto(m.caixa.id, DesenhoTexto.remedir(reduzido, m.caixa.props.cor))
            }
        }
        camada.mostrar(ids)
        sobreposicao.invalidate()
    }

    private fun limparTextosMarcados() {
        if (textosMarcados.isEmpty()) return
        val ids = textosMarcados.keys.toList()
        textosMarcados.clear()
        camada.mostrar(ids)
        sobreposicao.invalidate()
    }

    // ------------------------------------------------------------------ caixas de texto

    val editandoTexto get() = edicao != null

    /**
     * Toque (caneta ou dedo) em (x, y) da tela com a ferramenta Texto: numa caixa, edita ela
     * (o cursor vai para o toque); fora, encerra a edição aberta ou, sem edição, cria uma caixa.
     * O dedo abre o teclado; a caneta não (escreve-se na caixa).
     */
    private fun tocarTexto(x: Float, y: Float, pelaCaneta: Boolean) {
        val ed = editor ?: return
        val atual = edicao
        val caixa = ed.cena.caixaTextoEm(xMundo(x), yMundo(y), ed.camadaAtiva, folga = 8f * densidade / viewport.escala)
        if (atual != null && caixa != null && caixa.id == atual.id) {
            atual.cursorEm(x, y)
            if (!pelaCaneta) mostrarTeclado(atual)
            return
        }
        if (caixa != null) {
            encerrarEdicaoTexto()
            abrirEdicao(caixa, x, y, teclado = !pelaCaneta)
            return
        }
        if (atual != null) {
            encerrarEdicaoTexto()
            return
        }
        novaCaixa(x, y, teclado = !pelaCaneta, delegada = false)
    }

    /**
     * A caneta começou a escrever no canvas com a ferramenta Texto (o Android já tirou o gesto do
     * canvas e está esperando o campo que vai receber a escrita): numa caixa, edita ela; fora,
     * cria uma caixa onde a caneta encostou.
     */
    private fun escritaComecou() {
        val ed = editor ?: return
        if (estado.ferramenta != Ferramenta.TEXTO || !camadaAtivaEditavel()) return
        val x = textoX0
        val y = textoY0
        val caixa = ed.cena.caixaTextoEm(xMundo(x), yMundo(y), ed.camadaAtiva, folga = 8f * densidade / viewport.escala)
        val atual = edicao
        if (atual != null && caixa?.id == atual.id && atual.id != null) {
            atual.cursorEm(x, y)
            delegar(atual)
            return
        }
        encerrarEdicaoTexto()
        if (caixa != null) abrirEdicao(caixa, x, y, teclado = false, delegada = true)
        else novaCaixa(x, y, teclado = false, delegada = true)
    }

    private fun novaCaixa(x: Float, y: Float, teclado: Boolean, delegada: Boolean) {
        val ed = editor ?: return
        val f = estado.tamanhoTexto
        val xm = xMundo(x)
        val ym = yMundo(y)
        // A primeira linha passa pelo ponto do toque; a escala acompanha o zoom para manter o tamanho visual (f dp).
        val tr = ConteudoTexto.transformacaoNova(xm, ym, f, viewport.zoomRelativo)
        val conteudo = ConteudoTexto("", tamanhoFonte = f)
        val e = EdicaoTexto(context, null, conteudo, estado.cor, tr, ed.cena.paginaEm(xm, ym)) { avisarEdicao() }
        iniciarEdicao(e, teclado, delegada)
    }

    private fun abrirEdicao(caixa: CaixaTexto, x: Float, y: Float, teclado: Boolean, delegada: Boolean = false) {
        val ed = editor ?: return
        camada.ocultar(listOf(caixa.id))
        val e = EdicaoTexto(context, caixa.id, caixa.conteudo, caixa.props.cor, caixa.props.transformacao, ed.cena.dono(caixa.id)) { avisarEdicao() }
        iniciarEdicao(e, teclado, delegada)
        // O cursor vai para o toque depois do primeiro layout (antes disso o campo não tem linhas).
        e.campo.post { if (edicao === e) e.cursorEm(x, y) }
    }

    private fun iniciarEdicao(e: EdicaoTexto, teclado: Boolean, delegada: Boolean) {
        edicao = e
        e.posicionar(mundoParaTela)
        if (Build.VERSION.SDK_INT >= 34 && delegada) e.campo.setIsHandwritingDelegate(true)
        addView(e.campo)
        e.campo.requestFocus()
        if (teclado) mostrarTeclado(e)
        avisarEdicao()
        sobreposicao.invalidate()
    }

    /** O campo já aberto passa a receber a escrita que começou fora dele (delegação). */
    private fun delegar(e: EdicaoTexto) {
        if (Build.VERSION.SDK_INT < 34) return
        e.campo.setIsHandwritingDelegate(true)
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return
        imm.acceptStylusHandwritingDelegation(e.campo)
    }

    private fun mostrarTeclado(e: EdicaoTexto) {
        e.campo.post {
            if (edicao !== e) return@post
            e.campo.requestFocus()
            context.getSystemService(InputMethodManager::class.java)?.showSoftInput(e.campo, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /**
     * Grava a caixa em edição e tira o campo: caixa nova só entra se tiver texto; uma caixa que
     * ficou vazia é apagada. Tudo num passo de desfazer.
     */
    fun encerrarEdicaoTexto() {
        val e = edicao ?: return
        edicao = null
        val conteudo = e.conteudo()
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(e.campo.windowToken, 0)
        e.campo.clearFocus()
        removeView(e.campo)
        // Sem campo, o teclado não tem o que editar: fecha mesmo se o foco foi parar em outra View.
        imm?.hideSoftInputFromWindow(windowToken, 0)
        val ed = editor
        if (ed != null) {
            if (e.id == null) {
                if (!conteudo.vazio) ed.adicionarTexto(conteudo, e.transformacao, e.cor, e.dono)
            } else {
                camada.mostrar(listOf(e.id))
                if (conteudo.vazio) ed.apagar(listOf(e.id)) else ed.editarTexto(e.id, conteudo)
            }
        }
        if (conteudo.vazio.not()) estado.definirTamanhoTexto(e.fonte)
        avisarEdicao()
        sobreposicao.invalidate()
    }

    /** Liga/desliga negrito, itálico, sublinhado ou riscado na caixa em edição. */
    fun alternarEstiloTexto(tipo: TipoTrecho) { edicao?.alternar(tipo) }

    /** Pinta a seleção da caixa em edição (ou o que for digitado) com [cor]. */
    fun pintarTexto(cor: Int) { edicao?.pintar(cor) }

    /** Aumenta (+1) ou diminui (-1) a letra: da seleção, ou da caixa inteira sem seleção. */
    fun mudarTamanhoTexto(passo: Int) {
        val e = edicao ?: return
        e.mudarTamanho(passo)?.let { estado.definirTamanhoTexto(it) }
    }

    fun alternarListaTexto(tipo: TipoLista) { edicao?.alternarLista(tipo) }

    /** O estado da edição para a barra de formatação (caixa em coordenadas da janela). */
    private fun avisarEdicao() {
        val e = edicao
        if (e == null) {
            estado.edicaoTexto = null
        } else {
            val r = e.retanguloTela()
            val pos = IntArray(2)
            getLocationInWindow(pos)
            estado.edicaoTexto = EstadoEdicaoTexto(e.formato(), r.left + pos[0], r.top + pos[1], r.right + pos[0], r.bottom + pos[1])
            sobreposicao.invalidate()
            if (teclaAberta()) garantirEdicaoVisivel()
        }
        aoMudarEdicaoTexto()
    }

    private fun teclaAberta(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
    }

    /** Com o teclado aberto, rola o canvas para a caixa em edição ficar acima dele. */
    private fun garantirEdicaoVisivel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val e = edicao ?: return
        val raiz = rootView ?: return
        val ime = rootWindowInsets?.getInsets(WindowInsets.Type.ime())?.bottom ?: return
        if (ime <= 0) return
        val pos = IntArray(2)
        getLocationInWindow(pos)
        val limite = raiz.height - ime - pos[1] - 24f * densidade
        val r = e.retanguloTela()
        if (r.bottom <= limite) return
        // Sobe o necessário, sem tirar o topo da caixa da tela.
        val dy = max(limite - r.bottom, 16f * densidade - r.top).coerceAtMost(0f)
        if (dy == 0f) return
        cancelarAnimacaoCamera()
        viewport.mover(0f, dy)
        atualizarMatrizes()
    }

    /**
     * A caixa de texto selecionada com o lado [alca] arrastado (dx, dy) no mundo: a largura em
     * que o texto quebra muda (puxando a esquerda, a caixa anda junto para a direita ficar).
     */
    private fun previaLargura(alca: Alca, dx: Float, dy: Float): CaixaTexto? {
        val sel = selecao ?: return null
        val c = editor?.cena?.caixaTexto(sel.ids.singleOrNull() ?: return null) ?: return null
        val tr = c.props.transformacao
        val inv = tr.inversa() ?: return null
        // O arrasto nas unidades da caixa (só a parte linear da transformação).
        val lx = inv.a * dx + inv.c * dy
        val atual = c.conteudo
        val base = c.largura
        val minimo = max(ConteudoTexto.LARGURA_MIN, atual.tamanhoFonte * 1.5f)
        val nova = (if (alca == Alca.LADO_L) base + lx else base - lx).coerceIn(minimo, ConteudoTexto.LARGURA_MAX)
        val conteudo = DesenhoTexto.remedir(atual.copy(larguraMax = nova), c.props.cor)
        val props = if (alca == Alca.LADO_O) c.props.copy(transformacao = tr.apos(Afim.translacao(base - nova, 0f))) else c.props
        return CaixaTexto(c.id, c.z, conteudo, c.versaoConteudo, props, c.versaoProps, c.versaoCria)
    }

    // ------------------------------------------------------------------ laço e seleção

    private fun terminarLaco() {
        val ed = editor
        val poligono = pontosLaco.toFloatArray()
        pontosLaco.clear()
        if (ed == null) return
        val ids = comFilhosNaTela(Laco.selecionar(ed.cena, poligono, ed.camadaAtiva))
        val sel = Selecao.de(ed.cena, ids) ?: return
        selecao = sel
        selecaoAbertaEmMs = SystemClock.uptimeMillis()
        camada.ocultar(sel.ids)
    }

    private fun terminarAlca() {
        val sel = selecao ?: return
        if (alcaLargura) {
            alcaLargura = false
            alcaAtiva = null
            val p = previaTexto ?: return
            previaTexto = null
            val ed = editor ?: return
            ed.editarTexto(p.id, p.conteudo, p.props)
            // A caixa mudou de tamanho: a seleção passa a ser a caixa nova.
            selecao = Selecao.de(ed.cena, sel.ids)
            return
        }
        val delta = deltaVivo
        deltaVivo = Afim.IDENTIDADE
        alcaAtiva = null
        if (!delta.identidade) {
            editor?.transformar(sel.ids, delta)
            sel.transformacao = delta.apos(alcaInicial)
        }
    }

    private fun duplicarSelecao() {
        val sel = selecao ?: return
        val ed = editor ?: return
        val desloc = 24f
        val novos = ed.duplicar(sel.ids, Afim.translacao(desloc, desloc))
        camada.mostrar(sel.ids)
        val nova = Selecao.de(ed.cena, novos) ?: run { selecao = null; return }
        selecao = nova
        camada.ocultar(nova.ids)
    }

    private fun encerrarSelecao(voltarParaCaneta: Boolean) {
        val sel = selecao
        if (sel != null) {
            camada.mostrar(sel.ids)
            selecao = null
            alcaAtiva = null
            deltaVivo = Afim.IDENTIDADE
        }
        if (voltarParaCaneta && estado.ferramenta == Ferramenta.LACO) estado.ferramenta = Ferramenta.CANETA
        sobreposicao.invalidate()
    }

    // ------------------------------------------------------------------ botões da caneta

    /**
     * Um botão da caneta enquanto apertado. O que clique e segurar fazem vem de
     * [EstadoApp.atalhosCaneta] (Ajustes); o atalho é lido no aperto e vale até soltar.
     */
    private inner class BotaoApertado(val botao: BotoesCaneta.Botao) {
        val gesto = CliqueOuSegura()
        var atalho = AtalhosCaneta.PADRAO.getValue(botao)
        /** Chegou como tecla (true) ou pelo buttonState do MotionEvent (false). */
        var porTecla = false
        /** Bit do botão em buttonState (0 se veio como tecla). */
        var bit = 0
        /** Este aperto está usando o [gesto3] (segurar = tamanho deslizando). */
        var deslizando = false
        var apertadoEm = 0L
        val aviso = Runnable {
            if (gesto.verificar(SystemClock.uptimeMillis())) executarSegurar(this)
        }
    }

    private val botoesCaneta = BotoesCaneta.Botao.entries.associateWith { BotaoApertado(it) }

    /** Até quando a bolinha do tamanho fica na ponta depois de um "próximo tamanho". */
    private var mostrarTamanhoAte = 0L

    private fun apertarBotaoCaneta(b: BotaoApertado, quando: Long, porTecla: Boolean, bit: Int) {
        b.atalho = estado.atalhosCaneta.de(b.botao)
        b.porTecla = porTecla
        b.bit = bit
        b.apertadoEm = quando
        b.deslizando = false
        removeCallbacks(b.aviso)
        if (b.atalho.segurar == AcaoBotao.TAMANHO_DESLIZANDO) {
            // Clique e segurar decididos pelo gesto3 (segurar sem mexer não faz nada).
            if (acao != Acao.NENHUMA || gesto3.apertado) { b.gesto.cancelar(); return }
            b.deslizando = true
            val (atual, faixa) = tamanhoDaFerramenta()
            gesto3.apertar(hoverY, atual, faixa)
            // O mini menu fica parado onde a ponta estava ao apertar.
            menuX = if (hoverX.isNaN()) width / 2f else hoverX
            menuY = if (hoverY.isNaN()) height / 2f else hoverY
            sobreposicao.invalidate()
            return
        }
        b.gesto.apertar(quando)
        postDelayed(b.aviso, (quando + b.gesto.limiteMs - SystemClock.uptimeMillis()).coerceAtLeast(0L) + 1L)
    }

    private fun soltarBotaoCaneta(b: BotaoApertado, quando: Long) {
        removeCallbacks(b.aviso)
        if (b.deslizando) {
            b.deslizando = false
            if (gesto3.soltar(quando - b.apertadoEm) == GestoBotaoTres.Resultado.CLIQUE) executar(b.atalho.clique)
            sobreposicao.invalidate()
            return
        }
        when (b.gesto.soltar(quando)) {
            CliqueOuSegura.Resultado.CLIQUE -> executar(b.atalho.clique)
            // O aviso atrasou: segurou, mas só se percebeu agora. O anel não abre depois de soltar.
            CliqueOuSegura.Resultado.SEGUROU -> if (b.atalho.segurar != AcaoBotao.CORES) executar(b.atalho.segurar)
            CliqueOuSegura.Resultado.NADA -> Unit
        }
        // Pela tecla, o anel não vê o botão soltar: avisa para escolher a cor sob a ponta.
        if (b.porTecla && b.atalho.segurar == AcaoBotao.CORES) soltarBotaoCores()
    }

    private fun executarSegurar(b: BotaoApertado) {
        if (b.atalho.segurar != AcaoBotao.CORES) {
            executar(b.atalho.segurar)
            return
        }
        if (acao != Acao.NENHUMA) return
        val x = if (hoverX.isNaN()) width / 2f else hoverX
        val y = if (hoverY.isNaN()) height / 2f else hoverY
        // Pela tecla, a cor sob a ponta é escolhida quando o botão for solto.
        if (b.porTecla) abrirAnelNaTela(x, y, 0, paraSelecao = false, pelaCaneta = true)
        else abrirAnelNaTela(x, y, b.bit, paraSelecao = false)
    }

    private fun executar(a: AcaoBotao) {
        if (acao != Acao.NENHUMA) return
        when (a) {
            AcaoBotao.NADA, AcaoBotao.CORES, AcaoBotao.TAMANHO_DESLIZANDO -> Unit
            AcaoBotao.BORRACHA -> alternarBorracha()
            AcaoBotao.PROXIMO_PINCEL -> trocarPincel(1)
            AcaoBotao.PINCEL_ANTERIOR -> trocarPincel(-1)
            AcaoBotao.PROXIMO_TAMANHO -> proximoTamanho()
            AcaoBotao.SELECIONAR -> alternarSelecionar()
            AcaoBotao.TEXTO -> alternarTexto()
            AcaoBotao.DESFAZER -> desfazer()
            AcaoBotao.REFAZER -> refazer()
        }
        sobreposicao.invalidate()
    }

    private fun verificarBotoes(e: MotionEvent) {
        val tipo = e.getToolType(0)
        if (tipo != MotionEvent.TOOL_TYPE_STYLUS && tipo != MotionEvent.TOOL_TYPE_ERASER) return
        val b = e.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY)
        ultimosBotoes = e.buttonState
        val apertados = b and botoesAntes.inv()
        val soltos = botoesAntes and b.inv()
        botoesAntes = b
        val t = e.eventTime
        for ((bit, botao) in BITS_DOS_BOTOES) {
            val estadoBotao = botoesCaneta.getValue(botao)
            if (apertados and bit != 0) apertarBotaoCaneta(estadoBotao, t, porTecla = false, bit = bit)
            if (soltos and bit != 0) soltarBotaoCaneta(estadoBotao, t)
        }
    }

    /**
     * Tecla vinda da caneta (alguns aparelhos mandam os botões como KeyEvent).
     * Devolve true se tratou.
     */
    fun teclaCaneta(ev: KeyEvent): Boolean {
        val nome = ev.device?.name
        ultimaTecla = "${ev.keyCode} (${KeyEvent.keyCodeToString(ev.keyCode)}, ${nome ?: "?"})"
        val b = botoesCaneta.getValue(BotoesCaneta.botao(ev.keyCode, nome) ?: return false)
        when {
            ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0 -> apertarBotaoCaneta(b, ev.downTime, porTecla = true, bit = 0)
            ev.action == KeyEvent.ACTION_UP -> soltarBotaoCaneta(b, ev.eventTime)
        }
        return true
    }

    /** Passa ao próximo dos 3 atalhos de tamanho do pincel atual e mostra a bolinha na ponta. */
    private fun proximoTamanho() {
        val i = estado.indiceTamanho.getValue(estado.pincel)
        estado.escolherIndiceTamanho(AtalhosCaneta.proximoIndiceTamanho(i))
        mostrarTamanhoAte = SystemClock.uptimeMillis() + MOSTRAR_TAMANHO_MS
        sobreposicao.invalidate()
        sobreposicao.postInvalidateDelayed(MOSTRAR_TAMANHO_MS + 16L)
    }

    /** Tamanho atual da ferramenta e a faixa permitida: a borracha, se ativa; senão o pincel. */
    private fun tamanhoDaFerramenta(): Pair<Float, ClosedFloatingPointRange<Float>> =
        if (estado.ferramenta == Ferramenta.BORRACHA) estado.tamanhoBorracha to EstadoApp.FAIXA_BORRACHA
        else estado.tamanhoAtual to EstadoApp.faixaTamanho(estado.pincel)

    private fun aplicarTamanho(v: Float) {
        if (estado.ferramenta == Ferramenta.BORRACHA) estado.ajustarTamanhoBorracha(v)
        else estado.ajustarTamanho(estado.indiceTamanho.getValue(estado.pincel), v)
    }

    private fun alternarSelecionar() {
        if (estado.ferramenta == Ferramenta.LACO) {
            encerrarSelecao(voltarParaCaneta = true)
            return
        }
        encerrarSelecao(voltarParaCaneta = false)
        estado.ferramenta = Ferramenta.LACO
        cursorBorracha = null
    }

    private fun alternarTexto() {
        if (acao != Acao.NENHUMA) return
        if (estado.ferramenta == Ferramenta.TEXTO) {
            encerrarEdicaoTexto()
            estado.ferramenta = Ferramenta.CANETA
        } else {
            encerrarSelecao(voltarParaCaneta = false)
            estado.ferramenta = Ferramenta.TEXTO
            cursorBorracha = null
        }
        ferramentaMudou()
    }

    /** Clique nos botões da caneta: o pincel seguinte (1) ou anterior (-1) do ciclo. */
    private fun trocarPincel(passo: Int) {
        if (acao != Acao.NENHUMA) return
        encerrarSelecao(voltarParaCaneta = false)
        estado.escolherGrupo(CliqueOuSegura.pincelVizinho(estado.pincel, passo))
        cursorBorracha = null
        sobreposicao.invalidate()
    }

    private fun alternarBorracha() {
        if (acao != Acao.NENHUMA) return
        encerrarSelecao(voltarParaCaneta = false)
        estado.ferramenta = if (estado.ferramenta == Ferramenta.BORRACHA) Ferramenta.CANETA else Ferramenta.BORRACHA
        cursorBorracha = if (estado.ferramenta == Ferramenta.BORRACHA && !hoverX.isNaN()) Ponto(hoverX, hoverY) else null
        sobreposicao.invalidate()
    }

    private fun abrirAnelNaTela(x: Float, y: Float, botao: Int, paraSelecao: Boolean, pelaCaneta: Boolean = botao != 0) {
        val pos = IntArray(2)
        getLocationInWindow(pos)
        abrirAnel(x + pos[0], y + pos[1], botao, paraSelecao, pelaCaneta)
    }

    // ------------------------------------------------------------------ diagnóstico

    fun textoDiagnostico(): String = buildString {
        append("ferramenta: $ferramentaVista")
        append(" · pressão: %.2f (traço %.2f–%.2f)".format(pressao, pressaoMin, pressaoMax))
        append(" · amostras: $taxaHz Hz · palma ignorada: $ignorados")
        append(" · zoom: ${(viewport.zoomRelativo * 100).toInt()}%")
        append(" · traços: ${sessao?.cena?.quantidadeVisivel ?: 0} (na tela ${camada.contarNaTela()}, ${camada.blocosDesenhados} blocos, ${camada.descreverModo()})")
        append(" · quadro: %.1f ms".format(camada.msUltimoQuadro))
        append(" · botões: 0x${Integer.toHexString(ultimosBotoes)} · tecla: $ultimaTecla")
        sessao?.erroGravacao?.let { append(" · ERRO AO GRAVAR: ${it.message}") }
    }

    /** Enche a área visível (e em volta) de rabiscos sintéticos, num só passo de desfazer. */
    fun gerarTracosDeTeste(quantidade: Int) {
        val ed = editor ?: return
        val rnd = Random(quantidade)
        val cx = xMundo(width / 2f)
        val cy = yMundo(height / 2f)
        val lado = 6000f
        ed.abrirGrupo()
        repeat(quantidade) {
            val x0 = cx + (rnd.nextFloat() - 0.5f) * lado
            val y0 = cy + (rnd.nextFloat() - 0.5f) * lado
            val n = 30 + rnd.nextInt(60)
            val xs = FloatArray(n); val ys = FloatArray(n); val ts = LongArray(n); val ps = FloatArray(n)
            var x = x0; var y = y0
            for (k in 0 until n) {
                x += (rnd.nextFloat() - 0.3f) * 6f
                y += (rnd.nextFloat() - 0.5f) * 6f
                xs[k] = x; ys[k] = y; ts[k] = k * 4L; ps[k] = 0.05f + rnd.nextFloat() * 0.25f
            }
            val e = Codec.quantizar(Entradas(xs, ys, ts, ps))
            ed.adicionar(Estilo(br.caderno.modelo.TipoPincel.CANETA, estado.cor, 2.5f, estado.sensibilidade.pressaoMaxima), e)
        }
        ed.fecharGrupo()
    }

    // ------------------------------------------------------------------ desenho por cima

    private enum class BotaoSelecao(val rotulo: String) { APAGAR("Apagar"), DUPLICAR("Duplicar"), COR("Cor"), CAMADA("Camada"), EXIBIR("Exibir") }

    /** Os botões do menu da seleção: "Exibir" só quando há link selecionado. */
    private fun botoesMenu(): List<BotaoSelecao> {
        val c = editor?.cena
        val temLink = selecao?.ids?.any { c?.elemento(it) is Link } == true
        return BotaoSelecao.entries.filter { it != BotaoSelecao.EXIBIR || temLink }
    }

    /** Cursor da borracha, laço sendo desenhado, seleção com alças e menu. */
    private inner class Sobreposicao(context: Context) : View(context) {
        private var corAcento = 0xFF2563EB.toInt()
        private var corSuperficie = 0xF5FFFFFF.toInt()
        private var corBorda = 0xFFE6E4DC.toInt()
        private var corTexto = 0xFF18181B.toInt()
        private var corPerigo = 0xFFDC2626.toInt()
        val corPerigoAtual get() = corPerigo
        private var raioMenu = 22f * densidade
        private var raioCard = 20f * densidade

        // Contorno tracejado desenhado traço a traço (ver Geo.tracejar): sem DashPathEffect.
        private val tracejado = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = corAcento; strokeWidth = 1.75f * densidade
        }
        // Sem antisserrilhado de propósito: um caminho grande e côncavo (o laço) com AA vira uma
        // máscara de software na GPU a cada quadro; com alfa 0x14 a borda serrilhada não aparece.
        private val preenchSelecao = Paint().apply {
            style = Paint.Style.FILL; color = (corAcento and 0x00FFFFFF) or (0x14 shl 24)
        }
        private var faseTracejado = 0f
        private var contorno = FloatArray(64)
        private val tracos = FloatArray(4 * 4000)
        private val preenchAlcaSombra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = corSuperficie
            setShadowLayer(4f * densidade, 0f, 1.5f * densidade, 0x28000000)
        }
        private val bordaAlca = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = corAcento; strokeWidth = 2f * densidade
        }
        private val hasteGiro = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = corAcento; strokeWidth = 1.6f * densidade
        }
        private val iconeGiro = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = corAcento; strokeWidth = 1.7f * densidade
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val fundoMenuSombra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = corSuperficie
            setShadowLayer(8f * densidade, 0f, 3f * densidade, 0x28000000)
        }
        private val fundoMenuSemSombra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL; color = corSuperficie
        }
        private val bordaMenu = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = corBorda; strokeWidth = 1f * densidade
        }
        private val divisorMenu = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = corBorda; strokeWidth = 1f * densidade
        }
        private val textoBotao = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = corTexto; textSize = 13.5f * densidade; textAlign = Paint.Align.LEFT
        }
        private val textoHud = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = corTexto; textSize = 14f * densidade; textAlign = Paint.Align.CENTER
        }
        private val iconeBotao = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f * densidade
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val bolinhaCor = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borrachaPreench = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL; color = 0x16FFFFFF
        }
        private val borrachaAroExterno = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = 0xCC1E2025.toInt(); strokeWidth = 1.4f * densidade
        }
        private val borrachaAroInterno = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = 0xDDFFFFFF.toInt(); strokeWidth = 1.1f * densidade
        }
        private val caminho = Path()
        private val caminhoAux = Path()
        private val rectGiro = RectF()
        private val rectAux = RectF()
        private val botoes = LinkedHashMap<BotaoSelecao, RectF>()

        init {
            setWillNotDraw(false)
        }

        fun atualizarVisual(tokens: TokensVisual) {
            corAcento = tokens.acento.toArgb()
            corSuperficie = tokens.superficieBarraFlutuante.toArgb()
            corBorda = tokens.borda.toArgb()
            corTexto = tokens.textoPrincipal.toArgb()
            corPerigo = tokens.perigo.toArgb()
            raioMenu = tokens.raioBarraFlutuante.value.coerceAtMost(22f) * densidade
            raioCard = tokens.raioPainel.value.coerceAtMost(20f) * densidade

            tracejado.color = corAcento
            preenchSelecao.color = (corAcento and 0x00FFFFFF) or (0x14 shl 24)
            preenchAlcaSombra.color = corSuperficie
            bordaAlca.color = corAcento
            hasteGiro.color = corAcento
            iconeGiro.color = corAcento
            fundoMenuSombra.color = corSuperficie
            fundoMenuSemSombra.color = corSuperficie
            bordaMenu.color = corBorda
            divisorMenu.color = corBorda
            trilho.color = corBorda
            trilhoCheio.color = corAcento
            textoHud.color = corTexto
            invalidate()
        }

        fun botaoEm(x: Float, y: Float): BotaoSelecao? = botoes.entries.firstOrNull { it.value.contains(x, y) }?.key
        fun retanguloBotao(b: BotaoSelecao): RectF = botoes[b] ?: RectF()

        private var ultimoPassoTracejado = -1
        private var menuTamanhoAbertoEmMs = 0L
        private var estavaAjustandoTamanho = false

        override fun onDraw(canvas: Canvas) {
            botoes.clear()
            val agora = SystemClock.uptimeMillis()
            val temLacoOuSelecao = pontosLaco.size >= 4 || selecao != null
            if (temLacoOuSelecao) {
                val passo = ((agora % 700L) / 20L).toInt()
                if (passo != ultimoPassoTracejado) {
                    ultimoPassoTracejado = passo
                    val periodo = 10f * densidade
                    faseTracejado = -(agora % 700L) / 700f * periodo
                }
            }
            desenharLaco(canvas)
            edicao?.let { desenharMolduraEdicao(canvas, it) }
            selecao?.let { desenharSelecao(canvas, it, agora) }
            if (textosMarcados.isNotEmpty()) {
                for (m in textosMarcados.values) {
                    camada.desenharTextoMarcado(canvas, m.caixa, m.layoutMarcado, m.retangulos, corPerigo)
                }
            }
            cursorBorracha?.let {
                val r = diametroBorrachaDp() / 2f * densidade
                canvas.drawCircle(it.x, it.y, r, borrachaPreench)
                canvas.drawCircle(it.x, it.y, r, borrachaAroExterno)
                canvas.drawCircle(it.x, it.y, (r - 1.2f * densidade).coerceAtLeast(1f), borrachaAroInterno)
            }
            if (gesto3.apertado || agora < mostrarTamanhoAte) desenharPontaDoTamanho(canvas)
            if (gesto3.ajustando) {
                if (!estavaAjustandoTamanho) {
                    estavaAjustandoTamanho = true
                    menuTamanhoAbertoEmMs = agora
                }
                desenharMenuTamanho(canvas, agora)
            } else {
                estavaAjustandoTamanho = false
            }

            val animandoEntradaSelecao = selecao != null && agora - selecaoAbertaEmMs < 170L
            val animandoEntradaTamanho = gesto3.ajustando && agora - menuTamanhoAbertoEmMs < 170L
            if (temLacoOuSelecao || animandoEntradaSelecao || animandoEntradaTamanho) {
                postInvalidateOnAnimation()
            }
        }

        private val bola = Paint(Paint.ANTI_ALIAS_FLAG)
        private val aroBola = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * densidade }

        /**
         * Com o botão do tamanho segurado (ou logo após "próximo tamanho"): na ponta, o tamanho do traço na cor atual (preenchido: largura
         * com pressão média; aro: largura máxima). A borracha já tem o próprio círculo.
         */
        private fun desenharPontaDoTamanho(canvas: Canvas) {
            if (estado.ferramenta == Ferramenta.BORRACHA || hoverX.isNaN()) return
            val est = Estilo(estado.pincel, estado.cor, estado.tamanhoAtual, estado.sensibilidade.pressaoMaxima)
            val escala = viewport.escala
            val rMedio = (est.meiaLargura(est.pressaoMaxima / 2f) * escala).coerceAtLeast(1f)
            val rMax = (est.meiaLarguraMaxima * escala).coerceAtLeast(1f)
            bola.color = if (estado.pincel == TipoPincel.MARCA_TEXTO) (estado.cor and 0x00FFFFFF) or (Editor.ALFA_MARCA_TEXTO shl 24) else estado.cor
            canvas.drawCircle(hoverX, hoverY, rMedio, bola)
            if (rMax > rMedio + 1f) {
                aroBola.color = (estado.cor and 0x00FFFFFF) or (0x80 shl 24)
                canvas.drawCircle(hoverX, hoverY, rMax, aroBola)
            }
        }

        private val trilho = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corBorda }
        private val trilhoCheio = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corAcento }
        private val painel = RectF()

        /** Mini menu ao lado da ponta: deslizador vertical (escala log) e o valor embaixo. */
        private fun desenharMenuTamanho(canvas: Canvas, agora: Long) {
            val (_, faixa) = tamanhoDaFerramenta()
            val v = gesto3.valor
            val d = densidade
            val larg = 56f * d
            val alt = 196f * d
            val px = menuX
            val py = menuY
            // À direita de onde a ponta estava ao apertar; se não couber, à esquerda.
            var x0 = px + 40f * d
            if (x0 + larg > width - 8f * d) x0 = px - 40f * d - larg
            val y0 = (py - alt / 2f).coerceIn(8f * d, (height - alt - 8f * d).coerceAtLeast(8f * d))
            painel.set(x0, y0, x0 + larg, y0 + alt)

            val tEntrada = ((agora - menuTamanhoAbertoEmMs) / 170f).coerceIn(0f, 1f)
            val p = interpEntrada.getInterpolation(tEntrada)
            val esc = 0.90f + 0.10f * p
            val salvo = canvas.save()
            canvas.scale(esc, esc, painel.centerX(), painel.centerY())

            val raio = raioCard.coerceAtMost(20f * d)
            canvas.drawRoundRect(painel, raio, raio, fundoMenuSombra)
            canvas.drawRoundRect(painel, raio, raio, bordaMenu)

            val cx = painel.centerX()
            val topo = y0 + 16f * d
            val base = y0 + alt - 44f * d
            val f = GestoBotaoTres.fracao(v, faixa)
            val yPolegar = base - f * (base - topo)
            val meia = 3f * d
            canvas.drawRoundRect(cx - meia, topo, cx + meia, base, meia, meia, trilho)
            canvas.drawRoundRect(cx - meia, yPolegar, cx + meia, base, meia, meia, trilhoCheio)
            canvas.drawCircle(cx, yPolegar, 9.5f * d, preenchAlcaSombra)
            canvas.drawCircle(cx, yPolegar, 9.5f * d, bordaAlca)

            val rotulo = if (v < 10f) "%.1f".format(java.util.Locale.forLanguageTag("pt-BR"), v) else v.toInt().toString()
            canvas.drawText(rotulo, cx, y0 + alt - 16f * d, textoHud)
            canvas.restoreToCount(salvo)
        }

        private val molduraEdicao = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * densidade }

        /** Moldura em volta da caixa de texto em edição (a área que recebe a escrita). */
        private fun desenharMolduraEdicao(canvas: Canvas, e: EdicaoTexto) {
            val c = e.campo
            if (c.width <= 0) return
            val folga = 6f * densidade
            molduraEdicao.color = (corAcento and 0x00FFFFFF) or (0x99 shl 24)
            canvas.save()
            canvas.translate(c.left + c.translationX, c.top + c.translationY)
            canvas.rotate(c.rotation)
            rectAux.set(-folga, -folga, c.width + folga, c.height + folga)
            canvas.drawRoundRect(rectAux, 6f * densidade, 6f * densidade, molduraEdicao)
            canvas.restore()
        }

        private fun desenharLaco(canvas: Canvas) {
            if (pontosLaco.size < 4) return
            caminho.reset()
            caminho.moveTo(viewport.paraTelaX(pontosLaco[0]), viewport.paraTelaY(pontosLaco[1]))
            var i = 2
            while (i < pontosLaco.size) {
                caminho.lineTo(viewport.paraTelaX(pontosLaco[i]), viewport.paraTelaY(pontosLaco[i + 1]))
                i += 2
            }
            caminho.close()
            canvas.drawPath(caminho, preenchSelecao)
            val n = pontosLaco.size / 2
            if (contorno.size < 2 * n) contorno = FloatArray(2 * n + 64)
            for (j in 0 until n) {
                contorno[2 * j] = viewport.paraTelaX(pontosLaco[2 * j])
                contorno[2 * j + 1] = viewport.paraTelaY(pontosLaco[2 * j + 1])
            }
            desenharTracejado(canvas, n)
        }

        /** Os [n] primeiros pontos de [contorno] (tela), fechados, em tracejado animado. */
        private fun desenharTracejado(canvas: Canvas, n: Int) {
            val m = tracejado.strokeWidth
            val limite = Retangulo(-m, -m, width + m, height + m)
            val k = Geo.tracejar(contorno, n, true, 6f * densidade, 4f * densidade, faseTracejado, limite, tracos)
            // Um drawLine por traço: a GPU faz cada um como um retângulo, sem máscara de caminho.
            for (i in 0 until k) canvas.drawLine(tracos[4 * i], tracos[4 * i + 1], tracos[4 * i + 2], tracos[4 * i + 3], tracejado)
        }

        private fun desenharSelecao(canvas: Canvas, sel: Selecao, agora: Long, semPrevia: Boolean = false) {
            val c = sessao?.cena ?: return
            val previa = previaTexto
            if (previa != null && !semPrevia) {
                // Largura de uma caixa de texto mudando: o texto já quebra na largura nova.
                camada.desenharElemento(canvas, previa, null)
                desenharSelecao(canvas, Selecao(sel.ids, previa.limitesMundo, lados = true, soLargura = true), agora, semPrevia = true)
                return
            }
            val delta = deltaVivo
            matrizDelta.setValues(floatArrayOf(delta.a, delta.c, delta.e, delta.b, delta.d, delta.f, 0f, 0f, 1f))
            if (!semPrevia) for (el in sel.ids.mapNotNull { c.elemento(it)?.takeIf { e -> e.visivel } }.sortedBy { c.chaveDesenho(it) }) {
                camada.desenharElemento(canvas, el, matrizDelta)
            }

            val tr = delta.apos(sel.transformacao)
            val k = sel.cantos(tr)
            caminho.reset()
            caminho.moveTo(viewport.paraTelaX(k[0]), viewport.paraTelaY(k[1]))
            for (j in 1 until 4) caminho.lineTo(viewport.paraTelaX(k[2 * j]), viewport.paraTelaY(k[2 * j + 1]))
            caminho.close()
            canvas.drawPath(caminho, preenchSelecao)
            for (j in 0 until 8) contorno[j] = if (j % 2 == 0) viewport.paraTelaX(k[j]) else viewport.paraTelaY(k[j])
            desenharTracejado(canvas, 4)

            val raio = 7.5f * densidade
            if (sel.lados) {
                // Meio de cada lado: uma pílula ao longo do lado (estica só na largura ou só na altura).
                // Num lado curto na tela ela some, para não brigar com os cantos.
                val m = sel.meiosDosLados(tr)
                val comp = 9f * densidade
                val esp = 4.5f * densidade
                for (j in 0 until 4) {
                    if (sel.soLargura && (j == 0 || j == 2)) continue
                    val ax = viewport.paraTelaX(k[2 * j]); val ay = viewport.paraTelaY(k[2 * j + 1])
                    val bx = viewport.paraTelaX(k[2 * ((j + 1) % 4)]); val by = viewport.paraTelaY(k[2 * ((j + 1) % 4) + 1])
                    // Lado curto: a alça encostaria nos cantos (a da largura do texto fica sempre).
                    if (!sel.soLargura && hypot(bx - ax, by - ay) < 56f * densidade) continue
                    val x = viewport.paraTelaX(m[2 * j]); val y = viewport.paraTelaY(m[2 * j + 1])
                    canvas.save()
                    canvas.rotate(Math.toDegrees(atan2(by - ay, bx - ax).toDouble()).toFloat(), x, y)
                    rectGiro.set(x - comp, y - esp, x + comp, y + esp)
                    canvas.drawRoundRect(rectGiro, esp, esp, preenchAlcaSombra)
                    canvas.drawRoundRect(rectGiro, esp, esp, bordaAlca)
                    canvas.restore()
                }
            }
            for (j in 0 until 4) {
                val x = viewport.paraTelaX(k[2 * j]); val y = viewport.paraTelaY(k[2 * j + 1])
                canvas.drawCircle(x, y, raio, preenchAlcaSombra)
                canvas.drawCircle(x, y, raio, bordaAlca)
            }
            val g = sel.pontoGiro(DIST_GIRO_DP * densidade / viewport.escala, tr)
            val gx = viewport.paraTelaX(g[0]); val gy = viewport.paraTelaY(g[1])
            val mx = viewport.paraTelaX((k[0] + k[2]) / 2f); val my = viewport.paraTelaY((k[1] + k[3]) / 2f)
            canvas.drawLine(mx, my, gx, gy, hasteGiro)
            val raioGiro = 12f * densidade
            canvas.drawCircle(gx, gy, raioGiro, preenchAlcaSombra)
            canvas.drawCircle(gx, gy, raioGiro, bordaAlca)

            // Ícone vetorial de seta circular na alça de giro
            val rIcone = 5.2f * densidade
            rectGiro.set(gx - rIcone, gy - rIcone, gx + rIcone, gy + rIcone)
            canvas.drawArc(rectGiro, 0f, 270f, false, iconeGiro)
            val pontaY = gy - rIcone
            caminhoAux.reset()
            caminhoAux.moveTo(gx - 2.3f * densidade, pontaY - 2.3f * densidade)
            caminhoAux.lineTo(gx + 0.9f * densidade, pontaY)
            caminhoAux.lineTo(gx - 2.3f * densidade, pontaY + 2.3f * densidade)
            canvas.drawPath(caminhoAux, iconeGiro)

            if (alcaAtiva != null) return
            // Menu embaixo da seleção (ou em cima, se não couber).
            var base = -Float.MAX_VALUE; var topo = Float.MAX_VALUE; var esq = Float.MAX_VALUE; var dir = -Float.MAX_VALUE
            for (j in 0 until 4) {
                val x = viewport.paraTelaX(k[2 * j]); val y = viewport.paraTelaY(k[2 * j + 1])
                base = max(base, y); topo = min(topo, y); esq = min(esq, x); dir = max(dir, x)
            }
            val larguraBotao = 96f * densidade
            val altura = 44f * densidade
            val margem = 16f * densidade
            val lista = botoesMenu()
            botoes.clear()
            val total = larguraBotao * lista.size
            var y0 = base + margem
            if (y0 + altura > height) y0 = topo - margem - altura
            y0 = y0.coerceIn(0f, max(0f, height - altura))
            val x0 = ((esq + dir) / 2f - total / 2f).coerceIn(0f, max(0f, width - total))
            val fundo = RectF(x0, y0, x0 + total, y0 + altura)
            val raioPilula = raioMenu.coerceAtMost(altura / 2f)

            val tMenu = ((agora - selecaoAbertaEmMs) / 170f).coerceIn(0f, 1f)
            val pMenu = interpEntrada.getInterpolation(tMenu)
            val escMenu = 0.90f + 0.10f * pMenu
            val salvoMenu = canvas.save()
            canvas.scale(escMenu, escMenu, fundo.centerX(), fundo.centerY())

            canvas.drawRoundRect(fundo, raioPilula, raioPilula, fundoMenuSombra)
            canvas.drawRoundRect(fundo, raioPilula, raioPilula, bordaMenu)

            for (j in 1 until lista.size) {
                val xDiv = x0 + j * larguraBotao
                canvas.drawLine(xDiv, y0 + 10f * densidade, xDiv, y0 + altura - 10f * densidade, divisorMenu)
            }

            val tamIcone = 14f * densidade
            val espaco = 6f * densidade
            val fm = textoBotao.fontMetrics
            for ((j, b) in lista.withIndex()) {
                val r = RectF(x0 + j * larguraBotao, y0, x0 + (j + 1) * larguraBotao, y0 + altura)
                botoes[b] = r
                val corItem = if (b == BotaoSelecao.APAGAR) corPerigo else corTexto
                textoBotao.color = corItem
                val largTexto = textoBotao.measureText(b.rotulo)
                val inicioX = r.centerX() - (tamIcone + espaco + largTexto) / 2f
                val icx = inicioX + tamIcone / 2f
                val icy = r.centerY()
                desenharIconeBotao(canvas, b, icx, icy, corItem)
                val ty = r.centerY() - (fm.ascent + fm.descent) / 2f
                canvas.drawText(b.rotulo, inicioX + tamIcone + espaco, ty, textoBotao)
            }
            canvas.restoreToCount(salvoMenu)
        }

        private fun desenharIconeBotao(canvas: Canvas, b: BotaoSelecao, cx: Float, cy: Float, corItem: Int) {
            val d = densidade
            when (b) {
                BotaoSelecao.COR -> {
                    val r = 6f * d
                    bolinhaCor.color = estado.cor or (0xFF shl 24)
                    canvas.drawCircle(cx, cy, r, bolinhaCor)
                    canvas.drawCircle(cx, cy, r, bordaMenu)
                }
                BotaoSelecao.DUPLICAR -> {
                    val lado = 8f * d
                    val desl = 2f * d
                    val rc = 1.6f * d
                    iconeBotao.color = corItem
                    rectAux.set(cx - lado / 2f - desl, cy - lado / 2f - desl, cx + lado / 2f - desl, cy + lado / 2f - desl)
                    canvas.drawRoundRect(rectAux, rc, rc, iconeBotao)
                    rectAux.set(cx - lado / 2f + desl, cy - lado / 2f + desl, cx + lado / 2f + desl, cy + lado / 2f + desl)
                    canvas.drawRoundRect(rectAux, rc, rc, fundoMenuSemSombra)
                    canvas.drawRoundRect(rectAux, rc, rc, iconeBotao)
                }
                BotaoSelecao.EXIBIR -> {
                    // Um cartão com uma paisagem (imagem) em cima e uma linha (dados) embaixo.
                    iconeBotao.color = corItem
                    val w = 7f * d
                    val h = 6f * d
                    rectAux.set(cx - w, cy - h, cx + w, cy + h)
                    canvas.drawRoundRect(rectAux, 1.8f * d, 1.8f * d, iconeBotao)
                    caminhoAux.reset()
                    caminhoAux.moveTo(cx - w + 2f * d, cy + 0.5f * d)
                    caminhoAux.lineTo(cx - 1.5f * d, cy - 3.5f * d)
                    caminhoAux.lineTo(cx + 1f * d, cy - 1f * d)
                    caminhoAux.lineTo(cx + 2.5f * d, cy - 2.5f * d)
                    caminhoAux.lineTo(cx + w - 2f * d, cy + 0.5f * d)
                    canvas.drawPath(caminhoAux, iconeBotao)
                    canvas.drawLine(cx - w + 2.5f * d, cy + 3.3f * d, cx + 2f * d, cy + 3.3f * d, iconeBotao)
                }
                BotaoSelecao.CAMADA -> {
                    // Duas folhas em losango, uma sobre a outra.
                    iconeBotao.color = corItem
                    val w = 7f * d
                    val h = 3.4f * d
                    for (dy in floatArrayOf(2.2f * d, -2.2f * d)) {
                        caminhoAux.reset()
                        caminhoAux.moveTo(cx - w, cy + dy)
                        caminhoAux.lineTo(cx, cy + dy - h)
                        caminhoAux.lineTo(cx + w, cy + dy)
                        caminhoAux.lineTo(cx, cy + dy + h)
                        caminhoAux.close()
                        if (dy < 0f) canvas.drawPath(caminhoAux, fundoMenuSemSombra)
                        canvas.drawPath(caminhoAux, iconeBotao)
                    }
                }
                BotaoSelecao.APAGAR -> {
                    iconeBotao.color = corItem
                    val u = 14f * d / 24f
                    val ox = cx - 7f * d
                    val oy = cy - 7f * d
                    canvas.drawLine(ox + 4f * u, oy + 7f * u, ox + 20f * u, oy + 7f * u, iconeBotao)
                    caminhoAux.reset()
                    caminhoAux.moveTo(ox + 9f * u, oy + 7f * u)
                    caminhoAux.lineTo(ox + 9f * u, oy + 4.2f * u)
                    caminhoAux.lineTo(ox + 15f * u, oy + 4.2f * u)
                    caminhoAux.lineTo(ox + 15f * u, oy + 7f * u)
                    canvas.drawPath(caminhoAux, iconeBotao)
                    caminhoAux.reset()
                    caminhoAux.moveTo(ox + 6f * u, oy + 7f * u)
                    caminhoAux.lineTo(ox + 7.2f * u, oy + 20f * u)
                    caminhoAux.lineTo(ox + 16.8f * u, oy + 20f * u)
                    caminhoAux.lineTo(ox + 18f * u, oy + 7f * u)
                    canvas.drawPath(caminhoAux, iconeBotao)
                }
            }
        }
    }

    companion object {
        /** Quanto o dedo fica parado sobre uma imagem para selecioná-la. */
        const val SEGURAR_DEDO_MS = 500L

        /** Quanto a caneta fica pairando sobre um link para abrir a espiada. */
        const val ESPIAR_MS = 500L

        /** Distância da alça de girar acima da caixa, em dp. */
        const val DIST_GIRO_DP = 30f

        /** Quanto a bolinha do tamanho fica na ponta depois do atalho "próximo tamanho". */
        const val MOSTRAR_TAMANHO_MS = 700L

        /** Bit em buttonState de cada botão (o de baixo é o primário, como nas teclas). */
        private val BITS_DOS_BOTOES = listOf(
            MotionEvent.BUTTON_STYLUS_PRIMARY to BotoesCaneta.Botao.PRIMARIO,
            MotionEvent.BUTTON_STYLUS_SECONDARY to BotoesCaneta.Botao.SECUNDARIO,
        )
    }
}

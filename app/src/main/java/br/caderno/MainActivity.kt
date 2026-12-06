package br.caderno

import android.content.ClipboardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import br.caderno.modelo.TipoTrecho
import br.caderno.modelo.TipoLista
import br.caderno.ui.BarraFormatoTexto
import br.caderno.ui.AcoesTexto
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import android.provider.Settings
import br.caderno.dados.Diagnostico
import br.caderno.dados.Anexos
import br.caderno.dados.BuscadorPrevia
import br.caderno.dados.MiniaturasDestino
import br.caderno.tela.Fotografo
import br.caderno.tela.VivoNoCartao
import br.caderno.sinc.ControleSinc
import br.caderno.dados.Importador
import br.caderno.dados.ModoJogo
import br.caderno.dados.Repositorio
import br.caderno.dados.SessaoArvore
import br.caderno.dados.SessaoCaderno
import br.caderno.modelo.Afim
import br.caderno.modelo.Arvore
import br.caderno.modelo.CartaoLink
import br.caderno.modelo.Destino
import br.caderno.modelo.ExibicaoLink
import br.caderno.modelo.Link
import br.caderno.modelo.PreviaWeb
import br.caderno.modelo.NivelDetalhe
import br.caderno.modelo.Retangulo
import br.caderno.modelo.Cena
import br.caderno.modelo.EdicaoArvore
import br.caderno.modelo.FonteImagem
import br.caderno.modelo.NovaImagem
import br.caderno.modelo.Posicionamento
import br.caderno.modelo.Props
import br.caderno.modelo.Registro
import br.caderno.modelo.TipoNo
import br.caderno.tela.CacheTinta
import br.caderno.tela.CanvasCaderno
import br.caderno.ui.AcoesCamadas
import br.caderno.ui.EstadoCamadas
import br.caderno.ui.InfoCamada
import br.caderno.ui.PainelCamadas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import br.caderno.ui.AcoesArvore
import br.caderno.ui.AcoesCanvas
import br.caderno.ui.AcoesDialogoLink
import br.caderno.ui.DialogoLink
import br.caderno.ui.DialogoExibicaoLink
import br.caderno.ui.EscolhaExibicao
import br.caderno.ui.Espiada
import br.caderno.ui.EspiadaLink
import br.caderno.ui.EstadoEspiada
import br.caderno.ui.TipoEspiada
import br.caderno.ui.ItemDestinoLink
import br.caderno.ui.PassoLink
import br.caderno.ui.AnelDeCoresView
import br.caderno.ui.BarraFerramentas
import br.caderno.ui.BotaoSairFoco
import br.caderno.ui.CadernoTema
import br.caderno.ui.Datas
import br.caderno.ui.DialogoImportarPdf
import br.caderno.ui.DialogoEscolherPagina
import br.caderno.ui.EscolhaPagina
import br.caderno.ui.EstadoApp
import br.caderno.ui.EstadoGaveta
import br.caderno.ui.Ferramenta
import br.caderno.ui.FaixaEscolherLugar
import br.caderno.ui.Fundo
import br.caderno.ui.HistoricoVisitas
import br.caderno.ui.GavetaArvore
import br.caderno.ui.IndicadorFerramenta
import br.caderno.ui.IndicadorAbrindo
import br.caderno.ui.IndicadorZoom
import br.caderno.ui.LayoutBarra
import br.caderno.ui.PapelFundo
import br.caderno.ui.PdfPendente
import br.caderno.ui.resolverEscuro
import br.caderno.ui.tokensParaView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * O canvas é uma View comum direto na janela (sem passar pelo Compose) para os eventos da
 * caneta chegarem sem cópia nem atraso; a barra é Compose, em uma de 3 posições (ajustes).
 * A gaveta da árvore (Compose) fica por cima, escondida (GONE) enquanto fechada.
 */
class MainActivity : ComponentActivity() {
    private lateinit var estado: EstadoApp
    private lateinit var canvas: CanvasCaderno
    private lateinit var barra: ComposeView
    private lateinit var anel: AnelDeCoresView
    private lateinit var conteudo: FrameLayout
    private lateinit var raiz: Raiz
    private lateinit var gaveta: ComposeView
    private lateinit var botaoSairFoco: ComposeView
    private lateinit var hudZoom: ComposeView
    /** Barra de formatação da caixa de texto em edição (tela inteira, só os botões pegam toque). */
    private lateinit var barraTexto: ComposeView
    private lateinit var hudFerramenta: FrameLayout
    private lateinit var faixaLugar: ComposeView

    /** A espiada de um link (caneta pairando sobre o cartão), flutuando ao lado dele. */
    private lateinit var espiadaView: ComposeView
    private val estadoEspiada = EstadoEspiada()

    /** A caixa do cartão espiado, nas coordenadas da [raiz]. */
    private val caixaEspiada = android.graphics.RectF()
    private lateinit var painelCamadas: ComposeView
    /** O canvas e, à direita dele, o painel de camadas. */
    private lateinit var areaCanvas: FrameLayout

    /** O player (ou a página) de um link da web no modo vivo, por cima do cartão. */
    private lateinit var vivo: VivoNoCartao
    private lateinit var estadoCamadas: EstadoCamadas
    private val miniaturas = HashMap<String, ImageBitmap>()
    /** Todas as miniaturas precisam ser refeitas (vista mudou, camadas mudaram, painel abriu). */
    private var miniaturasSujas = true
    /** Camadas cujo desenho mudou desde as últimas miniaturas. */
    private val camadasSujas = HashSet<String>()
    /** Miniaturas pedidas e ainda não chegadas (não pede de novo enquanto isso). */
    private var miniaturasPendentes = 0
    /** De que caderno são as miniaturas guardadas (o id "base" se repete entre cadernos). */
    private var cadernoDasMiniaturas = ""
    private var viewportDasMiniaturas: FloatArray? = null
    private var ultimaVista: FloatArray? = null
    private var ultimoAvisoMs = 0L
    private val estadoGaveta = EstadoGaveta()
    private var escolhendoLugar by mutableStateOf(false)
    private var sessao: SessaoCaderno? = null
    private var tintaAtual: CacheTinta? = null
    private var sessaoArvore: SessaoArvore? = null
    private var idCaderno = ""

    /** Cópia no PC (fase 5): sincroniza ao abrir, depois de editar e ao sair. */
    private var sinc: ControleSinc? = null
    private var disp = 0L
    private val principal by lazy { Handler(Looper.getMainLooper()) }
    private val fundo = Executors.newSingleThreadExecutor { r -> Thread(r, "arquivos-arvore") }

    /**
     * Busca das prévias dos links da web: a do link sendo inserido (alguém esperando) e, à parte,
     * as dos links antigos sem prévia, para aquela não esperar na fila destas.
     */
    private val rede = Executors.newSingleThreadExecutor { r -> Thread(r, "previas") }
    private val redeFundo = Executors.newSingleThreadExecutor { r -> Thread(r, "previas-fundo").apply { priority = Thread.MIN_PRIORITY } }
    private val buscador = BuscadorPrevia()

    /** O link da web esperando a prévia para entrar (o diálogo "Buscando a prévia"); null = nenhum. */
    private var linkEsperandoPrevia: String? = null

    /** Fotos dos destinos dos links internos (cadernos e lugares), só neste aparelho. */
    private val miniaturasDestino by lazy { MiniaturasDestino(File(filesDir, "miniaturas")) }

    /** O lugar aberto por um link: ao sair dele (se a tela ainda estiver lá), a foto dele é refeita. */
    private var lugarVisitado: Destino.Caderno? = null

    /** Prévias já pedidas neste processo ("<caderno> <url>"), para não buscar de novo a cada abertura. */
    private val previasPedidas = HashSet<String>()
    private val pastaCadernos get() = File(filesDir, "cadernos")
    private var anelParaSelecao = false
    private var layoutAplicado: LayoutBarra? = null
    private val importador by lazy { Importador(contentResolver) }

    /** De onde se saiu ao seguir links (o Voltar retorna). */
    private val historico = HistoricoVisitas()

    /** Escolhendo o lugar de um link: o caderno e a posição de onde se partiu (o link entra lá). */
    private class EscolhaLugar(val origem: String, val vista: FloatArray)
    private var escolha: EscolhaLugar? = null

    /** "Compartilhar com" que chegou antes de o caderno terminar de abrir. */
    private var compartilhadoPendente: Intent? = null

    /** Foto que a câmera está tirando: o arquivo e o endereço dele para a câmera. */
    private var fotoPendente: Pair<File, Uri>? = null

    private val escolherImagens = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) inserirImagens(uris)
    }
    private val escolherPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perguntarPdf(uri)
    }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val (arq, uri) = fotoPendente ?: return@registerForActivityResult
        fotoPendente = null
        if (ok) inserirImagens(listOf(uri)) { arq.delete() } else arq.delete()
    }

    private val modoJogo by lazy {
        val prefs = getSharedPreferences("caderno", Context.MODE_PRIVATE)
        ModoJogo(
            ler = {
                try { Settings.Secure.getInt(contentResolver, ModoJogo.CHAVE) } catch (_: Settings.SettingNotFoundException) { null }
            },
            gravar = { v ->
                // Sem a permissão (não concedida pelo adb) dá SecurityException: o app segue sem.
                try { Settings.Secure.putInt(contentResolver, ModoJogo.CHAVE, v) } catch (_: SecurityException) { false }
            },
            memoria = object : ModoJogo.Memoria {
                override var anterior: Int?
                    get() = prefs.getInt("modo_jogo_anterior", -1).takeIf { it >= 0 }
                    set(v) { prefs.edit().putInt("modo_jogo_anterior", v ?: -1).commit() }
            },
        )
    }

    private val acoes = object : AcoesCanvas {
        override fun abrirArvore() = abrirGaveta()
        override fun desfazer() = canvas.desfazer()
        override fun refazer() = canvas.refazer()
        override fun centralizar() = canvas.centralizar(animar = true)
        override fun definirFundo(fundo: Fundo) = canvas.definirFundo(fundo)
        override fun definirPapel(papel: PapelFundo) = canvas.definirPapel(papel)
        override fun quantidadeTracos() = canvas.quantidadeTracos
        override fun limparCaderno() = canvas.limparTudo()
        override fun inserirImagem() = escolherImagens.launch(arrayOf("image/*"))
        override fun inserirPdf() = escolherPdf.launch(arrayOf("application/pdf"))
        override fun tirarFoto() {
            val arq = File(Importador.pastaCamera(cacheDir), "foto-${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.arquivos", arq)
            fotoPendente = arq to uri
            try {
                camera.launch(uri)
            } catch (_: android.content.ActivityNotFoundException) {
                fotoPendente = null
                avisar("Nenhum app de câmera encontrado")
            }
        }
        override fun inserirLink() = escolherDestinoLink()
        override fun colar() {
            val clip = getSystemService(ClipboardManager::class.java)?.primaryClip
            val uris = (0 until (clip?.itemCount ?: 0)).mapNotNull { clip!!.getItemAt(it).uri }
            when {
                uris.isEmpty() -> avisar("Não há imagem copiada para colar")
                clip!!.description.hasMimeType("application/pdf") -> perguntarPdf(uris.first())
                else -> inserirImagens(uris)
            }
        }
        override fun abrirAnelDeCores(x: Float, y: Float) = abrirAnel(x, y, 0, paraSelecao = false, pelaCaneta = false)
        override fun gerarTracosDeTeste(quantidade: Int) = canvas.gerarTracosDeTeste(quantidade)
    }

    private val acoesTexto = object : AcoesTexto {
        override fun alternar(tipo: TipoTrecho) = canvas.alternarEstiloTexto(tipo)
        override fun tamanho(passo: Int) = canvas.mudarTamanhoTexto(passo)
        override fun lista(tipo: TipoLista) = canvas.alternarListaTexto(tipo)
        override fun escolherCor(x: Float, y: Float) = abrirAnel(x, y, 0, paraSelecao = false, pelaCaneta = false)
        override fun concluir() = canvas.encerrarEdicaoTexto()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("caderno", Context.MODE_PRIVATE)
        estado = EstadoApp(prefs)

        canvas = CanvasCaderno(this, estado)
        canvas.camada.miniaturasDestino = miniaturasDestino
        fundo.execute {
            miniaturasDestino.carregar()
            principal.post { canvas.camada.invalidarLinks() }
        }
        canvas.abrirAnel = { x, y, botao, paraSelecao, pelaCaneta -> abrirAnel(x, y, botao, paraSelecao, pelaCaneta) }
        canvas.soltarBotaoCores = { if (anel.aberto) anel.aoBotaoDaCanetaSolto() }
        canvas.aoAbrirLink = { abrirLink(it) }
        canvas.aoEspiarLink = { link, caixa -> if (link == null) fecharEspiada() else mostrarEspiada(link, caixa) }
        canvas.aoEscolherPagina = { visor, atual, total -> estado.escolhaPagina = EscolhaPagina(visor, atual, total) }
        canvas.camada.cartaoDe = { link ->
            val arvore = sessaoArvore?.takeIf { estadoGaveta.carregada }?.arvore
            val cena = canvas.sessaoAtual?.editor?.cena
            val c = CartaoLink.de(link.destino, arvore) { cena?.meta(it) }
            val d = Destino.ler(link.destino) as? Destino.Caderno
            val exibicao = exibicaoDe(link)
            val miniatura = if (c.valido && d != null && miniaturasDestino.existe(d)) miniaturasDestino.chave(d) else c.miniatura
            c.copy(miniatura = miniatura, exibicao = exibicao)
        }
        estadoCamadas = EstadoCamadas(prefs.getBoolean("camadas_recolhido", false))
        canvas.aoMudarCamadas = { atualizarCamadas() }
        canvas.aoMudarConteudo = { camadasSujas += it }
        canvas.aoAvisar = { texto ->
            val agora = android.os.SystemClock.uptimeMillis()
            if (agora - ultimoAvisoMs > 1500L) {
                ultimoAvisoMs = agora
                Toast.makeText(this, texto, Toast.LENGTH_SHORT).show()
            }
        }
        canvas.aoEscolherCamadaDaSelecao = { estadoCamadas.escolhendoParaSelecao = true }
        canvas.aoEscolherExibicaoDaSelecao = { ids ->
            val cena = canvas.sessaoAtual?.editor?.cena
            val valores = ids.map { cena?.meta(ExibicaoLink.chave(it)).orEmpty() }
            if (ids.isNotEmpty()) estado.escolhaExibicao = EscolhaExibicao(
                ids = ids,
                atual = valores.distinct().singleOrNull()?.let { ExibicaoLink.ler(it) },
                todosNoPadrao = valores.all { it.isEmpty() },
            )
        }
        canvas.aoMudarHistorico = {
            estado.podeDesfazer = canvas.podeDesfazer
            estado.podeRefazer = canvas.podeRefazer
            sinc?.agendar()
        }

        barra = ComposeView(this).apply {
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    val l = estado.layoutBarra
                    BarraFerramentas(
                        estado = estado,
                        acoes = acoes,
                        vertical = l == LayoutBarra.LATERAL_ESQUERDA || l == LayoutBarra.LATERAL_DIREITA,
                        flutuante = l == LayoutBarra.FLUTUANTE,
                        aoArrastar = ::arrastarBarra,
                    )
                }
            }
        }

        anel = AnelDeCoresView(this).apply {
            visibility = View.GONE
            aoEscolherCor = { cor -> aplicarCor(cor) }
            // A View chama aoEscolherCor logo depois: a cor substituída vira a atual.
            aoSubstituirCor = { i, cor ->
                estado.substituirCorAnel(i, cor)
                cores = estado.coresAnel
            }
            aoFechar = { anelParaSelecao = false }
        }

        gaveta = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    GavetaArvore(estadoGaveta, acoesArvore, aoSumir = { if (!estadoGaveta.aberta) visibility = View.GONE })
                }
            }
        }

        botaoSairFoco = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    BotaoSairFoco(
                        visivel = estado.modoFoco,
                        aoSumir = { if (!estado.modoFoco) visibility = View.GONE },
                    ) { estado.modoFoco = false }
                }
            }
        }

        hudFerramenta = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent?) = false
        }.apply {
            visibility = View.GONE
            addView(
                ComposeView(this@MainActivity).apply {
                    setContent {
                        CadernoTema(estado.estiloVisual, estado.modoTema) {
                            IndicadorFerramenta(
                                estado = estado,
                                ocultar = escolhendoLugar,
                                aoMudarVisibilidade = { visivel ->
                                    hudFerramenta.visibility = if (visivel) View.VISIBLE else View.GONE
                                },
                            )
                        }
                    }
                },
                FrameLayout.LayoutParams(WRAP, WRAP),
            )
        }

        barraTexto = ComposeView(this).apply {
            // Tocar nos botões não pode tirar o foco do campo de texto (o teclado fecharia).
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    BarraFormatoTexto(estado, acoesTexto)
                }
            }
        }

        hudZoom = ComposeView(this).apply {
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                        IndicadorAbrindo(estado)
                        IndicadorZoom(estado) { acoes.centralizar() }
                    }
                    estado.pdfPendente?.let { pdf ->
                        DialogoImportarPdf(
                            titulo = pdf.titulo,
                            aoCadernoNovo = {
                                estado.pdfPendente = null
                                pdfEmCadernoNovo(pdf.uri)
                            },
                            aoInserirAqui = {
                                estado.pdfPendente = null
                                pdfNoCadernoAberto(pdf.uri)
                            },
                            aoVisualizador = {
                                estado.pdfPendente = null
                                pdfComoVisualizador(pdf.uri)
                            },
                            aoCancelar = { estado.pdfPendente = null },
                        )
                    }
                    estado.passoLink?.let { DialogoLink(it, acoesLink) }
                    estado.escolhaPagina?.let { e ->
                        DialogoEscolherPagina(
                            atual = e.atual,
                            total = e.total,
                            aoEscolher = { p ->
                                estado.escolhaPagina = null
                                canvas.irParaPagina(e.visor, p)
                            },
                            aoCancelar = { estado.escolhaPagina = null },
                        )
                    }
                    estado.escolhaExibicao?.let { e ->
                        DialogoExibicaoLink(
                            escolha = e,
                            padrao = estado.exibicaoLinks,
                            aoEscolher = { modo ->
                                estado.escolhaExibicao = null
                                canvas.definirExibicao(e.ids, modo)
                            },
                            aoCancelar = { estado.escolhaExibicao = null },
                        )
                    }
                }
            }
        }

        espiadaView = ComposeView(this).apply {
            visibility = View.GONE
            isClickable = false
            isFocusable = false
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    estadoEspiada.atual?.let { EspiadaLink(it, estadoEspiada.imagem) }
                }
            }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> posicionarEspiada() }
        }

        faixaLugar = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    FaixaEscolherLugar(
                        visivel = escolhendoLugar,
                        aoSumir = { if (!escolhendoLugar) visibility = View.GONE },
                        aoCancelar = { terminarEscolha(ligar = false) },
                        aoLigar = { terminarEscolha(ligar = true) },
                    )
                }
            }
        }

        painelCamadas = ComposeView(this).apply {
            setContent {
                CadernoTema(estado.estiloVisual, estado.modoTema) {
                    PainelCamadas(estadoCamadas, acoesCamadas)
                }
            }
        }
        // O painel de camadas flutua por cima do canvas, no canto de cima à direita.
        areaCanvas = FrameLayout(this).apply {
            addView(canvas, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(painelCamadas, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END))
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reservarBordaDireita() }
        }

        conteudo = FrameLayout(this)
        val dens = resources.displayMetrics.density
        raiz = Raiz().apply {
            addView(conteudo, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(
                botaoSairFoco,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START).apply {
                    val m = (12 * dens).toInt()
                    setMargins(m, m, 0, 0)
                },
            )
            addView(
                hudFerramenta,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                    val m = (20 * dens).toInt()
                    setMargins(0, 0, 0, m)
                },
            )
            addView(
                hudZoom,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
                    val m = (16 * dens).toInt()
                    setMargins(0, 0, m, m)
                },
            )
            addView(faixaLugar, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            addView(espiadaView, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START))
            addView(barraTexto, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(gaveta, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(anel, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        ViewCompat.setOnApplyWindowInsetsListener(raiz) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(raiz)
        aplicarLayout(estado.layoutBarra)
        sincronizarTema()

        lifecycleScope.launch { snapshotFlow { estado.layoutBarra }.collect { aplicarLayout(it) } }
        lifecycleScope.launch { snapshotFlow { estado.ferramenta }.collect { canvas.ferramentaMudou() } }
        lifecycleScope.launch { snapshotFlow { estado.exibicaoLinks }.collect { canvas.camada.invalidarLinks() } }
        lifecycleScope.launch { snapshotFlow { estado.posicaoFlutuante }.collect { posicionarFlutuante() } }
        lifecycleScope.launch { snapshotFlow { estado.estiloVisual to estado.modoTema }.collect { sincronizarTema() } }
        lifecycleScope.launch {
            var primeiroFoco = true
            snapshotFlow { estado.modoFoco }.collect { foco ->
                if (primeiroFoco) {
                    primeiroFoco = false
                    barra.visibility = if (foco) View.GONE else View.VISIBLE
                    painelCamadas.visibility = if (foco) View.GONE else View.VISIBLE
                    botaoSairFoco.visibility = if (foco) View.VISIBLE else View.GONE
                    return@collect
                }
                animarModoFoco(foco)
            }
        }
        lifecycleScope.launch {
            while (true) {
                if (estado.diagnostico) estado.textoDiagnostico = canvas.textoDiagnostico()
                delay(200)
            }
        }
        lifecycleScope.launch {
            // Miniaturas das camadas: refeitas quando o desenho muda ou a vista para de mexer.
            while (true) {
                delay(500)
                atualizarMiniaturasSePreciso()
            }
        }

        vivo = VivoNoCartao(
            contexto = this,
            area = areaCanvas,
            telaCheia = raiz,
            caixa = { canvas.caixaDoLink(it) },
            escala = { canvas.escalaTela },
            abrirFora = { abrirNoNavegador(it) },
        )
        vivo.aoMudar = { voltarFechaVivo.isEnabled = vivo.ativo != null }
        // O player acompanha o caderno quadro a quadro (arrastar, zoom, mover o cartão).
        canvas.viewTreeObserver.addOnPreDrawListener { vivo.atualizar(); true }

        // O que é adicionado depois tem prioridade: a gaveta fecha antes de o Voltar seguir o histórico.
        onBackPressedDispatcher.addCallback(this, voltarDosLinks)
        onBackPressedDispatcher.addCallback(this, voltarFechaGaveta)
        onBackPressedDispatcher.addCallback(this, voltarFechaVivo)

        disp = prefs.getLong("disp", 0L)
        if (disp == 0L) {
            disp = Random.nextLong().let { if (it == 0L) 1L else it }
            prefs.edit().putLong("disp", disp).apply()
        }
        sinc = ControleSinc(this, disp, principal) { aplicarBaixados(it) }.also {
            estado.sinc = it.estado
            estado.acoesSinc = it
        }
        estadoGaveta.pastasAbertas = prefs.getStringSet("pastas_abertas", emptySet())!!.toSet()
        if (savedInstanceState == null && ehCompartilhamento(intent)) compartilhadoPendente = intent
        Diagnostico.arquivo = getExternalFilesDir(null)?.let { java.io.File(it, "diagnostico.txt") }
        val atual = prefs.getString("caderno_atual", null) ?: UUID.randomUUID().toString()
        abrirCaderno(atual)
        carregarArvore()
    }

    private fun prefs() = getSharedPreferences("caderno", Context.MODE_PRIVATE)

    // ------------------------------------------------------------------ cadernos

    /**
     * Fecha o caderno aberto (esperando as gravações) e abre [id], criando a pasta se for novo.
     * A tela vai para [lugar] (link), ou para [vista] (Voltar), ou para onde o caderno parou.
     * [depois] roda quando ele terminar de abrir.
     */
    private fun abrirCaderno(id: String, lugar: Destino.Lugar? = null, vista: FloatArray? = null, depois: (() -> Unit)? = null) {
        val inicioNs = System.nanoTime()
        if (::vivo.isInitialized) vivo.fechar()
        sessao?.let { antigo ->
            salvarViewport()
            fotografarSaida()
            canvas.desconectar()
            antigo.fechar()
        }
        idCaderno = id
        if (lugarVisitado?.id != id) lugarVisitado = null
        estadoGaveta.cadernoAtual = id
        atualizarNomeCadernoAtual()
        prefs().edit().putString("caderno_atual", id).apply()
        tintaAtual?.parar()
        val tinta = CacheTinta()
        tintaAtual = tinta
        val vpSalvo = prefs().getString("vp_$id", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.toFloatArray()
        val s = SessaoCaderno(File(pastaCadernos, id), id, disp) { principal.post(it) }
        sessao = s
        estado.abrindoCaderno = true
        s.abrir(
            aoMudar = { canvas.aoMudarCena(it) },
            areaInicial = areaInicial(lugar, vista ?: vpSalvo),
            preparar = { tinta.preparar(it) },
            pronto = { sess, erro ->
                if (sess !== sessao) return@abrir // trocou de caderno no meio do carregamento
                estado.abrindoCaderno = false
                Diagnostico.registrar("abrir: pronto ${(System.nanoTime() - inicioNs) / 1_000_000} ms depois do pedido")
                if (erro != null) {
                    Toast.makeText(this, "Não consegui abrir o caderno: ${erro.message}", Toast.LENGTH_LONG).show()
                    return@abrir
                }
                // Lida antes de conectar: conectar já avisa o painel, que grava a ativa por cima.
                val camadaSalva = prefs().getString("camada_$id", null)
                canvas.conectar(sess, tinta)
                camadaSalva?.let { canvas.escolherCamada(it) }
                when {
                    lugar != null -> canvas.irPara(lugar, animar = false)
                    vista != null -> canvas.restaurarViewport(vista)
                    vpSalvo != null -> canvas.restaurarViewport(vpSalvo)
                    else -> canvas.centralizar(animar = false)
                }
                // O que ficou fora da tela: em segundo plano, do mais perto para o mais longe.
                tinta.prepararEmFundo(sess.tracosParaDepois)
                completarPrevias(sess)
                depois?.invoke()
                compartilhadoPendente?.let { compartilhadoPendente = null; receberCompartilhado(it) }
            },
        )
    }

    /**
     * O pedaço do mundo que vai aparecer ao abrir (mesma conta de [CanvasCaderno.irPara] e
     * [CanvasCaderno.restaurarViewport]), com folga, para preparar as malhas dele antes de
     * mostrar. Null no zoom afastado: lá a tela desenha imagens e não usa malhas.
     */
    private fun areaInicial(lugar: Destino.Lugar?, vista: FloatArray?): Retangulo? {
        val dens = resources.displayMetrics.density
        val l = (if (canvas.width > 0) canvas.width else resources.displayMetrics.widthPixels).toFloat()
        val a = (if (canvas.height > 0) canvas.height else resources.displayMetrics.heightPixels).toFloat()
        val min = Viewport.ESCALA_MIN * dens; val max = Viewport.ESCALA_MAX * dens
        val escala: Float; val dx: Float; val dy: Float
        when {
            lugar != null -> {
                escala = (lugar.escala * dens).coerceIn(min, max)
                dx = l / 2f - lugar.x * escala; dy = a / 2f - lugar.y * escala
            }
            vista != null && vista.size == 3 && vista.all { it.isFinite() } && vista[0] > 0f -> {
                escala = (vista[0] * dens).coerceIn(min, max); dx = vista[1]; dy = vista[2]
            }
            else -> { escala = dens; dx = 0f; dy = 0f }
        }
        if (NivelDetalhe.usarImagens(escala, false)) return null
        val r = Retangulo(-dx / escala, -dy / escala, (l - dx) / escala, (a - dy) / escala)
        return r.expandir(maxOf(r.largura, r.altura) * 0.15f)
    }

    private fun salvarViewport() {
        if (idCaderno.isEmpty()) return
        prefs().edit().putString("vp_$idCaderno", canvas.estadoViewport().joinToString(",")).apply()
    }

    // ------------------------------------------------------------------ imagens e PDF

    private fun avisar(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_LONG).show()

    /**
     * Importa as imagens em segundo plano e as põe no centro da tela, já selecionadas (várias:
     * em escada). [depois] roda no fundo, depois de copiar (ex.: apagar a foto temporária).
     */
    private fun inserirImagens(uris: List<Uri>, depois: () -> Unit = {}) {
        val s = sessao ?: return
        val anexos = Anexos(s.pasta)
        fundo.execute {
            val res = uris.map { runCatching { importador.importarImagem(it, anexos) } }
            depois()
            principal.post {
                val ok = res.mapNotNull { it.getOrNull() }
                val falhas = res.count { it.isFailure }
                if (falhas > 0) {
                    avisar(if (ok.isEmpty()) "Não consegui abrir essa imagem" else "$falhas das imagens não puderam ser abertas")
                }
                if (ok.isEmpty()) return@post
                if (canvas.sessaoAtual !== s) return@post // trocou de caderno no meio
                val vis = canvas.areaVisivel()
                val dens = resources.displayMetrics.density
                val novas = ok.mapIndexed { i, im ->
                    val l = Posicionamento.imagem(im.larguraPx, im.alturaPx, dens, vis)
                    val escada = Afim.translacao(ESCADA * i, ESCADA * i)
                    NovaImagem(FonteImagem(im.anexo), l.largura, l.altura, escada.apos(l.transformacao))
                }
                canvas.inserirImagens(novas, selecionarNovas = true)
            }
        }
    }

    private fun perguntarPdf(uri: Uri) {
        estado.pdfPendente = PdfPendente(uri, importador.titulo(uri))
    }

    /** As páginas entram no caderno aberto, uma embaixo da outra, a primeira no centro da tela. */
    private fun pdfNoCadernoAberto(uri: Uri) {
        val s = sessao ?: return
        fundo.execute {
            val r = runCatching { importador.importarPdf(uri, Anexos(s.pasta)) }
            principal.post {
                r.exceptionOrNull()?.let { avisar("Não consegui abrir o PDF: ${it.message}"); return@post }
                val pdf = r.getOrThrow()
                if (canvas.sessaoAtual !== s) return@post
                val vis = canvas.areaVisivel()
                val altura1 = pdf.paginasPt.first().second * Posicionamento.UNIDADES_POR_PONTO
                val lugares = Posicionamento.paginas(pdf.paginasPt, vis.centroX, vis.centroY - altura1 / 2f)
                canvas.inserirImagens(
                    lugares.mapIndexed { i, l -> NovaImagem(FonteImagem(pdf.anexo, i), l.largura, l.altura, l.transformacao) },
                    selecionarNovas = false,
                    naPagina = false,
                )
            }
        }
    }

    /** O PDF entra no caderno aberto como um visualizador (uma página por vez), no centro da tela. */
    private fun pdfComoVisualizador(uri: Uri) {
        val s = sessao ?: return
        fundo.execute {
            val r = runCatching { importador.importarPdf(uri, Anexos(s.pasta)) }
            principal.post {
                r.exceptionOrNull()?.let { avisar("Não consegui abrir o PDF: ${it.message}"); return@post }
                val pdf = r.getOrThrow()
                if (canvas.sessaoAtual !== s) return@post
                canvas.inserirVisor(pdf.anexo, pdf.paginasPt)
            }
        }
    }

    /**
     * Caderno novo com o nome do PDF, na mesma pasta do caderno aberto: as páginas são gravadas
     * direto no log dele, e ele abre mostrando o topo da primeira página.
     */
    private fun pdfEmCadernoNovo(uri: Uri) {
        val id = UUID.randomUUID().toString()
        val pasta = File(pastaCadernos, id)
        val larguraTela = canvas.width
        fundo.execute {
            val r = runCatching {
                val pdf = importador.importarPdf(uri, Anexos(pasta))
                val repo = Repositorio(pasta, disp)
                repo.garantirCriado(id)
                val cena = Cena(disp)
                val lugares = Posicionamento.paginas(pdf.paginasPt, 0f, 0f)
                repo.anexar(lugares.mapIndexed { i, l ->
                    Registro.CriaImagem(
                        cena.novoId(), cena.novaVersao(), cena.novoZ(), FonteImagem(pdf.anexo, i),
                        l.largura, l.altura, Props(l.transformacao, cor = 0),
                    )
                })
                pdf
            }
            if (r.isFailure) pasta.deleteRecursively()
            principal.post {
                r.exceptionOrNull()?.let { avisar("Não consegui abrir o PDF: ${it.message}"); return@post }
                val pdf = r.getOrThrow()
                val dens = resources.displayMetrics.density
                // Mostra a primeira página centrada, a 100% (ou menor, se não couber na largura).
                val largura1 = pdf.paginasPt.first().first * Posicionamento.UNIDADES_POR_PONTO
                val zoom = minOf(1f, larguraTela * 0.95f / dens / largura1)
                prefs().edit().putString("vp_$id", "$zoom,${larguraTela / 2f},${24f * dens}").apply()
                val mae = sessaoArvore?.arvore?.mae(idCaderno)
                sessaoArvore?.aplicar(EdicaoArvore.criar(id, TipoNo.CADERNO, pdf.titulo ?: Datas.nomeNovoCaderno(System.currentTimeMillis()), mae))
                abrirCaderno(id)
            }
        }
    }

    private fun ehCompartilhamento(i: Intent?) =
        i != null && (i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (ehCompartilhamento(intent)) receberCompartilhado(intent)
    }

    /** "Compartilhar com Meu caderno": imagens entram no caderno aberto; PDF pergunta; um endereço vira link. */
    private fun receberCompartilhado(intent: Intent) {
        if (canvas.sessaoAtual == null) { compartilhadoPendente = intent; return }
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val url = Destino.enderecoNoTexto(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
                ?: return avisar("O texto compartilhado não tem um endereço da web")
            fecharGaveta()
            acoesLink.linkWeb(url)
            return
        }
        val uris = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        if (uris.isEmpty()) { avisar("Nada para inserir"); return }
        fecharGaveta()
        val pdf = intent.type == "application/pdf" || contentResolver.getType(uris.first()) == "application/pdf"
        if (pdf) perguntarPdf(uris.first()) else inserirImagens(uris)
    }

    // ------------------------------------------------------------------ árvore

    private fun carregarArvore() {
        val s = SessaoArvore(File(filesDir, "arvore"), disp) { principal.post(it) }
        sessaoArvore = s
        s.aoMudar = {
            estadoGaveta.arvore = it
            atualizarNomeCadernoAtual()
            canvas.camada.invalidarLinks()
            sinc?.agendar()
        }
        s.abrir { erro ->
            if (erro != null) {
                Toast.makeText(this, "Não consegui abrir a lista de cadernos: ${erro.message}", Toast.LENGTH_LONG).show()
                return@abrir
            }
            // Cadernos sem lugar na árvore (o da fase 1, ou o recém-criado) entram na raiz.
            val noDisco = pastaCadernos.listFiles { f -> f.isDirectory }?.map { it.name }.orEmpty() + idCaderno
            s.aplicar(EdicaoArvore.adotar(s.arvore, noDisco.distinct()) { id ->
                if (id == idCaderno) "Primeiro caderno" else Datas.nomeNovoCaderno(File(pastaCadernos, id).lastModified())
            })
            estadoGaveta.arvore = s.arvore
            estadoGaveta.carregada = true
            atualizarNomeCadernoAtual()
            canvas.camada.invalidarLinks()
            if (!s.arvore.ativo(idCaderno)) abrirOutroCaderno()
            sinc?.sincronizarAgora()
        }
    }

    /**
     * Chegaram arquivos do PC (a cópia voltando para um tablet novo, por exemplo): relê a
     * árvore, que mostra os cadernos que vieram, e o caderno aberto, se algo dele chegou.
     */
    private fun aplicarBaixados(caminhos: List<String>) {
        if (caminhos.any { it.startsWith("cadernos/$idCaderno/") }) abrirCaderno(idCaderno)
        sessaoArvore?.fechar()
        estadoGaveta.carregada = false
        carregarArvore()
    }

    private fun atualizarNomeCadernoAtual() {
        estado.nomeCadernoAtual = sessaoArvore?.arvore?.no(idCaderno)?.nome ?: "Meu caderno"
    }

    /** O caderno aberto saiu da árvore (Lixeira): abre o editado por último, ou um novo. */
    private fun abrirOutroCaderno() {
        val a = sessaoArvore?.arvore ?: return
        val editados = estadoGaveta.editadoEm
        val proximo = a.maisRecente({ editados[it] ?: ultimaEdicao(it) }, exceto = idCaderno)
        if (proximo != null) abrirCaderno(proximo.id) else acoesArvore.novoCaderno(null)
    }

    /** Quando o caderno foi editado por último: o arquivo de log mais novo dele. */
    private fun ultimaEdicao(id: String): Long {
        val pasta = File(pastaCadernos, id)
        val logs = File(pasta, "registros").listFiles()
        return logs?.maxOfOrNull { it.lastModified() } ?: pasta.lastModified()
    }

    private fun abrirGaveta() = mostrarGaveta(mostrarCadernoAtual = true)

    private fun mostrarGaveta(mostrarCadernoAtual: Boolean) {
        canvas.fecharEspiada()
        val a = sessaoArvore?.arvore
        if (a != null) {
            // Mostra o caderno aberto: abre as pastas acima dele.
            val acima = a.caminho(idCaderno).map { it.id }
            if (mostrarCadernoAtual && !estadoGaveta.pastasAbertas.containsAll(acima)) {
                estadoGaveta.pastasAbertas = estadoGaveta.pastasAbertas + acima
                salvarPastasAbertas()
            }
            val ids = a.cadernosAtivos().map { it.id }
            fundo.execute {
                val datas = ids.associateWith { ultimaEdicao(it) }
                principal.post { estadoGaveta.editadoEm = datas }
            }
        }
        estadoGaveta.vendoLixeira = false
        gaveta.visibility = View.VISIBLE
        estadoGaveta.aberta = true
        voltarFechaGaveta.isEnabled = true
    }

    private fun fecharGaveta() {
        estadoGaveta.aberta = false
        voltarFechaGaveta.isEnabled = false
    }

    private fun salvarPastasAbertas() {
        prefs().edit().putStringSet("pastas_abertas", estadoGaveta.pastasAbertas).apply()
    }

    /** Voltar com o player vivo aberto: sai da tela cheia, ou fecha o player. */
    private val voltarFechaVivo = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (!vivo.voltar()) vivo.fechar()
        }
    }

    /** Como o cartão de [link] mostra o destino: o dele, ou o padrão dos Ajustes. */
    private fun exibicaoDe(link: Link): ExibicaoLink =
        ExibicaoLink.ler(canvas.sessaoAtual?.editor?.cena?.meta(ExibicaoLink.chave(link.id))) ?: estado.exibicaoLinks

    private fun abrirNoNavegador(url: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            startActivity(i)
        } catch (_: ActivityNotFoundException) {
            avisar("Nenhum app abre esse endereço")
        }
    }

    private val voltarDosLinks = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (escolha != null) {
                terminarEscolha(ligar = false)
                return
            }
            val a = sessaoArvore?.arvore
            val v = historico.voltar { a == null || a.ativo(it) }
            atualizarVoltar()
            if (v == null) {
                // Nada para onde voltar: o Voltar faz o de sempre (sai do app).
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                return
            }
            if (v.caderno == idCaderno) {
                fotografarLugarVisitado()
                lugarVisitado = null
                canvas.restaurarViewport(v.vista)
            } else {
                abrirCaderno(v.caderno, vista = v.vista)
            }
        }
    }

    private fun atualizarVoltar() {
        voltarDosLinks.isEnabled = escolha != null || !historico.vazio
    }

    private val voltarFechaGaveta = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (estadoGaveta.vendoLixeira) estadoGaveta.vendoLixeira = false else fecharGaveta()
        }
    }

    private val acoesArvore = object : AcoesArvore {
        private fun aplicar(v: List<Pair<String, String>>) = sessaoArvore?.aplicar(v)
        private val arvore get() = sessaoArvore?.arvore

        override fun abrirCaderno(id: String) {
            fecharGaveta()
            if (id != idCaderno) this@MainActivity.abrirCaderno(id)
        }

        override fun novoCaderno(mae: String?) {
            val id = UUID.randomUUID().toString()
            aplicar(EdicaoArvore.criar(id, TipoNo.CADERNO, Datas.nomeNovoCaderno(System.currentTimeMillis()), mae))
            if (mae != null) abrirPasta(mae)
            abrirCaderno(id)
        }

        override fun novaPasta(mae: String?, nome: String) {
            aplicar(EdicaoArvore.criar(UUID.randomUUID().toString(), TipoNo.PASTA, nome, mae))
            if (mae != null) abrirPasta(mae)
        }

        override fun renomear(id: String, nome: String) = aplicar(EdicaoArvore.renomear(id, nome)).let {}

        override fun mover(id: String, destino: String?) {
            val a = arvore ?: return
            aplicar(EdicaoArvore.mover(a, id, destino))
            if (destino != null) abrirPasta(destino)
        }

        override fun paraLixeira(id: String) {
            aplicar(EdicaoArvore.paraLixeira(id, System.currentTimeMillis()))
            if (arvore?.ativo(idCaderno) == false) abrirOutroCaderno()
        }

        override fun restaurar(id: String) {
            val a = arvore ?: return
            aplicar(EdicaoArvore.restaurar(a, id))
        }

        override fun apagarDeVez(id: String) {
            val a = arvore ?: return
            apagar(EdicaoArvore.apagarDeVez(a, listOf(id)))
        }

        override fun esvaziarLixeira() {
            val a = arvore ?: return
            apagar(EdicaoArvore.esvaziarLixeira(a))
        }

        private fun apagar(r: Pair<List<Pair<String, String>>, List<String>>) {
            aplicar(r.first)
            val cadernos = r.second.filter { it != idCaderno }
            val editor = prefs().edit()
            for (c in cadernos) editor.remove("vp_$c")
            editor.apply()
            fundo.execute { for (c in cadernos) File(pastaCadernos, c).deleteRecursively() }
        }

        override fun alternarPasta(id: String) {
            val abertas = estadoGaveta.pastasAbertas
            estadoGaveta.pastasAbertas = if (id in abertas) abertas - id else abertas + id
            salvarPastasAbertas()
        }

        private fun abrirPasta(id: String) {
            val a = arvore ?: return
            val ids = a.caminho(id).map { it.id } + id
            estadoGaveta.pastasAbertas = estadoGaveta.pastasAbertas + ids
            salvarPastasAbertas()
        }

        override fun fechar() = fecharGaveta()
    }

    // ------------------------------------------------------------------ links

    /** Toque do dedo num link: abre o destino (caderno, lugar, pasta ou página da web). */
    private fun abrirLink(link: Link) {
        canvas.fecharEspiada()
        val a = sessaoArvore?.arvore ?: return
        val cartao = CartaoLink.de(link.destino, a)
        when (val d = Destino.ler(link.destino)) {
            is Destino.Caderno -> {
                if (!cartao.valido) return avisar(if (a.no(d.id) != null) "Esse caderno está na Lixeira" else "Esse caderno foi apagado")
                if (d.id == idCaderno && d.lugar == null) return avisar("Esse link é para este caderno")
                historico.empilhar(HistoricoVisitas.Visita(idCaderno, canvas.estadoViewport()))
                atualizarVoltar()
                fotografarLugarVisitado()
                lugarVisitado = d.takeIf { it.lugar != null }
                if (d.id == idCaderno) canvas.irPara(d.lugar!!, animar = true) else abrirCaderno(d.id, lugar = d.lugar)
            }
            is Destino.Pasta -> {
                if (!cartao.valido) return avisar(if (a.no(d.id) != null) "Essa pasta está na Lixeira" else "Essa pasta foi apagada")
                estadoGaveta.pastasAbertas = estadoGaveta.pastasAbertas + a.caminho(d.id).map { it.id } + d.id
                salvarPastasAbertas()
                mostrarGaveta(mostrarCadernoAtual = false)
            }
            is Destino.Web -> {
                if (exibicaoDe(link) == ExibicaoLink.VIVO) vivo.abrir(link.id, d.url) else abrirNoNavegador(d.url)
            }
            null -> avisar("Esse link foi feito numa versão mais nova do app")
        }
    }

    /** A caneta pairou sobre [link] (cuja caixa na tela do canvas é [caixa]): mostra para onde ele leva. */
    private fun mostrarEspiada(link: Link, caixa: android.graphics.RectF) {
        if (gaveta.visibility == View.VISIBLE || estado.passoLink != null) return
        val arvore = sessaoArvore?.takeIf { estadoGaveta.carregada }?.arvore
        val s = canvas.sessaoAtual ?: return
        val cena = s.editor.cena
        val cartao = CartaoLink.de(link.destino, arvore) { cena.meta(it) }
        var arquivo: File? = null
        val quebrado = Espiada(TipoEspiada.QUEBRADO, cartao.titulo, cartao.subtitulo)
        val e = when (val d = Destino.ler(link.destino)) {
            is Destino.Caderno -> if (!cartao.valido) quebrado else {
                val lugar = d.lugar != null
                val tem = miniaturasDestino.existe(d)
                if (tem) arquivo = miniaturasDestino.arquivo(miniaturasDestino.chave(d))
                Espiada(
                    tipo = if (lugar) TipoEspiada.LUGAR else TipoEspiada.CADERNO,
                    titulo = cartao.titulo,
                    subtitulo = if (lugar) "Lugar no caderno" else "Caderno · abre onde parou",
                    comImagem = tem,
                    proporcao = if (canvas.height > 0) canvas.width.toFloat() / canvas.height else 1.5f,
                    semImagem = if (tem) null
                    else "A miniatura aparece depois que você passar por ${if (lugar) "esse lugar" else "esse caderno"} neste tablet.",
                )
            }
            is Destino.Pasta -> if (!cartao.valido || arvore == null) quebrado else {
                val filhos = arvore.filhos(d.id)
                Espiada(
                    tipo = TipoEspiada.PASTA,
                    titulo = cartao.titulo,
                    subtitulo = when (filhos.size) { 0 -> "Pasta"; 1 -> "Pasta · 1 item"; else -> "Pasta · ${filhos.size} itens" },
                    itens = filhos.take(ITENS_ESPIADA).map { it.nome.ifBlank { "Sem título" } to (it.tipo == TipoNo.PASTA) },
                    mais = (filhos.size - ITENS_ESPIADA).coerceAtLeast(0),
                )
            }
            is Destino.Web -> {
                val p = cartao.previa
                if (p?.imagem != null) arquivo = Anexos(s.pasta).arquivo(p.imagem)
                val endereco = d.url.substringAfter("://")
                Espiada(
                    tipo = TipoEspiada.WEB,
                    titulo = cartao.titulo,
                    subtitulo = listOfNotNull(p?.site?.takeIf { it.isNotBlank() }, endereco).joinToString(" · "),
                    descricao = p?.descricao.orEmpty(),
                    comImagem = arquivo != null,
                    proporcao = 1.91f,
                )
            }
            null -> quebrado
        }
        // A caixa do cartão nas coordenadas da raiz (a espiada é filha dela).
        val pc = IntArray(2).also { canvas.getLocationInWindow(it) }
        val pr = IntArray(2).also { raiz.getLocationInWindow(it) }
        caixaEspiada.set(caixa)
        caixaEspiada.offset((pc[0] - pr[0]).toFloat(), (pc[1] - pr[1]).toFloat())
        estadoEspiada.atual = e
        estadoEspiada.imagem = null
        espiadaView.visibility = View.VISIBLE
        posicionarEspiada()
        val arq = arquivo ?: return
        fundo.execute {
            val bmp = runCatching { decodificarReduzida(arq, LADO_FOTO) }.getOrNull()
            principal.post { if (estadoEspiada.atual === e && bmp != null) estadoEspiada.imagem = bmp.asImageBitmap() }
        }
    }

    private fun fecharEspiada() {
        estadoEspiada.atual = null
        estadoEspiada.imagem = null
        if (::espiadaView.isInitialized) espiadaView.visibility = View.GONE
    }

    /** Ao lado do cartão (à direita ou à esquerda); sem espaço dos lados, embaixo ou em cima dele. */
    private fun posicionarEspiada() {
        val v = espiadaView
        if (v.visibility != View.VISIBLE || v.width == 0 || v.height == 0) return
        val m = 12f * resources.displayMetrics.density
        val r = caixaEspiada
        val minX = raiz.paddingLeft + m
        val maxX = maxOf(minX, raiz.width - raiz.paddingRight - m - v.width)
        val minY = raiz.paddingTop + m
        val maxY = maxOf(minY, raiz.height - raiz.paddingBottom - m - v.height)
        var x = r.right + m
        if (x > maxX) x = r.left - m - v.width
        val y: Float
        if (x < minX) {
            x = (r.centerX() - v.width / 2f).coerceIn(minX, maxX)
            y = if (r.bottom + m <= maxY) r.bottom + m else r.top - m - v.height
        } else {
            y = r.centerY() - v.height / 2f
        }
        v.translationX = x - raiz.paddingLeft
        v.translationY = y.coerceIn(minY, maxY) - raiz.paddingTop
    }

    /** [arq] decodificado com no máximo [lado] px no lado maior (de 2 em 2, sem passar muito). */
    private fun decodificarReduzida(arq: File, lado: Int): android.graphics.Bitmap? {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(arq.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var amostra = 1
        while (maxOf(o.outWidth, o.outHeight) / (amostra * 2) >= lado) amostra *= 2
        return android.graphics.BitmapFactory.decodeFile(arq.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = amostra })
    }

    /** Inserir → Link…: escolhe o destino na árvore (ou um endereço da web). */
    private fun escolherDestinoLink() {
        val a = sessaoArvore?.arvore ?: return avisar("A lista de cadernos ainda está carregando")
        estado.passoLink = PassoLink.Escolher(
            a.tudoEmOrdem().map { (no, nivel) ->
                ItemDestinoLink(no.id, no.nome, nivel, pasta = no.tipo == TipoNo.PASTA, atual = no.id == idCaderno)
            },
        )
    }

    private val acoesLink = object : AcoesDialogoLink {
        override fun escolherWeb() {
            estado.passoLink = PassoLink.Endereco(enderecoCopiado() ?: "")
        }

        override fun escolherItem(item: ItemDestinoLink) {
            if (item.pasta) {
                estado.passoLink = null
                canvas.inserirLink(Destino.Pasta(item.id))
            } else {
                estado.passoLink = PassoLink.CadernoOuLugar(item.id, item.nome, item.atual)
            }
        }

        override fun linkCaderno(id: String) {
            estado.passoLink = null
            canvas.inserirLink(Destino.Caderno(id))
        }

        override fun escolherLugar(id: String) {
            estado.passoLink = null
            comecarEscolha(id)
        }

        override fun linkWeb(url: String) {
            val s = canvas.sessaoAtual ?: return
            val host = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")
            linkEsperandoPrevia = url
            estado.passoLink = PassoLink.Buscando(url, host)
            buscarPrevia(s, url) { previa ->
                if (linkEsperandoPrevia != url) return@buscarPrevia // inseriu sem esperar ou cancelou
                linkEsperandoPrevia = null
                estado.passoLink = null
                if (canvas.sessaoAtual === s) canvas.inserirLink(Destino.Web(url), grande = previa?.imagem != null && estado.exibicaoLinks != ExibicaoLink.DADOS)
            }
        }

        override fun inserirSemPrevia(url: String) {
            // A busca continua: quando a prévia chegar, o cartão compacto já a mostra.
            linkEsperandoPrevia = null
            estado.passoLink = null
            canvas.inserirLink(Destino.Web(url))
        }

        override fun cancelar() {
            linkEsperandoPrevia = null
            estado.passoLink = null
        }
    }

    /**
     * Busca em segundo plano a prévia de [url] para o caderno de [s], grava nele (se ainda estiver
     * aberto) e chama [depois] na thread principal com ela (null se não deu).
     */
    private fun buscarPrevia(s: SessaoCaderno, url: String, fila: ExecutorService = rede, depois: (PreviaWeb?) -> Unit = {}) {
        val pedido = "${s.pasta.name} $url"
        previasPedidas += pedido
        val anexos = Anexos(s.pasta)
        fila.execute {
            val previa = runCatching { buscador.buscar(url, anexos) }.getOrNull()
            principal.post {
                if (canvas.sessaoAtual !== s) {
                    previasPedidas -= pedido // trocou de caderno: tenta de novo quando ele abrir
                } else if (previa != null) {
                    for ((k, v) in PreviaWeb.valores(url, previa)) s.editor.definirMeta(k, v)
                }
                depois(previa)
            }
        }
    }

    /**
     * Links da web do caderno que ainda não têm prévia (feitos antes dela, ou sem internet na
     * hora): busca em segundo plano, uma vez por abertura do app.
     */
    private fun completarPrevias(s: SessaoCaderno) {
        val cena = s.editor.cena
        val urls = cena.links.asSequence()
            .filter { it.visivel }
            .mapNotNull { (Destino.ler(it.destino) as? Destino.Web)?.url }
            .distinct()
            .filter { PreviaWeb.ler(it) { k -> cena.meta(k) } == null && "${s.pasta.name} $it" !in previasPedidas }
            .toList()
        for (u in urls) buscarPrevia(s, u, redeFundo)
    }

    /**
     * Tira a foto da tela do caderno aberto (só o caderno, sem barra nem painéis) e a grava como
     * a de [destino]; os cartões que levam a ele passam a mostrá-la.
     */
    private fun fotografar(destino: Destino.Caderno) {
        if (canvas.sessaoAtual == null) return
        val bmp = Fotografo.fotografar(canvas.camada, LADO_FOTO) ?: return
        val m = miniaturasDestino
        fundo.execute {
            val jpeg = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
            bmp.recycle()
            if (runCatching { m.gravar(destino, jpeg) }.isSuccess) {
                principal.post { canvas.camada.miniaturaMudou(m.chave(destino)) }
            }
        }
    }

    /** Saindo do caderno (ou do app): a foto dele (é onde um link para ele abre) e a do lugar visitado. */
    private fun fotografarSaida() {
        if (idCaderno.isEmpty() || canvas.sessaoAtual == null) return
        fotografar(Destino.Caderno(idCaderno))
        fotografarLugarVisitado()
    }

    /** Refaz a foto do lugar aberto pelo último link, se a tela ainda estiver nele. */
    private fun fotografarLugarVisitado() {
        val d = lugarVisitado ?: return
        val l = d.lugar ?: return
        if (d.id != idCaderno || canvas.sessaoAtual == null) return
        val a = canvas.lugarAtual()
        if (abs(a.escala / l.escala - 1f) > 0.08f) return
        val larguraMundo = canvas.width / (resources.displayMetrics.density * a.escala)
        if (hypot(a.x - l.x, a.y - l.y) > larguraMundo * 0.08f) return
        fotografar(d)
    }

    /** O endereço da web na área de transferência, se houver um (o campo já vem com ele). */
    private fun enderecoCopiado(): String? {
        val cm = getSystemService(ClipboardManager::class.java) ?: return null
        // Olhar só a descrição não mostra o aviso de "colou da área de transferência".
        if (cm.primaryClipDescription?.hasMimeType("text/*") != true) return null
        val texto = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        return texto?.takeIf { it.contains('.') && Destino.normalizarUrl(it) != null }
    }

    /** Começa a escolher um lugar em [destino]: abre o caderno e mostra a faixa "Ligar aqui". */
    private fun comecarEscolha(destino: String) {
        escolha = EscolhaLugar(idCaderno, canvas.estadoViewport())
        faixaLugar.visibility = View.VISIBLE
        escolhendoLugar = true
        atualizarVoltar()
        if (destino != idCaderno) abrirCaderno(destino)
    }

    /** Termina a escolha do lugar: volta ao caderno de origem e, com [ligar], põe lá o link para onde a tela está. */
    private fun terminarEscolha(ligar: Boolean) {
        val e = escolha ?: return
        val destino = Destino.Caderno(idCaderno, canvas.lugarAtual())
        // O cartão já nasce com a foto do lugar (a tela está nele agora).
        if (ligar) fotografar(destino)
        escolha = null
        escolhendoLugar = false
        atualizarVoltar()
        val inserir = { if (ligar) canvas.inserirLink(destino) }
        if (e.origem == idCaderno) {
            canvas.restaurarViewport(e.vista)
            inserir()
        } else {
            abrirCaderno(e.origem, vista = e.vista, depois = inserir)
        }
    }

    /**
     * Raiz da janela: além de conter tudo, abre a gaveta quando um dedo desliza para a direita
     * a partir da borda esquerda, e o painel de camadas recolhido quando desliza para a esquerda
     * a partir da borda direita do canvas (e não é palma, com a caneta por perto).
     */
    private inner class Raiz : FrameLayout(this@MainActivity) {
        private val dens = resources.displayMetrics.density
        private var naBorda = false
        private var naBordaDireita = false
        private var tomou = false
        private var x0 = 0f
        private var y0 = 0f

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (gaveta.visibility == View.VISIBLE || anel.aberto) return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    tomou = false
                    x0 = e.x
                    y0 = e.y
                    val dedo = e.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER
                    naBorda = dedo && e.x - paddingLeft <= BORDA_DP * dens && canvas.dedoNavegaria(e.eventTime)
                    naBordaDireita = !naBorda && dedo && estadoCamadas.recolhido &&
                        painelCamadas.visibility == View.VISIBLE && naBordaDoCanvas(e.x, e.y) &&
                        canvas.dedoNavegaria(e.eventTime)
                }
                MotionEvent.ACTION_MOVE -> if (naBorda) {
                    val dx = e.x - x0
                    val dy = abs(e.y - y0)
                    if (dx > PUXAO_DP * dens && dx > 2 * dy) {
                        naBorda = false
                        tomou = true
                        abrirGaveta()
                        return true
                    }
                    if (dy > PUXAO_DP * dens || dx < -PUXAO_DP * dens) naBorda = false
                } else if (naBordaDireita) {
                    val dx = e.x - x0
                    val dy = abs(e.y - y0)
                    if (-dx > PUXAO_DP * dens && -dx > 2 * dy) {
                        naBordaDireita = false
                        tomou = true
                        acoesCamadas.definirRecolhido(false)
                        return true
                    }
                    if (dy > PUXAO_DP * dens || dx > PUXAO_DP * dens) naBordaDireita = false
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    naBorda = false
                    naBordaDireita = false
                }
            }
            return false
        }

        /** (x, y) da raiz está na faixa da borda direita do canvas (à esquerda da barra, se ela estiver lá)? */
        private fun naBordaDoCanvas(x: Float, y: Float): Boolean {
            val r = IntArray(2).also { getLocationInWindow(it) }
            val a = IntArray(2).also { areaCanvas.getLocationInWindow(it) }
            val direita = a[0] - r[0] + areaCanvas.width
            val topo = a[1] - r[1]
            return x <= direita && x >= direita - BORDA_DP * dens && y >= topo && y <= topo + areaCanvas.height
        }

        /** Depois de tomar o gesto, engole o resto dele. */
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean = tomou
    }

    private fun aplicarCor(cor: Int) {
        if (canvas.editandoTexto) {
            // Com uma caixa de texto aberta, a cor vale para a seleção dela (ou o que vier).
            estado.escolherCor(cor)
            canvas.pintarTexto(estado.cor)
            return
        }
        if (anelParaSelecao && canvas.temSelecao) {
            canvas.recolorirSelecao(cor)
            return
        }
        estado.escolherCor(cor)
        if (estado.ferramenta == Ferramenta.BORRACHA) estado.ferramenta = Ferramenta.CANETA
    }

    private fun abrirAnel(xJanela: Float, yJanela: Float, botao: Int, paraSelecao: Boolean, pelaCaneta: Boolean) {
        anelParaSelecao = paraSelecao
        val pos = IntArray(2)
        anel.getLocationInWindow(pos)
        anel.cores = estado.coresAnel
        anel.corAtual = estado.cor
        anel.visibility = View.VISIBLE
        val x = xJanela - pos[0]
        val y = yJanela - pos[1]
        if (pelaCaneta) anel.abrirPelaCaneta(x, y, botao) else anel.abrirPeloToque(x, y)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val gavetaFechada = !::gaveta.isInitialized || gaveta.visibility != View.VISIBLE
        if (gavetaFechada && ::canvas.isInitialized && canvas.teclaCaneta(event)) return true
        return super.dispatchKeyEvent(event)
    }

    // ------------------------------------------------------------------ posição da barra

    private fun aplicarLayout(l: LayoutBarra) {
        if (layoutAplicado == l) return
        layoutAplicado = l
        barra.animate().cancel()
        barra.alpha = 1f
        (areaCanvas.parent as? ViewGroup)?.removeView(areaCanvas)
        (barra.parent as? ViewGroup)?.removeView(barra)
        conteudo.removeAllViews()
        barra.translationX = 0f
        barra.translationY = 0f
        when (l) {
            LayoutBarra.TOPO -> conteudo.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(barra, LinearLayout.LayoutParams(MATCH, WRAP))
                addView(areaCanvas, LinearLayout.LayoutParams(MATCH, 0, 1f))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
            LayoutBarra.LATERAL_ESQUERDA, LayoutBarra.LATERAL_DIREITA -> conteudo.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (l == LayoutBarra.LATERAL_DIREITA) addView(areaCanvas, LinearLayout.LayoutParams(0, MATCH, 1f))
                addView(barra, LinearLayout.LayoutParams(WRAP, MATCH))
                if (l == LayoutBarra.LATERAL_ESQUERDA) addView(areaCanvas, LinearLayout.LayoutParams(0, MATCH, 1f))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
            LayoutBarra.FLUTUANTE -> {
                conteudo.addView(areaCanvas, FrameLayout.LayoutParams(MATCH, MATCH))
                conteudo.addView(barra, FrameLayout.LayoutParams(WRAP, WRAP))
                barra.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> posicionarFlutuante() }
                conteudo.post { posicionarFlutuante() }
            }
        }
    }

    private fun posicionarFlutuante() {
        if (estado.layoutBarra != LayoutBarra.FLUTUANTE || barra.parent !== conteudo) return
        val (fx, fy) = estado.posicaoFlutuante
        barra.translationX = fx * (conteudo.width - barra.width).coerceAtLeast(0)
        barra.translationY = fy * (conteudo.height - barra.height).coerceAtLeast(0)
    }

    private fun arrastarBarra(dx: Float, dy: Float) {
        if (estado.layoutBarra != LayoutBarra.FLUTUANTE) return
        val livreX = (conteudo.width - barra.width).coerceAtLeast(1)
        val livreY = (conteudo.height - barra.height).coerceAtLeast(1)
        val x = (barra.translationX + dx).coerceIn(0f, livreX.toFloat())
        val y = (barra.translationY + dy).coerceIn(0f, livreY.toFloat())
        estado.moverFlutuante(x / livreX, y / livreY)
    }

    private fun animarModoFoco(foco: Boolean) {
        val dens = resources.displayMetrics.density
        val desl = 28f * dens
        val layout = estado.layoutBarra
        val baseX: Float
        val baseY: Float
        if (layout == LayoutBarra.FLUTUANTE) {
            val (fx, fy) = estado.posicaoFlutuante
            baseX = fx * (conteudo.width - barra.width).coerceAtLeast(0)
            baseY = fy * (conteudo.height - barra.height).coerceAtLeast(0)
        } else {
            baseX = 0f
            baseY = 0f
        }
        val offX = when (layout) {
            LayoutBarra.LATERAL_ESQUERDA -> -desl
            LayoutBarra.LATERAL_DIREITA -> desl
            else -> 0f
        }
        val offY = when (layout) {
            LayoutBarra.TOPO, LayoutBarra.FLUTUANTE -> -desl
            else -> 0f
        }

        barra.animate().cancel()
        painelCamadas.visibility = if (foco) View.GONE else View.VISIBLE
        if (foco) {
            botaoSairFoco.visibility = View.VISIBLE
            barra.animate()
                .alpha(0f)
                .translationX(baseX + offX)
                .translationY(baseY + offY)
                .setDuration(220L)
                .withEndAction {
                    if (estado.modoFoco) barra.visibility = View.GONE
                }
                .start()
        } else {
            if (barra.visibility != View.VISIBLE) {
                barra.alpha = 0f
                barra.translationX = baseX + offX
                barra.translationY = baseY + offY
                barra.visibility = View.VISIBLE
            }
            barra.animate()
                .alpha(1f)
                .translationX(baseX)
                .translationY(baseY)
                .setDuration(220L)
                .start()
        }
    }

    // ------------------------------------------------------------------ camadas

    private val acoesCamadas = object : AcoesCamadas {
        override fun escolher(id: String) = canvas.escolherCamada(id)
        override fun criar() = canvas.criarCamada()
        override fun definirOculta(id: String, oculta: Boolean) = canvas.definirOculta(id, oculta)
        override fun definirTravada(id: String, travada: Boolean) = canvas.definirTravada(id, travada)
        override fun definirOpacidade(id: String, opacidade: Float) = canvas.definirOpacidade(id, opacidade)
        override fun pedirApagar(id: String) {
            val n = canvas.quantosNaCamada(id)
            val c = estadoCamadas.lista.firstOrNull { it.id == id } ?: return
            if (n == 0) canvas.apagarCamada(id) else estadoCamadas.confirmarApagar = c to n
        }
        override fun apagar(id: String) { canvas.apagarCamada(id) }
        override fun reordenar(id: String, posicao: Int) = canvas.reordenarCamada(id, posicao)
        override fun definirRecolhido(recolhido: Boolean) {
            if (estadoCamadas.recolhido == recolhido) return
            estadoCamadas.recolhido = recolhido
            prefs().edit().putBoolean("camadas_recolhido", recolhido).apply()
            reservarBordaDireita()
        }
        override fun moverSelecao(id: String) = canvas.moverSelecaoParaCamada(id)
    }

    /**
     * Com o painel de camadas recolhido, tira do gesto de voltar do sistema o alto da borda direita
     * do canvas (onde fica a alcinha), para o puxão da borda abrir o painel. O Android aceita até
     * 200 dp por borda.
     */
    private fun reservarBordaDireita() {
        if (!::areaCanvas.isInitialized) return
        val d = resources.displayMetrics.density
        val w = areaCanvas.width
        areaCanvas.systemGestureExclusionRects =
            if (estadoCamadas.recolhido && w > 0) {
                listOf(android.graphics.Rect(w - (BORDA_DP * d).toInt(), 0, w, minOf(areaCanvas.height, (200 * d).toInt())))
            } else emptyList()
    }

    /** Relê as camadas do canvas para o painel e guarda a ativa do caderno. */
    private fun atualizarCamadas() {
        val lista = canvas.camadas
        if (cadernoDasMiniaturas != idCaderno) miniaturas.clear()
        miniaturas.keys.retainAll(lista.map { it.id }.toSet())
        estadoCamadas.lista = lista.map { InfoCamada(it.id, it.nome, it.oculta, it.travada, it.opacidade, miniaturas[it.id]) }
        estadoCamadas.ativa = canvas.camadaAtiva
        if (idCaderno.isNotEmpty() && lista.isNotEmpty()) prefs().edit().putString("camada_$idCaderno", canvas.camadaAtiva).apply()
    }

    private fun atualizarMiniaturasSePreciso() {
        if (estado.modoFoco || canvas.width == 0) return
        // Recolhido, o painel não mostra miniaturas: refaz tudo quando abrir.
        if (estadoCamadas.recolhido) { miniaturasSujas = true; return }
        if (miniaturasPendentes > 0) return
        val vp = canvas.estadoViewport()
        // Só refaz com a vista parada (igual à da última olhada), para não pesar durante o pan.
        val parada = vp.contentEquals(ultimaVista)
        ultimaVista = vp
        if (!parada) return
        val todas = miniaturasSujas || !vp.contentEquals(viewportDasMiniaturas) || cadernoDasMiniaturas != idCaderno
        val alvo = canvas.camadas.filter { todas || it.id in camadasSujas || it.id !in miniaturas }
        miniaturasSujas = false
        camadasSujas.clear()
        viewportDasMiniaturas = vp
        cadernoDasMiniaturas = idCaderno
        if (alvo.isEmpty()) return
        val dens = resources.displayMetrics.density
        val l = (58 * dens).toInt()
        val a = (42 * dens).toInt()
        val caderno = idCaderno
        miniaturasPendentes = alvo.size
        for (c in alvo) {
            canvas.pedirMiniaturaCamada(c.id, l, a) { bmp ->
                miniaturasPendentes--
                if (caderno != idCaderno) return@pedirMiniaturaCamada
                if (bmp != null) miniaturas[c.id] = bmp.asImageBitmap()
                if (miniaturasPendentes == 0) {
                    estadoCamadas.lista = estadoCamadas.lista.map { it.copy(miniatura = miniaturas[it.id]) }
                }
            }
        }
    }

    private fun sincronizarTema() {
        if (!::raiz.isInitialized) return
        val sistemaEscuro = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val escuro = resolverEscuro(estado.modoTema, sistemaEscuro)
        val tokens = tokensParaView(estado.estiloVisual, escuro, this)
        raiz.setBackgroundColor(tokens.fundoJanela.toArgb())
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !escuro
            isAppearanceLightNavigationBars = !escuro
        }
        canvas.atualizarVisual(tokens)
        anel.atualizarTema(tokens)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        sincronizarTema()
    }

    // ------------------------------------------------------------------ ciclo de vida

    override fun onResume() {
        super.onResume()
        modoJogo.ativar()
        if (::vivo.isInitialized) vivo.retomar()
        if (estadoGaveta.carregada) sinc?.sincronizarAgora()
    }

    override fun onPause() {
        super.onPause()
        canvas.encerrarEdicaoTexto()
        modoJogo.restaurar()
        if (::vivo.isInitialized) vivo.pausar()
        salvarViewport()
        fotografarSaida()
        sinc?.sincronizarAgora()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::vivo.isInitialized) vivo.fechar()
        canvas.camada.fechar()
        sessao?.fechar()
        sessaoArvore?.fechar()
        sinc?.fechar()
        fundo.shutdown()
        rede.shutdownNow()
        redeFundo.shutdownNow()
    }

    private companion object {
        /** Lado maior da foto de um destino, em px. */
        const val LADO_FOTO = 960

        /** Quantos itens de uma pasta a espiada lista. */
        const val ITENS_ESPIADA = 8

        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        /** Largura da borda esquerda de onde o dedo puxa a gaveta, e quanto precisa andar. */
        const val BORDA_DP = 24f
        const val PUXAO_DP = 32f

        /** Deslocamento entre várias imagens inseridas juntas, no mundo. */
        const val ESCADA = 24f
    }
}

package br.caderno

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import android.provider.Settings
import br.caderno.dados.ModoJogo
import br.caderno.dados.SessaoCaderno
import br.caderno.tela.CanvasCaderno
import br.caderno.ui.AcoesCanvas
import br.caderno.ui.AnelDeCoresView
import br.caderno.ui.BarraFerramentas
import br.caderno.ui.EstadoApp
import br.caderno.ui.Ferramenta
import br.caderno.ui.Fundo
import br.caderno.ui.LayoutBarra
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.random.Random

/**
 * Fase 1: um caderno só (a árvore de arquivos vem na fase 2).
 * O canvas é uma View comum direto na janela (sem passar pelo Compose) para os eventos da
 * caneta chegarem sem cópia nem atraso; a barra é Compose, em uma de 3 posições (ajustes).
 */
class MainActivity : ComponentActivity() {
    private lateinit var estado: EstadoApp
    private lateinit var canvas: CanvasCaderno
    private lateinit var barra: ComposeView
    private lateinit var anel: AnelDeCoresView
    private lateinit var conteudo: FrameLayout
    private var sessao: SessaoCaderno? = null
    private var idCaderno = ""
    private var anelParaSelecao = false
    private var layoutAplicado: LayoutBarra? = null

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
        override fun desfazer() = canvas.desfazer()
        override fun refazer() = canvas.refazer()
        override fun centralizar() = canvas.centralizar()
        override fun definirFundo(fundo: Fundo) = canvas.definirFundo(fundo)
        override fun abrirAnelDeCores(x: Float, y: Float) = abrirAnel(x, y, 0, paraSelecao = false, pelaCaneta = false)
        override fun gerarTracosDeTeste(quantidade: Int) = canvas.gerarTracosDeTeste(quantidade)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("caderno", Context.MODE_PRIVATE)
        estado = EstadoApp(prefs)

        canvas = CanvasCaderno(this, estado)
        canvas.abrirAnel = { x, y, botao, paraSelecao, pelaCaneta -> abrirAnel(x, y, botao, paraSelecao, pelaCaneta) }
        canvas.soltarBotaoCores = { if (anel.aberto) anel.aoBotaoDaCanetaSolto() }
        canvas.aoMudarHistorico = {
            estado.podeDesfazer = canvas.podeDesfazer
            estado.podeRefazer = canvas.podeRefazer
        }

        barra = ComposeView(this).apply {
            setContent {
                MaterialTheme {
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

        conteudo = FrameLayout(this)
        val raiz = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(conteudo, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(anel, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        ViewCompat.setOnApplyWindowInsetsListener(raiz) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(raiz)
        aplicarLayout(estado.layoutBarra)

        lifecycleScope.launch { snapshotFlow { estado.layoutBarra }.collect { aplicarLayout(it) } }
        lifecycleScope.launch { snapshotFlow { estado.ferramenta }.collect { canvas.ferramentaMudou() } }
        lifecycleScope.launch { snapshotFlow { estado.posicaoFlutuante }.collect { posicionarFlutuante() } }
        lifecycleScope.launch {
            while (true) {
                if (estado.diagnostico) estado.textoDiagnostico = canvas.textoDiagnostico()
                delay(200)
            }
        }

        abrirCaderno(prefs)
    }

    private fun abrirCaderno(prefs: android.content.SharedPreferences) {
        var disp = prefs.getLong("disp", 0L)
        if (disp == 0L) {
            disp = Random.nextLong().let { if (it == 0L) 1L else it }
            prefs.edit().putLong("disp", disp).apply()
        }
        idCaderno = prefs.getString("caderno_atual", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("caderno_atual", it).apply()
        }
        val pasta = File(File(filesDir, "cadernos"), idCaderno)
        val principal = Handler(Looper.getMainLooper())
        val s = SessaoCaderno(pasta, idCaderno, disp) { principal.post(it) }
        sessao = s
        s.abrir(
            aoMudar = { canvas.aoMudarCena(it) },
            preparar = { canvas.camada.tinta.preparar(it) },
            pronto = { sess, erro ->
                if (erro != null) {
                    Toast.makeText(this, "Não consegui abrir o caderno: ${erro.message}", Toast.LENGTH_LONG).show()
                    return@abrir
                }
                canvas.conectar(sess)
                prefs.getString("vp_$idCaderno", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.let {
                    canvas.restaurarViewport(it.toFloatArray())
                }
            },
        )
    }

    private fun aplicarCor(cor: Int) {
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
        if (::canvas.isInitialized && canvas.teclaCaneta(event)) return true
        return super.dispatchKeyEvent(event)
    }

    // ------------------------------------------------------------------ posição da barra

    private fun aplicarLayout(l: LayoutBarra) {
        if (layoutAplicado == l) return
        layoutAplicado = l
        (canvas.parent as? ViewGroup)?.removeView(canvas)
        (barra.parent as? ViewGroup)?.removeView(barra)
        conteudo.removeAllViews()
        barra.translationX = 0f
        barra.translationY = 0f
        when (l) {
            LayoutBarra.TOPO -> conteudo.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(barra, LinearLayout.LayoutParams(MATCH, WRAP))
                addView(canvas, LinearLayout.LayoutParams(MATCH, 0, 1f))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
            LayoutBarra.LATERAL_ESQUERDA, LayoutBarra.LATERAL_DIREITA -> conteudo.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (l == LayoutBarra.LATERAL_DIREITA) addView(canvas, LinearLayout.LayoutParams(0, MATCH, 1f))
                addView(barra, LinearLayout.LayoutParams(WRAP, MATCH))
                if (l == LayoutBarra.LATERAL_ESQUERDA) addView(canvas, LinearLayout.LayoutParams(0, MATCH, 1f))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
            LayoutBarra.FLUTUANTE -> {
                conteudo.addView(canvas, FrameLayout.LayoutParams(MATCH, MATCH))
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

    // ------------------------------------------------------------------ ciclo de vida

    override fun onResume() {
        super.onResume()
        modoJogo.ativar()
    }

    override fun onPause() {
        super.onPause()
        modoJogo.restaurar()
        val v = canvas.estadoViewport()
        getSharedPreferences("caderno", Context.MODE_PRIVATE).edit()
            .putString("vp_$idCaderno", v.joinToString(",")).apply()
    }

    override fun onDestroy() {
        super.onDestroy()
        sessao?.fechar()
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}

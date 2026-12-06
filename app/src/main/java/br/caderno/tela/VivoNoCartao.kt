package br.caderno.tela

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import br.caderno.modelo.EmbedVivo
import br.caderno.modelo.IdElemento

/**
 * O "embed vivo" de um cartão de link da web: um WebView com o player do site (ou a página) posto
 * por cima do cartão, que anda e cresce com o caderno, e dois botões (abrir fora, fechar) no canto.
 * Um de cada vez; fecha ao sair da tela, ao trocar de caderno ou quando o link some.
 *
 * [area] é a View por cima do canvas (mesmas coordenadas); [telaCheia], onde o vídeo vai quando o
 * player pede tela cheia. [caixa] dá a caixa do link na tela (null: o link não existe mais) e
 * [escala], quantos pixels da tela vale uma unidade do mundo agora.
 */
class VivoNoCartao(
    private val contexto: Context,
    private val area: FrameLayout,
    private val telaCheia: FrameLayout,
    private val caixa: (IdElemento) -> RectF?,
    private val escala: () -> Float,
    private val abrirFora: (String) -> Unit,
) {
    var ativo: IdElemento? = null
        private set

    /** Abriu ou fechou. */
    var aoMudar: () -> Unit = {}
    private var url: String? = null
    private var web: WebView? = null
    private var botoes: LinearLayout? = null
    private var cheia: View? = null
    private var aoSairDaTelaCheia: WebChromeClient.CustomViewCallback? = null
    private var escalaAbertura = 1f
    private var larguraMundo = 0f
    private var alturaMundo = 0f
    private val dens = contexto.resources.displayMetrics.density

    /** Põe o player do link [id] (endereço [endereco]) por cima do cartão dele. */
    @SuppressLint("SetJavaScriptEnabled")
    fun abrir(id: IdElemento, endereco: String) {
        fechar()
        val r = caixa(id) ?: return
        val s = escala()
        ativo = id
        url = endereco
        escalaAbertura = s
        larguraMundo = r.width() / s
        alturaMundo = r.height() / s
        val embed = EmbedVivo.de(endereco)
        val w = WebView(contexto).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            if (!embed.player) {
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                    val u = req.url
                    val web = u.scheme == "http" || u.scheme == "https"
                    // No player, um clique que leva para o site (o título, "ver no YouTube") vai para fora;
                    // numa página, navegar continua aqui, menos o que não é web (intent:, mailto:...).
                    if (!req.isForMainFrame || (web && !embed.player)) return false
                    abrirFora(u.toString())
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    sairDaTelaCheia()
                    cheia = view
                    aoSairDaTelaCheia = callback
                    view.setBackgroundColor(Color.BLACK)
                    telaCheia.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                }

                override fun onHideCustomView() = sairDaTelaCheia()
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val raio = minOf(alturaMundo, larguraMundo * 0.22f) * 0.18f * escalaAbertura
                    outline.setRoundRect(0, 0, view.width, view.height, raio)
                }
            }
            clipToOutline = true
            pivotX = 0f
            pivotY = 0f
        }
        web = w
        // Debaixo dos painéis que ficam por cima do canvas (o das camadas).
        area.addView(w, 1.coerceAtMost(area.childCount), FrameLayout.LayoutParams(r.width().toInt().coerceAtLeast(1), r.height().toInt().coerceAtLeast(1)))
        val b = LinearLayout(contexto).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(botao("↗", "Abrir no navegador") { url?.let(abrirFora); fechar() })
            addView(botao("✕", "Fechar") { fechar() })
        }
        botoes = b
        area.addView(b, area.indexOfChild(w) + 1, FrameLayout.LayoutParams(WRAP, WRAP))
        if (embed.player) w.loadDataWithBaseURL(EmbedVivo.ORIGEM, EmbedVivo.html(embed.endereco), "text/html", "UTF-8", null)
        else w.loadUrl(embed.endereco)
        atualizar()
        aoMudar()
    }

    /** Acompanha o caderno (chamar a cada quadro): o player segue a caixa do cartão. */
    fun atualizar() {
        val id = ativo ?: return
        val w = web ?: return
        val r = caixa(id)
        if (r == null || r.right < 0 || r.bottom < 0 || r.left > area.width || r.top > area.height) {
            fechar()
            return
        }
        val s = escala() / escalaAbertura
        w.translationX = r.left
        w.translationY = r.top
        w.scaleX = s
        w.scaleY = s
        botoes?.let { b ->
            val m = 6 * dens
            val bw = b.width.toFloat()
            val bh = b.height.toFloat()
            b.translationX = (r.right - bw).coerceIn(0f, maxOf(0f, area.width - bw))
            b.translationY = if (r.top - bh - m >= 0) r.top - bh - m else (r.top + m).coerceAtLeast(m)
        }
    }

    fun fechar() {
        sairDaTelaCheia()
        web?.let {
            area.removeView(it)
            it.stopLoading()
            it.loadUrl("about:blank")
            it.destroy()
        }
        botoes?.let { area.removeView(it) }
        val estava = ativo != null
        web = null
        botoes = null
        ativo = null
        url = null
        if (estava) aoMudar()
    }

    /** Volta da tela cheia; false se não estava nela. */
    fun voltar(): Boolean {
        if (cheia == null) return false
        sairDaTelaCheia()
        return true
    }

    fun pausar() = web?.onPause()
    fun retomar() = web?.onResume()

    private fun sairDaTelaCheia() {
        cheia?.let { (it.parent as? ViewGroup)?.removeView(it) }
        cheia = null
        val c = aoSairDaTelaCheia ?: return
        aoSairDaTelaCheia = null
        c.onCustomViewHidden()
    }

    private fun botao(texto: String, descricao: String, aoTocar: () -> Unit) = TextView(contexto).apply {
        text = texto
        contentDescription = descricao
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xCC202124.toInt())
        }
        val lado = (36 * dens).toInt()
        layoutParams = LinearLayout.LayoutParams(lado, lado).apply { marginStart = (6 * dens).toInt() }
        elevation = 4 * dens
        setOnClickListener { aoTocar() }
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}

package br.caderno.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.MotionEvent
import android.view.View
import br.caderno.FiltroDeToque
import br.caderno.Papel
import br.caderno.Ponto
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min

/**
 * Anel das 8 cores rápidas e roda de cores. Fica por cima de tudo, em tela inteira, e só
 * aparece (VISIBLE) enquanto aberto; aberto, consome todo toque e hover.
 *
 * Pela caneta ([abrirPelaCaneta]): com o botão apertado, a ponta pairando escolhe a cor
 * destacada ao soltar o botão; descer a ponta para baixo do anel abre a roda. Pelo toque
 * ([abrirPeloToque]): tocar numa cor escolhe e fecha; o botãozinho embaixo abre a roda.
 * Com a roda aberta: encostar nela escolhe a cor ao vivo; arrastar da roda (ou da amostra)
 * até um espaço do anel substitui aquela cor rápida. Tocar fora fecha tudo.
 *
 * A geometria fica em [GeometriaAnel]; aqui só há eventos e desenho.
 */
class AnelDeCoresView(context: Context) : View(context) {
    /** Cor escolhida (ARGB opaca). Ao escolher num espaço do anel, vem antes de [aoFechar]. */
    var aoEscolherCor: (Int) -> Unit = {}

    /** O espaço [indice] do anel passou a ter [cor]; logo depois vem [aoEscolherCor] com a mesma cor. */
    var aoSubstituirCor: (indice: Int, cor: Int) -> Unit = { _, _ -> }

    /** Chamado uma vez cada vez que o anel fecha, escolhendo cor ou não. */
    var aoFechar: () -> Unit = {}

    var cores: List<Int> = EstadoApp.CORES_PADRAO
        set(valor) {
            field = valor
            invalidate()
        }

    var corAtual: Int = OPACO
        set(valor) {
            field = valor or OPACO
            invalidate()
        }

    val aberto: Boolean get() = modo != Modo.FECHADO

    private enum class Modo { FECHADO, CANETA, TOQUE, RODA }

    /** O que o toque em andamento está fazendo, decidido onde ele começou. */
    private enum class Gesto { NENHUM, ANEL, BOTAO_RODA, RODA, FAIXA, AMOSTRA, IGNORADO }

    private val densidade = resources.displayMetrics.density
    private val geo = GeometriaAnel.emDp(densidade)
    private val folgaRoda = geo.tolerancia / 2

    private var modo = Modo.FECHADO
    private var botao = 0
    private var centro = Ponto(0f, 0f)

    /** Ponto pedido na abertura, para reencaixar se o tamanho da View mudar. */
    private var pedidoX = 0f
    private var pedidoY = 0f

    /** Espaço do anel destacado: sob a ponta pairando, sob o dedo ou alvo do arrasto. */
    private var destaque: Int? = null

    // Cor em edição na roda, em HSV.
    private var matiz = 0f
    private var saturacao = 0f
    private var brilho = 0f
    private var matizCarregado = 0f
    private var saturacaoCarregada = 0f
    private val corEditada get() = GeometriaAnel.hsvParaArgb(matiz, saturacao, brilho)

    private var gesto = Gesto.NENHUM
    private var idPonteiro = -1
    private var gestoComDedo = false
    private var dentroDaRoda = false
    private var carregando = false
    private var arrastoX = 0f
    private var arrastoY = 0f
    private val rastro = RastroNaRoda(VELOCIDADE_FIRME_DP_POR_MS * densidade)
    private val filtro = FiltroDeToque()

    // --- Desenho ---
    private val pintaFundo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pintaTraco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pintaBitmap = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pintaMatizes = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = SweepGradient(0f, 0f, IntArray(7) { GeometriaAnel.hsvParaArgb(it * 60f, 1f, 1f) }, null)
    }
    private val pintaFaixa = Paint(Paint.ANTI_ALIAS_FLAG)
    private var chaveFaixa = 0
    private var bitmapRoda: Bitmap? = null

    init {
        visibility = GONE
    }

    // --- API ---

    /** Abre em volta da ponta (x, y); [botao] é o bit de buttonState que está apertado (0 se veio por tecla). */
    fun abrirPelaCaneta(x: Float, y: Float, botao: Int) = abrir(x, y, Modo.CANETA, botao)

    fun abrirPeloToque(x: Float, y: Float) = abrir(x, y, Modo.TOQUE, 0)

    /** A soltura do botão da caneta: escolhe a cor sob a ponta, ou fecha sem mudar nada. */
    fun aoBotaoDaCanetaSolto() {
        if (modo != Modo.CANETA) return
        val i = destaque
        if (i != null && i in cores.indices) escolherEFechar(cores[i]) else fechar()
    }

    fun fechar() {
        if (!aberto) return
        modo = Modo.FECHADO
        botao = 0
        cancelarGesto()
        destaque = null
        visibility = GONE
        aoFechar()
    }

    private fun abrir(x: Float, y: Float, novoModo: Modo, botaoApertado: Int) {
        cancelarGesto()
        modo = novoModo
        botao = botaoApertado
        pedidoX = x
        pedidoY = y
        centro = encaixar(x, y)
        destaque = null
        val hsv = GeometriaAnel.argbParaHsv(corAtual)
        matiz = hsv[0]
        saturacao = hsv[1]
        brilho = hsv[2]
        visibility = VISIBLE
        invalidate()
    }

    private fun abrirRoda() {
        if (modo == Modo.RODA) return
        modo = Modo.RODA
        // Se a roda não couber embaixo, sobe o conjunto todo o necessário.
        centro = encaixar(centro.x, centro.y)
        pedidoX = centro.x
        pedidoY = centro.y
        destaque = null
        invalidate()
    }

    private fun encaixar(x: Float, y: Float): Ponto {
        val (w, h) = tamanhoDisponivel()
        val m = MARGEM_DP * densidade
        val area = GeometriaAnel.Retangulo(m, m, w - m, h - m)
        return geo.ajustarCentro(x, y, area, comBotao = true, comRoda = modo == Modo.RODA)
    }

    /** Fechada (GONE) desde o início, a View ainda não foi medida na primeira abertura. */
    private fun tamanhoDisponivel(): Pair<Float, Float> {
        if (width > 0 && height > 0) return width.toFloat() to height.toFloat()
        val pai = parent as? View
        if (pai != null && pai.width > 0 && pai.height > 0) return pai.width.toFloat() to pai.height.toFloat()
        val dm = resources.displayMetrics
        return dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (aberto) centro = encaixar(pedidoX, pedidoY)
    }

    // --- Eventos ---

    override fun onHoverEvent(e: MotionEvent): Boolean {
        if (!aberto) return false
        val ferramenta = e.getToolType(0)
        if (ehCaneta(ferramenta)) filtro.canetaVista(e.eventTime)
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                if (gesto == Gesto.NENHUM) destaque = geo.espacoNoPonto(centro, e.x, e.y)
                if (!verificarSolturaDoBotao(e, ferramenta) && modo == Modo.CANETA &&
                    geo.naZonaDaRoda(centro, e.x, e.y)
                ) {
                    abrirRoda()
                }
                invalidate()
            }
            MotionEvent.ACTION_HOVER_EXIT -> if (modo != Modo.CANETA && gesto == Gesto.NENHUM) {
                destaque = null
                invalidate()
            }
        }
        return true
    }

    /** A soltura do botão também chega como ACTION_BUTTON_RELEASE, que não é toque nem hover. */
    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (!aberto) return false
        if (e.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE && modo == Modo.CANETA && botao != 0 &&
            (e.actionButton and botao) != 0
        ) {
            destaque = geo.espacoNoPonto(centro, e.x, e.y)
            aoBotaoDaCanetaSolto()
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val t = e.eventTime
        val acao = e.actionMasked
        val ferramenta = e.getToolType(e.actionIndex)
        if (ehCaneta(ferramenta)) {
            filtro.canetaVista(t)
            when (acao) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> filtro.canetaEncostada = true
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL ->
                    filtro.canetaEncostada = false
            }
        }
        // Fechada no meio do gesto (o toque que fechou): engole o resto para não desenhar.
        if (!aberto) return true

        when (acao) {
            MotionEvent.ACTION_DOWN -> {
                if (verificarSolturaDoBotao(e, ferramenta)) return true
                if (filtro.papel(ferramenta, t) == Papel.IGNORADO) {
                    gesto = Gesto.IGNORADO
                    return true
                }
                idPonteiro = e.getPointerId(0)
                gestoComDedo = ferramenta == FiltroDeToque.FERRAMENTA_DEDO
                iniciarGesto(e.x, e.y, t)
            }
            MotionEvent.ACTION_MOVE -> {
                if (verificarSolturaDoBotao(e, e.getToolType(0))) return true
                val i = e.findPointerIndex(idPonteiro)
                if (i < 0 || gesto == Gesto.NENHUM || gesto == Gesto.IGNORADO) return true
                for (h in 0 until e.historySize) {
                    moverGesto(e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalEventTime(h))
                }
                moverGesto(e.getX(i), e.getY(i), t)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                if (e.getPointerId(i) == idPonteiro) {
                    if (gesto != Gesto.IGNORADO) terminarGesto(e.getX(i), e.getY(i), t)
                    idPonteiro = -1
                    gesto = Gesto.NENHUM
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelarGesto()
                invalidate()
            }
        }
        return true
    }

    /** Com a caneta e o botão que abriu: se o bit sumiu do buttonState, é a soltura. */
    private fun verificarSolturaDoBotao(e: MotionEvent, ferramenta: Int): Boolean {
        if (modo != Modo.CANETA || botao == 0 || !ehCaneta(ferramenta)) return false
        if ((e.buttonState and botao) != 0) return false
        destaque = geo.espacoNoPonto(centro, e.x, e.y)
        aoBotaoDaCanetaSolto()
        return true
    }

    private fun iniciarGesto(x: Float, y: Float, t: Long) {
        arrastoX = x
        arrastoY = y
        val espaco = geo.espacoNoPonto(centro, x, y)
        val comRoda = modo == Modo.RODA
        gesto = when {
            espaco != null -> {
                destaque = espaco
                Gesto.ANEL
            }
            comRoda && geo.naAmostra(centro, x, y, folgaRoda) -> {
                destaque = null
                carregando = true
                Gesto.AMOSTRA
            }
            comRoda && geo.naRoda(centro, x, y, folgaRoda) -> {
                // Com o brilho quase zerado, toda a roda daria preto: sobe para o máximo.
                if (brilho < BRILHO_MINIMO_NA_RODA) brilho = 1f
                ajustarNaRoda(x, y)
                matizCarregado = matiz
                saturacaoCarregada = saturacao
                dentroDaRoda = true
                rastro.reiniciar(t, x, y, firme = true)
                Gesto.RODA
            }
            comRoda && geo.naFaixa(centro, x, y, folgaRoda) -> {
                brilho = geo.brilhoNaFaixa(centro, y)
                Gesto.FAIXA
            }
            !comRoda && geo.noBotaoRoda(centro, x, y) -> Gesto.BOTAO_RODA
            geo.dentroDoAnel(centro, x, y) || (comRoda && geo.painelRoda(centro).contem(x, y)) -> Gesto.NENHUM
            else -> {
                fechar()
                Gesto.IGNORADO
            }
        }
        invalidate()
    }

    private fun moverGesto(x: Float, y: Float, t: Long) {
        arrastoX = x
        arrastoY = y
        when (gesto) {
            Gesto.ANEL, Gesto.AMOSTRA -> destaque = geo.espacoNoPonto(centro, x, y)
            Gesto.FAIXA -> brilho = geo.brilhoNaFaixa(centro, y)
            Gesto.RODA -> if (geo.naRoda(centro, x, y, folgaRoda)) {
                if (dentroDaRoda) {
                    rastro.adicionar(t, x, y)
                } else {
                    // Voltou para a roda: retoma o ajuste ao vivo.
                    rastro.reiniciar(t, x, y, firme = false)
                    dentroDaRoda = true
                    carregando = false
                    destaque = null
                }
                ajustarNaRoda(x, y)
            } else {
                if (dentroDaRoda) {
                    // Saiu: leva a cor do último ponto em que a ponta andava devagar.
                    rastro.pontoFirme(t, x, y)?.let {
                        val hs = geo.matizSaturacao(centro, it.x, it.y)
                        matizCarregado = hs[0]
                        saturacaoCarregada = hs[1]
                    }
                    matiz = matizCarregado
                    saturacao = saturacaoCarregada
                    dentroDaRoda = false
                    carregando = true
                }
                destaque = geo.espacoNoPonto(centro, x, y)
            }
            else -> {}
        }
    }

    private fun terminarGesto(x: Float, y: Float, t: Long) {
        moverGesto(x, y, t)
        val g = gesto
        val estavaNaRoda = dentroDaRoda
        cancelarGesto()
        destaque = null
        when (g) {
            Gesto.ANEL -> geo.espacoNoPonto(centro, x, y)?.takeIf { it in cores.indices }?.let {
                escolherEFechar(cores[it])
                return
            }
            Gesto.BOTAO_RODA -> if (geo.noBotaoRoda(centro, x, y)) abrirRoda()
            Gesto.RODA -> if (estavaNaRoda) escolher(corEditada) else soltarCarregada(x, y)
            Gesto.FAIXA -> escolher(corEditada)
            Gesto.AMOSTRA -> if (geo.naAmostra(centro, x, y, folgaRoda)) escolher(corEditada) else soltarCarregada(x, y)
            else -> {}
        }
        invalidate()
    }

    private fun cancelarGesto() {
        gesto = Gesto.NENHUM
        idPonteiro = -1
        dentroDaRoda = false
        carregando = false
    }

    private fun ajustarNaRoda(x: Float, y: Float) {
        val hs = geo.matizSaturacao(centro, x, y)
        matiz = hs[0]
        saturacao = hs[1]
    }

    /** Fim do arrasto com a cor carregada: sobre um espaço do anel, substitui; fora, não muda nada. */
    private fun soltarCarregada(x: Float, y: Float) {
        val i = geo.espacoNoPonto(centro, x, y)?.takeIf { it in cores.indices } ?: return
        val cor = corEditada
        aoSubstituirCor(i, cor)
        cores = cores.toMutableList().also { it[i] = cor }
        escolher(cor)
    }

    private fun escolher(cor: Int) {
        corAtual = cor
        aoEscolherCor(cor or OPACO)
    }

    private fun escolherEFechar(cor: Int) {
        escolher(cor)
        fechar()
    }

    private fun ehCaneta(ferramenta: Int) =
        ferramenta == FiltroDeToque.FERRAMENTA_CANETA || ferramenta == FiltroDeToque.FERRAMENTA_BORRACHA

    // --- Desenho ---

    override fun onDraw(canvas: Canvas) {
        if (!aberto) return
        canvas.drawColor(COR_ESCURECER)
        desenharAnel(canvas)
        if (modo == Modo.RODA) desenharRoda(canvas) else desenharBotaoRoda(canvas)
        if (carregando) desenharBolinha(canvas)
    }

    private fun desenharAnel(canvas: Canvas) {
        val d = densidade
        val raioFundo = geo.raioExterno + geo.espaco * 0.6f
        circulo(canvas, centro.x, centro.y, raioFundo, COR_PAINEL)
        contorno(canvas, centro.x, centro.y, raioFundo, COR_CONTORNO, 1f * d)

        // No meio, a cor atual.
        circulo(canvas, centro.x, centro.y, geo.raioCor * 0.55f, corAtual)
        contorno(canvas, centro.x, centro.y, geo.raioCor * 0.55f, COR_CONTORNO, 1f * d)

        for (i in 0 until min(cores.size, geo.quantidade)) {
            val p = geo.posicaoEspaco(centro, i)
            val r = geo.raioCor * if (destaque == i) 1.18f else 1f
            desenharCorComBorda(canvas, p.x, p.y, r, cores[i])
            if ((cores[i] or OPACO) == corAtual) contorno(canvas, p.x, p.y, r + 6f * d, COR_MARCA, 2.5f * d)
        }
    }

    private fun desenharBotaoRoda(canvas: Canvas) {
        val b = geo.centroBotaoRoda(centro)
        canvas.save()
        canvas.translate(b.x, b.y)
        canvas.drawCircle(0f, 0f, geo.raioBotaoRoda, pintaMatizes)
        canvas.restore()
        contorno(canvas, b.x, b.y, geo.raioBotaoRoda, COR_BORDA, 2f * densidade)
        contorno(canvas, b.x, b.y, geo.raioBotaoRoda + 1.5f * densidade, COR_CONTORNO, 1f * densidade)
    }

    private fun desenharRoda(canvas: Canvas) {
        val d = densidade
        val painel = geo.painelRoda(centro)
        pintaFundo.color = COR_PAINEL
        canvas.drawRoundRect(painel.esquerda, painel.topo, painel.direita, painel.base, 16f * d, 16f * d, pintaFundo)
        pintaTraco.color = COR_CONTORNO
        pintaTraco.strokeWidth = 1f * d
        canvas.drawRoundRect(painel.esquerda, painel.topo, painel.direita, painel.base, 16f * d, 16f * d, pintaTraco)

        // Roda: sempre no brilho máximo, para ler bem os matizes; a amostra mostra a cor real.
        val rc = geo.centroRoda(centro)
        val bmp = bitmapDaRoda()
        canvas.drawBitmap(bmp, rc.x - bmp.width / 2f, rc.y - bmp.height / 2f, pintaBitmap)
        contorno(canvas, rc.x, rc.y, geo.raioRoda, COR_CONTORNO, 1f * d)
        val m = geo.pontoNaRoda(centro, matiz, saturacao)
        contorno(canvas, m.x, m.y, 7f * d, COR_BORDA, 3f * d)
        contorno(canvas, m.x, m.y, 8.5f * d, 0xFF000000.toInt(), 1f * d)

        // Faixa de brilho: da cor no máximo, em cima, ao preto, embaixo.
        val f = geo.faixaBrilho(centro)
        val topo = GeometriaAnel.hsvParaArgb(matiz, saturacao, 1f)
        if (pintaFaixa.shader == null || chaveFaixa != topo) {
            pintaFaixa.shader = LinearGradient(0f, 0f, 0f, f.altura, topo, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            chaveFaixa = topo
        }
        val rf = 6f * d
        canvas.save()
        canvas.translate(f.esquerda, f.topo)
        canvas.drawRoundRect(0f, 0f, f.largura, f.altura, rf, rf, pintaFaixa)
        canvas.restore()
        pintaTraco.color = COR_CONTORNO
        pintaTraco.strokeWidth = 1f * d
        canvas.drawRoundRect(f.esquerda, f.topo, f.direita, f.base, rf, rf, pintaTraco)
        val yb = geo.yNaFaixa(centro, brilho)
        val alca = 3.5f * d
        pintaFundo.color = COR_BORDA
        canvas.drawRoundRect(f.esquerda - alca, yb - alca, f.direita + alca, yb + alca, alca, alca, pintaFundo)
        pintaTraco.color = 0xFF000000.toInt()
        canvas.drawRoundRect(f.esquerda - alca, yb - alca, f.direita + alca, yb + alca, alca, alca, pintaTraco)

        val a = geo.centroAmostra(centro)
        desenharCorComBorda(canvas, a.x, a.y, geo.raioAmostra, corEditada)
    }

    /** A bolinha que acompanha a ponta no arrasto; com o dedo, um pouco acima para não ficar escondida. */
    private fun desenharBolinha(canvas: Canvas) {
        val y = if (gestoComDedo) arrastoY - DESLOCAMENTO_DEDO_DP * densidade else arrastoY
        desenharCorComBorda(canvas, arrastoX, y, RAIO_BOLINHA_DP * densidade, corEditada)
    }

    private fun desenharCorComBorda(canvas: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        val d = densidade
        circulo(canvas, x, y, r, cor or OPACO)
        contorno(canvas, x, y, r, COR_BORDA, 2.5f * d)
        contorno(canvas, x, y, r + 1.75f * d, COR_CONTORNO, 1f * d)
    }

    private fun circulo(canvas: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        pintaFundo.color = cor
        canvas.drawCircle(x, y, r, pintaFundo)
    }

    private fun contorno(canvas: Canvas, x: Float, y: Float, r: Float, cor: Int, largura: Float) {
        pintaTraco.color = cor
        pintaTraco.strokeWidth = largura
        canvas.drawCircle(x, y, r, pintaTraco)
    }

    /** Gerada uma vez por tamanho, pixel a pixel com a mesma conta da escolha (sem serrilhado na borda). */
    private fun bitmapDaRoda(): Bitmap {
        val r = geo.raioRoda
        val lado = ceil(2 * r).toInt()
        bitmapRoda?.let { if (it.width == lado) return it }
        val c = lado / 2f
        val pixels = IntArray(lado * lado)
        for (j in 0 until lado) {
            val dy = j + 0.5f - c
            for (i in 0 until lado) {
                val dx = i + 0.5f - c
                val dist = hypot(dx, dy)
                val cobertura = (r - dist + 0.5f).coerceIn(0f, 1f)
                if (cobertura <= 0f) continue
                val cor = GeometriaAnel.hsvParaArgb(GeometriaAnel.matizDoVetor(dx, dy), min(dist / r, 1f), 1f)
                pixels[j * lado + i] = (cor and 0xFFFFFF) or ((cobertura * 255f).toInt() shl 24)
            }
        }
        return Bitmap.createBitmap(pixels, lado, lado, Bitmap.Config.ARGB_8888).also { bitmapRoda = it }
    }

    private companion object {
        const val OPACO = 0xFF shl 24
        const val COR_ESCURECER = 0x1A000000
        const val COR_PAINEL = 0xFFF8F8F8.toInt() // claro e opaco, legível sobre qualquer fundo
        const val COR_BORDA = 0xFFFFFFFF.toInt()
        const val COR_CONTORNO = 0x40000000
        const val COR_MARCA = 0xFF303030.toInt()
        const val MARGEM_DP = 8f
        const val RAIO_BOLINHA_DP = 18f
        const val DESLOCAMENTO_DEDO_DP = 44f
        const val VELOCIDADE_FIRME_DP_POR_MS = 0.2f
        const val BRILHO_MINIMO_NA_RODA = 0.15f
    }
}

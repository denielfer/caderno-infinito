package br.caderno.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.compose.ui.graphics.toArgb
import br.caderno.FiltroDeToque
import br.caderno.Papel
import br.caderno.Ponto
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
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
 * até um espaço do anel substitui aquela cor rápida. Tocar fora fecha tudo; com a roda
 * aberta, fica com a cor da amostra se ela foi mexida e ainda não tinha sido escolhida
 * (assim dá para usar uma cor da roda sem pô-la no anel).
 *
 * Sub-cores: a ponta pairando (ou o dedo encostado) [ESPERA_SUB_MS] parada numa cor do anel
 * escurece o resto e mostra os tons dela num arco ([TonsDeCor], [GeometriaSubCores]) e um ✕.
 * Escolher um tom substitui aquela cor no anel. Pela caneta: leve a ponta ao tom e solte o
 * botão; pairar no ✕ volta ao anel. Pelo toque: toque no tom (ou arraste o dedo do aperto
 * até ele e solte); tocar no ✕ ou fora volta ao anel.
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
    private enum class Gesto { NENHUM, ANEL, BOTAO_RODA, RODA, FAIXA, AMOSTRA, SUB, IGNORADO }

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

    /** A cor da roda foi mexida depois da última escolha: tocar fora fica com ela. */
    private var rodaPendente = false

    private var gesto = Gesto.NENHUM
    private var idPonteiro = -1
    private var gestoComDedo = false
    private var dentroDaRoda = false
    private var carregando = false
    private var arrastoX = 0f
    private var arrastoY = 0f
    private val rastro = RastroNaRoda(VELOCIDADE_FIRME_DP_POR_MS * densidade)
    private val filtro = FiltroDeToque()

    /** O botão da caneta que abriu o anel ainda não foi solto. */
    private var botaoSegurado = false

    /** Última posição da ponta ou do dedo (para a soltura por tecla, que não traz posição). */
    private var ultimoX = 0f
    private var ultimoY = 0f

    // --- Sub-cores ---
    private val geoSub = GeometriaSubCores.emDp(densidade, geo.raioCor)
    private val permanencia = Permanencia(ESPERA_SUB_MS)
    private val aoPermanecer = Runnable { verificarPermanencia() }

    private class SubAberta(
        val indice: Int,
        val leiaute: GeometriaSubCores.Leiaute,
        val tons: TonsDeCor.Tons,
        val xInicial: Float,
        val yInicial: Float,
    ) {
        /** A ponta já saiu do ✕ (se abriu em cima dele, não pode fechar na hora). */
        var xArmado = false

        /** A ponta já andou desde a abertura; antes disso, ela ainda está "na cor" que abriu. */
        var moveu = false

        /** O tom sob a ponta. */
        var tom: Int? = null

        /** Aberta pelo dedo que ainda está encostado (o aperto longo). */
        var doToqueAtual = false
    }

    private var sub: SubAberta? = null

    // --- Animações (120fps) ---
    private var progressoAbertura = 1f
    private var progressoRoda = 1f
    private var progressoSub = 1f
    private var centroAnterior = Ponto(0f, 0f)
    private var centroVisual = Ponto(0f, 0f)
    private var ultimoQuadroMs = 0L
    private val escalaEspacos = FloatArray(8) { 1f }
    private val escalaTons = FloatArray(TonsDeCor.QUANTIDADE) { 1f }
    private val rectArco = RectF()

    private val animAbertura = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 230L
        interpolator = OvershootInterpolator(1.1f)
        addUpdateListener {
            progressoAbertura = it.animatedValue as Float
            invalidate()
        }
    }
    private val animRoda = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 210L
        interpolator = DecelerateInterpolator(1.8f)
        addUpdateListener {
            progressoRoda = it.animatedValue as Float
            invalidate()
        }
    }
    private val animSub = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 210L
        interpolator = OvershootInterpolator(1.08f)
        addUpdateListener {
            progressoSub = it.animatedValue as Float
            invalidate()
        }
    }

    private fun cancelarAnimacoes() {
        animAbertura.cancel()
        animRoda.cancel()
        animSub.cancel()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelarAnimacoes()
        removeCallbacks(aoPermanecer)
    }

    // --- Desenho ---
    private var corPainel = 0xFFF8F8F8.toInt()
    private var corBorda = 0xFFFFFFFF.toInt()
    private var corContorno = 0x40000000
    private var corMarca = 0xFF303030.toInt()
    private var corAcento = 0xFF2563EB.toInt()
    private var corEscurecer = 0x1A000000
    private var corEscurecerSub = 0x99000000.toInt()
    private var raioPainelDp = 16f

    private val pintaFundo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pintaPainelSombra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        setShadowLayer(8f * densidade, 0f, 3f * densidade, 0x30000000)
    }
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

    fun atualizarTema(tokens: TokensVisual) {
        corPainel = tokens.superficiePainel.toArgb()
        corBorda = if (tokens.escuro) tokens.bordaForte.toArgb() else 0xFFFFFFFF.toInt()
        corContorno = tokens.borda.toArgb()
        corMarca = tokens.textoPrincipal.toArgb()
        corAcento = tokens.acento.toArgb()
        corEscurecer = if (tokens.escuro) 0x4D000000 else 0x1A000000
        corEscurecerSub = if (tokens.escuro) 0xB3000000.toInt() else 0x99000000.toInt()
        raioPainelDp = tokens.raioPainel.value.coerceIn(10f, 22f)
        invalidate()
    }

    /** Abre em volta da ponta (x, y); [botao] é o bit de buttonState que está apertado (0 se veio por tecla). */
    fun abrirPelaCaneta(x: Float, y: Float, botao: Int) {
        abrir(x, y, Modo.CANETA, botao)
        botaoSegurado = true
    }

    fun abrirPeloToque(x: Float, y: Float) = abrir(x, y, Modo.TOQUE, 0)

    /** A soltura do botão da caneta: escolhe a cor (ou o tom) sob a ponta, ou fecha sem mudar nada. */
    fun aoBotaoDaCanetaSolto() {
        if (!botaoSegurado) return
        botaoSegurado = false
        val s = sub
        if (s != null) {
            val cor = corDaSubNaSoltura(s, ultimoX, ultimoY)
            if (cor != null) escolherDaSub(s, cor) else fechar()
            return
        }
        if (modo != Modo.CANETA) return
        val i = destaque
        if (i != null && i in cores.indices) escolherEFechar(cores[i]) else fechar()
    }

    fun fechar() {
        if (!aberto) return
        cancelarAnimacoes()
        modo = Modo.FECHADO
        botao = 0
        botaoSegurado = false
        cancelarGesto()
        destaque = null
        sub = null
        visibility = GONE
        aoFechar()
    }

    private fun abrir(x: Float, y: Float, novoModo: Modo, botaoApertado: Int) {
        cancelarAnimacoes()
        cancelarGesto()
        modo = novoModo
        botao = botaoApertado
        botaoSegurado = false
        sub = null
        ultimoX = x
        ultimoY = y
        pedidoX = x
        pedidoY = y
        centro = encaixar(x, y)
        centroAnterior = centro
        centroVisual = centro
        destaque = null
        escalaEspacos.fill(1f)
        escalaTons.fill(1f)
        ultimoQuadroMs = SystemClock.uptimeMillis()
        val hsv = GeometriaAnel.argbParaHsv(corAtual)
        matiz = hsv[0]
        saturacao = hsv[1]
        brilho = hsv[2]
        rodaPendente = false
        progressoAbertura = 0f
        progressoRoda = 1f
        progressoSub = 1f
        visibility = VISIBLE
        animAbertura.start()
        invalidate()
    }

    private fun abrirRoda() {
        if (modo == Modo.RODA) return
        modo = Modo.RODA
        centroAnterior = centro
        // Se a roda não couber embaixo, sobe o conjunto todo o necessário.
        centro = encaixar(centro.x, centro.y)
        pedidoX = centro.x
        pedidoY = centro.y
        destaque = null
        pararPermanencia()
        progressoRoda = 0f
        animRoda.cancel()
        animRoda.start()
        invalidate()
    }

    private fun encaixar(x: Float, y: Float): Ponto =
        geo.ajustarCentro(x, y, areaUtil(), comBotao = true, comRoda = modo == Modo.RODA)

    private fun areaUtil(): GeometriaAnel.Retangulo {
        val (w, h) = tamanhoDisponivel()
        val m = MARGEM_DP * densidade
        return GeometriaAnel.Retangulo(m, m, w - m, h - m)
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
        // O arco das sub-cores foi posto para o tamanho antigo: volta ao anel.
        if (sub != null) fecharSub(destacar = false)
    }

    // --- Sub-cores ---

    /** Segue o espaço sob a ponta/dedo; ficando [ESPERA_SUB_MS] no mesmo, abre as sub-cores dele. */
    private fun seguirPermanencia(alvo: Int?, t: Long) {
        if (!permanencia.atualizar(alvo, t)) return
        removeCallbacks(aoPermanecer)
        permanencia.restante(SystemClock.uptimeMillis())?.let { postDelayed(aoPermanecer, it) }
    }

    private fun pararPermanencia() {
        permanencia.limpar()
        removeCallbacks(aoPermanecer)
    }

    private fun verificarPermanencia() {
        val i = permanencia.alvo ?: return
        if (!aberto || sub != null) return
        val agora = SystemClock.uptimeMillis()
        if (!permanencia.pronto(agora)) {
            permanencia.restante(agora)?.let { postDelayed(aoPermanecer, it) }
            return
        }
        if (gesto != Gesto.NENHUM && gesto != Gesto.ANEL) return
        if (i !in cores.indices || destaque != i) return
        abrirSub(i)
    }

    private fun abrirSub(i: Int) {
        val l = geoSub.posicionar(geo.posicaoEspaco(centro, i), areaUtil())
        val s = SubAberta(i, l, TonsDeCor.gerar(cores[i]), ultimoX, ultimoY)
        s.xArmado = !geoSub.noX(l, ultimoX, ultimoY)
        s.doToqueAtual = gesto == Gesto.ANEL
        if (gesto == Gesto.ANEL) gesto = Gesto.SUB
        sub = s
        permanencia.bloquear()
        escalaTons.fill(1f)
        progressoSub = 0f
        animSub.cancel()
        animSub.start()
        invalidate()
    }

    /** Volta ao anel; a cor sob a ponta não reabre as sub-cores até a ponta sair dela. */
    private fun fecharSub(destacar: Boolean) {
        sub = null
        removeCallbacks(aoPermanecer)
        val sob = geo.espacoNoPonto(centro, ultimoX, ultimoY)
        destaque = if (destacar) sob else null
        permanencia.atualizar(sob, SystemClock.uptimeMillis())
        permanencia.bloquear()
        invalidate()
    }

    private fun moverNaSub(s: SubAberta, x: Float, y: Float) {
        if (!s.moveu && hypot(x - s.xInicial, y - s.yInicial) > LIMIAR_MOVER_SUB_DP * densidade) s.moveu = true
        s.tom = if (s.moveu) geoSub.tomNoPonto(s.leiaute, x, y) else null
    }

    /** Na soltura do botão: o tom sob a ponta, a própria cor (no pivô, no espaço dela ou sem ter mexido) ou nada. */
    private fun corDaSubNaSoltura(s: SubAberta, x: Float, y: Float): Int? {
        if (s.moveu) geoSub.tomNoPonto(s.leiaute, x, y)?.let { return s.tons.cores[it] }
        val i = s.indice.takeIf { it in cores.indices } ?: return null
        val naPropria = !s.moveu || geoSub.noPivo(s.leiaute, x, y) || geo.espacoNoPonto(centro, x, y) == i
        return if (naPropria) cores[i] else null
    }

    /** Fim de um toque com as sub-cores abertas. */
    private fun terminarNaSub(s: SubAberta, x: Float, y: Float) {
        moverNaSub(s, x, y)
        val tom = s.tom
        when {
            tom != null -> escolherDaSub(s, s.tons.cores[tom])
            geoSub.noX(s.leiaute, x, y) -> fecharSub(destacar = false)
            // O dedo do aperto longo saiu longe de tudo: deixa aberto para tocar com calma.
            s.doToqueAtual -> s.doToqueAtual = false
            (geoSub.noPivo(s.leiaute, x, y) || geo.espacoNoPonto(centro, x, y) == s.indice) &&
                s.indice in cores.indices -> escolherDaSub(s, cores[s.indice])
            else -> fecharSub(destacar = false)
        }
    }

    /** O tom escolhido passa a ser aquela cor do anel e a cor atual; o anel fecha. */
    private fun escolherDaSub(s: SubAberta, cor: Int) {
        sub = null
        val i = s.indice
        val opaca = cor or OPACO
        if (i in cores.indices && (cores[i] or OPACO) != opaca) {
            aoSubstituirCor(i, opaca)
            cores = cores.toMutableList().also { it[i] = opaca }
        }
        escolherEFechar(opaca)
    }

    // --- Eventos ---

    override fun onHoverEvent(e: MotionEvent): Boolean {
        if (!aberto) return false
        val ferramenta = e.getToolType(0)
        if (ehCaneta(ferramenta)) filtro.canetaVista(e.eventTime)
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                ultimoX = e.x
                ultimoY = e.y
                if (verificarSolturaDoBotao(e, ferramenta)) return true
                val s = sub
                if (s != null) {
                    if (gesto == Gesto.NENHUM) pairarNaSub(s, e.x, e.y)
                } else {
                    if (gesto == Gesto.NENHUM) {
                        destaque = geo.espacoNoPonto(centro, e.x, e.y)
                        seguirPermanencia(destaque, e.eventTime)
                    }
                    if (modo == Modo.CANETA && geo.naZonaDaRoda(centro, e.x, e.y)) abrirRoda()
                }
                invalidate()
            }
            MotionEvent.ACTION_HOVER_EXIT -> if (gesto == Gesto.NENHUM) {
                if (sub == null) pararPermanencia()
                if (modo != Modo.CANETA && sub == null) destaque = null
                invalidate()
            }
        }
        return true
    }

    /** Pairando com as sub-cores abertas: destaca o tom; chegar ao ✕ volta ao anel. */
    private fun pairarNaSub(s: SubAberta, x: Float, y: Float) {
        moverNaSub(s, x, y)
        if (!geoSub.noX(s.leiaute, x, y)) {
            s.xArmado = true
        } else if (s.xArmado) {
            fecharSub(destacar = true)
        }
    }

    /** A soltura do botão também chega como ACTION_BUTTON_RELEASE, que não é toque nem hover. */
    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (!aberto) return false
        if (e.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE && botaoSegurado && botao != 0 &&
            (e.actionButton and botao) != 0
        ) {
            ultimoX = e.x
            ultimoY = e.y
            if (sub == null) destaque = geo.espacoNoPonto(centro, e.x, e.y)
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
                ultimoX = e.x
                ultimoY = e.y
                iniciarGesto(e.x, e.y, t)
            }
            MotionEvent.ACTION_MOVE -> {
                if (verificarSolturaDoBotao(e, e.getToolType(0))) return true
                val i = e.findPointerIndex(idPonteiro)
                if (i < 0 || gesto == Gesto.NENHUM || gesto == Gesto.IGNORADO) return true
                for (h in 0 until e.historySize) {
                    moverGesto(e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalEventTime(h))
                }
                ultimoX = e.getX(i)
                ultimoY = e.getY(i)
                moverGesto(e.getX(i), e.getY(i), t)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                if (e.getPointerId(i) == idPonteiro) {
                    ultimoX = e.getX(i)
                    ultimoY = e.getY(i)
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

    /**
     * Com a caneta e o botão que abriu: se o bit sumiu do buttonState, é a soltura. Consome o
     * evento quando a soltura fez algo (no anel da caneta ou nas sub-cores).
     */
    private fun verificarSolturaDoBotao(e: MotionEvent, ferramenta: Int): Boolean {
        if (!botaoSegurado || botao == 0 || !ehCaneta(ferramenta)) return false
        if ((e.buttonState and botao) != 0) return false
        val consome = modo == Modo.CANETA || sub != null
        ultimoX = e.x
        ultimoY = e.y
        if (sub == null) destaque = geo.espacoNoPonto(centro, e.x, e.y)
        aoBotaoDaCanetaSolto()
        return consome
    }

    private fun iniciarGesto(x: Float, y: Float, t: Long) {
        arrastoX = x
        arrastoY = y
        sub?.let {
            it.doToqueAtual = false
            moverNaSub(it, x, y)
            gesto = Gesto.SUB
            invalidate()
            return
        }
        val espaco = geo.espacoNoPonto(centro, x, y)
        val comRoda = modo == Modo.RODA
        seguirPermanencia(espaco, t)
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
                ajustarBrilho(y)
                Gesto.FAIXA
            }
            !comRoda && geo.noBotaoRoda(centro, x, y) -> Gesto.BOTAO_RODA
            geo.dentroDoAnel(centro, x, y) || (comRoda && geo.painelRoda(centro).contem(x, y)) -> Gesto.NENHUM
            else -> {
                if (comRoda && rodaPendente) escolher(corEditada)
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
            Gesto.ANEL -> {
                destaque = geo.espacoNoPonto(centro, x, y)
                seguirPermanencia(destaque, t)
            }
            Gesto.AMOSTRA -> destaque = geo.espacoNoPonto(centro, x, y)
            Gesto.SUB -> sub?.let { moverNaSub(it, x, y) }
            Gesto.FAIXA -> ajustarBrilho(y)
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
            Gesto.SUB -> sub?.let { terminarNaSub(it, x, y) }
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
        pararPermanencia()
    }

    private fun ajustarNaRoda(x: Float, y: Float) {
        val hs = geo.matizSaturacao(centro, x, y)
        matiz = hs[0]
        saturacao = hs[1]
        rodaPendente = true
    }

    private fun ajustarBrilho(y: Float) {
        brilho = geo.brilhoNaFaixa(centro, y)
        rodaPendente = true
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
        rodaPendente = false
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
        val agora = SystemClock.uptimeMillis()
        val dt = (agora - ultimoQuadroMs).coerceIn(1L, 48L)
        ultimoQuadroMs = agora
        val fatorSuave = 1f - exp(-dt / 42f)
        var precisaOutroQuadro = false

        for (i in 0 until min(cores.size, geo.quantidade)) {
            val alvo = if (destaque == i) 1.22f else 1f
            val diff = alvo - escalaEspacos[i]
            if (abs(diff) > 0.004f) {
                escalaEspacos[i] += diff * fatorSuave
                precisaOutroQuadro = true
            } else {
                escalaEspacos[i] = alvo
            }
        }

        val sAtual = sub
        if (sAtual != null) {
            for (k in sAtual.tons.cores.indices) {
                val alvo = if (sAtual.tom == k) 1.25f else 1f
                val diff = alvo - escalaTons[k]
                if (abs(diff) > 0.004f) {
                    escalaTons[k] += diff * fatorSuave
                    precisaOutroQuadro = true
                } else {
                    escalaTons[k] = alvo
                }
            }
        }

        val pRoda = if (modo == Modo.RODA) progressoRoda else 1f
        centroVisual = Ponto(
            centroAnterior.x + (centro.x - centroAnterior.x) * pRoda,
            centroAnterior.y + (centro.y - centroAnterior.y) * pRoda,
        )

        val fAbertura = progressoAbertura.coerceIn(0f, 1f)
        canvas.drawColor(corComFatorAlfa(corEscurecer, fAbertura))

        val progPermanencia = if (sAtual == null && permanencia.alvo != null) {
            permanencia.progresso(agora).also {
                if (it in 0.01f..0.99f) precisaOutroQuadro = true
            }
        } else {
            0f
        }

        desenharAnel(canvas, progPermanencia)
        if (modo == Modo.RODA) desenharRoda(canvas) else desenharBotaoRoda(canvas)
        if (carregando) desenharBolinha(canvas)
        sAtual?.let { desenharSub(canvas, it) }

        if (precisaOutroQuadro) postInvalidateOnAnimation()
    }

    private fun corComFatorAlfa(cor: Int, fator: Float): Int {
        val alfaBase = (cor ushr 24) and 0xFF
        val novoAlfa = (alfaBase * fator.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (cor and 0x00FFFFFF) or (novoAlfa shl 24)
    }

    private fun desenharSub(canvas: Canvas, s: SubAberta) {
        val d = densidade
        val l = s.leiaute
        val p = progressoSub
        val pAlfa = p.coerceIn(0f, 1f)
        canvas.drawColor(corComFatorAlfa(corEscurecerSub, pAlfa))

        s.indice.takeIf { it in cores.indices }?.let {
            val rPivo = geoSub.raioPivo * (0.88f + 0.12f * p)
            desenharCorComBorda(canvas, l.pivo.x, l.pivo.y, rPivo, cores[it])
        }

        val nTons = s.tons.cores.size
        for (k in s.tons.cores.indices) {
            val atraso = if (nTons > 1) k * 0.045f else 0f
            val local = ((p - atraso) / (1f - atraso).coerceAtLeast(0.2f)).coerceIn(0f, 1.15f)
            val alvo = geoSub.posicaoTom(l, k)
            val px = l.pivo.x + (alvo.x - l.pivo.x) * local
            val py = l.pivo.y + (alvo.y - l.pivo.y) * local
            val r = geoSub.raioTom * escalaTons[k] * (0.35f + 0.65f * local.coerceAtLeast(0f))
            if (r > 0.5f) {
                if (s.tom == k) {
                    circulo(canvas, px, py, r + 5f * d, corComFatorAlfa(s.tons.cores[k] or OPACO, 0.25f))
                }
                desenharCorComBorda(canvas, px, py, r, s.tons.cores[k])
                if (k == s.tons.original) contorno(canvas, px, py, r + 5f * d, corComFatorAlfa(0xE6FFFFFF.toInt(), pAlfa), 1.75f * d)
            }
        }

        val x = geoSub.centroX(l)
        val escX = p.coerceAtLeast(0.01f)
        val rx = geoSub.raioX * escX
        pintaPainelSombra.color = corComFatorAlfa(corPainel, pAlfa)
        canvas.drawCircle(x.x, x.y, rx, pintaPainelSombra)
        contorno(canvas, x.x, x.y, rx, corComFatorAlfa(corContorno, pAlfa), 1f * d)
        val b = rx * 0.42f
        pintaTraco.color = corComFatorAlfa(corMarca, pAlfa)
        pintaTraco.strokeWidth = 2.5f * d
        pintaTraco.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x.x - b, x.y - b, x.x + b, x.y + b, pintaTraco)
        canvas.drawLine(x.x - b, x.y + b, x.x + b, x.y - b, pintaTraco)
        pintaTraco.strokeCap = Paint.Cap.BUTT
    }

    private fun desenharAnel(canvas: Canvas, progPermanencia: Float) {
        val d = densidade
        val p = progressoAbertura
        val pAlfa = p.coerceIn(0f, 1f)
        val c = centroVisual
        val raioFundo = (geo.raioExterno + geo.espaco * 0.6f) * (0.68f + 0.32f * p)
        pintaPainelSombra.color = corComFatorAlfa(corPainel, pAlfa)
        canvas.drawCircle(c.x, c.y, raioFundo, pintaPainelSombra)
        contorno(canvas, c.x, c.y, raioFundo, corComFatorAlfa(corContorno, pAlfa), 1f * d)

        // No meio, a cor atual com anel sutil.
        val rCentro = geo.raioCor * 0.55f * (0.6f + 0.4f * p).coerceAtLeast(0.01f)
        circulo(canvas, c.x, c.y, rCentro, corComFatorAlfa(corAtual, pAlfa))
        contorno(canvas, c.x, c.y, rCentro, corComFatorAlfa(corBorda, pAlfa), 1.5f * d)
        contorno(canvas, c.x, c.y, rCentro + 1.25f * d, corComFatorAlfa(corContorno, pAlfa), 1f * d)

        val qtd = min(cores.size, geo.quantidade)
        for (i in 0 until qtd) {
            val atraso = i * 0.03f
            val local = ((p - atraso) / (1f - atraso).coerceAtLeast(0.2f)).coerceIn(0f, 1.15f)
            val alvo = geo.posicaoEspaco(c, i)
            val px = c.x + (alvo.x - c.x) * local
            val py = c.y + (alvo.y - c.y) * local
            val r = geo.raioCor * escalaEspacos[i] * (0.35f + 0.65f * local.coerceAtLeast(0f))
            if (r <= 0.5f) continue

            if (escalaEspacos[i] > 1.03f) {
                val tHalo = ((escalaEspacos[i] - 1f) / 0.22f).coerceIn(0f, 1f)
                circulo(canvas, px, py, r + 6f * d * tHalo, corComFatorAlfa(cores[i] or OPACO, 0.24f * tHalo))
            }

            desenharCorComBorda(canvas, px, py, r, cores[i])
            if ((cores[i] or OPACO) == corAtual) {
                contorno(canvas, px, py, r + 4.5f * d, corComFatorAlfa(corPainel, pAlfa), 2f * d)
                contorno(canvas, px, py, r + 6.5f * d, corComFatorAlfa(corAcento, pAlfa), 2.5f * d)
            }

            // Arco de carregamento progressivo ao segurar sobre uma cor para abrir sub-cores
            if (i == permanencia.alvo && progPermanencia > 0.04f) {
                val rArco = r + 5.5f * d
                rectArco.set(px - rArco, py - rArco, px + rArco, py + rArco)
                pintaTraco.color = corAcento
                pintaTraco.strokeWidth = 2.6f * d
                pintaTraco.strokeCap = Paint.Cap.ROUND
                canvas.drawArc(rectArco, -90f, 360f * progPermanencia, false, pintaTraco)
                pintaTraco.strokeCap = Paint.Cap.BUTT
            }
        }
    }

    private fun desenharBotaoRoda(canvas: Canvas) {
        val p = progressoAbertura
        val pAlfa = p.coerceIn(0f, 1f)
        val b = geo.centroBotaoRoda(centroVisual)
        val esc = (0.55f + 0.45f * p).coerceAtLeast(0.01f)
        val rBotao = geo.raioBotaoRoda * esc
        pintaPainelSombra.color = corComFatorAlfa(corPainel, pAlfa)
        canvas.drawCircle(b.x, b.y, rBotao, pintaPainelSombra)
        canvas.save()
        canvas.translate(b.x, b.y)
        pintaMatizes.alpha = (255 * pAlfa).toInt()
        canvas.drawCircle(0f, 0f, rBotao, pintaMatizes)
        pintaMatizes.alpha = 255
        canvas.restore()
        contorno(canvas, b.x, b.y, rBotao, corComFatorAlfa(corBorda, pAlfa), 2f * densidade)
        contorno(canvas, b.x, b.y, rBotao + 1.5f * densidade, corComFatorAlfa(corContorno, pAlfa), 1f * densidade)
    }

    private fun desenharRoda(canvas: Canvas) {
        val d = densidade
        val p = progressoRoda
        val pAlfa = p.coerceIn(0f, 1f)
        val c = centroVisual
        val painel = geo.painelRoda(c)
        val esc = 0.92f + 0.08f * p
        val pxCentro = (painel.esquerda + painel.direita) / 2f
        val pyCentro = painel.topo

        canvas.save()
        canvas.scale(esc, esc, pxCentro, pyCentro)

        val raioPainel = raioPainelDp * d
        pintaPainelSombra.color = corComFatorAlfa(corPainel, pAlfa)
        canvas.drawRoundRect(painel.esquerda, painel.topo, painel.direita, painel.base, raioPainel, raioPainel, pintaPainelSombra)
        pintaTraco.color = corComFatorAlfa(corContorno, pAlfa)
        pintaTraco.strokeWidth = 1f * d
        canvas.drawRoundRect(painel.esquerda, painel.topo, painel.direita, painel.base, raioPainel, raioPainel, pintaTraco)

        // Roda: sempre no brilho máximo, para ler bem os matizes; a amostra mostra a cor real.
        val rc = geo.centroRoda(c)
        val bmp = bitmapDaRoda()
        pintaBitmap.alpha = (255 * pAlfa).toInt()
        canvas.drawBitmap(bmp, rc.x - bmp.width / 2f, rc.y - bmp.height / 2f, pintaBitmap)
        pintaBitmap.alpha = 255
        contorno(canvas, rc.x, rc.y, geo.raioRoda, corComFatorAlfa(corContorno, pAlfa), 1f * d)
        val m = geo.pontoNaRoda(c, matiz, saturacao)
        contorno(canvas, m.x, m.y, 7f * d, corComFatorAlfa(0xFFFFFFFF.toInt(), pAlfa), 3f * d)
        contorno(canvas, m.x, m.y, 8.5f * d, corComFatorAlfa(0xCC000000.toInt(), pAlfa), 1.2f * d)

        // Faixa de brilho: da cor no máximo, em cima, ao preto, embaixo.
        val f = geo.faixaBrilho(c)
        val topo = GeometriaAnel.hsvParaArgb(matiz, saturacao, 1f)
        if (pintaFaixa.shader == null || chaveFaixa != topo) {
            pintaFaixa.shader = LinearGradient(0f, 0f, 0f, f.altura, topo, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            chaveFaixa = topo
        }
        val rf = 6f * d
        pintaFaixa.alpha = (255 * pAlfa).toInt()
        canvas.save()
        canvas.translate(f.esquerda, f.topo)
        canvas.drawRoundRect(0f, 0f, f.largura, f.altura, rf, rf, pintaFaixa)
        canvas.restore()
        pintaFaixa.alpha = 255
        pintaTraco.color = corComFatorAlfa(corContorno, pAlfa)
        pintaTraco.strokeWidth = 1f * d
        canvas.drawRoundRect(f.esquerda, f.topo, f.direita, f.base, rf, rf, pintaTraco)
        val yb = geo.yNaFaixa(c, brilho)
        val alca = 4f * d
        pintaPainelSombra.color = corComFatorAlfa(0xFFFFFFFF.toInt(), pAlfa)
        canvas.drawRoundRect(f.esquerda - alca, yb - alca, f.direita + alca, yb + alca, alca, alca, pintaPainelSombra)
        pintaTraco.color = corComFatorAlfa(0xCC1E2025.toInt(), pAlfa)
        pintaTraco.strokeWidth = 1.2f * d
        canvas.drawRoundRect(f.esquerda - alca, yb - alca, f.direita + alca, yb + alca, alca, alca, pintaTraco)

        val a = geo.centroAmostra(c)
        desenharCorComBorda(canvas, a.x, a.y, geo.raioAmostra, corEditada)
        canvas.restore()
    }

    /** A bolinha que acompanha a ponta no arrasto; com o dedo, um pouco acima para não ficar escondida. */
    private fun desenharBolinha(canvas: Canvas) {
        val y = if (gestoComDedo) arrastoY - DESLOCAMENTO_DEDO_DP * densidade else arrastoY
        val r = RAIO_BOLINHA_DP * densidade
        pintaPainelSombra.color = corEditada or OPACO
        canvas.drawCircle(arrastoX, y, r, pintaPainelSombra)
        contorno(canvas, arrastoX, y, r, corBorda, 2.5f * densidade)
        contorno(canvas, arrastoX, y, r + 1.75f * densidade, corContorno, 1f * densidade)
    }

    private fun desenharCorComBorda(canvas: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        val d = densidade
        circulo(canvas, x, y, r, cor or OPACO)
        contorno(canvas, x, y, r, corBorda, 2.5f * d)
        contorno(canvas, x, y, r + 1.75f * d, corContorno, 1f * d)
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
        const val MARGEM_DP = 8f
        const val RAIO_BOLINHA_DP = 18f
        const val DESLOCAMENTO_DEDO_DP = 44f
        const val VELOCIDADE_FIRME_DP_POR_MS = 0.2f
        const val BRILHO_MINIMO_NA_RODA = 0.15f

        /** Quanto parado numa cor do anel abre as sub-cores dela. */
        const val ESPERA_SUB_MS = 500L

        /** Até onde a ponta ainda está "na cor que abriu" as sub-cores. */
        const val LIMIAR_MOVER_SUB_DP = 10f
    }
}

package br.caderno

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor

enum class TipoPincel { CANETA_PRESSAO, MARCADOR }

/** Retrato do diagnóstico para a barra de cima (lido ~6x por segundo, não a cada evento). */
data class Diagnostico(
    val ferramenta: String = "—",
    val pressao: Float = 0f,
    val pressaoMin: Float = 0f,
    val pressaoMax: Float = 0f,
    val taxaHz: Int = 0,
    val ignorados: Int = 0,
    val pairando: Boolean = false,
    val zoomPct: Int = 100,
    val tracos: Int = 0,
)

/**
 * Tela de teste da caneta: traços já terminados numa View comum e o traço em andamento no
 * InProgressStrokesView (renderização em front-buffer, a de menor latência do Jetpack Ink).
 * Caneta (e mouse, para o emulador) desenha; dedo faz pan e pinça; dedo perto da caneta é palma.
 */
@SuppressLint("ViewConstructor")
class CanvasDeTeste(context: Context) : FrameLayout(context) {
    private val viewport = Viewport()
    private val mundoParaTela = Matrix()
    private val telaParaMundo = Matrix()
    private val identidade = Matrix()

    private val filtro = FiltroDeToque()
    private val gesto = GestoNavegacao()
    private val taxa = MedidorTaxa()

    private val tracosView = TracosView(context)
    private val emAndamento = InProgressStrokesView(context)
    private val preditor = MotionEventPredictor.newInstance(this)

    private var tracoAtual: InProgressStrokeId? = null
    private var ponteiroCaneta = -1
    private val ponteirosNavegacao = linkedSetOf<Int>()

    @Volatile private var ferramenta = "—"
    @Volatile private var pressao = 0f
    @Volatile private var pressaoMin = 0f
    @Volatile private var pressaoMax = 0f
    @Volatile private var taxaHz = 0
    @Volatile private var ignorados = 0
    @Volatile private var pairando = false

    var usarPredicao = true
    var tipoPincel = TipoPincel.CANETA_PRESSAO
    var sensibilidade = Sensibilidade.MEDIA
    var tamanho = 4f
    var cor = Color.BLACK

    init {
        setBackgroundColor(Color.WHITE)
        addView(tracosView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(emAndamento, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        emAndamento.eagerInit()
        emAndamento.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
            override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
                tracosView.adicionar(strokes.values)
                emAndamento.removeFinishedStrokes(strokes.keys)
            }
        })
        atualizarMatrizes()
    }

    fun diagnostico() = Diagnostico(
        ferramenta = ferramenta,
        pressao = pressao,
        pressaoMin = pressaoMin,
        pressaoMax = pressaoMax,
        taxaHz = taxaHz,
        ignorados = ignorados,
        pairando = pairando,
        zoomPct = (viewport.escala * 100).toInt(),
        tracos = tracosView.quantidade(),
    )

    fun desfazer() = tracosView.desfazer()

    fun limpar() {
        tracosView.limpar()
        ignorados = 0
    }

    fun centralizar() {
        viewport.reiniciar()
        atualizarMatrizes()
    }

    private fun pincelAtual(): Brush {
        val familia = when (tipoPincel) {
            TipoPincel.CANETA_PRESSAO -> familiaCanetaPressao(sensibilidade)
            TipoPincel.MARCADOR -> StockBrushes.marker()
        }
        // Tamanho em dp: na tela de alta densidade do tablet, 4 px ficava fino demais para a pressão aparecer.
        val px = tamanho * resources.displayMetrics.density
        return Brush.createWithColorIntArgb(familia, cor, px, 0.1f)
    }

    private fun atualizarMatrizes() {
        mundoParaTela.setScale(viewport.escala, viewport.escala)
        mundoParaTela.postTranslate(viewport.deslocX, viewport.deslocY)
        mundoParaTela.invert(telaParaMundo)
        tracosView.definirMatriz(mundoParaTela, viewport)
    }

    // Os filhos só desenham: todo toque e hover vem para este FrameLayout.
    override fun onInterceptTouchEvent(ev: MotionEvent) = true
    override fun onInterceptHoverEvent(event: MotionEvent) = true

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val tipo = event.getToolType(0)
        if (tipo == MotionEvent.TOOL_TYPE_STYLUS || tipo == MotionEvent.TOOL_TYPE_ERASER) {
            filtro.canetaVista(event.eventTime)
            pairando = event.actionMasked != MotionEvent.ACTION_HOVER_EXIT
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val agora = e.eventTime
        if (usarPredicao) preditor.record(e)

        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> aoEncostar(e, agora)
            MotionEvent.ACTION_MOVE -> aoMover(e, agora)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> aoSoltar(e, agora)
            MotionEvent.ACTION_CANCEL -> {
                tracoAtual?.let { emAndamento.cancelStroke(it, e) }
                tracoAtual = null
                ponteiroCaneta = -1
                filtro.canetaEncostada = false
                ponteirosNavegacao.clear()
                gesto.reiniciar()
            }
        }
        return true
    }

    private fun aoEncostar(e: MotionEvent, agora: Long) {
        val i = e.actionIndex
        val id = e.getPointerId(i)
        val tipo = e.getToolType(i)
        ferramenta = FiltroDeToque.nome(tipo)

        when (filtro.papel(tipo, agora)) {
            Papel.DESENHO -> {
                if (tracoAtual != null) return
                // Entrega cada amostra assim que chega, sem esperar o próximo quadro.
                requestUnbufferedDispatch(e)
                filtro.canetaEncostada = true
                filtro.canetaVista(agora)
                if (ponteirosNavegacao.isNotEmpty()) {
                    ponteirosNavegacao.clear()
                    gesto.reiniciar()
                }
                ponteiroCaneta = id
                val p = e.getPressure(i)
                pressao = p
                pressaoMin = p
                pressaoMax = p
                taxa.limpar()
                tracoAtual = emAndamento.startStroke(e, id, pincelAtual(), telaParaMundo, identidade)
            }
            Papel.NAVEGACAO -> {
                ponteirosNavegacao += id
                gesto.reiniciar()
            }
            Papel.IGNORADO -> ignorados++
        }
    }

    private fun aoMover(e: MotionEvent, agora: Long) {
        val traco = tracoAtual
        if (traco != null) {
            val i = e.findPointerIndex(ponteiroCaneta)
            if (i < 0) return
            filtro.canetaVista(agora)
            taxa.registrar(agora, e.historySize + 1)
            taxaHz = taxa.hz(agora)
            for (h in 0 until e.historySize) registrarPressao(e.getHistoricalPressure(i, h))
            registrarPressao(e.getPressure(i))
            val previsto = if (usarPredicao) preditor.predict() else null
            try {
                emAndamento.addToStroke(e, ponteiroCaneta, traco, previsto)
            } finally {
                previsto?.recycle()
            }
            return
        }

        if (ponteirosNavegacao.isEmpty()) return
        val pontos = ponteirosNavegacao.mapNotNull { id ->
            val i = e.findPointerIndex(id)
            if (i >= 0) Ponto(e.getX(i), e.getY(i)) else null
        }
        val m = gesto.atualizar(pontos) ?: return
        viewport.mover(m.dx, m.dy)
        if (m.fator != 1f) viewport.zoom(m.fator, m.focoX, m.focoY)
        atualizarMatrizes()
    }

    private fun aoSoltar(e: MotionEvent, agora: Long) {
        val id = e.getPointerId(e.actionIndex)
        val traco = tracoAtual
        if (traco != null && id == ponteiroCaneta) {
            if (e.flags and MotionEvent.FLAG_CANCELED != 0) {
                emAndamento.cancelStroke(traco, e)
            } else {
                emAndamento.finishStroke(e, id, traco)
            }
            tracoAtual = null
            ponteiroCaneta = -1
            filtro.canetaEncostada = false
            filtro.canetaVista(agora)
        } else if (ponteirosNavegacao.remove(id)) {
            gesto.reiniciar()
        }
    }

    private fun registrarPressao(p: Float) {
        pressao = p
        if (p < pressaoMin) pressaoMin = p
        if (p > pressaoMax) pressaoMax = p
    }

    /** Traços terminados + uma grade de pontos para dar noção de pan e zoom. */
    private class TracosView(context: Context) : View(context) {
        private val renderizador = CanvasStrokeRenderer.create()
        private val tracos = mutableListOf<Stroke>()
        private val matriz = Matrix()
        private var viewport = Viewport()
        private val pontoGrade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFD4DA.toInt() }

        fun quantidade() = tracos.size

        fun adicionar(novos: Collection<Stroke>) {
            tracos += novos
            invalidate()
        }

        fun desfazer() {
            if (tracos.isNotEmpty()) tracos.removeAt(tracos.lastIndex)
            invalidate()
        }

        fun limpar() {
            tracos.clear()
            invalidate()
        }

        fun definirMatriz(nova: Matrix, vp: Viewport) {
            matriz.set(nova)
            viewport = vp
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            desenharGrade(canvas)
            canvas.save()
            canvas.concat(matriz)
            for (t in tracos) renderizador.draw(canvas, t, matriz)
            canvas.restore()
        }

        private fun desenharGrade(canvas: Canvas) {
            // Passo da grade no mundo dobra até os pontos ficarem a pelo menos 24 px na tela.
            var passo = 40f
            while (passo * viewport.escala < 24f) passo *= 2f
            val x0 = kotlin.math.floor(viewport.paraMundoX(0f) / passo) * passo
            val y0 = kotlin.math.floor(viewport.paraMundoY(0f) / passo) * passo
            val x1 = viewport.paraMundoX(width.toFloat())
            val y1 = viewport.paraMundoY(height.toFloat())
            var y = y0
            while (y <= y1) {
                var x = x0
                while (x <= x1) {
                    canvas.drawCircle(viewport.paraTelaX(x), viewport.paraTelaY(y), 2f, pontoGrade)
                    x += passo
                }
                y += passo
            }
        }
    }
}

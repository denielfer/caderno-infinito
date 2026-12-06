package br.caderno.tela

import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import androidx.ink.strokes.StrokeInputBatch
import br.caderno.Pinceis
import br.caderno.modelo.Entradas
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Traco

/** Conversão entre as amostras do modelo ([Entradas]) e os traços do Jetpack Ink. */
object Tinta {
    fun entradasDe(batch: StrokeInputBatch): Entradas {
        val n = batch.size
        val temP = batch.hasPressure()
        val temI = batch.hasTilt()
        val temO = batch.hasOrientation()
        val xs = FloatArray(n); val ys = FloatArray(n); val ts = LongArray(n)
        val ps = if (temP) FloatArray(n) else null
        val inc = if (temI) FloatArray(n) else null
        val ori = if (temO) FloatArray(n) else null
        val s = StrokeInput()
        for (i in 0 until n) {
            batch.populate(i, s)
            xs[i] = s.x; ys[i] = s.y; ts[i] = s.elapsedTimeMillis
            ps?.set(i, s.pressure); inc?.set(i, s.tiltRadians); ori?.set(i, s.orientationRadians)
        }
        val primeiro = if (n > 0) batch.get(0) else StrokeInput()
        val ferramenta = when (primeiro.toolType) {
            InputToolType.STYLUS -> Entradas.FERRAMENTA_CANETA
            InputToolType.TOUCH -> Entradas.FERRAMENTA_DEDO
            InputToolType.MOUSE -> Entradas.FERRAMENTA_MOUSE
            else -> Entradas.FERRAMENTA_DESCONHECIDA
        }
        val unidade = if (batch.hasStrokeUnitLength()) primeiro.strokeUnitLengthCm else Float.NaN
        // A semente de ruído só importa para pincéis com ruído, que o app não usa.
        return Entradas(xs, ys, ts, ps, inc, ori, ferramenta, unidade, 0)
    }

    fun batchDe(e: Entradas): MutableStrokeInputBatch {
        val tipo = when (e.ferramenta) {
            Entradas.FERRAMENTA_CANETA -> InputToolType.STYLUS
            Entradas.FERRAMENTA_DEDO -> InputToolType.TOUCH
            Entradas.FERRAMENTA_MOUSE -> InputToolType.MOUSE
            else -> InputToolType.UNKNOWN
        }
        val unidade = if (e.unidadeCm.isNaN()) StrokeInput.NO_STROKE_UNIT_LENGTH else e.unidadeCm
        val b = MutableStrokeInputBatch()
        for (i in 0 until e.tamanho) {
            b.add(
                tipo, e.xs[i], e.ys[i], e.tempos[i], unidade,
                e.pressoes?.get(i) ?: StrokeInput.NO_PRESSURE,
                e.inclinacoes?.get(i) ?: StrokeInput.NO_TILT,
                e.orientacoes?.get(i) ?: StrokeInput.NO_ORIENTATION,
            )
        }
        return b
    }

    fun stroke(t: Traco): Stroke = Stroke(Pinceis.brush(t.estilo, t.props.cor), batchDe(t.entradas))
}

/**
 * Traços do Ink já montados (a malha custa caro), por elemento. Recolorir reaproveita a malha.
 * Usado na thread principal; [preparar] roda no carregamento e [prepararEmFundo] na thread
 * própria dele, por isso o mapa é concorrente (o fundo só acrescenta, nunca troca).
 */
class CacheTinta {
    private val strokes = java.util.concurrent.ConcurrentHashMap<IdElemento, Stroke>()
    /** Apagados na tela: o fundo não os traz de volta. */
    private val removidos: MutableSet<IdElemento> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    @Volatile private var parado = false
    private var fundo: java.util.concurrent.ExecutorService? = null

    operator fun get(t: Traco): Stroke? {
        val atual = strokes[t.id]
        if (atual != null) {
            if (atual.brush.colorIntArgb == t.props.cor) return atual
            val nova = atual.copy(atual.brush.copyWithColorIntArgb(t.props.cor))
            strokes[t.id] = nova
            return nova
        }
        val nova = try { Tinta.stroke(t) } catch (_: IllegalArgumentException) { return null }
        strokes[t.id] = nova
        return nova
    }

    fun colocar(id: IdElemento, s: Stroke) { strokes[id] = s }

    fun remover(id: IdElemento) {
        removidos += id
        strokes.remove(id)
    }

    fun preparar(t: Traco) { get(t) }

    /**
     * Monta, numa thread de baixa prioridade e na ordem dada, as malhas que o carregamento
     * deixou para depois (fora da tela), para que navegar até elas não trave a tela.
     */
    fun prepararEmFundo(tracos: List<Traco>) {
        if (tracos.isEmpty() || parado) return
        val ex = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "malhas").apply { priority = Thread.MIN_PRIORITY }
        }
        fundo = ex
        ex.execute {
            for (t in tracos) {
                if (parado) break
                if (strokes.containsKey(t.id) || t.id in removidos) continue
                val s = try { Tinta.stroke(t) } catch (_: IllegalArgumentException) { continue }
                strokes.putIfAbsent(t.id, s)
            }
        }
        ex.shutdown()
    }

    /** Outro caderno abriu: o fundo para no próximo traço. */
    fun parar() {
        parado = true
        fundo?.shutdownNow()
    }

    fun limpar() = strokes.clear()
}

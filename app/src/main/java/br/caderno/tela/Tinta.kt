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
 * Só usado na thread principal, exceto [preparar] no carregamento (antes de a tela ver o cache).
 */
class CacheTinta {
    private val strokes = HashMap<IdElemento, Stroke>()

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

    fun remover(id: IdElemento) { strokes.remove(id) }

    fun preparar(t: Traco) { get(t) }

    fun limpar() = strokes.clear()
}

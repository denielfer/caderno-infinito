package br.caderno

/**
 * Câmera do canvas infinito: tela = mundo * escala + deslocamento.
 * [base] é a escala de 100% (no app, a densidade da tela: 1 unidade do mundo = 1 dp),
 * e os limites de zoom são relativos a ela.
 * Puro Kotlin (sem android.graphics) para poder ser testado na JVM.
 */
class Viewport(
    escala: Float = 1f,
    deslocX: Float = 0f,
    deslocY: Float = 0f,
    val base: Float = 1f,
) {
    var escala = escala
        private set
    var deslocX = deslocX
        private set
    var deslocY = deslocY
        private set

    /** Zoom relativo à base (1 = 100%). */
    val zoomRelativo get() = escala / base

    fun paraTelaX(x: Float) = x * escala + deslocX
    fun paraTelaY(y: Float) = y * escala + deslocY
    fun paraMundoX(x: Float) = (x - deslocX) / escala
    fun paraMundoY(y: Float) = (y - deslocY) / escala

    fun mover(dx: Float, dy: Float) {
        deslocX += dx
        deslocY += dy
    }

    /** Zoom mantendo fixo o ponto da tela (focoX, focoY), como numa pinça. */
    fun zoom(fator: Float, focoX: Float, focoY: Float) {
        if (!fator.isFinite() || fator <= 0f) return
        val nova = (escala * fator).coerceIn(ESCALA_MIN * base, ESCALA_MAX * base)
        val real = nova / escala
        deslocX = focoX - (focoX - deslocX) * real
        deslocY = focoY - (focoY - deslocY) * real
        escala = nova
    }

    fun reiniciar() {
        escala = base
        deslocX = 0f
        deslocY = 0f
    }

    fun definir(escala: Float, deslocX: Float, deslocY: Float) {
        if (!escala.isFinite() || escala <= 0f || !deslocX.isFinite() || !deslocY.isFinite()) return
        this.escala = escala.coerceIn(ESCALA_MIN * base, ESCALA_MAX * base)
        this.deslocX = deslocX
        this.deslocY = deslocY
    }

    companion object {
        const val ESCALA_MIN = 0.05f
        const val ESCALA_MAX = 10f
    }
}

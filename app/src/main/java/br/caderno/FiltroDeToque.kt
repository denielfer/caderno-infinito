package br.caderno

enum class Papel { DESENHO, NAVEGACAO, IGNORADO }

/**
 * Decide o que cada ponteiro faz: caneta desenha, dedo navega.
 * Enquanto a caneta está encostada, ou foi vista (encostada ou pairando) há pouco tempo,
 * qualquer toque de dedo é tratado como palma e ignorado.
 */
class FiltroDeToque(
    private val bloqueioAposCanetaMs: Long = 400,
    var mouseDesenha: Boolean = true,
) {
    var canetaEncostada = false
    private var canetaVistaEmMs: Long? = null

    fun canetaVista(agoraMs: Long) {
        canetaVistaEmMs = agoraMs
    }

    fun papel(ferramenta: Int, agoraMs: Long): Papel = when (ferramenta) {
        FERRAMENTA_CANETA, FERRAMENTA_BORRACHA -> Papel.DESENHO
        FERRAMENTA_MOUSE -> if (mouseDesenha) Papel.DESENHO else Papel.NAVEGACAO
        else -> if (canetaAtiva(agoraMs)) Papel.IGNORADO else Papel.NAVEGACAO
    }

    private fun canetaAtiva(agoraMs: Long): Boolean {
        if (canetaEncostada) return true
        val vista = canetaVistaEmMs ?: return false
        return agoraMs - vista in 0..bloqueioAposCanetaMs
    }

    companion object {
        // Mesmos valores de MotionEvent.TOOL_TYPE_*; repetidos aqui para o filtro rodar na JVM.
        const val FERRAMENTA_DEDO = 1
        const val FERRAMENTA_CANETA = 2
        const val FERRAMENTA_MOUSE = 3
        const val FERRAMENTA_BORRACHA = 4

        fun nome(ferramenta: Int) = when (ferramenta) {
            FERRAMENTA_DEDO -> "dedo"
            FERRAMENTA_CANETA -> "caneta"
            FERRAMENTA_MOUSE -> "mouse"
            FERRAMENTA_BORRACHA -> "borracha da caneta"
            else -> "desconhecida ($ferramenta)"
        }
    }
}

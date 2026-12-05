package br.caderno

import kotlin.math.hypot

data class Ponto(val x: Float, val y: Float)

/** Quanto mover e quanto dar zoom desde o último evento, com o foco do zoom na tela. */
data class Movimento(val dx: Float, val dy: Float, val fator: Float, val focoX: Float, val focoY: Float)

/**
 * Pan com um dedo e pan + pinça com dois ou mais: compara o centro e a abertura dos dedos
 * com os do evento anterior. Chame [reiniciar] sempre que o conjunto de dedos mudar.
 */
class GestoNavegacao {
    private var centroAnterior: Ponto? = null
    private var aberturaAnterior = 0f

    fun reiniciar() {
        centroAnterior = null
        aberturaAnterior = 0f
    }

    /** Devolve null no primeiro evento depois de [reiniciar] (só guarda a referência). */
    fun atualizar(pontos: List<Ponto>): Movimento? {
        if (pontos.isEmpty()) {
            reiniciar()
            return null
        }
        val cx = pontos.sumOf { it.x.toDouble() }.toFloat() / pontos.size
        val cy = pontos.sumOf { it.y.toDouble() }.toFloat() / pontos.size
        val abertura = if (pontos.size >= 2) {
            pontos.sumOf { hypot((it.x - cx).toDouble(), (it.y - cy).toDouble()) }.toFloat() / pontos.size
        } else {
            0f
        }

        val anterior = centroAnterior
        val aberturaAntes = aberturaAnterior
        centroAnterior = Ponto(cx, cy)
        aberturaAnterior = abertura
        if (anterior == null) return null

        val fator = if (pontos.size >= 2 && aberturaAntes > ABERTURA_MINIMA && abertura > ABERTURA_MINIMA) {
            abertura / aberturaAntes
        } else {
            1f
        }
        return Movimento(cx - anterior.x, cy - anterior.y, fator, cx, cy)
    }

    private companion object {
        /** Dedos quase encostados dão uma razão instável; abaixo disso não aplica zoom. */
        const val ABERTURA_MINIMA = 4f
    }
}

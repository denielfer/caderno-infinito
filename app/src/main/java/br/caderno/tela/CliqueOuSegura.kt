package br.caderno.tela

import br.caderno.modelo.TipoPincel

/**
 * Separa clique de segurar num botão da caneta (os de cima e de baixo). Kotlin puro (testado na JVM).
 * Tempos em ms do mesmo relógio (no app, uptimeMillis, o dos KeyEvent/MotionEvent).
 *
 * - Soltou antes de [limiteMs]: [Resultado.CLIQUE].
 * - Passou de [limiteMs] ainda apertado: [verificar] devolve true uma vez (o app chama no prazo,
 *   por um postDelayed), e soltar depois não faz nada.
 * - Se o prazo passou e ninguém verificou (o aviso atrasou), soltar devolve [Resultado.SEGUROU].
 */
class CliqueOuSegura(val limiteMs: Long = LIMITE_MS) {
    enum class Resultado { NADA, CLIQUE, SEGUROU }

    private var apertadoEm = -1L
    private var segurou = false

    val apertado get() = apertadoEm >= 0

    fun apertar(t: Long) {
        apertadoEm = t
        segurou = false
    }

    /** True uma única vez, quando o botão passa a contar como segurado. */
    fun verificar(t: Long): Boolean {
        if (apertadoEm < 0 || segurou || t - apertadoEm < limiteMs) return false
        segurou = true
        return true
    }

    fun soltar(t: Long): Resultado {
        if (apertadoEm < 0) return Resultado.NADA
        val r = when {
            segurou -> Resultado.NADA
            t - apertadoEm < limiteMs -> Resultado.CLIQUE
            else -> Resultado.SEGUROU
        }
        cancelar()
        return r
    }

    fun cancelar() {
        apertadoEm = -1L
        segurou = false
    }

    companion object {
        const val LIMITE_MS = 350L

        /** Os pincéis que o clique dos botões percorre, nesta ordem (o Marcador fica de fora). */
        val CICLO = listOf(TipoPincel.CANETA, TipoPincel.MARCA_TEXTO, TipoPincel.LAPIS)

        /**
         * O pincel seguinte ([passo] = 1) ou anterior (-1) no [CICLO], dando a volta. Partindo de um
         * pincel fora do ciclo, vai para o vizinho dele na ordem de [TipoPincel].
         */
        fun pincelVizinho(atual: TipoPincel, passo: Int): TipoPincel {
            val i = CICLO.indexOf(atual)
            if (i >= 0) return CICLO[Math.floorMod(i + passo, CICLO.size)]
            val todos = TipoPincel.entries
            var j = atual.ordinal
            repeat(todos.size) {
                j = Math.floorMod(j + passo, todos.size)
                if (todos[j] in CICLO) return todos[j]
            }
            return CICLO.first()
        }
    }
}

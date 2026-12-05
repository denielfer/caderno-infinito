package br.caderno.tela

import kotlin.math.ln
import kotlin.math.pow

/**
 * O botão 3 da caneta (o curto da Xiaomi Focus Pen):
 * - clique rápido, sem mexer: [Resultado.CLIQUE] (entra no Selecionar);
 * - segurado, mexendo a ponta para cima ou para baixo: ajusta o tamanho da ferramenta atual,
 *   em escala proporcional (subir [DP_POR_DOBRO] dobra; descer o mesmo tanto divide por 2).
 * Kotlin puro (testado na JVM). Posições em pixels da tela; [densidade] converte para dp.
 */
class GestoBotaoTres(private val densidade: Float) {
    enum class Resultado { NADA, CLIQUE }

    var ajustando = false
        private set
    var apertado = false
        private set

    private var yInicial = Float.NaN
    private var valorInicial = 0f
    private var faixa: ClosedFloatingPointRange<Float> = 0f..1f

    /** Valor atual do ajuste (só vale enquanto [ajustando]). */
    var valor = 0f
        private set

    /**
     * Botão apertado com a ponta em [y] (NaN se a caneta não está pairando: aí espera o primeiro
     * movimento para ter a referência). [atual] é o tamanho de agora, dentro de [faixa].
     */
    fun apertar(y: Float, atual: Float, faixa: ClosedFloatingPointRange<Float>) {
        apertado = true
        ajustando = false
        yInicial = y
        this.faixa = faixa
        valorInicial = atual.coerceIn(faixa)
        valor = valorInicial
    }

    /** A ponta se moveu (pairando) para [y]. Devolve true se o valor mudou. */
    fun mover(y: Float): Boolean {
        if (!apertado) return false
        if (yInicial.isNaN()) { yInicial = y; return false }
        val dyDp = (y - yInicial) / densidade
        if (!ajustando) {
            if (kotlin.math.abs(dyDp) < LIMIAR_DP) return false
            ajustando = true
            // Começa a contar a partir do limiar, para não dar um salto ao entrar no ajuste.
            yInicial += LIMIAR_DP * densidade * kotlin.math.sign(dyDp)
            return mover(y)
        }
        val novo = valorPara(valorInicial, (y - yInicial) / densidade, faixa)
        if (novo == valor) return false
        valor = novo
        return true
    }

    /** Botão solto depois de [duracaoMs] apertado. */
    fun soltar(duracaoMs: Long): Resultado {
        if (!apertado) return Resultado.NADA
        apertado = false
        val eraAjuste = ajustando
        ajustando = false
        return if (!eraAjuste && duracaoMs < CLIQUE_MS) Resultado.CLIQUE else Resultado.NADA
    }

    fun cancelar() {
        apertado = false
        ajustando = false
    }

    companion object {
        const val CLIQUE_MS = 350L
        const val LIMIAR_DP = 4f
        const val DP_POR_DOBRO = 40f

        /** Para cima (dy negativo) aumenta. */
        fun valorPara(inicial: Float, dyDp: Float, faixa: ClosedFloatingPointRange<Float>): Float =
            (inicial * 2f.pow(-dyDp / DP_POR_DOBRO)).coerceIn(faixa)

        /** Posição (0 embaixo, 1 em cima) de [v] no deslizador, em escala logarítmica. */
        fun fracao(v: Float, faixa: ClosedFloatingPointRange<Float>): Float {
            val a = ln(faixa.start); val b = ln(faixa.endInclusive)
            if (b <= a) return 0f
            return ((ln(v.coerceIn(faixa)) - a) / (b - a)).coerceIn(0f, 1f)
        }
    }
}

package br.caderno.ui

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Os tons de uma cor do anel (as sub-cores): mesma matiz e saturação (HSL), do mais claro ao
 * mais escuro, com a própria cor no meio da fileira. Uma cor já muito clara ou muito escura
 * não tem para onde ir de um dos lados, então os tons vão todos para o outro (o preto fica no
 * fim da fileira, o branco no começo) e nenhum tom se repete.
 */
object TonsDeCor {
    const val QUANTIDADE = 7

    /** O tom mais claro e o mais escuro (luminosidade HSL). */
    const val CLARO_MAX = 0.95f
    const val ESCURO_MIN = 0.12f

    /** [cores] do mais claro ao mais escuro; [original] é a posição da própria cor. */
    class Tons(val cores: List<Int>, val original: Int)

    fun gerar(cor: Int): Tons {
        val hsl = argbParaHsl(cor)
        val h = hsl[0]
        val s = hsl[1]
        val l = hsl[2]
        val lc = l.coerceIn(ESCURO_MIN, CLARO_MAX)
        val lados = QUANTIDADE - 1
        val claros = (lados * (CLARO_MAX - lc) / (CLARO_MAX - ESCURO_MIN)).roundToInt().coerceIn(0, lados)
        val escuros = lados - claros
        val lista = ArrayList<Int>(QUANTIDADE)
        for (k in 0 until claros) {
            val f = (claros - k).toFloat() / claros
            lista += hslParaArgb(h, s, l + (CLARO_MAX - l) * f)
        }
        lista += cor or OPACO
        for (k in 1..escuros) {
            val f = k.toFloat() / escuros
            lista += hslParaArgb(h, s, l - (l - ESCURO_MIN) * f)
        }
        return Tons(lista, claros)
    }

    /** ARGB (alfa ignorado) para [h (graus), s, l], em HSL. Sem matiz definido (cinzas), h = s = 0. */
    fun argbParaHsl(cor: Int): FloatArray {
        val r = ((cor shr 16) and 0xFF) / 255f
        val g = ((cor shr 8) and 0xFF) / 255f
        val b = (cor and 0xFF) / 255f
        val maior = max(r, max(g, b))
        val menor = min(r, min(g, b))
        val d = maior - menor
        val l = (maior + menor) / 2f
        val s = if (d <= 0f) 0f else d / (1f - abs(2f * l - 1f))
        var h = when {
            d <= 0f -> 0f
            maior == r -> 60f * (((g - b) / d) % 6f)
            maior == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        if (h < 0f) h += 360f
        return floatArrayOf(h, s.coerceIn(0f, 1f), l)
    }

    /** HSL (h em graus, s e l em 0..1) para ARGB opaco. */
    fun hslParaArgb(h: Float, s: Float, l: Float): Int {
        val ll = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * ll - 1f)) * s.coerceIn(0f, 1f)
        val hh = ((h % 360f) + 360f) % 360f / 60f
        val x = c * (1f - abs(hh % 2f - 1f))
        val m = ll - c / 2f
        val (r, g, b) = when (floor(hh).toInt() % 6) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return OPACO or (canal(r + m) shl 16) or (canal(g + m) shl 8) or canal(b + m)
    }

    private fun canal(v: Float) = (v * 255f).roundToInt().coerceIn(0, 255)

    private const val OPACO = 0xFF shl 24
}

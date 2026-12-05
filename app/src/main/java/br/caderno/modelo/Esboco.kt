package br.caderno.modelo

import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Desenho simplificado (esboço) de um traço, para quando ele aparece pequeno: zoom muito
 * afastado e miniaturas das camadas. Em vez da malha do Ink, uma linha só com a espessura e a
 * opacidade médias do traço. Geometria pura, sem Android.
 */
object Esboco {
    /** Pressão média normalizada (0..1) do traço; 1 sem pressão. */
    fun pressaoMedia(t: Traco): Float {
        val e = t.entradas
        val ps = e.pressoes ?: return -1f
        if (e.tamanho == 0) return -1f
        var soma = 0.0
        for (i in 0 until e.tamanho) soma += ps[i]
        return (soma / e.tamanho).toFloat()
    }

    /** Espessura do esboço, nas coordenadas locais do traço. */
    fun largura(t: Traco): Float = 2f * t.estilo.meiaLargura(pressaoMedia(t))

    /** Cor (com alfa) do esboço: a do traço, com a opacidade que o pincel dá na pressão média. */
    fun cor(t: Traco): Int {
        val c = t.props.cor
        val mult = when (t.estilo.tipo) {
            TipoPincel.LAPIS -> {
                val p = pressaoMedia(t)
                val n = if (p < 0f || t.estilo.pressaoMaxima <= 0f) 1f else (p / t.estilo.pressaoMaxima).coerceIn(0f, 1f)
                LAPIS_OPACIDADE_MIN + (1f - LAPIS_OPACIDADE_MIN) * n
            }
            TipoPincel.LAPIS_SEM_PRESSAO -> LAPIS_SEM_PRESSAO_OPACIDADE
            else -> 1f
        }
        if (mult >= 1f) return c
        val alfa = ((c ushr 24) * mult).roundToInt().coerceIn(0, 255)
        return (c and 0x00FFFFFF) or (alfa shl 24)
    }

    /**
     * Índices das amostras que sobram ao descartar as que ficam a menos de [distMin] da última
     * mantida (a primeira e a última sempre ficam). Em [saida]; devolve quantas.
     */
    fun decimar(xs: FloatArray, ys: FloatArray, n: Int, distMin: Float, saida: IntArray): Int {
        if (n <= 0) return 0
        var k = 0
        saida[k++] = 0
        if (n == 1) return k
        val d2 = distMin * distMin
        var ux = xs[0]; var uy = ys[0]
        for (i in 1 until n - 1) {
            val dx = xs[i] - ux; val dy = ys[i] - uy
            if (dx * dx + dy * dy >= d2) {
                saida[k++] = i
                ux = xs[i]; uy = ys[i]
            }
        }
        saida[k++] = n - 1
        return k
    }
}

/**
 * Níveis de detalhe da tela. Com o zoom muito afastado ([escala] em pixels por unidade do mundo
 * abaixo de [LIMIAR_ENTRA]), os blocos viram imagens de [LADO_PX] pixels desenhadas em segundo
 * plano: um bloco do nível k cobre [TAM_BASE] * 2^k unidades do mundo.
 */
object NivelDetalhe {
    const val TAM_BASE = 1024f
    const val LADO_PX = 512

    /** Abaixo disto (px por unidade) entra no modo de imagens... */
    const val LIMIAR_ENTRA = 0.5f

    /** ...e só volta aos vetores acima disto (folga para não ficar alternando). */
    const val LIMIAR_SAI = 0.56f

    /** O máximo de níveis (k vai de 0 a MAX_NIVEL). */
    const val MAX_NIVEL = 8

    /** Continua (ou passa a ficar) no modo de imagens, dado se já estava nele. */
    fun usarImagens(escala: Float, jaUsando: Boolean): Boolean =
        if (jaUsando) escala <= LIMIAR_SAI else escala < LIMIAR_ENTRA

    /**
     * O nível para a [escala]: o maior k cujo bloco ainda tem pelo menos uns 3/4 de pixel da
     * imagem por pixel da tela.
     */
    fun nivel(escala: Float): Int {
        if (!(escala > 0f)) return MAX_NIVEL
        val razao = LADO_PX / (0.75f * escala * TAM_BASE)
        if (razao < 2f) return 0
        return floor(ln(razao.toDouble()) / ln(2.0)).toInt().coerceIn(0, MAX_NIVEL)
    }

    fun tamanho(nivel: Int) = TAM_BASE * (1 shl nivel)

    fun bloco(v: Float, nivel: Int): Int = floor(v / tamanho(nivel)).toDouble().coerceIn(-1e8, 1e8).toInt()

    fun area(nivel: Int, tx: Int, ty: Int): Retangulo {
        val t = tamanho(nivel)
        return Retangulo(tx * t, ty * t, (tx + 1) * t, (ty + 1) * t)
    }

    /** Chave única de (nível, bloco x, bloco y). */
    fun chave(nivel: Int, tx: Int, ty: Int): Long =
        (nivel.toLong() shl 58) or ((tx.toLong() and 0x1FFFFFFFL) shl 29) or (ty.toLong() and 0x1FFFFFFFL)

    /** Pixels por unidade do mundo na imagem de um bloco do [nivel]. */
    fun pxPorUnidade(nivel: Int) = LADO_PX / tamanho(nivel)
}

/**
 * Ordem em que os blocos que só precisam ser regravados pela qualidade (o zoom mudou) são
 * refeitos: do mais perto do centro da tela para fora.
 */
object OrdemRegravacao {
    fun porDistancia(centros: List<Pair<Float, Float>>, cx: Float, cy: Float): List<Int> =
        centros.indices.sortedBy { i ->
            val (x, y) = centros[i]
            (x - cx) * (x - cx) + (y - cy) * (y - cy)
        }
}

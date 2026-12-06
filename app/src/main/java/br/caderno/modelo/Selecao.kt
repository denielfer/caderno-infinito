package br.caderno.modelo

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

enum class Alca { MOVER, CANTO_NO, CANTO_NE, CANTO_SE, CANTO_SO, LADO_N, LADO_L, LADO_S, LADO_O, GIRAR }

/**
 * Seleção do laço: os elementos e a caixa que os contém no momento da seleção ([caixa], no
 * mundo). [transformacao] acumula o que já foi aplicado desde então, para a caixa girar e
 * crescer junto com os traços. Os cantos redimensionam mantendo a proporção; os meios dos lados
 * ([lados]), só na largura ou só na altura, ao longo dos eixos da própria caixa (girada ou não).
 */
class Selecao(
    val ids: List<IdElemento>,
    val caixa: Retangulo,
    val lados: Boolean = true,
    /**
     * Só os meios da esquerda e da direita, e eles mudam a largura em que o texto quebra (uma
     * caixa de texto sozinha) em vez de esticar.
     */
    val soLargura: Boolean = false,
) {
    var transformacao: Afim = Afim.IDENTIDADE

    /** Cantos da caixa transformada: NO, NE, SE, SO (x, y alternados). */
    fun cantos(tr: Afim = transformacao): FloatArray {
        val c = caixa
        val px = floatArrayOf(c.esq, c.dir, c.dir, c.esq)
        val py = floatArrayOf(c.topo, c.topo, c.base, c.base)
        return FloatArray(8) { i -> if (i % 2 == 0) tr.x(px[i / 2], py[i / 2]) else tr.y(px[i / 2], py[i / 2]) }
    }

    /** Meios dos lados da caixa transformada: N, L, S, O (x, y alternados). */
    fun meiosDosLados(tr: Afim = transformacao): FloatArray {
        val k = cantos(tr)
        return FloatArray(8) { i ->
            val lado = i / 2
            val eixo = i % 2
            (k[2 * lado + eixo] + k[2 * ((lado + 1) % 4) + eixo]) / 2f
        }
    }

    fun centro(tr: Afim = transformacao) = floatArrayOf(tr.x(caixa.centroX, caixa.centroY), tr.y(caixa.centroX, caixa.centroY))

    /** Ponto da alça de girar: acima do meio do lado de cima, a [distancia] dele (no mundo). */
    fun pontoGiro(distancia: Float, tr: Afim = transformacao): FloatArray {
        val k = cantos(tr)
        val mx = (k[0] + k[2]) / 2f
        val my = (k[1] + k[3]) / 2f
        val c = centro(tr)
        var dx = mx - c[0]
        var dy = my - c[1]
        val n = hypot(dx, dy)
        if (n < 1e-6f) { dx = 0f; dy = -1f } else { dx /= n; dy /= n }
        return floatArrayOf(mx + dx * distancia, my + dy * distancia)
    }

    /** Qual alça está em (x, y) no mundo, ou null se fora da seleção. */
    fun alcaEm(x: Float, y: Float, tolerancia: Float, distanciaGiro: Float): Alca? {
        val g = pontoGiro(distanciaGiro)
        if (hypot(x - g[0], y - g[1]) <= tolerancia) return Alca.GIRAR
        val k = cantos()
        val alcas = arrayOf(Alca.CANTO_NO, Alca.CANTO_NE, Alca.CANTO_SE, Alca.CANTO_SO)
        if (soLargura) {
            // Caixa de texto de uma linha: os meios ficam colados nos cantos, então vale o mais perto.
            val m = meiosDosLados()
            var melhor: Alca? = null
            var dMelhor = tolerancia
            for (i in 0 until 4) {
                val d = hypot(x - k[2 * i], y - k[2 * i + 1])
                if (d <= dMelhor) { dMelhor = d; melhor = alcas[i] }
            }
            for (i in intArrayOf(1, 3)) {
                val d = hypot(x - m[2 * i], y - m[2 * i + 1])
                if (d <= dMelhor) { dMelhor = d; melhor = if (i == 1) Alca.LADO_L else Alca.LADO_O }
            }
            if (melhor != null) return melhor
            return if (Geo.dentroDoPoligono(x, y, k)) Alca.MOVER else null
        }
        for (i in 0 until 4) if (hypot(x - k[2 * i], y - k[2 * i + 1]) <= tolerancia) return alcas[i]
        if (lados) {
            val m = meiosDosLados()
            val ladosAlca = arrayOf(Alca.LADO_N, Alca.LADO_L, Alca.LADO_S, Alca.LADO_O)
            for (i in 0 until 4) {
                if (hypot(x - m[2 * i], y - m[2 * i + 1]) <= tolerancia) return ladosAlca[i]
            }
        }
        if (Geo.dentroDoPoligono(x, y, k)) return Alca.MOVER
        return null
    }

    /**
     * Transformação do arrasto de [alca] de (x0, y0) até (x1, y1), relativa à transformação
     * [inicial] (a do começo do arrasto). Aplicar: delta.apos(inicial).
     */
    fun delta(alca: Alca, inicial: Afim, x0: Float, y0: Float, x1: Float, y1: Float): Afim {
        return when (alca) {
            Alca.MOVER -> Afim.translacao(x1 - x0, y1 - y0)
            Alca.GIRAR -> {
                val c = centro(inicial)
                val a = atan2(y1 - c[1], x1 - c[0]) - atan2(y0 - c[1], x0 - c[0])
                Afim.rotacao(a, c[0], c[1])
            }
            Alca.LADO_N, Alca.LADO_L, Alca.LADO_S, Alca.LADO_O -> {
                // Nas coordenadas da caixa original, estica num eixo com o lado oposto parado; depois
                // volta para o mundo: delta = inicial · E · inicial⁻¹ (então delta.apos(inicial) = inicial · E).
                val inv = inicial.inversa() ?: return Afim.IDENTIDADE
                val c = caixa
                val horizontal = alca == Alca.LADO_L || alca == Alca.LADO_O
                val fixo = when (alca) {
                    Alca.LADO_L -> c.esq
                    Alca.LADO_O -> c.dir
                    Alca.LADO_S -> c.topo
                    else -> c.base
                }
                val p0 = if (horizontal) inv.x(x0, y0) else inv.y(x0, y0)
                val p1 = if (horizontal) inv.x(x1, y1) else inv.y(x1, y1)
                val d0 = p0 - fixo
                if (kotlin.math.abs(d0) < 1e-3f) return Afim.IDENTIDADE
                val s = max((p1 - fixo) / d0, ESCALA_MIN)
                val estica = if (horizontal) Afim(a = s, e = fixo * (1f - s)) else Afim(d = s, f = fixo * (1f - s))
                inicial.apos(estica.apos(inv))
            }
            else -> {
                val k = cantos(inicial)
                val oposto = when (alca) {
                    Alca.CANTO_NO -> 2
                    Alca.CANTO_NE -> 3
                    Alca.CANTO_SE -> 0
                    else -> 1
                }
                val ax = k[2 * oposto]
                val ay = k[2 * oposto + 1]
                val d0 = hypot(x0 - ax, y0 - ay)
                if (d0 < 1e-3f) return Afim.IDENTIDADE
                val s = max(hypot(x1 - ax, y1 - ay) / d0, ESCALA_MIN)
                Afim.escala(s, ax, ay)
            }
        }
    }

    companion object {
        const val ESCALA_MIN = 0.05f

        fun de(cena: Cena, ids: List<IdElemento>): Selecao? {
            if (ids.isEmpty()) return null
            var caixa = Retangulo.VAZIO
            for (id in ids) cena.elemento(id)?.takeIf { it.visivel }?.let { caixa = caixa.uniao(it.limitesMundo) }
            if (caixa.vazio) return null
            // Uma caixa de texto sozinha: os lados mudam a largura da linha.
            if (ids.size == 1 && cena.elemento(ids[0]) is CaixaTexto) return Selecao(ids, caixa, lados = true, soLargura = true)
            // Um visualizador de PDF esticado deformaria as páginas: com ele, só os cantos.
            return Selecao(ids, caixa, lados = ids.none { cena.elemento(it) is Visor })
        }
    }
}

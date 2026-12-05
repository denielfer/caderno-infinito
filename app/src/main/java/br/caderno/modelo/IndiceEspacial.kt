package br.caderno.modelo

import kotlin.math.floor

/**
 * Grade uniforme de células: cada elemento entra em todas as células que a sua caixa toca.
 * Consultar uma área custa só as células dela, não o total de traços. Elementos enormes
 * (mais de [MAX_CELULAS] células) ficam numa lista à parte, sempre devolvida.
 */
class IndiceEspacial<K : Any>(private val tamanhoCelula: Float = 256f) {
    private val celulas = HashMap<Long, MutableSet<K>>()
    private val caixas = HashMap<K, Retangulo>()
    private val grandes = HashSet<K>()

    val tamanho get() = caixas.size

    fun limites(chave: K): Retangulo? = caixas[chave]

    fun inserir(chave: K, caixa: Retangulo) {
        remover(chave)
        if (caixa.vazio) return
        caixas[chave] = caixa
        val (cx0, cy0, cx1, cy1) = faixa(caixa)
        if ((cx1 - cx0 + 1).toLong() * (cy1 - cy0 + 1) > MAX_CELULAS) {
            grandes += chave
            return
        }
        for (cy in cy0..cy1) for (cx in cx0..cx1) celulas.getOrPut(chaveCelula(cx, cy)) { HashSet() } += chave
    }

    fun remover(chave: K) {
        val caixa = caixas.remove(chave) ?: return
        if (grandes.remove(chave)) return
        val (cx0, cy0, cx1, cy1) = faixa(caixa)
        for (cy in cy0..cy1) for (cx in cx0..cx1) {
            val k = chaveCelula(cx, cy)
            val s = celulas[k] ?: continue
            s -= chave
            if (s.isEmpty()) celulas.remove(k)
        }
    }

    fun limpar() {
        celulas.clear(); caixas.clear(); grandes.clear()
    }

    /** Elementos cuja caixa intersecta [area]. */
    fun consultar(area: Retangulo): Set<K> {
        if (area.vazio) return emptySet()
        val saida = HashSet<K>()
        for (k in grandes) if (caixas[k]!!.intersecta(area)) saida += k
        val (cx0, cy0, cx1, cy1) = faixa(area)
        val nCelulas = (cx1 - cx0 + 1).toLong() * (cy1 - cy0 + 1)
        if (nCelulas > celulas.size) {
            // Área maior que o conteúdo (zoom muito afastado): mais barato varrer as caixas.
            for ((k, c) in caixas) if (c.intersecta(area)) saida += k
            return saida
        }
        for (cy in cy0..cy1) for (cx in cx0..cx1) {
            val s = celulas[chaveCelula(cx, cy)] ?: continue
            for (k in s) if (k !in saida && caixas[k]!!.intersecta(area)) saida += k
        }
        return saida
    }

    private data class Faixa(val cx0: Int, val cy0: Int, val cx1: Int, val cy1: Int)

    private fun faixa(r: Retangulo) = Faixa(
        celula(r.esq), celula(r.topo), celula(r.dir), celula(r.base),
    )

    private fun celula(v: Float): Int = floor(v / tamanhoCelula).toDouble().coerceIn(-1e9, 1e9).toInt()

    private fun chaveCelula(cx: Int, cy: Int) = (cx.toLong() shl 32) or (cy.toLong() and 0xffffffffL)

    companion object {
        const val MAX_CELULAS = 4096L
    }
}

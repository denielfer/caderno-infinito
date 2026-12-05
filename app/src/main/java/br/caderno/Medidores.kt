package br.caderno

/** Amostras por segundo da caneta, contando também as amostras históricas de cada evento. */
class MedidorTaxa(private val janelaMs: Long = 1000) {
    private val registros = ArrayDeque<Pair<Long, Int>>()

    fun registrar(agoraMs: Long, amostras: Int) {
        registros.addLast(agoraMs to amostras)
        descartarAntigos(agoraMs)
    }

    fun hz(agoraMs: Long): Int {
        descartarAntigos(agoraMs)
        if (registros.isEmpty()) return 0
        val total = registros.sumOf { it.second }
        return (total * 1000L / janelaMs).toInt()
    }

    fun limpar() = registros.clear()

    private fun descartarAntigos(agoraMs: Long) {
        while (registros.isNotEmpty() && agoraMs - registros.first().first >= janelaMs) registros.removeFirst()
    }
}

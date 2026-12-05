package br.caderno.ui

/**
 * De onde se saiu ao seguir links, para o Voltar retornar ao caderno e ao lugar de antes.
 * Kotlin puro (testado na JVM). Só vale enquanto o app está aberto.
 */
class HistoricoVisitas(private val limite: Int = 50) {
    /** Um caderno e a posição da tela nele ([CanvasCaderno.estadoViewport]). */
    class Visita(val caderno: String, val vista: FloatArray)

    private val pilha = ArrayDeque<Visita>()

    val vazio get() = pilha.isEmpty()
    val tamanho get() = pilha.size

    fun empilhar(v: Visita) {
        pilha.addLast(v)
        while (pilha.size > limite) pilha.removeFirst()
    }

    /**
     * Tira e devolve a visita mais recente cujo caderno ainda [valido] (não foi para a Lixeira
     * nem apagado); as que não valem mais são descartadas. Null se não sobrou nenhuma.
     */
    fun voltar(valido: (String) -> Boolean): Visita? {
        while (pilha.isNotEmpty()) {
            val v = pilha.removeLast()
            if (valido(v.caderno)) return v
        }
        return null
    }

    fun limpar() = pilha.clear()
}

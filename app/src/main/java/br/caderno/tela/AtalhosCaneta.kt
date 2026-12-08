package br.caderno.tela

import br.caderno.tela.BotoesCaneta.Botao

/**
 * O que cada botão da caneta faz ao clicar e ao segurar (escolhido em Ajustes). Kotlin puro
 * (testado na JVM).
 *
 * Algumas ações só fazem sentido segurando ([AcaoBotao.soSegurando]): o anel de cores (escolhe
 * a cor sob a ponta ao soltar) e o tamanho deslizando (subir/descer a ponta com o botão apertado).
 */
enum class AcaoBotao(val codigo: String, val rotulo: String, val soSegurando: Boolean = false) {
    NADA("nada", "Nada"),
    BORRACHA("borracha", "Borracha (liga/desliga)"),
    PROXIMO_PINCEL("pincel_seguinte", "Próximo pincel"),
    PINCEL_ANTERIOR("pincel_anterior", "Pincel anterior"),
    PROXIMO_TAMANHO("tamanho_seguinte", "Próximo tamanho da ponta"),
    SELECIONAR("selecionar", "Selecionar (liga/desliga)"),
    TEXTO("texto", "Texto (liga/desliga)"),
    DESFAZER("desfazer", "Desfazer"),
    REFAZER("refazer", "Refazer"),
    CORES("cores", "Anel de cores", soSegurando = true),
    TAMANHO_DESLIZANDO("tamanho_deslizando", "Tamanho subindo/descendo a ponta", soSegurando = true),
    ;

    companion object {
        val PARA_CLIQUE = entries.filter { !it.soSegurando }
        val PARA_SEGURAR = entries.toList()

        fun doCodigo(c: String?): AcaoBotao? = entries.firstOrNull { it.codigo == c }
    }
}

data class AtalhoBotao(val clique: AcaoBotao, val segurar: AcaoBotao) {
    fun codificar(): String = "${clique.codigo},${segurar.codigo}"

    companion object {
        /** Lê o que [codificar] gravou; qualquer parte inválida fica a de [padrao]. */
        fun decodificar(texto: String?, padrao: AtalhoBotao): AtalhoBotao {
            val partes = texto?.split(",") ?: return padrao
            val clique = AcaoBotao.doCodigo(partes.getOrNull(0))?.takeIf { !it.soSegurando } ?: padrao.clique
            val segurar = AcaoBotao.doCodigo(partes.getOrNull(1)) ?: padrao.segurar
            return AtalhoBotao(clique, segurar)
        }
    }
}

data class AtalhosCaneta(val porBotao: Map<Botao, AtalhoBotao>) {
    fun de(b: Botao): AtalhoBotao = porBotao[b] ?: PADRAO.getValue(b)

    fun com(b: Botao, atalho: AtalhoBotao): AtalhosCaneta = AtalhosCaneta(porBotao + (b to atalho))

    val ehPadrao get() = Botao.entries.all { de(it) == PADRAO.getValue(it) }

    companion object {
        /**
         * Padrão (pedido do usuário em 2026-12-05; atualizado em 2026-12-08):
         * - de baixo: clique liga/desliga a borracha; segurar liga/desliga o Texto;
         * - de cima: clique passa ao próximo tamanho da ponta; segurar abre o anel de cores;
         * - curto (3): clique liga/desliga o Selecionar; segurar e subir/descer muda o tamanho.
         */
        val PADRAO: Map<Botao, AtalhoBotao> = mapOf(
            Botao.PRIMARIO to AtalhoBotao(AcaoBotao.BORRACHA, AcaoBotao.TEXTO),
            Botao.SECUNDARIO to AtalhoBotao(AcaoBotao.PROXIMO_TAMANHO, AcaoBotao.CORES),
            Botao.TERCEIRO to AtalhoBotao(AcaoBotao.SELECIONAR, AcaoBotao.TAMANHO_DESLIZANDO),
        )

        val PADRAO_TODOS = AtalhosCaneta(PADRAO)

        fun chave(b: Botao) = "atalho_caneta_${b.name}"

        /** Lê de uma fonte chave → texto (as preferências do app). */
        fun ler(ler: (String) -> String?): AtalhosCaneta =
            AtalhosCaneta(Botao.entries.associateWith { AtalhoBotao.decodificar(ler(chave(it)), PADRAO.getValue(it)) })

        /** O índice seguinte entre os 3 atalhos de tamanho, dando a volta. */
        fun proximoIndiceTamanho(i: Int, quantos: Int = 3): Int = Math.floorMod(i + 1, quantos)
    }
}

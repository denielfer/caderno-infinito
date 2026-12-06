package br.caderno.modelo

/**
 * Como um cartão de link mostra o destino quando há imagem (a da página ou a foto do caderno ou
 * do lugar): a imagem e os dados (título, descrição, site), só a imagem, ou só os dados. Nos links
 * da web há ainda o "vivo": o cartão mostra a imagem e os dados e, ao ser tocado, toca o player do
 * site (ou abre a página) ali mesmo, por cima dele ([EmbedVivo]).
 *
 * Cada cartão pode ter a sua, no `Meta` `link.<id>.exibicao` (`<id>` como `<aparelho em hex>:<n>`):
 * `ambos`, `imagem`, `dados` ou `vivo`. Sem ela (ou vazia), vale o padrão escolhido em Ajustes.
 */
enum class ExibicaoLink(val codigo: String, val rotulo: String) {
    AMBOS("ambos", "Imagem e dados"),
    IMAGEM("imagem", "Só imagem"),
    DADOS("dados", "Só dados"),
    VIVO("vivo", "Vivo");

    companion object {
        fun ler(codigo: String?): ExibicaoLink? = entries.firstOrNull { it.codigo == codigo }

        fun chave(id: IdElemento) = "link.$id.exibicao"

        /** O id do link numa [chave], ou null se a chave for de outra coisa. */
        fun idDaChave(chave: String): IdElemento? {
            if (!chave.startsWith("link.") || !chave.endsWith(".exibicao")) return null
            return IdElemento.ler(chave.substring(5, chave.length - 9))
        }
    }
}

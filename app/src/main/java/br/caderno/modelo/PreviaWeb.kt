package br.caderno.modelo

import java.security.MessageDigest

/**
 * A prévia de uma página da web, mostrada no cartão de um link `web:`: título, descrição, nome do
 * site e, se houver, a imagem da página e o ícone do site (nomes de anexos do caderno).
 *
 * Fica gravada como `Meta` do caderno, uma chave por campo, `web.<h>.<campo>`, onde `<h>` são os
 * 16 primeiros dígitos hexadecimais do SHA-256 do endereço. Assim, dois cartões para o mesmo
 * endereço (ou um duplicado) usam a mesma prévia, e o registro `CriaLink` não muda.
 */
data class PreviaWeb(
    val titulo: String,
    val descricao: String = "",
    val site: String = "",
    /** Anexo com a imagem da página (og:image), ou null. */
    val imagem: String? = null,
    /** Anexo com o ícone do site, ou null. */
    val icone: String? = null,
) {
    companion object {
        const val TITULO = "titulo"
        const val DESCRICAO = "descricao"
        const val SITE = "site"
        const val IMAGEM = "imagem"
        const val ICONE = "icone"

        private const val PREFIXO = "web."
        private val CHAVE = Regex("web\\.([0-9a-f]{16})\\.[a-z]+")

        /** O `<h>` das chaves de [url]. */
        fun hash(url: String): String =
            MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
                .take(8).joinToString("") { "%02x".format(it) }

        fun chave(url: String, campo: String) = "$PREFIXO${hash(url)}.$campo"

        /** O `<h>` de uma chave de prévia; null se a chave for de outra coisa. */
        fun hashDaChave(chave: String): String? =
            if (chave.startsWith(PREFIXO)) CHAVE.matchEntire(chave)?.groupValues?.get(1) else null

        /** A prévia de [url] nos valores do caderno ([meta]); null se ainda não foi buscada. */
        fun ler(url: String, meta: (String) -> String?): PreviaWeb? {
            val h = hash(url)
            fun campo(c: String) = meta("$PREFIXO$h.$c")
            val titulo = campo(TITULO) ?: return null
            return PreviaWeb(
                titulo = titulo,
                descricao = campo(DESCRICAO).orEmpty(),
                site = campo(SITE).orEmpty(),
                imagem = campo(IMAGEM)?.takeIf { it.isNotEmpty() },
                icone = campo(ICONE)?.takeIf { it.isNotEmpty() },
            )
        }

        /**
         * Os pares (chave, valor) a gravar para [url]. O título vai por último: é ele que diz que a
         * prévia existe, então quem lê no meio da gravação nunca vê uma prévia pela metade.
         */
        fun valores(url: String, p: PreviaWeb): List<Pair<String, String>> = listOf(
            chave(url, DESCRICAO) to p.descricao,
            chave(url, SITE) to p.site,
            chave(url, IMAGEM) to p.imagem.orEmpty(),
            chave(url, ICONE) to p.icone.orEmpty(),
            chave(url, TITULO) to p.titulo,
        )
    }
}

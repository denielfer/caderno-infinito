package br.caderno.modelo

import java.util.Locale

/**
 * Para onde um link aponta. Gravado como texto no registro do link ([codificar]/[ler]):
 * - `caderno:<id>`: o caderno, onde ele parou;
 * - `caderno:<id>@<x>,<y>,<escala>`: um lugar dentro do caderno (centro da tela no mundo e zoom);
 * - `pasta:<id>`: a pasta, aberta na gaveta;
 * - `web:<endereço>`: uma página da web.
 * Os ids são os da árvore, que não mudam ao renomear ou mover.
 */
sealed class Destino {
    abstract fun codificar(): String

    data class Lugar(val x: Float, val y: Float, val escala: Float)

    data class Caderno(val id: String, val lugar: Lugar? = null) : Destino() {
        override fun codificar() = if (lugar == null) "caderno:$id"
        else "caderno:$id@${num(lugar.x)},${num(lugar.y)},${num(lugar.escala)}"
    }

    data class Pasta(val id: String) : Destino() {
        override fun codificar() = "pasta:$id"
    }

    data class Web(val url: String) : Destino() {
        override fun codificar() = "web:$url"
    }

    companion object {
        /** Interpreta o texto gravado; null se não for um destino que esta versão entende. */
        fun ler(texto: String): Destino? {
            val dois = texto.indexOf(':')
            if (dois <= 0) return null
            val resto = texto.substring(dois + 1)
            return when (texto.substring(0, dois)) {
                "caderno" -> {
                    val arroba = resto.indexOf('@')
                    if (arroba < 0) return if (idValido(resto)) Caderno(resto) else null
                    val id = resto.substring(0, arroba)
                    val n = resto.substring(arroba + 1).split(',').map { it.toFloatOrNull() }
                    if (!idValido(id) || n.size != 3 || n.any { it == null || !it.isFinite() } || n[2]!! <= 0f) return null
                    Caderno(id, Lugar(n[0]!!, n[1]!!, n[2]!!))
                }
                "pasta" -> if (idValido(resto)) Pasta(resto) else null
                "web" -> normalizarUrl(resto)?.let { Web(it) }
                else -> null
            }
        }

        /**
         * Endereço digitado pelo usuário pronto para abrir: sem espaços nas pontas e com
         * "https://" quando não veio esquema. Null se vazio, com espaços no meio ou com um esquema
         * que não seja http/https (javascript:, file:, intent:...).
         */
        fun normalizarUrl(digitado: String): String? {
            val t = digitado.trim()
            if (t.isEmpty() || t.any { it.isWhitespace() }) return null
            val esquema = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(t)?.groupValues?.get(1)?.lowercase()
            val url = when {
                esquema == null -> "https://$t"
                // "exemplo.com:8080/x" parece esquema, mas tem ponto antes dos dois-pontos.
                esquema.contains('.') -> "https://$t"
                esquema == "http" || esquema == "https" -> t
                else -> return null
            }
            val depois = url.substringAfter("://")
            return if (depois.isEmpty() || depois.startsWith("/")) null else url
        }

        /**
         * O primeiro endereço http ou https de um texto compartilhado (o navegador costuma mandar
         * "título da página https://..."), sem a pontuação colada no fim; null se não houver.
         */
        fun enderecoNoTexto(texto: String): String? {
            val m = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE).find(texto) ?: return null
            return normalizarUrl(m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '»'))
        }

        private fun idValido(id: String) = id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }

        private fun num(v: Float) = String.format(Locale.ROOT, "%.2f", v).trimEnd('0').trimEnd('.')
    }
}

/** O que o cartão de um link mostra. */
data class CartaoLink(
    val icone: Icone,
    val titulo: String,
    val subtitulo: String,
    /** O destino ainda existe e pode ser aberto. */
    val valido: Boolean,
    /** A prévia da página (só em links da web, depois de buscada). */
    val previa: PreviaWeb? = null,
    /** Chave da foto do destino de um link interno, para a caixa da esquerda; null = o ícone. */
    val miniatura: String? = null,
    /** Como mostrar o destino quando há imagem: a imagem e os dados, só a imagem ou só os dados. */
    val exibicao: ExibicaoLink = ExibicaoLink.AMBOS,
) {
    enum class Icone { CADERNO, LUGAR, PASTA, WEB, QUEBRADO }

    companion object {
        /**
         * O cartão de [destino] (texto gravado) segundo a [arvore] atual; [meta] são os valores do
         * caderno, de onde vem a prévia de um link da web ([PreviaWeb]).
         */
        fun de(destino: String, arvore: Arvore?, meta: (String) -> String? = { null }): CartaoLink {
            return when (val d = Destino.ler(destino)) {
                is Destino.Caderno -> {
                    if (arvore == null) return CartaoLink(Icone.CADERNO, "…", "", true)
                    val no = arvore.no(d.id)?.takeIf { it.tipo == TipoNo.CADERNO }
                    val icone = if (d.lugar != null) Icone.LUGAR else Icone.CADERNO
                    when {
                        no == null -> CartaoLink(Icone.QUEBRADO, "Caderno apagado", "o link não abre mais", false)
                        arvore.naLixeira(d.id) -> CartaoLink(icone, no.nome, "na Lixeira", false)
                        d.lugar != null -> CartaoLink(icone, no.nome, "lugar no caderno", true)
                        else -> CartaoLink(icone, no.nome, "caderno", true)
                    }
                }
                is Destino.Pasta -> {
                    if (arvore == null) return CartaoLink(Icone.PASTA, "…", "", true)
                    val no = arvore.no(d.id)?.takeIf { it.tipo == TipoNo.PASTA }
                    when {
                        no == null -> CartaoLink(Icone.QUEBRADO, "Pasta apagada", "o link não abre mais", false)
                        arvore.naLixeira(d.id) -> CartaoLink(Icone.PASTA, no.nome, "na Lixeira", false)
                        else -> CartaoLink(Icone.PASTA, no.nome, "pasta", true)
                    }
                }
                is Destino.Web -> {
                    val semEsquema = d.url.substringAfter("://")
                    val host = semEsquema.substringBefore('/').substringBefore('?').substringBefore('#').removePrefix("www.")
                    val previa = PreviaWeb.ler(d.url, meta)
                    when {
                        previa == null -> CartaoLink(Icone.WEB, host, semEsquema, true)
                        else -> CartaoLink(Icone.WEB, previa.titulo.ifBlank { host }, host, true, previa)
                    }
                }
                null -> CartaoLink(Icone.QUEBRADO, "Link desconhecido", "feito numa versão mais nova do app", false)
            }
        }
    }
}

package br.caderno.modelo

import java.net.URI
import java.nio.charset.Charset

/**
 * Lê de uma página HTML o que o cartão de um link mostra: as tags Open Graph (`og:title`,
 * `og:description`, `og:image`, `og:site_name`), as do Twitter como reserva, o `<title>`, a
 * descrição e o ícone do site. Não é um parser de HTML: só procura as tags do `<head>`, o que
 * basta para isso e não precisa de biblioteca.
 */
object ExtratorPrevia {
    /** O que veio da página. Endereços já absolutos (http ou https); null quando não há. */
    data class Dados(
        val titulo: String,
        val descricao: String,
        val site: String,
        val imagem: String?,
        val icone: String?,
        /** O endereço oEmbed (JSON) que a página anuncia, se anunciar. */
        val oembed: String? = null,
    )

    /** Um site que responde oEmbed: [endpoint] já termina no parâmetro `url=`; [site] é o nome dele. */
    data class Provedor(val endpoint: String, val site: String)

    private const val MAX_TITULO = 300
    private const val MAX_DESCRICAO = 500
    private const val MAX_SITE = 100

    private val TAG = Regex("<(meta|link)\\b([^>]*)>", RegexOption.IGNORE_CASE)
    private val ATRIBUTO = Regex("([a-zA-Z_:-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))")
    private val TITULO = Regex("<title\\b[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val FIM_HEAD = Regex("</head\\s*>|<body\\b", RegexOption.IGNORE_CASE)
    private val COMENTARIO = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val SCRIPT = Regex("<(script|style)\\b[^>]*>.*?</\\1\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ENTIDADE = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")
    private val CHARSET = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9_.:-]+)", RegexOption.IGNORE_CASE)

    fun extrair(html: String, url: String): Dados {
        val head = html.substring(0, FIM_HEAD.find(html)?.range?.first ?: html.length)
            .replace(COMENTARIO, "").replace(SCRIPT, "")
        val metas = HashMap<String, String>()
        val icones = ArrayList<Pair<Int, String>>()
        var oembed: String? = null
        for (m in TAG.findAll(head)) {
            val at = atributos(m.groupValues[2])
            if (m.groupValues[1].equals("meta", ignoreCase = true)) {
                val nome = (at["property"] ?: at["name"] ?: at["itemprop"])?.lowercase()?.trim() ?: continue
                val conteudo = at["content"] ?: continue
                metas.putIfAbsent(nome, conteudo)
            } else {
                val rel = at["rel"]?.lowercase()?.split(Regex("\\s+")) ?: continue
                val href = at["href"]?.takeIf { it.isNotBlank() } ?: continue
                if ("alternate" in rel && at["type"]?.trim()?.lowercase() == "application/json+oembed") {
                    if (oembed == null) oembed = absoluto(url, decodificar(href).trim())
                    continue
                }
                val prioridade = when {
                    "apple-touch-icon" in rel || "apple-touch-icon-precomposed" in rel -> 3
                    "icon" in rel -> 2
                    else -> continue
                }
                // SVG o BitmapFactory não lê.
                if (at["type"]?.contains("svg", ignoreCase = true) == true || href.substringBefore('?').endsWith(".svg", ignoreCase = true)) continue
                val lado = at["sizes"]?.lowercase()?.substringBefore('x')?.toIntOrNull() ?: 0
                icones += (prioridade * 10_000 + lado.coerceAtMost(9_999)) to href
            }
        }
        fun meta(vararg nomes: String) = nomes.firstNotNullOfOrNull { n -> metas[n]?.let(::limpar)?.takeIf { it.isNotEmpty() } }

        val titulo = meta("og:title", "twitter:title")
            ?: TITULO.find(head)?.groupValues?.get(1)?.let(::limpar)?.takeIf { it.isNotEmpty() }
            ?: ""
        val descricao = meta("og:description", "twitter:description", "description") ?: ""
        val site = meta("og:site_name", "application-name") ?: ""
        val imagem = listOf("og:image:secure_url", "og:image", "og:image:url", "twitter:image", "twitter:image:src")
            .firstNotNullOfOrNull { n -> metas[n]?.let { absoluto(url, decodificar(it).trim()) } }
        val icone = icones.sortedByDescending { it.first }.firstNotNullOfOrNull { absoluto(url, decodificar(it.second).trim()) }
            ?: absoluto(url, "/favicon.ico")
        return Dados(
            titulo = titulo.take(MAX_TITULO),
            descricao = descricao.take(MAX_DESCRICAO),
            site = site.take(MAX_SITE),
            imagem = imagem,
            icone = icone,
            oembed = oembed,
        )
    }

    /** O oEmbed de [url] num dos sites conhecidos (vídeo, música, posts); null se não for de um deles. */
    fun provedorOembed(url: String): Provedor? {
        val u = runCatching { URI(url) }.getOrNull() ?: return null
        val host = u.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("mobile.") ?: return null
        if (u.path.orEmpty().trim('/').isEmpty()) return null
        return when (host) {
            "vimeo.com", "player.vimeo.com" -> Provedor("https://vimeo.com/api/oembed.json?url=", "Vimeo")
            "open.spotify.com" -> Provedor("https://open.spotify.com/oembed?url=", "Spotify")
            "tiktok.com", "vm.tiktok.com" -> Provedor("https://www.tiktok.com/oembed?url=", "TikTok")
            "soundcloud.com" -> Provedor("https://soundcloud.com/oembed?format=json&url=", "SoundCloud")
            "twitter.com", "x.com" -> Provedor("https://publish.twitter.com/oembed?omit_script=1&url=", "X")
            "flickr.com", "flic.kr" -> Provedor("https://www.flickr.com/services/oembed?format=json&url=", "Flickr")
            "dailymotion.com", "dai.ly" -> Provedor("https://www.dailymotion.com/services/oembed?format=json&url=", "Dailymotion")
            else -> null
        }
    }

    /** O texto visível de um trecho de HTML (o `html` do oEmbed de um post): o primeiro parágrafo, sem tags. */
    fun textoDoHtml(html: String): String {
        val p = PARAGRAFO.find(html)?.groupValues?.get(1) ?: html
        return limpar(p.replace(QUEBRA, " ").replace(TAG_QUALQUER, ""))
    }

    private val PARAGRAFO = Regex("<p\\b[^>]*>(.*?)</p>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val QUEBRA = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val TAG_QUALQUER = Regex("<[^>]+>")

    /**
     * A codificação do HTML: a do cabeçalho Content-Type, senão a do `<meta charset>` no começo
     * da página, senão UTF-8.
     */
    fun charsetDe(contentType: String?, inicio: ByteArray): Charset {
        val nome = contentType?.let { CHARSET.find(it)?.groupValues?.get(1) }
            ?: CHARSET.find(String(inicio, 0, minOf(inicio.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1)
        return nome?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
    }

    /** O id de um vídeo do YouTube em [url] (watch, shorts, embed, live ou youtu.be); null se não for um. */
    fun idYoutube(url: String): String? {
        val u = runCatching { URI(url) }.getOrNull() ?: return null
        val host = u.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
        val partes = u.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val id = when (host) {
            "youtu.be" -> partes.firstOrNull()
            "youtube.com", "youtube-nocookie.com" -> when (partes.firstOrNull()) {
                "watch" -> u.rawQuery?.split('&')?.firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
                "shorts", "embed", "live", "v" -> partes.getOrNull(1)
                else -> null
            }
            else -> null
        }
        return id?.takeIf { Regex("[A-Za-z0-9_-]{6,20}").matches(it) }
    }

    /** A miniatura de um vídeo do YouTube (480 x 360; cortada no meio, as faixas pretas somem). */
    fun miniaturaYoutube(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    /** [ref] resolvido contra [base]; null se não der um endereço http ou https. */
    fun absoluto(base: String, ref: String): String? {
        if (ref.isEmpty() || ref.startsWith("data:", ignoreCase = true)) return null
        val r = runCatching { URI(base).resolve(ref.replace(" ", "%20")) }.getOrNull() ?: return null
        val esquema = r.scheme?.lowercase()
        if (esquema != "http" && esquema != "https" || r.host.isNullOrEmpty()) return null
        return r.toString()
    }

    /** Texto de uma tag pronto para mostrar: entidades decodificadas e espaços juntados. */
    fun limpar(texto: String): String = decodificar(texto).replace(Regex("\\s+"), " ").trim()

    private fun atributos(texto: String): Map<String, String> {
        val saida = HashMap<String, String>()
        for (m in ATRIBUTO.findAll(texto)) {
            val v = m.groups[3]?.value ?: m.groups[4]?.value ?: m.groups[5]?.value ?: ""
            saida.putIfAbsent(m.groupValues[1].lowercase(), v)
        }
        return saida
    }

    fun decodificar(texto: String): String {
        if ('&' !in texto) return texto
        return ENTIDADE.replace(texto) { m ->
            val e = m.groupValues[1]
            val cp = when {
                e.startsWith("#x") || e.startsWith("#X") -> e.substring(2).toIntOrNull(16)
                e.startsWith("#") -> e.substring(1).toIntOrNull()
                else -> NOMES[e]
            }
            if (cp == null || cp == 0 || cp > 0x10FFFF || cp in 0xD800..0xDFFF) m.value else String(Character.toChars(cp))
        }
    }

    private val NOMES = mapOf(
        "amp" to '&'.code, "lt" to '<'.code, "gt" to '>'.code, "quot" to '"'.code, "apos" to '\''.code,
        "nbsp" to 0xA0, "ndash" to 0x2013, "mdash" to 0x2014, "hellip" to 0x2026, "middot" to 0xB7,
        "lsquo" to 0x2018, "rsquo" to 0x2019, "ldquo" to 0x201C, "rdquo" to 0x201D, "laquo" to 0xAB,
        "raquo" to 0xBB, "bull" to 0x2022, "copy" to 0xA9, "reg" to 0xAE, "trade" to 0x2122,
        "aacute" to 0xE1, "agrave" to 0xE0, "acirc" to 0xE2, "atilde" to 0xE3, "eacute" to 0xE9,
        "ecirc" to 0xEA, "iacute" to 0xED, "oacute" to 0xF3, "ocirc" to 0xF4, "otilde" to 0xF5,
        "uacute" to 0xFA, "ccedil" to 0xE7, "Aacute" to 0xC1, "Eacute" to 0xC9, "Oacute" to 0xD3,
        "Ccedil" to 0xC7, "Atilde" to 0xC3, "Otilde" to 0xD5,
    )
}

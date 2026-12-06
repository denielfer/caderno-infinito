package br.caderno.modelo

import java.net.URI
import java.net.URLEncoder

/**
 * O que o modo [ExibicaoLink.VIVO] carrega por cima do cartão de um link da web: o player do site,
 * quando ele tem um (YouTube, Vimeo, Spotify, SoundCloud, Dailymotion), ou a própria página.
 */
object EmbedVivo {
    /**
     * [endereco] a carregar. [player]: é o player de um site, posto num `<iframe>` de uma página
     * nossa ([html]); senão, é a página mesma, aberta direto (muitas não deixam ser postas em iframe).
     */
    data class Embed(val endereco: String, val player: Boolean)

    fun de(url: String): Embed {
        val u = runCatching { URI(url) }.getOrNull() ?: return Embed(url, false)
        val host = u.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return Embed(url, false)
        val partes = u.path.orEmpty().split('/').filter { it.isNotEmpty() }
        ExtratorPrevia.idYoutube(url)?.let {
            return Embed("https://www.youtube-nocookie.com/embed/$it?autoplay=1&playsinline=1&rel=0", true)
        }
        val player = when (host) {
            "vimeo.com" -> partes.lastOrNull { p -> p.all { it.isDigit() } }
                ?.let { "https://player.vimeo.com/video/$it?autoplay=1" }
            "open.spotify.com" -> {
                val semIdioma = if (partes.firstOrNull()?.startsWith("intl-") == true) partes.drop(1) else partes
                val tipo = semIdioma.getOrNull(0)
                val id = semIdioma.getOrNull(1)
                if (tipo in TIPOS_SPOTIFY && id != null && ID.matches(id)) "https://open.spotify.com/embed/$tipo/$id" else null
            }
            "soundcloud.com" -> if (partes.size >= 2)
                "https://w.soundcloud.com/player/?url=${URLEncoder.encode(url, "UTF-8")}&auto_play=true&visual=true" else null
            "dailymotion.com" -> if (partes.getOrNull(0) == "video") partes.getOrNull(1)?.substringBefore('_')
                ?.takeIf { ID.matches(it) }?.let { "https://www.dailymotion.com/embed/video/$it?autoplay=1" } else null
            "dai.ly" -> partes.firstOrNull()?.takeIf { ID.matches(it) }
                ?.let { "https://www.dailymotion.com/embed/video/$it?autoplay=1" }
            else -> null
        }
        return if (player != null) Embed(player, true) else Embed(url, false)
    }

    /** A página que põe o player [endereco] ocupando tudo. */
    fun html(endereco: String): String {
        val src = endereco.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
        return "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}" +
            "iframe{border:0;width:100%;height:100%;display:block}</style></head><body>" +
            "<iframe src=\"$src\" allow=\"autoplay; encrypted-media; fullscreen; picture-in-picture\" allowfullscreen></iframe>" +
            "</body></html>"
    }

    /** A origem da página do player (o YouTube recusa tocar sem uma). */
    const val ORIGEM = "https://caderno-infinito.app/"

    private val TIPOS_SPOTIFY = setOf("track", "album", "playlist", "episode", "show", "artist")
    private val ID = Regex("[A-Za-z0-9]{3,40}")
}

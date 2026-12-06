package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedVivoTest {
    private fun player(url: String) = EmbedVivo.de(url).also { assertTrue(url, it.player) }.endereco

    @Test
    fun sitesConhecidosViramOPlayerDeles() {
        assertEquals(
            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?autoplay=1&playsinline=1&rel=0",
            player("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42"),
        )
        assertTrue(player("https://youtu.be/dQw4w9WgXcQ").contains("/embed/dQw4w9WgXcQ?"))
        assertEquals("https://player.vimeo.com/video/76979871?autoplay=1", player("https://vimeo.com/76979871"))
        assertEquals("https://player.vimeo.com/video/123?autoplay=1", player("https://vimeo.com/channels/staffpicks/123"))
        assertEquals("https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC",
            player("https://open.spotify.com/intl-pt/track/4uLU6hMCjMI75M1A2tKUQC?si=abc"))
        assertEquals("https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M",
            player("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("https://www.dailymotion.com/embed/video/x8abcd?autoplay=1", player("https://www.dailymotion.com/video/x8abcd_titulo"))
        assertEquals("https://www.dailymotion.com/embed/video/x8abcd?autoplay=1", player("https://dai.ly/x8abcd"))
        assertEquals(
            "https://w.soundcloud.com/player/?url=https%3A%2F%2Fsoundcloud.com%2Fa%2Fb&auto_play=true&visual=true",
            player("https://soundcloud.com/a/b"),
        )
    }

    @Test
    fun oRestoAbreAPaginaMesma() {
        for (u in listOf(
            "https://exemplo.com/artigo", "https://vimeo.com/sobre", "https://open.spotify.com/user/x",
            "https://soundcloud.com/so-o-artista", "https://www.youtube.com/@canal", "nao é url",
        )) EmbedVivo.de(u).let { assertFalse(u, it.player); assertEquals(u, it.endereco) }
    }

    @Test
    fun paginaDoPlayerEscapaOEndereco() {
        val h = EmbedVivo.html("https://a.b/x?c=1&d=\"2\"")
        assertTrue(h.contains("src=\"https://a.b/x?c=1&amp;d=&quot;2&quot;\""))
        assertTrue(h.contains("allowfullscreen"))
    }

    @Test
    fun vivoIdaEVoltaNoCodigo() {
        assertEquals(ExibicaoLink.VIVO, ExibicaoLink.ler("vivo"))
        assertEquals("vivo", ExibicaoLink.VIVO.codigo)
    }
}

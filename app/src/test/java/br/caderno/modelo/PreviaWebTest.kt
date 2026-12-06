package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviaWebTest {
    // ---------------------------------------------------------------- extrator

    @Test
    fun leOpenGraphEmQualquerOrdemDeAtributos() {
        val html = """
            <!doctype html><html><head>
            <meta charset="utf-8">
            <title>Título da aba</title>
            <meta content="Aula 3 &amp; exercícios" property="og:title" />
            <meta property='og:description' content='Resumo &quot;curto&quot;
                em duas linhas'>
            <meta property="og:site_name" content="Escola">
            <meta property="og:image" content="/img/capa.png">
            <link rel="icon" href="/favicon-16.png" sizes="16x16">
            <link rel="icon" href="/favicon-64.png" sizes="64x64">
            </head><body><meta property="og:title" content="do corpo, ignorado"></body></html>
        """.trimIndent()
        val d = ExtratorPrevia.extrair(html, "https://exemplo.com/aulas/3")
        assertEquals("Aula 3 & exercícios", d.titulo)
        assertEquals("Resumo \"curto\" em duas linhas", d.descricao)
        assertEquals("Escola", d.site)
        assertEquals("https://exemplo.com/img/capa.png", d.imagem)
        assertEquals("https://exemplo.com/favicon-64.png", d.icone)
    }

    @Test
    fun semOpenGraphUsaTitleDescriptionETwitter() {
        val html = """
            <html><head><TITLE> Só   o
            título </TITLE>
            <meta name="description" content="Descrição comum">
            <meta name="twitter:image" content="//cdn.exemplo.com/t.jpg">
            <link rel="shortcut icon" type="image/svg+xml" href="/i.svg">
            <link rel="apple-touch-icon" href="touch.png">
            </head>
        """.trimIndent()
        val d = ExtratorPrevia.extrair(html, "http://exemplo.com/a/b")
        assertEquals("Só o título", d.titulo)
        assertEquals("Descrição comum", d.descricao)
        assertEquals("", d.site)
        assertEquals("http://cdn.exemplo.com/t.jpg", d.imagem)
        // O SVG fica de fora (o Android não lê); o apple-touch-icon vence o ícone comum.
        assertEquals("http://exemplo.com/a/touch.png", d.icone)
    }

    @Test
    fun paginaSemNadaFicaComOFaviconPadraoEIgnoraComentariosEScripts() {
        val html = """<head><!-- <meta property="og:title" content="comentado"> -->
            <script>var s = '<meta property="og:image" content="x.png">';</script></head>"""
        val d = ExtratorPrevia.extrair(html, "https://a.com/x")
        assertEquals("", d.titulo)
        assertNull(d.imagem)
        assertEquals("https://a.com/favicon.ico", d.icone)
    }

    @Test
    fun imagemComEsquemaEstranhoOuDataEhIgnorada() {
        val html = """<meta property="og:image" content="data:image/png;base64,AAA">
            <meta property="og:image:url" content="javascript:alert(1)">"""
        assertNull(ExtratorPrevia.extrair(html, "https://a.com").imagem)
    }

    @Test
    fun entidades() {
        assertEquals("a & b < c — d’s ção é", ExtratorPrevia.decodificar("a &amp; b &lt; c &mdash; d&#8217;s &ccedil;&atilde;o &#xE9;"))
        assertEquals("&naoexiste; &#0;", ExtratorPrevia.decodificar("&naoexiste; &#0;"))
    }

    @Test
    fun codificacaoDoCabecalhoOuDaPagina() {
        assertEquals(Charsets.ISO_8859_1, ExtratorPrevia.charsetDe("text/html; charset=ISO-8859-1", ByteArray(0)))
        val pagina = "<html><head><meta charset=\"windows-1252\">".toByteArray()
        assertEquals("windows-1252", ExtratorPrevia.charsetDe("text/html", pagina).name())
        assertEquals(Charsets.UTF_8, ExtratorPrevia.charsetDe(null, "<html>".toByteArray()))
        assertEquals(Charsets.UTF_8, ExtratorPrevia.charsetDe("text/html; charset=nao-existe", ByteArray(0)))
    }

    @Test
    fun videosDoYoutube() {
        for (u in listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s",
            "https://m.youtube.com/watch?feature=x&v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
        )) assertEquals(u, "dQw4w9WgXcQ", ExtratorPrevia.idYoutube(u))
        for (u in listOf("https://www.youtube.com/", "https://www.youtube.com/@canal", "https://exemplo.com/watch?v=dQw4w9WgXcQ")) {
            assertNull(u, ExtratorPrevia.idYoutube(u))
        }
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", ExtratorPrevia.miniaturaYoutube("dQw4w9WgXcQ"))
    }

    @Test
    fun oembedAnunciadoPelaPaginaEProvedoresConhecidos() {
        val html = """<head><link rel="alternate" type="application/json+oembed" href="/oembed?url=x&amp;format=json">
            <link rel="alternate" type="text/xml+oembed" href="/xml"></head>"""
        assertEquals("https://a.com/oembed?url=x&format=json", ExtratorPrevia.extrair(html, "https://a.com/p").oembed)
        assertNull(ExtratorPrevia.extrair("<head></head>", "https://a.com/p").oembed)

        assertEquals("Vimeo", ExtratorPrevia.provedorOembed("https://vimeo.com/123456")!!.site)
        assertEquals("Spotify", ExtratorPrevia.provedorOembed("https://open.spotify.com/track/abc")!!.site)
        assertEquals("X", ExtratorPrevia.provedorOembed("https://x.com/fulano/status/1")!!.site)
        assertEquals("X", ExtratorPrevia.provedorOembed("https://mobile.twitter.com/fulano/status/1")!!.site)
        assertTrue(ExtratorPrevia.provedorOembed("https://www.tiktok.com/@a/video/1")!!.endpoint.endsWith("url="))
        // A página inicial do site não é um item.
        assertNull(ExtratorPrevia.provedorOembed("https://vimeo.com/"))
        assertNull(ExtratorPrevia.provedorOembed("https://exemplo.com/video"))
    }

    @Test
    fun textoDoPostNoHtmlDoOembed() {
        val html = """<blockquote class="twitter-tweet"><p lang="pt">Olá <a href="#">mundo</a><br>de novo &amp; sempre</p>&mdash; Fulano (@f) <a href="#">1 de jan</a></blockquote>"""
        assertEquals("Olá mundo de novo & sempre", ExtratorPrevia.textoDoHtml(html))
        assertEquals("só texto", ExtratorPrevia.textoDoHtml("<div>só <b>texto</b></div>"))
    }

    @Test
    fun enderecoNoTextoCompartilhado() {
        assertEquals("https://exemplo.com/a?b=1", Destino.enderecoNoTexto("Aula de cálculo https://exemplo.com/a?b=1"))
        assertEquals("https://exemplo.com/x", Destino.enderecoNoTexto("veja (https://exemplo.com/x)."))
        assertEquals("http://a.b/c", Destino.enderecoNoTexto("http://a.b/c\nmais texto"))
        assertNull(Destino.enderecoNoTexto("sem endereço nenhum"))
        assertNull(Destino.enderecoNoTexto("ftp://a.b/c"))
    }

    // ---------------------------------------------------------------- gravada no caderno

    private val url = "https://exemplo.com/aula"

    @Test
    fun valoresIdaEVoltaEChaves() {
        val p = PreviaWeb("Aula", "Resumo", "Escola", "a".repeat(64) + ".png", null)
        val meta = PreviaWeb.valores(url, p).toMap()
        assertEquals(p, PreviaWeb.ler(url) { meta[it] })
        // O título vai por último: é ele que diz que a prévia existe.
        assertEquals(PreviaWeb.chave(url, PreviaWeb.TITULO), PreviaWeb.valores(url, p).last().first)
        assertNull(PreviaWeb.ler("https://outro.com") { meta[it] })
        val h = PreviaWeb.hash(url)
        assertEquals(16, h.length)
        assertEquals(h, PreviaWeb.hashDaChave(PreviaWeb.chave(url, PreviaWeb.IMAGEM)))
        for (k in listOf("fundo", "camada.base.nome", "web.curto.titulo", "web.${h}x.titulo")) assertNull(k, PreviaWeb.hashDaChave(k))
    }

    @Test
    fun cartaoDaWebComPreviaMostraOTituloDaPaginaEOSite() {
        val meta = PreviaWeb.valores(url, PreviaWeb("Aula 3", imagem = "b".repeat(64) + ".jpg")).toMap()
        val c = CartaoLink.de("web:$url", null) { meta[it] }
        assertEquals("Aula 3", c.titulo)
        assertEquals("exemplo.com", c.subtitulo)
        assertEquals("b".repeat(64) + ".jpg", c.previa!!.imagem)
        // Página sem título: fica o site.
        val semTitulo = PreviaWeb.valores(url, PreviaWeb("")).toMap()
        assertEquals("exemplo.com", CartaoLink.de("web:$url", null) { semTitulo[it] }.titulo)
        // Sem árvore (ainda carregando), os links internos mostram reticências.
        assertEquals("…", CartaoLink.de("pasta:p1", null).titulo)
    }

    @Test
    fun previaQueChegaRedesenhaOsCartoesDaqueleEndereco() {
        val alteracoes = ArrayList<Alteracao>()
        val ed = Editor(Cena(Aux.DISP_A), gravar = {}, aoMudar = { alteracoes += it })
        val a = ed.adicionarLink(Destino.Web(url), 100f, 20f, Afim.translacao(0f, 0f))
        val b = ed.adicionarLink(Destino.Web(url), 100f, 20f, Afim.translacao(0f, 50f))
        ed.adicionarLink(Destino.Web("https://outro.com"), 100f, 20f, Afim.translacao(0f, 100f))
        alteracoes.clear()
        ed.definirMeta(PreviaWeb.chave(url, PreviaWeb.TITULO), "Aula")
        assertEquals(setOf(a, b), alteracoes.map { it.id }.toSet())
        assertTrue(alteracoes.all { it.antes == it.depois && it.depois != null })
    }

    @Test
    fun cartaoGrandeTemAProporcaoDoDesenhoGrande() {
        val l = Posicionamento.link(Retangulo(0f, 0f, 2000f, 2000f), 1f, grande = true)
        assertEquals(Posicionamento.LINK_GRANDE_LARGURA, l.largura, 1e-4f)
        assertTrue(l.largura / l.altura < 2.2f)
        val c = Posicionamento.link(Retangulo(0f, 0f, 2000f, 2000f), 1f)
        assertTrue(c.largura / c.altura > 2.2f)
    }
}

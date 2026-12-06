package br.caderno.dados

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import br.caderno.modelo.ExtratorPrevia.Provedor as ExtratorPreviaProvedor
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** A busca da prévia contra um servidor HTTP/1.1 mínimo, local (ServerSocket). */
class BuscadorPreviaTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Resposta(val codigo: Int, val tipo: String?, val corpo: ByteArray, val local: String? = null)

    private lateinit var servidor: ServerSocket
    private lateinit var base: String
    private val rotas = HashMap<String, Resposta>()
    private val pedidos = ArrayList<String>()

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(40) { it.toByte() }
    private val ico = byteArrayOf(0, 0, 1, 0, 1, 0) + ByteArray(30)

    @Before
    fun subir() {
        servidor = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        base = "http://127.0.0.1:${servidor.localPort}"
        Thread {
            while (!servidor.isClosed) {
                val s = runCatching { servidor.accept() }.getOrNull() ?: break
                runCatching { atender(s) }
            }
        }.apply { isDaemon = true; start() }
    }

    @After
    fun descer() = servidor.close()

    private fun atender(s: Socket) = s.use {
        val entrada = s.getInputStream()
        val linha = StringBuilder()
        val cabecalho = ByteArrayOutputStream()
        // Lê até a linha em branco (não há corpo nos GET).
        var ultimos = 0
        while (true) {
            val b = entrada.read()
            if (b < 0) break
            cabecalho.write(b)
            ultimos = (ultimos shl 8 or b) and 0xFFFFFFFF.toInt()
            if (ultimos == 0x0D0A0D0A) break
        }
        linha.append(cabecalho.toString(Charsets.ISO_8859_1.name()).substringBefore("\r\n"))
        val caminho = linha.split(' ')[1]
        synchronized(pedidos) { pedidos += caminho }
        val r = rotas[caminho.substringBefore('?')] ?: Resposta(404, "text/plain", "nada".toByteArray())
        val saida = s.getOutputStream()
        val cab = StringBuilder("HTTP/1.1 ${r.codigo} X\r\nContent-Length: ${r.corpo.size}\r\nConnection: close\r\n")
        r.tipo?.let { cab.append("Content-Type: $it\r\n") }
        r.local?.let { cab.append("Location: $it\r\n") }
        cab.append("\r\n")
        saida.write(cab.toString().toByteArray(Charsets.ISO_8859_1))
        saida.write(r.corpo)
        saida.flush()
    }

    private fun html(corpo: String, tipo: String = "text/html; charset=utf-8") = Resposta(200, tipo, corpo.toByteArray(Charsets.UTF_8))

    @Test
    fun paginaComOpenGraphGuardaImagemEIconeNosAnexos() {
        rotas["/aula"] = html(
            """<html><head><title>x</title>
            <meta property="og:title" content="Aula de cálculo">
            <meta property="og:description" content="Limites">
            <meta property="og:site_name" content="Escola">
            <meta property="og:image" content="/capa.png">
            <link rel="icon" href="/i.ico"></head><body></body></html>""",
        )
        rotas["/capa.png"] = Resposta(200, "application/octet-stream", png) // tipo errado: vale o conteúdo
        rotas["/i.ico"] = Resposta(200, "image/x-icon", ico)
        val anexos = Anexos(tmp.newFolder("c"))
        val p = BuscadorPrevia().buscar("$base/aula", anexos)!!
        assertEquals("Aula de cálculo", p.titulo)
        assertEquals("Limites", p.descricao)
        assertEquals("Escola", p.site)
        assertArrayEquals(png, anexos.arquivo(p.imagem!!)!!.readBytes())
        assertEquals("png", p.imagem.substringAfter('.'))
        assertEquals("ico", p.icone!!.substringAfter('.'))
    }

    @Test
    fun segueRedirecionamentoEResolveRelativoAoEnderecoFinal() {
        rotas["/curto"] = Resposta(301, null, ByteArray(0), local = "/pasta/pagina")
        rotas["/pasta/pagina"] = html("""<meta property="og:title" content="Final"><meta property="og:image" content="capa.png">""")
        rotas["/pasta/capa.png"] = Resposta(200, "image/png", png)
        val p = BuscadorPrevia().buscar("$base/curto", Anexos(tmp.newFolder("c")))!!
        assertEquals("Final", p.titulo)
        assertNotNull(p.imagem)
    }

    @Test
    fun imagemQueNaoEhImagemFicaDeForaMasOTituloVale() {
        rotas["/p"] = html("""<meta property="og:title" content="Sem capa"><meta property="og:image" content="/capa.png">""")
        rotas["/capa.png"] = Resposta(200, "image/png", "<html>erro</html>".toByteArray())
        val p = BuscadorPrevia().buscar("$base/p", Anexos(tmp.newFolder("c")))!!
        assertEquals("Sem capa", p.titulo)
        assertNull(p.imagem)
        assertNull(p.icone) // /favicon.ico dá 404
    }

    @Test
    fun linkParaUmaImagemViraAPropriaPrevia() {
        rotas["/fotos/praia.png"] = Resposta(200, "image/png", png)
        val p = BuscadorPrevia().buscar("$base/fotos/praia.png", Anexos(tmp.newFolder("c")))!!
        assertEquals("praia.png", p.titulo)
        assertNotNull(p.imagem)
    }

    @Test
    fun paginaEmLatin1() {
        rotas["/l"] = Resposta(200, "text/html", "<meta charset=\"iso-8859-1\"><title>Promoção</title>".toByteArray(Charsets.ISO_8859_1))
        assertEquals("Promoção", BuscadorPrevia().buscar("$base/l", Anexos(tmp.newFolder("c")))!!.titulo)
    }

    @Test
    fun erroArquivoQueNaoEhPaginaOuSemServidorDaoNull() {
        val anexos = Anexos(tmp.newFolder("c"))
        assertNull(BuscadorPrevia().buscar("$base/nao-existe", anexos))
        rotas["/doc.pdf"] = Resposta(200, "application/pdf", "%PDF-1.4".toByteArray())
        assertNull(BuscadorPrevia().buscar("$base/doc.pdf", anexos))
        rotas["/vazia"] = html("<html><head></head><body>oi</body></html>")
        assertNull(BuscadorPrevia().buscar("$base/vazia", anexos))
        val porta = ServerSocket(0).use { it.localPort }
        assertNull(BuscadorPrevia(tempoConexaoMs = 500).buscar("http://127.0.0.1:$porta/", anexos))
    }

    @Test
    fun youtubeUsaOOembed() {
        rotas["/oembed"] = Resposta(200, "application/json", """{"title":"Vídeo &amp; aula","author_name":"Canal"}""".toByteArray())
        rotas["/vi/dQw4w9WgXcQ/hqdefault.jpg"] = Resposta(200, "image/jpeg", png)
        rotas["/yt.ico"] = Resposta(200, "image/x-icon", ico)
        val enderecos = BuscadorPrevia.EnderecosYoutube("$base/oembed", "$base/yt.ico") { "$base/vi/$it/hqdefault.jpg" }
        val p = BuscadorPrevia(youtube = enderecos).buscar("https://youtu.be/dQw4w9WgXcQ", Anexos(tmp.newFolder("c")))
        assertEquals("Vídeo & aula", p!!.titulo)
        assertNotNull(p.imagem)
        assertNotNull(p.icone)
        assertEquals("Canal", p.descricao)
        assertEquals("YouTube", p.site)
        assertEquals(1, pedidos.count { it.startsWith("/oembed?format=json&url=https%3A%2F%2Fyoutu.be%2FdQw4w9WgXcQ") })
    }

    @Test
    fun siteConhecidoUsaOOembedDele() {
        rotas["/oe"] = Resposta(
            200, "application/json",
            """{"title":"Clipe","author_name":"Banda","provider_name":"Vimeo","thumbnail_url":"$base/thumb.png"}""".toByteArray(),
        )
        rotas["/thumb.png"] = Resposta(200, "image/png", png)
        val buscador = BuscadorPrevia(provedor = { ExtratorPreviaProvedor("$base/oe?url=", "Vimeo") })
        val p = buscador.buscar("$base/video/1", Anexos(tmp.newFolder("c")))!!
        assertEquals("Clipe", p.titulo)
        assertEquals("Banda", p.descricao)
        assertEquals("Vimeo", p.site)
        assertNotNull(p.imagem)
        assertEquals(1, pedidos.count { it.startsWith("/oe?url=http%3A%2F%2F127.0.0.1") })
    }

    @Test
    fun postSemTituloUsaOAutorEOTexto() {
        rotas["/oe"] = Resposta(
            200, "application/json",
            """{"author_name":"Fulano","provider_name":"X","html":"<blockquote><p>Bom dia</p>&mdash; Fulano</blockquote>"}""".toByteArray(),
        )
        val buscador = BuscadorPrevia(provedor = { ExtratorPreviaProvedor("$base/oe?url=", "X") })
        val p = buscador.buscar("$base/f/status/1", Anexos(tmp.newFolder("c")))!!
        assertEquals("Fulano", p.titulo)
        assertEquals("Bom dia", p.descricao)
        assertNull(p.imagem)
    }

    @Test
    fun paginaSemImagemUsaAMiniaturaDoOembedQueAnuncia() {
        rotas["/p"] = html("""<title>Página</title><link rel="alternate" type="application/json+oembed" href="/oe.json">""")
        rotas["/oe.json"] = Resposta(200, "application/json", """{"title":"x","thumbnail_url":"$base/t.png"}""".toByteArray())
        rotas["/t.png"] = Resposta(200, "image/png", png)
        val p = BuscadorPrevia().buscar("$base/p", Anexos(tmp.newFolder("c")))!!
        assertEquals("Página", p.titulo)
        assertNotNull(p.imagem)
    }

    @Test
    fun extensaoPeloConteudo() {
        assertEquals("png", BuscadorPrevia.extensaoImagem(png))
        assertEquals("jpg", BuscadorPrevia.extensaoImagem(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)))
        assertEquals("gif", BuscadorPrevia.extensaoImagem("GIF89a".toByteArray()))
        assertEquals("webp", BuscadorPrevia.extensaoImagem("RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray()))
        assertEquals("ico", BuscadorPrevia.extensaoImagem(ico))
        assertNull(BuscadorPrevia.extensaoImagem("<svg/>".toByteArray()))
        assertNull(BuscadorPrevia.extensaoImagem(ByteArray(0)))
    }
}

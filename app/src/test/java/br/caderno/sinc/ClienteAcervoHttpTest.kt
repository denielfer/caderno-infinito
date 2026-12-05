package br.caderno.sinc

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI

/**
 * O cliente HTTP contra um servidor local que responde como o Hub (rotas, cabeçalhos, códigos
 * e corpos de `internal/acervo` e do pareamento). O servidor é um HTTP/1.1 mínimo sobre
 * ServerSocket (o com.sun.net.httpserver não aparece no classpath do Android).
 */
class ClienteAcervoHttpTest {
    private class Pedido(val metodo: String, val uri: URI, val cabecalhos: Map<String, String>, val corpo: ByteArray)
    private class Resposta(val codigo: Int, val corpo: ByteArray, val cabecalhos: Map<String, String> = emptyMap())

    private lateinit var servidor: ServerSocket
    private lateinit var thread: Thread
    private val hub = AcervoNaMemoria()
    private val token = "chave-certa"
    private val prefixo = "/sinc/v1/acervo/meu-caderno/"
    private var ultimoPareamento: JSONObject? = null
    private lateinit var endereco: String

    @Before
    fun subir() {
        servidor = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread = Thread {
            while (!servidor.isClosed) {
                val s = try {
                    servidor.accept()
                } catch (e: Exception) {
                    break
                }
                s.use { atenderConexao(it) }
            }
        }.apply { isDaemon = true; start() }
        endereco = "127.0.0.1:${servidor.localPort}"
    }

    @After
    fun descer() = servidor.close()

    private fun linha(i: InputStream): String {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = i.read()
            if (c < 0 || c == 10) break
            if (c != 13) b.write(c)
        }
        return b.toString(Charsets.UTF_8.name())
    }

    private fun atenderConexao(s: Socket) {
        val i = s.getInputStream()
        val (metodo, alvo) = linha(i).split(' ').let { it[0] to it[1] }
        val cab = HashMap<String, String>()
        while (true) {
            val l = linha(i)
            if (l.isEmpty()) break
            val k = l.substringBefore(':').trim().lowercase()
            cab[k] = l.substringAfter(':').trim()
        }
        val n = cab["content-length"]?.toInt() ?: 0
        val corpo = ByteArray(n)
        var lidos = 0
        while (lidos < n) lidos += i.read(corpo, lidos, n - lidos).also { if (it < 0) return }
        val r = rotear(Pedido(metodo, URI(alvo), cab, corpo))
        val o = s.getOutputStream()
        val head = StringBuilder("HTTP/1.1 ${r.codigo} X\r\nContent-Length: ${r.corpo.size}\r\nConnection: close\r\n")
        for ((k, v) in r.cabecalhos) head.append("$k: $v\r\n")
        head.append("\r\n")
        o.write(head.toString().toByteArray())
        o.write(r.corpo)
        o.flush()
    }

    private fun json(codigo: Int, o: JSONObject) = Resposta(codigo, o.toString().toByteArray())

    private fun rotear(p: Pedido): Resposta {
        if (p.uri.path == "/sinc/v1/parear") {
            val corpo = JSONObject(p.corpo.toString(Charsets.UTF_8))
            ultimoPareamento = corpo
            return if (corpo.getString("codigo") == "123456") json(200, JSONObject().put("token", token))
            else json(403, JSONObject().put("erro", "Código errado ou vencido."))
        }
        if (p.cabecalhos["authorization"] != "Bearer $token") {
            return json(401, JSONObject().put("erro", "Este aparelho não está pareado."))
        }
        val caminho = p.uri.path.removePrefix(prefixo)
        val desde = p.uri.query?.removePrefix("desde=")?.toLong() ?: 0
        return when {
            caminho.isEmpty() -> {
                val lista = JSONArray()
                for ((c, r) in hub.listar()) lista.put(JSONObject().put("caminho", c).put("tamanho", r.tamanho).put("sha256", r.sha256))
                json(200, JSONObject().put("arquivos", lista))
            }
            p.metodo == "GET" -> {
                val saida = ByteArrayOutputStream()
                val r = hub.baixar(caminho, desde, saida)
                Resposta(200, saida.toByteArray(), mapOf("X-Tamanho" to r.tamanho.toString(), "X-Sha256" to r.sha256))
            }
            p.metodo == "PUT" -> try {
                val r = hub.enviar(caminho, desde, p.cabecalhos["x-sha256-anterior"], p.corpo, p.corpo.size)
                json(200, JSONObject().put("tamanho", r.tamanho).put("sha256", r.sha256))
            } catch (e: ConflitoAcervo) {
                json(409, JSONObject().put("erro", "O arquivo no Hub mudou.").put("tamanho", e.atual.tamanho).put("sha256", e.atual.sha256))
            }
            p.metodo == "DELETE" -> {
                hub.apagar(caminho)
                json(200, JSONObject())
            }
            else -> json(405, JSONObject().put("erro", "Método não aceito."))
        }
    }

    private fun cliente(chave: String = token) = ClienteAcervoHttp(endereco, chave, "meu-caderno")

    @Test
    fun cicloCompleto() {
        val c = cliente()
        assertTrue(c.listar().isEmpty())
        val dados = ByteArray(300) { it.toByte() }
        val r1 = c.enviar("cadernos/c1/registros/a.log", 0, null, dados, 200)
        assertEquals(200L, r1.tamanho)
        val r2 = c.enviar("cadernos/c1/registros/a.log", 200, r1.sha256, dados.copyOfRange(200, 300), 100)
        assertEquals(PlanoSinc.Remoto(300, AcervoNaMemoria.sha(dados)), r2)
        assertEquals(mapOf("cadernos/c1/registros/a.log" to r2), c.listar())

        val saida = ByteArrayOutputStream()
        assertEquals(r2, c.baixar("cadernos/c1/registros/a.log", 120, saida))
        assertArrayEquals(dados.copyOfRange(120, 300), saida.toByteArray())

        c.apagar("cadernos/c1/registros/a.log")
        assertTrue(c.listar().isEmpty())
    }

    @Test
    fun conflitoVoltaComOQueOPcTem() {
        val c = cliente()
        val r = c.enviar("arvore/x.log", 0, null, ByteArray(10), 10)
        try {
            c.enviar("arvore/x.log", 10, "sha-que-nao-bate", ByteArray(5), 5)
            fail("devia dar conflito")
        } catch (e: ConflitoAcervo) {
            assertEquals(r, e.atual)
        }
    }

    @Test
    fun chaveErradaDizQueNaoTemAcesso() {
        try {
            cliente("outra").listar()
            fail("devia recusar")
        } catch (e: ErroSinc) {
            assertTrue(e.semAcesso)
            assertEquals("Este aparelho não está pareado.", e.message)
        }
    }

    @Test
    fun pcForaDoArDizQueEstaForaDeAlcance() {
        val porta = ServerSocket(0).use { it.localPort }
        try {
            ClienteAcervoHttp("127.0.0.1:$porta", token, "meu-caderno").listar()
            fail("devia falhar")
        } catch (e: ErroSinc) {
            assertTrue(e.foraDeAlcance)
        }
    }

    @Test
    fun parearTrocaOCodigoPelaChave() {
        assertEquals(token, ClienteAcervoHttp.parear(endereco, "123456", "id-1", "Meu caderno (Teste)"))
        assertEquals("id-1", ultimoPareamento!!.getString("aparelho"))
        assertEquals("Meu caderno (Teste)", ultimoPareamento!!.getString("nome"))
        try {
            ClienteAcervoHttp.parear(endereco, "000000", "id-1", "x")
            fail("devia recusar")
        } catch (e: ErroSinc) {
            assertEquals("Código errado ou vencido.", e.message)
        }
    }
}

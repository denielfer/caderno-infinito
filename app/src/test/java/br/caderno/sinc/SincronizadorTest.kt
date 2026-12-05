package br.caderno.sinc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest

/** Um Hub de mentira, com as mesmas regras do acervo de verdade (internal/acervo no Hub). */
class AcervoNaMemoria : ClienteAcervo {
    val arquivos = HashMap<String, ByteArray>()
    val pedidos = ArrayList<String>()
    /** Quantos pedidos ainda passam antes de o "PC sair do ar" (null = nunca sai). */
    var falharDepoisDe: Int? = null

    private fun pedido(p: String) {
        falharDepoisDe?.let {
            if (it <= 0) throw ErroSinc("O PC não respondeu", foraDeAlcance = true)
            falharDepoisDe = it - 1
        }
        pedidos += p
    }

    private fun remoto(b: ByteArray) = PlanoSinc.Remoto(b.size.toLong(), sha(b))

    override fun listar(): Map<String, PlanoSinc.Remoto> {
        pedido("listar")
        return arquivos.mapValues { remoto(it.value) }
    }

    override fun baixar(caminho: String, desde: Long, destino: OutputStream): PlanoSinc.Remoto {
        pedido("baixar $caminho $desde")
        val b = arquivos[caminho] ?: throw ErroSinc("O Hub não tem esse arquivo.")
        destino.write(b, desde.toInt(), b.size - desde.toInt())
        return remoto(b)
    }

    override fun enviar(caminho: String, desde: Long, anterior: String?, dados: ByteArray, tamanho: Int): PlanoSinc.Remoto {
        pedido("enviar $caminho $desde${if (anterior != null) " conferindo" else ""}")
        val atual = arquivos[caminho]
        if (desde > 0 && (atual == null || atual.size.toLong() != desde || (anterior != null && anterior != sha(atual)))) {
            throw ConflitoAcervo(atual?.let { remoto(it) } ?: PlanoSinc.Remoto(0, ""))
        }
        val novo = (if (desde == 0L) ByteArray(0) else atual!!) + dados.copyOf(tamanho)
        arquivos[caminho] = novo
        return remoto(novo)
    }

    override fun apagar(caminho: String) {
        pedido("apagar $caminho")
        arquivos.remove(caminho)
    }

    companion object {
        fun sha(b: ByteArray) = Sincronizador.hex(MessageDigest.getInstance("SHA-256").digest(b))
    }
}

class SincronizadorTest {
    @get:Rule val pasta = TemporaryFolder()

    private val hub = AcervoNaMemoria()
    private val disp = 0xaaL
    private val meuLog = "cadernos/c1/registros/00000000000000aa-000001.log"
    private val arvore = "arvore/arvore.json"
    private var vistos: Map<String, PlanoSinc.Visto> = emptyMap()

    private fun raiz() = pasta.root
    private fun escrever(c: String, b: ByteArray) = File(raiz(), c).apply { parentFile.mkdirs(); writeBytes(b) }
    private fun acrescentar(c: String, b: ByteArray) = File(raiz(), c).appendBytes(b)
    private fun bytes(n: Int, semente: Int = 1) = ByteArray(n) { ((it * 31 + semente) % 251).toByte() }

    private fun sinc(bloco: Int = 1024): Sincronizador.Resultado {
        val r = Sincronizador(raiz(), hub, Sincronizador.logsDoAparelho(disp), bloco).sincronizar(vistos, { vistos = it })
        vistos = r.vistos
        return r
    }

    @Test
    fun primeiraVezMandaTudoEmBlocos() {
        escrever(arvore, "{\"id\":\"arvore\"}".toByteArray())
        escrever(meuLog, bytes(2500))
        escrever("cadernos/c1/anexos/x.png.tmp", bytes(10)) // pela metade: fica de fora
        escrever("outra-coisa/a.txt", bytes(10)) // fora das raízes
        val r = sinc()
        assertEquals(setOf(arvore, meuLog), hub.arquivos.keys)
        assertArrayEquals(bytes(2500), hub.arquivos[meuLog])
        assertEquals(2, r.enviados)
        assertTrue(hub.pedidos.contains("enviar $meuLog 2048"))
        assertEquals(setOf(arvore, meuLog), vistos.keys)
    }

    @Test
    fun segundaVezSemMudancaSoLista() {
        escrever(meuLog, bytes(100))
        sinc()
        hub.pedidos.clear()
        sinc()
        assertEquals(listOf("listar"), hub.pedidos)
    }

    @Test
    fun logQueCresceuMandaSoOFim() {
        escrever(meuLog, bytes(100))
        sinc()
        acrescentar(meuLog, bytes(50, semente = 7))
        hub.pedidos.clear()
        sinc()
        assertEquals(listOf("listar", "enviar $meuLog 100 conferindo"), hub.pedidos)
        assertArrayEquals(File(raiz(), meuLog).readBytes(), hub.arquivos[meuLog])
    }

    @Test
    fun conflitoNoFimMandaInteiro() {
        escrever(meuLog, bytes(100))
        sinc()
        hub.arquivos[meuLog] = bytes(100, semente = 3) // o PC tem outra coisa do mesmo tamanho
        acrescentar(meuLog, bytes(10))
        sinc()
        assertArrayEquals(File(raiz(), meuLog).readBytes(), hub.arquivos[meuLog])
    }

    @Test
    fun compactacaoApagaOSegmentoVelhoNoPc() {
        escrever(meuLog, bytes(100))
        sinc()
        val novo = meuLog.replace("000001", "000002")
        escrever(novo, bytes(30))
        File(raiz(), meuLog).delete()
        val r = sinc()
        assertEquals(setOf(novo), hub.arquivos.keys)
        assertEquals(1, r.apagados)
        assertFalse(meuLog in vistos)
    }

    @Test
    fun tabletNovoBaixaTudoDeVolta() {
        escrever(arvore, "{\"id\":\"arvore\"}".toByteArray())
        escrever("cadernos/c1/caderno.json", "{\"id\":\"c1\"}".toByteArray())
        escrever(meuLog, bytes(3000))
        sinc()
        val copia = HashMap(hub.arquivos)

        // Reinstalou: pasta vazia, nenhum visto, outro aparelho (disp diferente).
        raiz().listFiles()!!.forEach { it.deleteRecursively() }
        vistos = emptyMap()
        val r = Sincronizador(raiz(), hub, Sincronizador.logsDoAparelho(0xbb), 1024)
            .sincronizar(vistos, { vistos = it })
        assertEquals(copia.keys, r.baixados.toSet())
        for ((c, b) in copia) assertArrayEquals(c, b, File(raiz(), c).readBytes())
        assertTrue(raiz().walkTopDown().none { it.name.endsWith(".tmp") })
        hub.pedidos.clear()
        Sincronizador(raiz(), hub, Sincronizador.logsDoAparelho(0xbb), 1024).sincronizar(r.vistos, { })
        assertEquals(listOf("listar"), hub.pedidos)
    }

    @Test
    fun downloadCortadoContinuaDeOndeParou() {
        val c = "cadernos/c2/registros/00000000000000bb-000001.log"
        hub.arquivos[c] = bytes(500)
        escrever("$c.tmp", bytes(200)) // começo certo de uma tentativa anterior
        sinc()
        assertTrue(hub.pedidos.contains("baixar $c 200"))
        assertArrayEquals(bytes(500), File(raiz(), c).readBytes())
    }

    @Test
    fun tmpVelhoDeOutraVersaoBaixaInteiro() {
        val c = "cadernos/c2/registros/00000000000000bb-000001.log"
        hub.arquivos[c] = bytes(500)
        escrever("$c.tmp", bytes(200, semente = 9)) // começo de outra coisa
        sinc()
        assertTrue(hub.pedidos.contains("baixar $c 0"))
        assertArrayEquals(bytes(500), File(raiz(), c).readBytes())
    }

    @Test
    fun meuLogQueSumiuNaoVoltaMesmoSemVisto() {
        hub.arquivos[meuLog] = bytes(10)
        sinc()
        assertFalse(File(raiz(), meuLog).exists())
        assertFalse(meuLog in hub.arquivos)
    }

    @Test
    fun pcSaiNoMeioGuardaOQueJaFoi() {
        for (i in 1..5) escrever("cadernos/c$i/caderno.json", bytes(10, i))
        hub.falharDepoisDe = 3 // listar + 2 envios
        try {
            sinc()
            fail("devia ter falhado")
        } catch (e: ErroSinc) {
            assertTrue(e.foraDeAlcance)
        }
        assertEquals(2, vistos.size)
        // Um dos enviados some daqui antes da próxima: é apagado no PC, não baixado de volta.
        val enviado = vistos.keys.first()
        File(raiz(), enviado).delete()
        hub.falharDepoisDe = null
        sinc()
        assertFalse(File(raiz(), enviado).exists())
        assertFalse(enviado in hub.arquivos)
        assertEquals(4, hub.arquivos.size)
    }

    @Test
    fun mesmoTamanhoConfereEDecideSemMandarSeIgual() {
        escrever(meuLog, bytes(100))
        hub.arquivos[meuLog] = bytes(100)
        sinc()
        assertEquals(listOf("listar"), hub.pedidos)
        assertTrue(meuLog in vistos)
        escrever(arvore, bytes(20))
        hub.arquivos[arvore] = bytes(20, semente = 5)
        sinc()
        assertArrayEquals(bytes(20), hub.arquivos[arvore])
    }

    @Test
    fun arquivoVazioTambemVai() {
        escrever("cadernos/c1/registros/vazio.log", ByteArray(0))
        sinc()
        assertEquals(0, hub.arquivos["cadernos/c1/registros/vazio.log"]!!.size)
    }

    @Test
    fun caminhosQueOHubRecusariaFicamDeFora() {
        assertTrue(Sincronizador.caminhoAceito(meuLog))
        assertFalse(Sincronizador.caminhoAceito("cadernos/c1/nome com espaço.png"))
        assertFalse(Sincronizador.caminhoAceito("cadernos/c1/.oculto"))
        assertFalse(Sincronizador.caminhoAceito("cadernos/c1/fim."))
        assertFalse(Sincronizador.caminhoAceito("a/b/c/d/e/f/g/h/i"))
    }
}

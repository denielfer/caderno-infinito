package br.caderno.sinc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConfigSincTest {
    @get:Rule val pasta = TemporaryFolder()

    @Test
    fun jsonVaiEVolta() {
        val c = ConfigSinc(
            endereco = "192.168.0.10:8766",
            token = "abc",
            aparelhoId = "id-1",
            ultimaSincEm = 123L,
            erro = "falhou",
            vistos = mapOf("arvore/arvore.json" to PlanoSinc.Visto(40, 7, "ff")),
        )
        assertEquals(c, ConfigSinc.deJson(c.paraJson()))
        assertTrue(c.ligada)
    }

    @Test
    fun textoEstragadoVoltaDesligada() {
        assertEquals(ConfigSinc(), ConfigSinc.deJson("{nao é json"))
        assertEquals(ConfigSinc(), ConfigSinc.deJson(null))
        assertFalse(ConfigSinc.deJson("{}").ligada)
        assertNull(ConfigSinc.deJson("{\"endereco\":null,\"ultimaSincEm\":null}").ultimaSincEm)
    }

    @Test
    fun armazemGuardaEmArquivoSemSobrarTmp() {
        val f = File(pasta.root, "sub/sinc.json")
        val a = ArmazemConfigSinc(f)
        assertEquals(ConfigSinc(), a.ler())
        a.atualizar { it.copy(endereco = "pc:8766", token = "t") }
        a.atualizar { it.copy(ultimaSincEm = 9) }
        val outro = ArmazemConfigSinc(f).ler()
        assertEquals("pc:8766", outro.endereco)
        assertEquals(9L, outro.ultimaSincEm)
        assertFalse(File(f.path + ".tmp").exists())
    }

    @Test
    fun enderecoNormaliza() {
        assertEquals("192.168.0.10:8766", EnderecoHub.normalizar(" 192.168.0.10 "))
        assertEquals("192.168.0.10:9000", EnderecoHub.normalizar("http://192.168.0.10:9000/"))
        assertEquals("meu-pc.local:8766", EnderecoHub.normalizar("meu-pc.local"))
        assertNull(EnderecoHub.normalizar(""))
        assertNull(EnderecoHub.normalizar("https://192.168.0.10"))
        assertNull(EnderecoHub.normalizar("192.168.0.10:0"))
        assertNull(EnderecoHub.normalizar("192.168.0.10/x"))
        assertNull(EnderecoHub.normalizar("meu pc"))
        assertEquals("192.168.0.10", EnderecoHub.paraMostrar("192.168.0.10:8766"))
        assertEquals("192.168.0.10:9000", EnderecoHub.paraMostrar("192.168.0.10:9000"))
        assertEquals("http://pc:8766/sinc/v1/acervo/x/", EnderecoHub.url("pc:8766", "acervo/x/"))
    }

    @Test
    fun textoDaUltimaCopia() {
        val agora = 1_000_000_000_000L
        assertEquals("Ainda não fez nenhuma cópia.", TextosSinc.ultimaCopia(null, agora))
        assertEquals("Última cópia: agora há pouco", TextosSinc.ultimaCopia(agora - 20_000, agora))
        assertEquals("Última cópia: há 1 minuto", TextosSinc.ultimaCopia(agora - 61_000, agora))
        assertEquals("Última cópia: há 45 minutos", TextosSinc.ultimaCopia(agora - 45 * 60_000, agora))
        assertEquals("Última cópia: há 1 hora", TextosSinc.ultimaCopia(agora - 70 * 60_000, agora))
        assertEquals("Última cópia: há 5 horas", TextosSinc.ultimaCopia(agora - 5 * 3_600_000, agora))
        assertTrue(TextosSinc.ultimaCopia(agora - 3 * 86_400_000L, agora).startsWith("Última cópia: "))
    }
}

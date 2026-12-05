package br.caderno.sinc

import br.caderno.sinc.PlanoSinc.Acao
import br.caderno.sinc.PlanoSinc.Local
import br.caderno.sinc.PlanoSinc.Remoto
import br.caderno.sinc.PlanoSinc.Visto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanoSincTest {
    private val log = "cadernos/c1/registros/00000000000000aa-000001.log"
    private val anexo = "cadernos/c1/anexos/" + "ab".repeat(32) + ".png"

    @Test
    fun arquivoNovoVaiInteiro() {
        val p = PlanoSinc.planejar(mapOf(log to Local(10, 1)), emptyMap(), emptyMap())
        assertEquals(listOf(Acao.Enviar(log)), p.acoes)
    }

    @Test
    fun logQueCresceuMandaSoOFimConferindoOComeco() {
        val p = PlanoSinc.planejar(
            mapOf(log to Local(30, 2)),
            mapOf(log to Remoto(10, "s1")),
            mapOf(log to Visto(10, 1, "s1")),
        )
        assertEquals(listOf(Acao.Acrescentar(log, 10, conferir = true)), p.acoes)
    }

    @Test
    fun anexoCortadoContinuaSemConferir() {
        val p = PlanoSinc.planejar(mapOf(anexo to Local(100, 1)), mapOf(anexo to Remoto(40, "x")), emptyMap())
        assertEquals(listOf(Acao.Acrescentar(anexo, 40, conferir = false)), p.acoes)
        assertTrue(PlanoSinc.imutavel(anexo))
        assertFalse(PlanoSinc.imutavel(log))
    }

    @Test
    fun igualAoVistoNaoFazNada() {
        val v = Visto(10, 5, "s")
        val p = PlanoSinc.planejar(mapOf(log to Local(10, 5)), mapOf(log to Remoto(10, "s")), mapOf(log to v))
        assertTrue(p.acoes.isEmpty())
        assertEquals(mapOf(log to v), p.vistosMantidos)
    }

    @Test
    fun mesmoTamanhoSemVistoConfereOHash() {
        val p = PlanoSinc.planejar(mapOf(log to Local(10, 5)), mapOf(log to Remoto(10, "s")), emptyMap())
        assertEquals(listOf(Acao.Conferir(log)), p.acoes)
    }

    @Test
    fun pcMudouPorFora() {
        // O visto diz uma coisa e o PC tem outra do mesmo tamanho: confere.
        val p = PlanoSinc.planejar(
            mapOf(log to Local(10, 5)),
            mapOf(log to Remoto(10, "outro")),
            mapOf(log to Visto(10, 5, "s")),
        )
        assertEquals(listOf(Acao.Conferir(log)), p.acoes)
    }

    @Test
    fun pcMaiorQueAquiTrocaOArquivo() {
        // Fim estragado cortado aqui: o tablet vale.
        val p = PlanoSinc.planejar(mapOf(log to Local(8, 9)), mapOf(log to Remoto(10, "s")), mapOf(log to Visto(10, 5, "s")))
        assertEquals(listOf(Acao.Enviar(log)), p.acoes)
    }

    @Test
    fun sumiuDaquiEJaTinhaIdoApagaNoPc() {
        val p = PlanoSinc.planejar(emptyMap(), mapOf(log to Remoto(10, "s")), mapOf(log to Visto(10, 5, "s")))
        assertEquals(listOf(Acao.ApagarNoPc(log)), p.acoes)
    }

    @Test
    fun soNoPcENuncaVistoBaixa() {
        val p = PlanoSinc.planejar(emptyMap(), mapOf(log to Remoto(10, "s"), anexo to Remoto(3, "a")), emptyMap())
        assertEquals(listOf(Acao.Baixar(anexo), Acao.Baixar(log)), p.acoes)
    }

    @Test
    fun logProprioQueSumiuNuncaVoltaDoPc() {
        val proprio = Sincronizador.logsDoAparelho(0xaa)
        val p = PlanoSinc.planejar(emptyMap(), mapOf(log to Remoto(10, "s")), emptyMap(), proprio)
        assertEquals(listOf(Acao.ApagarNoPc(log)), p.acoes)
    }

    @Test
    fun envioVemAntesDosDownloadsEAArvoreAntesDosCadernos() {
        val arvore = "arvore/registros/00000000000000bb-000001.log"
        val p = PlanoSinc.planejar(
            mapOf("arvore/arvore.json" to Local(5, 1)),
            mapOf(log to Remoto(1, "a"), arvore to Remoto(1, "b")),
            emptyMap(),
        )
        assertEquals(listOf(Acao.Enviar("arvore/arvore.json"), Acao.Baixar(arvore), Acao.Baixar(log)), p.acoes)
    }
}

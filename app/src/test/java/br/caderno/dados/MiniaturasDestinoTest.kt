package br.caderno.dados

import br.caderno.modelo.Destino
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MiniaturasDestinoTest {
    @get:Rule val tmp = TemporaryFolder()

    private val caderno = Destino.Caderno("abc")
    private val lugar = Destino.Caderno("abc", Destino.Lugar(10f, 20.5f, 1.25f))

    @Test
    fun cadaDestinoTemAPropriaFotoEOIndiceVemDoDisco() {
        val pasta = tmp.newFolder("miniaturas")
        val m = MiniaturasDestino(pasta)
        m.carregar()
        assertFalse(m.existe(caderno))
        m.gravar(caderno, byteArrayOf(1, 2, 3))
        assertTrue(m.existe(caderno))
        assertFalse(m.existe(lugar))
        assertNotEquals(m.chave(caderno), m.chave(lugar))
        assertArrayEquals(byteArrayOf(1, 2, 3), m.arquivo(m.chave(caderno))!!.readBytes())
        // Gravar de novo troca a foto.
        m.gravar(caderno, byteArrayOf(9))
        assertArrayEquals(byteArrayOf(9), m.arquivo(m.chave(caderno))!!.readBytes())
        assertEquals(listOf("${MiniaturasDestino.hash(caderno)}.jpg"), pasta.list()!!.toList())

        // Outra instância (o app reaberto) acha a foto pelo disco, mas só depois de carregar.
        val outra = MiniaturasDestino(pasta)
        assertFalse(outra.existe(caderno))
        outra.carregar()
        assertTrue(outra.existe(caderno))
    }

    @Test
    fun oLugarLidoDoArquivoDaAMesmaChaveDoQueFoiGravado() {
        // O lugar é gravado arredondado (2 casas); a chave usa o destino codificado, então bate.
        val m = MiniaturasDestino(tmp.newFolder("m"))
        val lido = Destino.ler(lugar.codificar()) as Destino.Caderno
        assertEquals(m.chave(lugar), m.chave(lido))
    }

    @Test
    fun chavesDeOutraOrigemNaoViramArquivo() {
        val m = MiniaturasDestino(tmp.newFolder("m"))
        assertNull(m.arquivo("a".repeat(64) + ".png"))
        assertNull(m.arquivo("destino:../../x"))
        assertNull(m.arquivo("destino:ABCDEF0123456789"))
    }
}

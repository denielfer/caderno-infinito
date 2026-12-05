package br.caderno.tela

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CoresCartaoLinkTest {
    private val azul = 0xFF2563EB.toInt()
    private val branco = 0xFFFFFFFF.toInt()
    private val preto = 0xFF000000.toInt()

    @Test
    fun misturarNasPontasEDoMeio() {
        assertEquals(branco, CoresCartaoLink.misturar(branco, preto, 0f))
        assertEquals(preto, CoresCartaoLink.misturar(branco, preto, 1f))
        assertEquals(0xFF808080.toInt(), CoresCartaoLink.misturar(branco, preto, 0.5f))
    }

    @Test
    fun cartaoValidoSegueOAcentoEOPapel() {
        val claro = CoresCartaoLink.de(azul, escuro = false, valido = true)
        assertEquals(azul, claro.icone)
        val escuro = CoresCartaoLink.de(azul, escuro = true, valido = true)
        assertNotEquals(claro.fundo, escuro.fundo)
        assertNotEquals(claro.titulo, escuro.titulo)
        // Outro estilo visual, outra cor de cartão.
        val verde = CoresCartaoLink.de(0xFF0F9D58.toInt(), escuro = false, valido = true)
        assertNotEquals(claro.borda, verde.borda)
        // Tudo opaco: o cartão tapa o que estiver embaixo.
        for (c in listOf(claro, escuro, verde)) {
            for (cor in listOf(c.fundo, c.borda, c.icone, c.titulo, c.subtitulo)) assertEquals(0xFF, cor ushr 24)
        }
    }

    @Test
    fun acentoTranslucidoViraOpaco() {
        val c = CoresCartaoLink.de(0x402563EB, escuro = false, valido = true)
        assertEquals(azul, c.icone)
    }

    @Test
    fun cartaoQuebradoEhCinzaEmQualquerAcento() {
        assertEquals(CoresCartaoLink.de(azul, false, false), CoresCartaoLink.de(0xFFFF0000.toInt(), false, false))
        assertNotEquals(CoresCartaoLink.de(azul, false, false), CoresCartaoLink.de(azul, true, false))
    }
}

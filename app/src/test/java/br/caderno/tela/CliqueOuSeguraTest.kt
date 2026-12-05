package br.caderno.tela

import br.caderno.modelo.TipoPincel
import br.caderno.tela.CliqueOuSegura.Resultado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliqueOuSeguraTest {
    @Test
    fun cliqueRapido() {
        val g = CliqueOuSegura(350)
        g.apertar(1000)
        assertFalse(g.verificar(1200))
        assertEquals(Resultado.CLIQUE, g.soltar(1349))
        assertFalse(g.apertado)
        assertEquals(Resultado.NADA, g.soltar(1400)) // soltar de novo não repete
    }

    @Test
    fun seguradoAvisaUmaVezESoltarNaoFazNada() {
        val g = CliqueOuSegura(350)
        g.apertar(1000)
        assertTrue(g.verificar(1350))
        assertFalse(g.verificar(1500))
        assertEquals(Resultado.NADA, g.soltar(2000))
    }

    @Test
    fun avisoAtrasadoViraSegurouNaSoltura() {
        val g = CliqueOuSegura(350)
        g.apertar(1000)
        assertEquals(Resultado.SEGUROU, g.soltar(1400))
    }

    @Test
    fun cicloDosPinceis() {
        val c = TipoPincel.CANETA; val mt = TipoPincel.MARCA_TEXTO; val l = TipoPincel.LAPIS
        assertEquals(mt, CliqueOuSegura.pincelVizinho(c, 1))
        assertEquals(l, CliqueOuSegura.pincelVizinho(mt, 1))
        assertEquals(c, CliqueOuSegura.pincelVizinho(l, 1))
        assertEquals(l, CliqueOuSegura.pincelVizinho(c, -1))
        assertEquals(c, CliqueOuSegura.pincelVizinho(mt, -1))
        // As variantes contam como o botão delas: Marcador = Caneta, lápis sem pressão = Lápis.
        assertEquals(mt, CliqueOuSegura.pincelVizinho(TipoPincel.MARCADOR, 1))
        assertEquals(l, CliqueOuSegura.pincelVizinho(TipoPincel.MARCADOR, -1))
        assertEquals(c, CliqueOuSegura.pincelVizinho(TipoPincel.LAPIS_SEM_PRESSAO, 1))
        assertEquals(mt, CliqueOuSegura.pincelVizinho(TipoPincel.LAPIS_SEM_PRESSAO, -1))
    }
}

package br.caderno

import org.junit.Assert.assertEquals
import org.junit.Test

class MedidoresTest {
    @Test
    fun taxaContaAmostrasNaJanela() {
        val m = MedidorTaxa(janelaMs = 1000)
        m.registrar(0, 4)
        m.registrar(500, 4)
        assertEquals(8, m.hz(900))
        assertEquals(4, m.hz(1200))
        assertEquals(0, m.hz(2000))
    }

    @Test
    fun taxaComJanelaMenorEscalaParaPorSegundo() {
        val m = MedidorTaxa(janelaMs = 250)
        m.registrar(0, 60)
        assertEquals(240, m.hz(100))
    }
}

package br.caderno.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoricoVisitasTest {
    private fun v(c: String) = HistoricoVisitas.Visita(c, floatArrayOf(1f, 2f, 3f))

    @Test
    fun voltaNaOrdemInversaPulandoCadernosQueSumiram() {
        val h = HistoricoVisitas()
        h.empilhar(v("a")); h.empilhar(v("b")); h.empilhar(v("c"))
        assertEquals("c", h.voltar { true }!!.caderno)
        // "b" foi para a Lixeira: pula para "a".
        assertEquals("a", h.voltar { it != "b" }!!.caderno)
        assertNull(h.voltar { true })
        assertTrue(h.vazio)
    }

    @Test
    fun guardaNoMaximoOLimite() {
        val h = HistoricoVisitas(limite = 3)
        for (c in listOf("1", "2", "3", "4", "5")) h.empilhar(v(c))
        assertEquals(3, h.tamanho)
        assertEquals(listOf("5", "4", "3"), List(3) { h.voltar { true }!!.caderno })
    }
}

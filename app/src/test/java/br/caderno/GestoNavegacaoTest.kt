package br.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestoNavegacaoTest {
    private val delta = 1e-4f

    @Test
    fun primeiroEventoSoGuardaReferencia() {
        val g = GestoNavegacao()
        assertNull(g.atualizar(listOf(Ponto(10f, 10f))))
    }

    @Test
    fun umDedoFazSoPan() {
        val g = GestoNavegacao()
        g.atualizar(listOf(Ponto(10f, 10f)))
        val m = g.atualizar(listOf(Ponto(25f, 4f)))!!
        assertEquals(15f, m.dx, delta)
        assertEquals(-6f, m.dy, delta)
        assertEquals(1f, m.fator, delta)
    }

    @Test
    fun doisDedosAfastandoDaoZoomNoCentro() {
        val g = GestoNavegacao()
        g.atualizar(listOf(Ponto(90f, 100f), Ponto(110f, 100f)))
        val m = g.atualizar(listOf(Ponto(80f, 100f), Ponto(120f, 100f)))!!
        assertEquals(2f, m.fator, delta)
        assertEquals(0f, m.dx, delta)
        assertEquals(100f, m.focoX, delta)
        assertEquals(100f, m.focoY, delta)
    }

    @Test
    fun doisDedosJuntosDemaisNaoDaoZoom() {
        val g = GestoNavegacao()
        g.atualizar(listOf(Ponto(100f, 100f), Ponto(101f, 100f)))
        val m = g.atualizar(listOf(Ponto(100f, 100f), Ponto(140f, 100f)))!!
        assertEquals(1f, m.fator, delta)
    }

    @Test
    fun reiniciarEvitaSaltoQuandoEntraOutroDedo() {
        val g = GestoNavegacao()
        g.atualizar(listOf(Ponto(0f, 0f)))
        g.reiniciar()
        assertNull(g.atualizar(listOf(Ponto(0f, 0f), Ponto(500f, 500f))))
    }

    @Test
    fun listaVaziaReinicia() {
        val g = GestoNavegacao()
        g.atualizar(listOf(Ponto(0f, 0f)))
        assertNull(g.atualizar(emptyList()))
        assertNull(g.atualizar(listOf(Ponto(50f, 50f))))
    }
}

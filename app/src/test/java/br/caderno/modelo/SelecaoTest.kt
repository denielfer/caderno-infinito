package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class SelecaoTest {
    private val sel = Selecao(listOf(IdElemento(1, 1)), Retangulo(0f, 0f, 100f, 50f))

    @Test
    fun alcasNosCantosNoGiroEDentro() {
        assertEquals(Alca.CANTO_NO, sel.alcaEm(1f, 1f, 5f, 30f))
        assertEquals(Alca.CANTO_SE, sel.alcaEm(99f, 49f, 5f, 30f))
        assertEquals(Alca.GIRAR, sel.alcaEm(50f, -30f, 5f, 30f))
        assertEquals(Alca.MOVER, sel.alcaEm(50f, 25f, 5f, 30f))
        assertNull(sel.alcaEm(300f, 25f, 5f, 30f))
    }

    @Test
    fun moverTransladaPeloArrasto() {
        val d = sel.delta(Alca.MOVER, Afim.IDENTIDADE, 10f, 10f, 25f, 4f)
        assertEquals(15f, d.e, 0f)
        assertEquals(-6f, d.f, 0f)
    }

    @Test
    fun cantoEscalaUniformeComOOpostoParado() {
        // Arrasta o canto SE de (100, 50) para (200, 100): dobra de tamanho em volta do NO.
        val d = sel.delta(Alca.CANTO_SE, Afim.IDENTIDADE, 100f, 50f, 200f, 100f)
        assertEquals(0f, d.x(0f, 0f), 1e-4f)
        assertEquals(0f, d.y(0f, 0f), 1e-4f)
        assertEquals(200f, d.x(100f, 50f), 1e-3f)
        assertEquals(2f, d.escalaMedia, 1e-4f)
    }

    @Test
    fun girarEmVoltaDoCentro() {
        // Do ponto acima do centro (50, -30) até a direita do centro (130, 25): 90° no sentido horário.
        val d = sel.delta(Alca.GIRAR, Afim.IDENTIDADE, 50f, -30f, 130f, 25f)
        assertEquals(50f, d.x(50f, 25f), 1e-3f)
        assertEquals(25f, d.y(50f, 25f), 1e-3f)
        val esperado = Afim.rotacao((PI / 2).toFloat(), 50f, 25f)
        assertEquals(esperado.x(0f, 0f), d.x(0f, 0f), 1e-3f)
        assertEquals(esperado.y(0f, 0f), d.y(0f, 0f), 1e-3f)
    }

    @Test
    fun alcasAcompanhamATransformacaoAcumulada() {
        val s = Selecao(listOf(IdElemento(1, 1)), Retangulo(0f, 0f, 100f, 50f))
        s.transformacao = Afim.translacao(1000f, 0f)
        assertEquals(Alca.CANTO_NO, s.alcaEm(1000f, 0f, 5f, 30f))
        assertNull(s.alcaEm(0f, 0f, 5f, 30f))
    }
}

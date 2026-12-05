package br.caderno

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportTest {
    private val delta = 1e-4f

    @Test
    fun idaEVoltaEntreTelaEMundo() {
        val v = Viewport(escala = 2.5f, deslocX = 30f, deslocY = -12f)
        assertEquals(17f, v.paraMundoX(v.paraTelaX(17f)), delta)
        assertEquals(-8f, v.paraMundoY(v.paraTelaY(-8f)), delta)
    }

    @Test
    fun moverDesloca() {
        val v = Viewport()
        v.mover(10f, -5f)
        assertEquals(10f, v.paraTelaX(0f), delta)
        assertEquals(-5f, v.paraTelaY(0f), delta)
    }

    @Test
    fun zoomMantemOFocoParado() {
        val v = Viewport(escala = 1f, deslocX = 40f, deslocY = 20f)
        val focoX = 300f
        val focoY = 200f
        val mundoX = v.paraMundoX(focoX)
        val mundoY = v.paraMundoY(focoY)
        v.zoom(3f, focoX, focoY)
        assertEquals(3f, v.escala, delta)
        assertEquals(focoX, v.paraTelaX(mundoX), delta)
        assertEquals(focoY, v.paraTelaY(mundoY), delta)
    }

    @Test
    fun zoomRespeitaLimitesEContinuaComFocoParado() {
        val v = Viewport()
        val mundoX = v.paraMundoX(500f)
        v.zoom(1000f, 500f, 0f)
        assertEquals(Viewport.ESCALA_MAX, v.escala, delta)
        assertEquals(500f, v.paraTelaX(mundoX), 1e-3f)
        v.zoom(1e-6f, 0f, 0f)
        assertEquals(Viewport.ESCALA_MIN, v.escala, delta)
    }

    @Test
    fun zoomInvalidoNaoMudaNada() {
        val v = Viewport(escala = 2f, deslocX = 1f, deslocY = 1f)
        v.zoom(0f, 10f, 10f)
        v.zoom(Float.NaN, 10f, 10f)
        v.zoom(-2f, 10f, 10f)
        assertEquals(2f, v.escala, delta)
        assertEquals(1f, v.deslocX, delta)
    }

    @Test
    fun reiniciarVoltaAoInicio() {
        val v = Viewport(escala = 4f, deslocX = 9f, deslocY = 9f)
        v.reiniciar()
        assertEquals(1f, v.escala, delta)
        assertEquals(0f, v.deslocX, delta)
        assertEquals(0f, v.deslocY, delta)
    }
}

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
    fun alcasNosMeiosDosLadosSoQuandoPermitido() {
        assertEquals(Alca.LADO_N, sel.alcaEm(50f, 1f, 5f, 30f))
        assertEquals(Alca.LADO_L, sel.alcaEm(99f, 25f, 5f, 30f))
        assertEquals(Alca.LADO_S, sel.alcaEm(50f, 49f, 5f, 30f))
        assertEquals(Alca.LADO_O, sel.alcaEm(1f, 25f, 5f, 30f))
        val semLados = Selecao(listOf(IdElemento(1, 1)), Retangulo(0f, 0f, 100f, 50f), lados = false)
        assertEquals(Alca.MOVER, semLados.alcaEm(99f, 25f, 5f, 30f))
    }

    @Test
    fun ladoEsticaSoNumEixoComOOpostoParado() {
        // Lado leste de x = 100 para 150: só a largura cresce 1,5x, o lado oeste fica parado.
        val d = sel.delta(Alca.LADO_L, Afim.IDENTIDADE, 100f, 25f, 150f, 80f)
        assertEquals(0f, d.x(0f, 0f), 1e-4f)
        assertEquals(150f, d.x(100f, 0f), 1e-3f)
        assertEquals(50f, d.y(100f, 50f), 1e-4f)
        // Lado norte de y = 0 para -50: a altura dobra em volta da base.
        val n = sel.delta(Alca.LADO_N, Afim.IDENTIDADE, 50f, 0f, 70f, -50f)
        assertEquals(50f, n.y(0f, 50f), 1e-4f)
        assertEquals(-50f, n.y(0f, 0f), 1e-3f)
        assertEquals(100f, n.x(100f, 0f), 1e-4f)
        // Passar do lado oposto não espelha: fica no mínimo.
        val m = sel.delta(Alca.LADO_O, Afim.IDENTIDADE, 0f, 25f, 300f, 25f)
        assertEquals(100f - 100f * Selecao.ESCALA_MIN, m.x(0f, 0f), 1e-3f)
    }

    @Test
    fun ladoDeCaixaGiradaEsticaAoLongoDoEixoDela() {
        // Caixa girada 90° em volta da origem: a largura (eixo x local) aponta para baixo no mundo.
        val s = Selecao(listOf(IdElemento(1, 1)), Retangulo(0f, 0f, 100f, 50f))
        val giro = Afim.rotacao((PI / 2).toFloat(), 0f, 0f)
        s.transformacao = giro
        val l = s.meiosDosLados()
        // O meio do lado leste (100, 25) local fica em (-25, 100) no mundo; puxa 100 para baixo.
        val d = s.delta(Alca.LADO_L, giro, l[2], l[3], l[2], l[3] + 100f)
        val t = d.apos(giro)
        // Local (100, 0) vai a 200 no eixo; (0, 50) não mexe.
        assertEquals(200f, t.y(100f, 0f), 1e-2f)
        assertEquals(0f, t.y(0f, 50f), 1e-3f)
        assertEquals(-50f, t.x(0f, 50f), 1e-3f)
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

package br.caderno.ui

import br.caderno.Ponto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class GeometriaAnelTest {
    // Densidade 1: os tamanhos em pixels são os próprios dp (anel 72, cor 24, tolerância 10, roda 110).
    private val geo = GeometriaAnel.emDp(1f)
    private val c = Ponto(500f, 400f)

    @Test
    fun espacosComecamNoTopoEmSentidoHorario() {
        assertPonto(Ponto(500f, 328f), geo.posicaoEspaco(c, 0))
        assertPonto(Ponto(572f, 400f), geo.posicaoEspaco(c, 2))
        assertPonto(Ponto(500f, 472f), geo.posicaoEspaco(c, 4))
        assertPonto(Ponto(428f, 400f), geo.posicaoEspaco(c, 6))
    }

    @Test
    fun espacoSobOPontoEmCadaUmaDasOitoPosicoes() {
        for (i in 0 until 8) {
            val p = geo.posicaoEspaco(c, i)
            assertEquals(i, geo.espacoNoPonto(c, p.x, p.y))
            // Perto da borda do círculo, para fora e para dentro do anel, ainda conta.
            val a = 2 * Math.PI * i / 8
            val fora = 30f
            assertEquals(i, geo.espacoNoPonto(c, p.x + fora * sin(a).toFloat(), p.y - fora * cos(a).toFloat()))
            assertEquals(i, geo.espacoNoPonto(c, p.x - fora * sin(a).toFloat(), p.y + fora * cos(a).toFloat()))
        }
    }

    @Test
    fun foraDosEspacosNaoApontaNenhum() {
        assertNull(geo.espacoNoPonto(c, c.x, c.y)) // meio do anel
        assertNull(geo.espacoNoPonto(c, c.x + 30f, c.y)) // entre o meio e o espaço da direita
        assertNull(geo.espacoNoPonto(c, c.x, c.y - 140f)) // além do anel, em cima
        assertNull(geo.espacoNoPonto(c, c.x + 300f, c.y + 300f)) // longe
    }

    @Test
    fun zonaDaRodaSoAbaixoDoAnel() {
        assertTrue(geo.naZonaDaRoda(c, c.x, c.y + 150f))
        assertTrue(geo.naZonaDaRoda(c, c.x + 60f, c.y + 150f)) // ~22° do "para baixo"
        assertTrue(geo.naZonaDaRoda(c, c.x - 60f, c.y + 150f))
        assertFalse(geo.naZonaDaRoda(c, c.x + 150f, c.y + 150f)) // 45°: na diagonal, não
        assertFalse(geo.naZonaDaRoda(c, c.x + 150f, c.y)) // ao lado
        assertFalse(geo.naZonaDaRoda(c, c.x - 150f, c.y))
        assertFalse(geo.naZonaDaRoda(c, c.x, c.y - 150f)) // acima
        assertFalse(geo.naZonaDaRoda(c, c.x, c.y + 80f)) // ainda no anel (espaço de baixo)
    }

    @Test
    fun zonaDaRodaNuncaSobrepoeOEspacoDeBaixo() {
        var y = c.y
        while (y < c.y + 300f) {
            assertFalse(geo.naZonaDaRoda(c, c.x, y) && geo.espacoNoPonto(c, c.x, y) != null)
            y += 0.5f
        }
    }

    @Test
    fun hsvParaArgbEmCoresConhecidas() {
        assertEquals(0xFFFF0000.toInt(), GeometriaAnel.hsvParaArgb(0f, 1f, 1f))
        assertEquals(0xFFFF0000.toInt(), GeometriaAnel.hsvParaArgb(360f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), GeometriaAnel.hsvParaArgb(120f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), GeometriaAnel.hsvParaArgb(240f, 1f, 1f))
        assertEquals(0xFFFFFF00.toInt(), GeometriaAnel.hsvParaArgb(60f, 1f, 1f))
        assertEquals(0xFFFFFFFF.toInt(), GeometriaAnel.hsvParaArgb(200f, 0f, 1f))
        assertEquals(0xFF000000.toInt(), GeometriaAnel.hsvParaArgb(200f, 1f, 0f))
        assertEquals(0xFF808080.toInt(), GeometriaAnel.hsvParaArgb(0f, 0f, 0.5f))
    }

    @Test
    fun argbParaHsvEIdaEVolta() {
        assertArrayEquals(floatArrayOf(0f, 1f, 1f), GeometriaAnel.argbParaHsv(0xFFFF0000.toInt()), 1e-4f)
        assertArrayEquals(floatArrayOf(120f, 1f, 1f), GeometriaAnel.argbParaHsv(0xFF00FF00.toInt()), 1e-4f)
        assertArrayEquals(floatArrayOf(240f, 1f, 1f), GeometriaAnel.argbParaHsv(0xFF0000FF.toInt()), 1e-4f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), GeometriaAnel.argbParaHsv(0xFF000000.toInt()), 1e-4f)
        for (cor in listOf(0xFF1E5BD8, 0xFFD32F2F, 0xFF2E7D32, 0xFFEF6C00, 0xFF7B1FA2, 0xFF757575, 0xFFFBC02D, 0xFFFFFFFF).map { it.toInt() }) {
            val hsv = GeometriaAnel.argbParaHsv(cor)
            assertEquals(cor, GeometriaAnel.hsvParaArgb(hsv[0], hsv[1], hsv[2]))
        }
    }

    @Test
    fun pontoCorPontoNaRoda() {
        for (h in 0 until 360 step 15) {
            for (s in listOf(0.1f, 0.5f, 1f)) {
                val p = geo.pontoNaRoda(c, h.toFloat(), s)
                assertTrue(geo.naRoda(c, p.x, p.y, folga = 0.01f))
                val hs = geo.matizSaturacao(c, p.x, p.y)
                assertEquals(0f, diferencaAngular(h.toFloat(), hs[0]), 0.01f)
                assertEquals(s, hs[1], 1e-4f)
                val p2 = geo.pontoNaRoda(c, hs[0], hs[1])
                assertPonto(p, p2)
            }
        }
        // Matiz 0 (vermelho) à direita do centro da roda, 90 embaixo (sentido horário da tela).
        val r = geo.centroRoda(c)
        assertEquals(0f, geo.matizSaturacao(c, r.x + 50f, r.y)[0], 1e-3f)
        assertEquals(90f, geo.matizSaturacao(c, r.x, r.y + 50f)[0], 1e-3f)
        // Fora da roda, a saturação fica em 1.
        assertEquals(1f, geo.matizSaturacao(c, r.x + 500f, r.y)[1], 0f)
    }

    @Test
    fun corDaRodaBateComHsv() {
        val r = geo.centroRoda(c)
        val hs = geo.matizSaturacao(c, r.x + geo.raioRoda, r.y)
        assertEquals(0xFFFF0000.toInt(), GeometriaAnel.hsvParaArgb(hs[0], hs[1], 1f))
        val meio = geo.matizSaturacao(c, r.x, r.y)
        assertEquals(0xFFFFFFFF.toInt(), GeometriaAnel.hsvParaArgb(meio[0], meio[1], 1f))
    }

    @Test
    fun faixaDeBrilho() {
        val f = geo.faixaBrilho(c)
        assertEquals(1f, geo.brilhoNaFaixa(c, f.topo), 1e-5f)
        assertEquals(0f, geo.brilhoNaFaixa(c, f.base), 1e-5f)
        assertEquals(0.5f, geo.brilhoNaFaixa(c, (f.topo + f.base) / 2), 1e-5f)
        assertEquals(1f, geo.brilhoNaFaixa(c, f.topo - 100f), 0f)
        assertEquals(0.25f, geo.brilhoNaFaixa(c, geo.yNaFaixa(c, 0.25f)), 1e-5f)
        // A faixa fica à direita da roda, sem encostar nela.
        assertTrue(f.esquerda > geo.centroRoda(c).x + geo.raioRoda)
    }

    @Test
    fun rodaEPainelFicamAbaixoDoAnel() {
        val painel = geo.painelRoda(c)
        assertTrue(painel.topo > c.y + geo.raioExterno)
        assertTrue(geo.naRoda(c, geo.centroRoda(c).x, geo.centroRoda(c).y))
        assertNull(geo.espacoNoPonto(c, geo.centroAmostra(c).x, geo.centroAmostra(c).y))
        assertFalse(geo.naRoda(c, geo.centroAmostra(c).x, geo.centroAmostra(c).y))
    }

    @Test
    fun ajusteDoCentroNasQuatroBordas() {
        val area = GeometriaAnel.Retangulo(0f, 0f, 1000f, 800f)
        // Só o anel + botãozinho da roda: 96 para cima e para os lados, 138 para baixo.
        fun ajusta(x: Float, y: Float) = geo.ajustarCentro(x, y, area, comBotao = true, comRoda = false)
        assertPonto(Ponto(500f, 400f), ajusta(500f, 400f))
        assertPonto(Ponto(96f, 400f), ajusta(10f, 400f))
        assertPonto(Ponto(904f, 400f), ajusta(990f, 400f))
        assertPonto(Ponto(500f, 96f), ajusta(500f, 10f))
        assertPonto(Ponto(500f, 662f), ajusta(500f, 790f))
        assertPonto(Ponto(96f, 662f), ajusta(-50f, 2000f))

        // Com a roda aberta, o conjunto é mais largo e bem mais alto.
        fun comRoda(x: Float, y: Float) = geo.ajustarCentro(x, y, area, comBotao = true, comRoda = true)
        val ext = geo.extensao(comBotao = true, comRoda = true)
        assertPonto(Ponto(-ext.esquerda, 400f), comRoda(10f, 400f))
        assertPonto(Ponto(1000f - ext.direita, 400f), comRoda(990f, 400f))
        assertPonto(Ponto(500f, 800f - ext.base), comRoda(500f, 790f))
        assertPonto(Ponto(500f, -ext.topo), comRoda(500f, 10f))
        // Tudo inteiro dentro da área.
        val p = comRoda(990f, 790f)
        val painel = geo.painelRoda(p)
        assertTrue(area.contem(painel.esquerda, painel.topo) && area.contem(painel.direita, painel.base))
    }

    @Test
    fun ajusteCentralizaQuandoNaoCabe() {
        val area = GeometriaAnel.Retangulo(0f, 0f, 100f, 100f)
        assertPonto(Ponto(50f, 50f), GeometriaAnel.encaixar(0f, 0f, GeometriaAnel.Retangulo(-80f, -80f, 80f, 80f), area))
    }

    @Test
    fun rastroIgnoraOTrechoRapidoAteABorda() {
        // Encostou, ficou parado, e saiu rápido: vale onde encostou.
        val r = RastroNaRoda(velocidadeFirme = 0.2f)
        r.reiniciar(0, 0f, 0f, firme = true)
        r.adicionar(300, 1f, 0f)
        r.adicionar(310, 20f, 0f)
        r.adicionar(320, 40f, 0f)
        r.adicionar(330, 60f, 0f)
        assertPonto(Ponto(0f, 0f), r.pontoFirme(340, 80f, 0f)!!)
    }

    @Test
    fun rastroValeOUltimoPontoDoAjusteLento() {
        val r = RastroNaRoda(velocidadeFirme = 0.2f)
        r.reiniciar(0, 0f, 0f, firme = true)
        var t = 0L
        var x = 0f
        repeat(20) { // 0,1 px/ms: ajuste fino
            t += 10
            x += 1f
            r.adicionar(t, x, 0f)
        }
        val ultimoLento = x
        repeat(5) { // 2 px/ms: a ida até o anel
            t += 10
            x += 20f
            r.adicionar(t, x, 0f)
        }
        val p = r.pontoFirme(t + 10, x + 20f, 0f)!!
        // O último ponto lento, ou um pouco antes dele (a janela de 50 ms enxerga o arranque).
        assertTrue(p.x <= ultimoLento && p.x >= ultimoLento - 6f)
    }

    @Test
    fun rastroDePassagemRapidaNaoTemPontoFirme() {
        val r = RastroNaRoda(velocidadeFirme = 0.2f)
        r.reiniciar(0, 0f, 0f, firme = false)
        r.adicionar(10, 20f, 0f)
        r.adicionar(20, 40f, 0f)
        assertNull(r.pontoFirme(30, 60f, 0f))
    }

    private fun assertPonto(esperado: Ponto, real: Ponto) {
        assertEquals("x", esperado.x, real.x, 0.01f)
        assertEquals("y", esperado.y, real.y, 0.01f)
    }

    private fun diferencaAngular(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }
}

package br.caderno.ui

import br.caderno.Ponto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometriaSubCoresTest {
    private val geo = GeometriaSubCores.emDp(densidade = 2f, raioPivo = 48f)
    private val area = GeometriaAnel.Retangulo(0f, 0f, 2000f, 1400f)

    private fun dentro(l: GeometriaSubCores.Leiaute) {
        val e = geo.extensao(l.paraCima)
        assertTrue(l.pivo.x + e.esquerda >= area.esquerda - 0.01f && l.pivo.x + e.direita <= area.direita + 0.01f)
        assertTrue(l.pivo.y + e.topo >= area.topo - 0.01f && l.pivo.y + e.base <= area.base + 0.01f)
    }

    @Test
    fun noMeioFicaAcimaSemDeslocar() {
        val l = geo.posicionar(Ponto(1000f, 700f), area)
        assertTrue(l.paraCima)
        assertEquals(Ponto(1000f, 700f), l.pivo)
        for (k in 0 until geo.quantidade) assertTrue(geo.posicaoTom(l, k).y < l.pivo.y)
        assertTrue(geo.centroX(l).y > l.pivo.y)
    }

    @Test
    fun tonsDoClaroAEsquerdaAoEscuroADireita() {
        val l = geo.posicionar(Ponto(1000f, 700f), area)
        for (k in 1 until geo.quantidade) assertTrue(geo.posicaoTom(l, k).x > geo.posicaoTom(l, k - 1).x)
    }

    @Test
    fun tonsNaoSeSobrepoem() {
        val l = geo.posicionar(Ponto(1000f, 700f), area)
        for (k in 1 until geo.quantidade) {
            val a = geo.posicaoTom(l, k - 1)
            val b = geo.posicaoTom(l, k)
            assertTrue(kotlin.math.hypot(a.x - b.x, a.y - b.y) > 2 * geo.raioTom)
        }
    }

    @Test
    fun pertoDoTopoViraParaBaixo() {
        val l = geo.posicionar(Ponto(1000f, 170f), area)
        assertFalse(l.paraCima)
        assertEquals(Ponto(1000f, 170f), l.pivo)
        for (k in 0 until geo.quantidade) assertTrue(geo.posicaoTom(l, k).y > l.pivo.y)
        assertTrue(geo.centroX(l).y < l.pivo.y)
        dentro(l)
    }

    @Test
    fun coladoNoTopoEscolheOMenorDeslocamento() {
        // Nem para cima nem para baixo cabe sem deslocar: para baixo (só o ✕ sobra) desloca menos.
        val l = geo.posicionar(Ponto(1000f, 80f), area)
        assertFalse(l.paraCima)
        dentro(l)
    }

    @Test
    fun pertoDaBordaDesloca() {
        val l = geo.posicionar(Ponto(40f, 700f), area)
        assertTrue(l.paraCima)
        assertTrue(l.pivo.x > 40f)
        dentro(l)
    }

    @Test
    fun acertaTomXEPivo() {
        val l = geo.posicionar(Ponto(1000f, 700f), area)
        for (k in 0 until geo.quantidade) {
            val p = geo.posicaoTom(l, k)
            assertEquals(k, geo.tomNoPonto(l, p.x + geo.raioTom, p.y))
        }
        assertNull(geo.tomNoPonto(l, l.pivo.x, l.pivo.y))
        val x = geo.centroX(l)
        assertTrue(geo.noX(l, x.x, x.y))
        assertTrue(geo.noPivo(l, l.pivo.x, l.pivo.y))
        assertFalse(geo.noX(l, l.pivo.x, l.pivo.y))
        assertNull(geo.tomNoPonto(l, x.x, x.y))
    }

    @Test
    fun pivoEXNaoDisputamOMesmoPonto() {
        val l = geo.posicionar(Ponto(1000f, 700f), area)
        var y = l.pivo.y
        while (y < geo.centroX(l).y) {
            assertFalse(geo.noPivo(l, l.pivo.x, y) && geo.noX(l, l.pivo.x, y))
            y += 1f
        }
    }

    @Test
    fun permanenciaDisparaDepoisDaEspera() {
        val p = Permanencia(500)
        assertTrue(p.atualizar(2, 1000))
        assertFalse(p.pronto(1499))
        assertEquals(1L, p.restante(1499))
        assertFalse(p.atualizar(2, 1200)) // mesmo alvo: não recomeça
        assertTrue(p.pronto(1500))
    }

    @Test
    fun permanenciaRecomecaAoTrocarDeAlvo() {
        val p = Permanencia(500)
        p.atualizar(2, 1000)
        p.atualizar(3, 1400)
        assertFalse(p.pronto(1600))
        assertTrue(p.pronto(1900))
        p.atualizar(null, 2000)
        assertFalse(p.pronto(9999))
        assertNull(p.restante(9999))
    }

    @Test
    fun permanenciaBloqueadaSoVoltaAoTrocarDeAlvo() {
        val p = Permanencia(500)
        p.atualizar(2, 0)
        p.bloquear()
        assertFalse(p.pronto(5000))
        assertNull(p.restante(5000))
        p.atualizar(2, 6000)
        assertFalse(p.pronto(7000))
        p.atualizar(4, 7000)
        assertTrue(p.pronto(7500))
    }

    @Test
    fun permanenciaReportaProgressoDeZeroAUm() {
        val p = Permanencia(500)
        assertEquals(0f, p.progresso(1000), 1e-4f)
        p.atualizar(2, 1000)
        assertEquals(0f, p.progresso(1000), 1e-4f)
        assertEquals(0.5f, p.progresso(1250), 1e-4f)
        assertEquals(1f, p.progresso(1500), 1e-4f)
        assertEquals(1f, p.progresso(2000), 1e-4f)
        p.bloquear()
        assertEquals(0f, p.progresso(2000), 1e-4f)
        p.atualizar(3, 2000)
        p.limpar()
        assertEquals(0f, p.progresso(2250), 1e-4f)
    }
}

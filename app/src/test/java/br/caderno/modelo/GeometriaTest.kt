package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GeometriaTest {
    private val d = 1e-4f

    @Test
    fun composicaoAplicaPrimeiroODaDireita() {
        val t = Afim.translacao(10f, 0f)
        val s = Afim.escala(2f, 0f, 0f)
        val st = s.apos(t) // translada, depois escala
        assertEquals(22f, st.x(1f, 0f), d)
        val ts = t.apos(s) // escala, depois translada
        assertEquals(12f, ts.x(1f, 0f), d)
    }

    @Test
    fun inversaDesfaz() {
        val a = Afim.rotacao(0.7f, 3f, -2f).apos(Afim.escala(2.5f, 1f, 1f)).apos(Afim.translacao(5f, 9f))
        val inv = a.inversa()!!
        val x = a.x(4f, -6f); val y = a.y(4f, -6f)
        assertEquals(4f, inv.x(x, y), 1e-3f)
        assertEquals(-6f, inv.y(x, y), 1e-3f)
        assertNull(Afim(0f, 0f, 0f, 0f).inversa())
    }

    @Test
    fun rotacaoDeNoventaGrausEmVoltaDoCentro() {
        // y para baixo: 90° leva (1, 0) a (0, 1) em volta da origem.
        val r = Afim.rotacao((PI / 2).toFloat(), 0f, 0f)
        assertEquals(0f, r.x(1f, 0f), d)
        assertEquals(1f, r.y(1f, 0f), d)
        val rc = Afim.rotacao((PI / 2).toFloat(), 5f, 5f)
        assertEquals(5f, rc.x(5f, 5f), d)
        assertEquals(5f, rc.y(5f, 5f), d)
        assertEquals(1f, r.escalaMedia, d)
    }

    @Test
    fun escalaMantemOCentroParadoETemEscalaMedia() {
        val s = Afim.escala(3f, 10f, 20f)
        assertEquals(10f, s.x(10f, 20f), d)
        assertEquals(20f, s.y(10f, 20f), d)
        assertEquals(3f, s.escalaMedia, d)
    }

    @Test
    fun caixaTransformadaContemOsCantosGirados() {
        val r = Retangulo(0f, 0f, 10f, 10f)
        val g = Afim.rotacao((PI / 4).toFloat(), 5f, 5f).aplicar(r)
        assertEquals(5f - 7.0711f, g.esq, 1e-3f)
        assertEquals(5f + 7.0711f, g.dir, 1e-3f)
    }

    @Test
    fun retanguloUniaoEIntersecao() {
        val a = Retangulo(0f, 0f, 10f, 10f)
        val b = Retangulo(20f, 5f, 30f, 6f)
        assertFalse(a.intersecta(b))
        assertTrue(a.intersecta(Retangulo(10f, 10f, 11f, 11f)))
        assertEquals(Retangulo(0f, 0f, 30f, 10f), a.uniao(b))
        assertEquals(a, Retangulo.VAZIO.uniao(a))
        assertFalse(Retangulo.VAZIO.intersecta(a))
    }

    @Test
    fun distanciaAoSegmento() {
        assertEquals(3f, Geo.distanciaSegmento(5f, 3f, 0f, 0f, 10f, 0f), d)
        assertEquals(5f, Geo.distanciaSegmento(-3f, 4f, 0f, 0f, 10f, 0f), d) // antes do início
        assertEquals(2f, Geo.distanciaSegmento(2f, 0f, 0f, 0f, 0f, 0f), d) // segmento de um ponto
    }

    @Test
    fun pontoNoPoligono() {
        val quadrado = floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)
        assertTrue(Geo.dentroDoPoligono(5f, 5f, quadrado))
        assertFalse(Geo.dentroDoPoligono(15f, 5f, quadrado))
        // Forma em "C": o vão não está dentro.
        val c = floatArrayOf(0f, 0f, 10f, 0f, 10f, 3f, 3f, 3f, 3f, 7f, 10f, 7f, 10f, 10f, 0f, 10f)
        assertFalse(Geo.dentroDoPoligono(7f, 5f, c))
        assertTrue(Geo.dentroDoPoligono(1f, 5f, c))
    }

    @Test
    fun retanguloAlinhadoSoSemRotacao() {
        val r = Retangulo(10f, 20f, 110f, 220f)
        val reto = floatArrayOf(10f, 20f, 110f, 20f, 110f, 220f, 10f, 220f)
        assertEquals(r, Geo.retanguloAlinhado(reto))
        // Girado 90° (cantos começando por um lado vertical) continua alinhado.
        val noventa = floatArrayOf(110f, 20f, 110f, 220f, 10f, 220f, 10f, 20f)
        assertEquals(r, Geo.retanguloAlinhado(noventa))
        // Girado 30°: precisa do caminho.
        val a = Afim(0.866f, 0.5f, -0.5f, 0.866f, 0f, 0f)
        val girado = FloatArray(8) { i -> if (i % 2 == 0) a.x(reto[i], reto[i + 1]) else a.y(reto[i - 1], reto[i]) }
        assertEquals(null, Geo.retanguloAlinhado(girado))
    }

    @Test
    fun tracejarSegueOPadraoEmVoltaDoContorno() {
        val tudo = Retangulo(-1000f, -1000f, 1000f, 1000f)
        val saida = FloatArray(400)
        // Quadrado 100 x 100, traço 6 + vão 4: 400 de perímetro = 40 períodos.
        val q = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)
        val n = Geo.tracejar(q, 4, true, 6f, 4f, 0f, tudo, saida)
        assertEquals(40, n)
        var soma = 0f
        for (i in 0 until n) soma += kotlin.math.hypot(saida[4 * i + 2] - saida[4 * i], saida[4 * i + 3] - saida[4 * i + 1])
        assertEquals(240f, soma, 0.01f)
        assertEquals(0f, saida[0], 1e-4f); assertEquals(6f, saida[2], 1e-4f)
        // Fase 3: começa no meio do primeiro traço; um traço atravessa a quina e vira dois pedaços.
        val m = Geo.tracejar(q, 4, true, 6f, 4f, 3f, tudo, saida)
        soma = 0f
        for (i in 0 until m) soma += kotlin.math.hypot(saida[4 * i + 2] - saida[4 * i], saida[4 * i + 3] - saida[4 * i + 1])
        assertEquals(240f, soma, 0.01f)
        assertEquals(3f, saida[2], 1e-4f)
    }

    @Test
    fun tracejarSoGeraODaTelaEMantemOPadrao() {
        val saida = FloatArray(4000)
        // Linha enorme (zoom alto): só os traços dentro de x 0..100 saem, alinhados ao padrão.
        val linha = floatArrayOf(-1_000_000f, 50f, 1_000_000f, 50f)
        val n = Geo.tracejar(linha, 2, false, 6f, 4f, 0f, Retangulo(0f, 0f, 100f, 100f), saida)
        assertTrue(n in 10..11)
        for (i in 0 until n) {
            assertTrue(saida[4 * i] >= -1e-3f && saida[4 * i + 2] <= 100.001f)
            // Início de cada traço inteiro cai num múltiplo de 10 (o padrão vem de -1e6).
            if (saida[4 * i + 2] - saida[4 * i] > 5.9f) assertEquals(0f, ((saida[4 * i] % 10f) + 10f) % 10f, 0.05f)
        }
        // Fora da tela: nada.
        assertEquals(0, Geo.tracejar(linha, 2, false, 6f, 4f, 0f, Retangulo(0f, 200f, 100f, 300f), saida))
        // Saída cheia: para no limite em vez de estourar.
        assertEquals(1, Geo.tracejar(linha, 2, false, 6f, 4f, 0f, Retangulo(0f, 0f, 100f, 100f), FloatArray(4)))
    }
}

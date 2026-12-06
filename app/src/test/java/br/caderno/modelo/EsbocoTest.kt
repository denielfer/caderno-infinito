package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EsbocoTest {
    @Test
    fun decimarGuardaPontasEDescartaOsMuitoPerto() {
        val xs = floatArrayOf(0f, 0.1f, 0.2f, 1.5f, 1.6f, 3f)
        val ys = FloatArray(6)
        val saida = IntArray(6)
        val k = Esboco.decimar(xs, ys, 6, 1f, saida)
        assertEquals(listOf(0, 3, 5), saida.take(k))
        // Distância zero: nada some.
        assertEquals(6, Esboco.decimar(xs, ys, 6, 0f, saida))
        assertEquals(1, Esboco.decimar(xs, ys, 1, 1f, saida))
        assertEquals(0, Esboco.decimar(xs, ys, 0, 1f, saida))
    }

    @Test
    fun larguraECorSeguemOPincel() {
        val cena = Cena(Aux.DISP_A)
        val caneta = Estilo(TipoPincel.CANETA, 0xFF112233.toInt(), 4f, 0.2f)
        val r = Aux.cria(cena, Aux.linha(0f, 10f, pressao = 0.2f), caneta)
        cena.aplicar(r)
        val t = cena.traco(r.id)!!
        // Pressão no máximo da sensibilidade: espessura máxima da caneta, cor sem mudar.
        assertEquals(2f * caneta.meiaLargura(0.2f), Esboco.largura(t), 1e-4f)
        assertEquals(0xFF112233.toInt(), Esboco.cor(t))

        val lapis = Estilo(TipoPincel.LAPIS, 0xFF000000.toInt(), 2f, 0.4f)
        val r2 = Aux.cria(cena, Aux.linha(0f, 10f, pressao = 0f), lapis)
        cena.aplicar(r2)
        // Lápis de leve: fica translúcido (opacidade mínima do lápis).
        val alfa = Esboco.cor(cena.traco(r2.id)!!) ushr 24
        assertEquals(Math.round(255 * LAPIS_OPACIDADE_MIN), alfa)
    }

    @Test
    fun nivelSobeQuandoOZoomAfasta() {
        var anterior = -1
        for (e in listOf(0.5f, 0.3f, 0.2f, 0.1f, 0.05f, 0.01f)) {
            val n = NivelDetalhe.nivel(e)
            assertTrue("nível não pode cair ao afastar", n >= anterior)
            // A imagem tem pelo menos ~3/4 px por px da tela.
            assertTrue(NivelDetalhe.pxPorUnidade(n) >= 0.75f * e - 1e-6f || n == NivelDetalhe.MAX_NIVEL)
            anterior = n
        }
        assertEquals(0, NivelDetalhe.nivel(0.5f))
        assertEquals(NivelDetalhe.MAX_NIVEL, NivelDetalhe.nivel(0f))
    }

    @Test
    fun modoDeImagensTemFolga() {
        assertTrue(NivelDetalhe.usarImagens(0.49f, jaUsando = false))
        assertFalse(NivelDetalhe.usarImagens(0.52f, jaUsando = false))
        // Já usando, só sai acima do limiar de saída.
        assertTrue(NivelDetalhe.usarImagens(0.52f, jaUsando = true))
        assertFalse(NivelDetalhe.usarImagens(0.6f, jaUsando = true))
    }

    @Test
    fun chavesDeBlocoNaoColidem() {
        val chaves = HashSet<Long>()
        for (n in 0..3) for (x in -3..3) for (y in -3..3) chaves += NivelDetalhe.chave(n, x, y)
        assertEquals(4 * 7 * 7, chaves.size)
        assertEquals(-1, NivelDetalhe.bloco(-0.5f, 0))
        assertEquals(1, NivelDetalhe.bloco(2048f, 1))
        assertEquals(Retangulo(-2048f, 0f, 0f, 2048f), NivelDetalhe.area(1, -1, 0))
    }

    @Test
    fun regravacaoComecaPeloCentro() {
        val centros = listOf(100f to 100f, 0f to 0f, 10f to 0f, -50f to 0f)
        assertEquals(listOf(1, 2, 3, 0), OrdemRegravacao.porDistancia(centros, 0f, 0f))
    }
}

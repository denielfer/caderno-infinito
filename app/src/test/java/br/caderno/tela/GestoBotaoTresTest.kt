package br.caderno.tela

import br.caderno.tela.GestoBotaoTres.Companion.DP_POR_DOBRO
import br.caderno.tela.GestoBotaoTres.Companion.LIMIAR_DP
import br.caderno.tela.GestoBotaoTres.Resultado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestoBotaoTresTest {
    private val d = 2f // densidade: 1 dp = 2 px
    private val faixa = 0.5f..30f

    @Test
    fun cliqueRapidoParadoEhClique() {
        val g = GestoBotaoTres(d)
        g.apertar(500f, 4f, faixa)
        g.mover(500f + (LIMIAR_DP - 1f) * d) // tremidinha abaixo do limiar
        assertEquals(Resultado.CLIQUE, g.soltar(120))
        assertFalse(g.apertado)
    }

    @Test
    fun seguradoSemMexerNaoFazNada() {
        val g = GestoBotaoTres(d)
        g.apertar(500f, 4f, faixa)
        assertEquals(Resultado.NADA, g.soltar(800))
    }

    @Test
    fun subirAumentaEDescerDiminui() {
        val g = GestoBotaoTres(d)
        g.apertar(500f, 4f, faixa)
        val partida = 500f - LIMIAR_DP * d
        // Sobe o limiar + DP_POR_DOBRO: dobra.
        assertTrue(g.mover(partida - DP_POR_DOBRO * d))
        assertTrue(g.ajustando)
        assertEquals(8f, g.valor, 0.01f)
        // Desce até DP_POR_DOBRO abaixo do ponto de partida do ajuste: metade.
        g.mover(partida + DP_POR_DOBRO * d)
        assertEquals(2f, g.valor, 0.01f)
        assertEquals(Resultado.NADA, g.soltar(100)) // ajustou: não é clique, mesmo rápido
    }

    @Test
    fun poucoMovimentoJaMudaBastante() {
        // Requisito: subir ~1 cm (≈ 60 dp) deve mais que dobrar o tamanho.
        assertTrue(GestoBotaoTres.valorPara(4f, -60f, faixa) > 8f)
    }

    @Test
    fun respeitaAFaixa() {
        val g = GestoBotaoTres(d)
        g.apertar(1000f, 4f, faixa)
        g.mover(1000f - 2000f * d)
        assertEquals(30f, g.valor, 0.001f)
        g.mover(1000f + 2000f * d)
        assertEquals(0.5f, g.valor, 0.001f)
    }

    @Test
    fun semPosicaoInicialUsaOPrimeiroMovimento() {
        val g = GestoBotaoTres(d)
        g.apertar(Float.NaN, 4f, faixa)
        assertFalse(g.mover(300f))
        g.mover(300f - (LIMIAR_DP + DP_POR_DOBRO) * d)
        assertEquals(8f, g.valor, 0.01f)
    }

    @Test
    fun entrarNoAjusteNaoDaSalto() {
        val g = GestoBotaoTres(d)
        g.apertar(500f, 4f, faixa)
        g.mover(500f - (LIMIAR_DP + 0.5f) * d) // passou do limiar por meio dp
        assertEquals(4f, g.valor, 0.05f)
    }

    @Test
    fun fracaoLogaritmica() {
        assertEquals(0f, GestoBotaoTres.fracao(0.5f, faixa), 1e-4f)
        assertEquals(1f, GestoBotaoTres.fracao(30f, faixa), 1e-4f)
        val meio = kotlin.math.sqrt(0.5f * 30f)
        assertEquals(0.5f, GestoBotaoTres.fracao(meio, faixa), 1e-4f)
    }
}

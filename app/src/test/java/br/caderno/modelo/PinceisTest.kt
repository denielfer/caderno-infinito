package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinceisTest {
    @Test
    fun variantesFicamNoBotaoDoPincelPrincipal() {
        assertEquals(listOf(TipoPincel.CANETA, TipoPincel.MARCA_TEXTO, TipoPincel.LAPIS), TipoPincel.GRUPOS)
        assertEquals(listOf(TipoPincel.CANETA, TipoPincel.MARCADOR), TipoPincel.CANETA.variantes)
        assertEquals(listOf(TipoPincel.LAPIS, TipoPincel.LAPIS_SEM_PRESSAO), TipoPincel.LAPIS.variantes)
        assertEquals(listOf(TipoPincel.MARCA_TEXTO), TipoPincel.MARCA_TEXTO.variantes)
        // Padrão: Caneta com pressão, Lápis sem pressão.
        assertEquals(TipoPincel.CANETA, TipoPincel.CANETA.variantePadrao)
        assertEquals(TipoPincel.MARCA_TEXTO, TipoPincel.MARCA_TEXTO.variantePadrao)
        assertEquals(TipoPincel.LAPIS_SEM_PRESSAO, TipoPincel.LAPIS.variantePadrao)
        // Todo pincel cai em algum botão da barra.
        for (t in TipoPincel.entries) assertTrue(t.grupo in TipoPincel.GRUPOS)
    }

    @Test
    fun codigosNuncaSeRepetem() {
        assertEquals(TipoPincel.entries.size, TipoPincel.entries.map { it.codigo }.toSet().size)
        assertEquals(TipoPincel.LAPIS_SEM_PRESSAO, TipoPincel.doCodigo(5))
    }

    @Test
    fun lapisSemPressaoEhOLapisA90PorCento() {
        val pm = 0.35f
        val comPressao = Estilo(TipoPincel.LAPIS, 0, 4f, pm)
        val semPressao = Estilo(TipoPincel.LAPIS_SEM_PRESSAO, 0, 4f, pm)
        val a90 = comPressao.meiaLargura(pm * FRACAO_SEM_PRESSAO)
        // Igual em qualquer pressão, e igual ao lápis comum a 90% da pressão máxima.
        for (p in listOf(0f, 0.05f, 0.3f, 1f, -1f)) assertEquals(a90, semPressao.meiaLargura(p), 1e-5f)
        assertEquals(a90, semPressao.meiaLarguraMaxima, 1e-5f)
        assertEquals(0.935f, LAPIS_SEM_PRESSAO_OPACIDADE, 1e-5f)
        assertTrue(!TipoPincel.LAPIS_SEM_PRESSAO.usaPressao)
    }
}

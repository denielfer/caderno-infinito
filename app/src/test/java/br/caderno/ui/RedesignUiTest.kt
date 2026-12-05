package br.caderno.ui

import br.caderno.modelo.Arvore
import br.caderno.modelo.EdicaoArvore
import br.caderno.modelo.TipoNo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedesignUiTest {
    private class Montagem {
        private val valores = LinkedHashMap<String, String>()
        var arvore = Arvore(emptyMap())
            private set

        fun aplicar(edicoes: List<Pair<String, String>>): Montagem {
            for ((chave, valor) in edicoes) valores[chave] = valor
            arvore = Arvore(valores)
            return this
        }
    }

    private fun arvoreExemplo(): Arvore = Montagem()
        .aplicar(EdicaoArvore.criar("p_fac", TipoNo.PASTA, "Faculdade", null))
        .aplicar(EdicaoArvore.criar("p_calc", TipoNo.PASTA, "Cálculo", "p_fac"))
        .aplicar(EdicaoArvore.criar("c_deriv", TipoNo.CADERNO, "Derivadas", "p_calc"))
        .aplicar(EdicaoArvore.criar("c_int", TipoNo.CADERNO, "Integrais", "p_calc"))
        .aplicar(EdicaoArvore.criar("c_raiz", TipoNo.CADERNO, "Notas Rápidas", null))
        .aplicar(EdicaoArvore.criar("p_lixo", TipoNo.PASTA, "Arquivo Antigo", null))
        .aplicar(EdicaoArvore.criar("c_dentro_lixo", TipoNo.CADERNO, "Cálculo Zero", "p_lixo"))
        .aplicar(EdicaoArvore.paraLixeira("p_lixo", 1000L))
        .aplicar(EdicaoArvore.criar("c_apagado_lixo", TipoNo.CADERNO, "Cálculo Rascunho", null))
        .aplicar(EdicaoArvore.paraLixeira("c_apagado_lixo", 2000L))
        .arvore

    @Test
    fun papelFundoDoCodigoResolveValoresValidosEFallback() {
        assertEquals(PapelFundo.BRANCO, PapelFundo.doCodigo("branco"))
        assertEquals(PapelFundo.CREME, PapelFundo.doCodigo("creme"))
        assertEquals(PapelFundo.CINZA, PapelFundo.doCodigo("cinza"))
        assertEquals(PapelFundo.GRAFITE, PapelFundo.doCodigo("grafite"))
        assertEquals(PapelFundo.BRANCO, PapelFundo.doCodigo(null))
        assertEquals(PapelFundo.BRANCO, PapelFundo.doCodigo("invalido"))
    }

    @Test
    fun resolverEscuroRespeitaModoETemaDoSistema() {
        assertTrue(resolverEscuro(ModoTema.SISTEMA, sistemaEscuro = true))
        assertFalse(resolverEscuro(ModoTema.SISTEMA, sistemaEscuro = false))

        assertFalse(resolverEscuro(ModoTema.CLARO, sistemaEscuro = true))
        assertFalse(resolverEscuro(ModoTema.CLARO, sistemaEscuro = false))

        assertTrue(resolverEscuro(ModoTema.ESCURO, sistemaEscuro = true))
        assertTrue(resolverEscuro(ModoTema.ESCURO, sistemaEscuro = false))
    }

    @Test
    fun filtrarArvoreComBuscaVaziaOuEspacosRetornaVazio() {
        val arvore = arvoreExemplo()
        assertTrue(filtrarArvore(arvore, "").isEmpty())
        assertTrue(filtrarArvore(arvore, "   \t\n  ").isEmpty())
    }

    @Test
    fun filtrarArvoreCaseInsensitiveECaminhoAninhado() {
        val arvore = arvoreExemplo()

        val resultadosDeriv = filtrarArvore(arvore, "dErIv")
        assertEquals(1, resultadosDeriv.size)
        assertEquals("c_deriv", resultadosDeriv[0].no.id)
        assertEquals("Faculdade / Cálculo", resultadosDeriv[0].caminhoPasta)

        val resultadosRaiz = filtrarArvore(arvore, "notas")
        assertEquals(1, resultadosRaiz.size)
        assertEquals("c_raiz", resultadosRaiz[0].no.id)
        assertNull(resultadosRaiz[0].caminhoPasta)

        val resultadoPasta = filtrarArvore(arvore, "CÁLCULO")
        assertEquals(listOf("p_calc"), resultadoPasta.map { it.no.id })
        assertEquals("Faculdade", resultadoPasta[0].caminhoPasta)
    }

    @Test
    fun filtrarArvoreExcluiItensNaLixeiraEOrdenaPastasAntesDeCadernos() {
        val arvore = Montagem()
            .aplicar(EdicaoArvore.criar("p_fac", TipoNo.PASTA, "Faculdade", null))
            .aplicar(EdicaoArvore.criar("p_calc", TipoNo.PASTA, "Cálculo", "p_fac"))
            .aplicar(EdicaoArvore.criar("c_calc", TipoNo.CADERNO, "Anotações de Cálculo", "p_fac"))
            .aplicar(EdicaoArvore.criar("p_lixo", TipoNo.PASTA, "Cálculo Antigo", null))
            .aplicar(EdicaoArvore.criar("c_dentro_lixo", TipoNo.CADERNO, "Cálculo Perdido", "p_lixo"))
            .aplicar(EdicaoArvore.paraLixeira("p_lixo", 1000L))
            .aplicar(EdicaoArvore.criar("c_lixo_direto", TipoNo.CADERNO, "Cálculo Descartado", null))
            .aplicar(EdicaoArvore.paraLixeira("c_lixo_direto", 2000L))
            .arvore

        val resultados = filtrarArvore(arvore, "cálculo")
        assertEquals(listOf("p_calc", "c_calc"), resultados.map { it.no.id })
        assertEquals("Faculdade", resultados[0].caminhoPasta)
        assertEquals("Faculdade", resultados[1].caminhoPasta)
    }
}

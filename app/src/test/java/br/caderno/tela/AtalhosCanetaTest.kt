package br.caderno.tela

import br.caderno.tela.BotoesCaneta.Botao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtalhosCanetaTest {
    @Test
    fun padraoPedido() {
        val a = AtalhosCaneta.PADRAO_TODOS
        assertEquals(AtalhoBotao(AcaoBotao.BORRACHA, AcaoBotao.TEXTO), a.de(Botao.PRIMARIO))
        assertEquals(AtalhoBotao(AcaoBotao.PROXIMO_TAMANHO, AcaoBotao.CORES), a.de(Botao.SECUNDARIO))
        assertEquals(AtalhoBotao(AcaoBotao.SELECIONAR, AcaoBotao.TAMANHO_DESLIZANDO), a.de(Botao.TERCEIRO))
        assertTrue(a.ehPadrao)
    }

    @Test
    fun semNadaGravadoUsaOPadrao() {
        assertEquals(AtalhosCaneta.PADRAO_TODOS, AtalhosCaneta.ler { null })
    }

    @Test
    fun idaEVolta() {
        val a = AtalhosCaneta.PADRAO_TODOS
            .com(Botao.SECUNDARIO, AtalhoBotao(AcaoBotao.DESFAZER, AcaoBotao.SELECIONAR))
            .com(Botao.TERCEIRO, AtalhoBotao(AcaoBotao.TEXTO, AcaoBotao.BORRACHA))
        val gravado = Botao.entries.associate { AtalhosCaneta.chave(it) to a.de(it).codificar() }
        val lido = AtalhosCaneta.ler { gravado[it] }
        assertEquals(a, lido)
        assertFalse(lido.ehPadrao)
    }

    @Test
    fun invalidoCaiNoPadraoParteAParte() {
        val p = AtalhoBotao(AcaoBotao.BORRACHA, AcaoBotao.PROXIMO_PINCEL)
        assertEquals(p, AtalhoBotao.decodificar("lixo", p))
        assertEquals(AtalhoBotao(AcaoBotao.DESFAZER, AcaoBotao.PROXIMO_PINCEL), AtalhoBotao.decodificar("desfazer,???", p))
        // Ação só de segurar não vale no clique.
        assertEquals(AtalhoBotao(AcaoBotao.BORRACHA, AcaoBotao.CORES), AtalhoBotao.decodificar("cores,cores", p))
        assertEquals(p, AtalhoBotao.decodificar("", p))
    }

    @Test
    fun listasDeEscolha() {
        assertFalse(AcaoBotao.CORES in AcaoBotao.PARA_CLIQUE)
        assertFalse(AcaoBotao.TAMANHO_DESLIZANDO in AcaoBotao.PARA_CLIQUE)
        assertTrue(AcaoBotao.TEXTO in AcaoBotao.PARA_CLIQUE)
        assertTrue(AcaoBotao.TEXTO in AcaoBotao.PARA_SEGURAR)
        assertTrue(AcaoBotao.entries.all { it in AcaoBotao.PARA_SEGURAR })
        // Códigos únicos (são o que fica gravado).
        assertEquals(AcaoBotao.entries.size, AcaoBotao.entries.map { it.codigo }.toSet().size)
    }

    @Test
    fun proximoTamanhoDaAVolta() {
        assertEquals(1, AtalhosCaneta.proximoIndiceTamanho(0))
        assertEquals(2, AtalhosCaneta.proximoIndiceTamanho(1))
        assertEquals(0, AtalhosCaneta.proximoIndiceTamanho(2))
    }
}

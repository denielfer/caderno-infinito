package br.caderno.modelo

import br.caderno.modelo.Aux.DISP_A
import br.caderno.modelo.Aux.DISP_B
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CenaTest {
    private val id = IdElemento(DISP_A, 1)

    private fun cria(v: Long = 1, disp: Long = DISP_A) =
        Registro.Cria(id, Versao(v, disp), 1, Aux.CANETA, Aux.linha(0f, 100f), Props(cor = 1))

    private fun altera(v: Long, disp: Long, cor: Int, apagado: Boolean = false) =
        Registro.Altera(id, Versao(v, disp), Props(cor = cor, apagado = apagado))

    @Test
    fun maiorVersaoVenceEmQualquerOrdem() {
        val regs = listOf(cria(), altera(5, DISP_A, cor = 5), altera(7, DISP_B, cor = 7), altera(6, DISP_A, cor = 6))
        for (ordem in listOf(regs, regs.reversed(), regs.shuffled(kotlin.random.Random(1)))) {
            val c = Cena(DISP_A)
            c.aplicarTodos(ordem)
            assertEquals(7, c.traco(id)!!.props.cor)
        }
    }

    @Test
    fun empateDeLamportDesempataPeloAparelho() {
        val c = Cena(DISP_A)
        c.aplicarTodos(listOf(cria(), altera(5, DISP_B, cor = 2), altera(5, DISP_A, cor = 1)))
        assertEquals(2, c.traco(id)!!.props.cor) // DISP_B > DISP_A
    }

    @Test
    fun alteracaoAntesDoCriaFicaPendente() {
        val c = Cena(DISP_A)
        c.aplicar(altera(9, DISP_B, cor = 9, apagado = true))
        assertNull(c.traco(id))
        c.aplicar(cria())
        assertTrue(c.traco(id)!!.props.apagado)
        assertEquals(0, c.quantidadeVisivel)
    }

    @Test
    fun aplicarDuasVezesNaoMudaNada() {
        val c = Cena(DISP_A)
        val regs = listOf(cria(), altera(3, DISP_B, cor = 3))
        c.aplicarTodos(regs)
        c.aplicarTodos(regs)
        assertEquals(1, c.quantidadeVisivel)
        assertEquals(3, c.traco(id)!!.props.cor)
    }

    @Test
    fun apagarTiraDoIndiceERestaurarDevolve() {
        val c = Cena(DISP_A)
        c.aplicar(cria())
        val area = Retangulo(0f, -5f, 100f, 5f)
        assertEquals(1, c.visiveisEm(area).size)
        val alt = c.aplicar(altera(2, DISP_A, cor = 1, apagado = true)).single()
        assertNull(alt.depois)
        assertTrue(c.visiveisEm(area).isEmpty())
        c.aplicar(altera(3, DISP_A, cor = 1, apagado = false))
        assertEquals(1, c.visiveisEm(area).size)
    }

    @Test
    fun relogioEIdsContinuamDepoisDoQueFoiCarregado() {
        val c = Cena(DISP_A)
        c.aplicarTodos(listOf(cria(), altera(40, DISP_B, cor = 1)))
        assertEquals(41L, c.novaVersao().lamport)
        assertEquals(2L, c.novoId().n) // já existia o n=1 deste aparelho
    }

    @Test
    fun metaUltimoEscritorVence() {
        val c = Cena(DISP_A)
        c.aplicar(Registro.Meta("fundo", "linhas", Versao(4, DISP_B)))
        c.aplicar(Registro.Meta("fundo", "liso", Versao(2, DISP_A)))
        assertEquals("linhas", c.meta("fundo"))
        assertFalse(c.meta("fundo") == "liso")
    }

    @Test
    fun ordemDeDesenhoQuemVemDepoisFicaPorCima() {
        val c = Cena(DISP_A)
        val antiga = Aux.cria(c, Aux.linha(0f, 10f))
        val marca = Aux.cria(c, Aux.linha(0f, 10f), Estilo(TipoPincel.MARCA_TEXTO, 0x66FFFF00, 20f))
        c.aplicarTodos(listOf(marca, antiga)) // a ordem de chegada não importa, só o z
        val ordem = c.visiveisEm(Retangulo(-50f, -50f, 50f, 50f)).map { it.id }
        // O marca-texto veio depois: fica por cima, como qualquer outro elemento.
        assertEquals(listOf(antiga.id, marca.id), ordem.filter { it == marca.id || it == antiga.id })
    }
}

package br.caderno.dados

import br.caderno.modelo.Afim
import br.caderno.modelo.Aux
import br.caderno.modelo.Cena
import br.caderno.modelo.Dono
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Props
import br.caderno.modelo.Registro
import br.caderno.modelo.Retangulo
import br.caderno.modelo.Versao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisorDadosTest {
    private val a = 0x1234L
    private val tudo = Retangulo(-10_000f, -10_000f, 10_000f, 10_000f)

    @Test
    fun registrosDoVisualizadorIdaEVolta() {
        val regs = listOf(
            Registro.CriaVisor(
                IdElemento(a, 3), Versao(9, a), 4, "ab.pdf", listOf(612f to 792f, 842f to 595f),
                816f, 1056f, Props(Afim.translacao(10f, -20f), 0),
            ),
            Registro.NaPagina(IdElemento(a, 4), Versao(10, a), Dono(IdElemento(a, 3), 1)),
            Registro.NaPagina(IdElemento(a, 4), Versao(11, a), null),
        )
        for (r in regs) assertEquals(r, Codec.decodificar(Codec.codificar(r)))
    }

    @Test(expected = FormatoInvalido::class)
    fun visualizadorSemPaginasEhRecusado() {
        val r = Registro.CriaVisor(IdElemento(a, 3), Versao(9, a), 4, "ab.pdf", emptyList(), 1f, 1f, Props(cor = 0))
        Codec.decodificar(Codec.codificar(r))
    }

    @Test
    fun compactarMantemPaginasEDonos() {
        val ed = Aux.editor()
        val v = ed.adicionarVisor("ab.pdf", listOf(600f to 800f, 600f to 800f), 600f, 800f, Afim.IDENTIDADE)
        val s0 = ed.adicionar(Aux.CANETA, Aux.linha(100f, 200f, 100f), dono = Dono(v, 0))
        val s1 = ed.adicionar(Aux.CANETA, Aux.linha(100f, 200f, 300f), dono = Dono(v, 1))
        ed.mudarPagina(v, 1)
        ed.transformar(listOf(s1), Afim.translacao(0f, 5000f)) // vira solto

        val c = Cena(Aux.DISP_A)
        c.aplicarTodos(Compactacao.meusRegistros(ed.cena))
        assertEquals(ed.cena.visiveisEm(tudo).map { it.id }.toSet(), c.visiveisEm(tudo).map { it.id }.toSet())
        assertEquals(Dono(v, 0), c.dono(s0))
        assertEquals(null, c.dono(s1))
        assertEquals(1, c.paginaAtual(c.visor(v)!!))
        assertTrue(s0 !in c.visiveisEm(tudo).map { it.id })
    }
}

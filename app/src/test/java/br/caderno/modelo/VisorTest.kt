package br.caderno.modelo

import br.caderno.modelo.Aux.CANETA
import br.caderno.modelo.Aux.DISP_A
import br.caderno.modelo.Aux.linha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisorTest {
    /** Retrato, paisagem, retrato. O quadro é a 1ª página: 600 x 800, na origem. */
    private val paginas = listOf(600f to 800f, 800f to 600f, 600f to 800f)
    private val tudo = Retangulo(-10_000f, -10_000f, 10_000f, 10_000f)

    private class Montagem {
        val gravados = ArrayList<Registro>()
        val alteracoes = ArrayList<Alteracao>()
        val ed = Editor(Cena(DISP_A), gravar = { gravados += it }, aoMudar = { alteracoes += it })
        val cena get() = ed.cena
        fun naTela() = cena.visiveisEm(Retangulo(-10_000f, -10_000f, 10_000f, 10_000f)).map { it.id }.toSet()
    }

    private fun montar(): Pair<Montagem, IdElemento> {
        val m = Montagem()
        val v = m.ed.adicionarVisor("abc.pdf", paginas, 600f, 800f, Afim.IDENTIDADE)
        return m to v
    }

    // ---------------------------------------------------------------- geometria

    @Test
    fun paginaEncaixaNoQuadroEFaixaFicaEmbaixo() {
        val (m, id) = montar()
        val v = m.cena.visor(id)!!
        assertEquals(Retangulo(0f, 0f, 600f, 800f), v.pagina(0))
        // Paisagem 800 x 600 num quadro 600 x 800: escala 0,75, centrada na vertical.
        assertEquals(Retangulo(0f, 175f, 600f, 625f), v.pagina(1))
        assertEquals(Retangulo(0f, 810f, 600f, 866f), v.faixa)
        assertEquals(866f, v.limitesMundo.base)
    }

    @Test
    fun zonasDaFaixaEDasBordas() {
        val (m, id) = montar()
        val v = m.cena.visor(id)!!
        assertEquals(ZonaVisor.FAIXA_ANTERIOR, v.zonaEm(10f, 838f, 0))
        assertEquals(ZonaVisor.FAIXA_NUMERO, v.zonaEm(300f, 838f, 0))
        assertEquals(ZonaVisor.FAIXA_PROXIMA, v.zonaEm(590f, 838f, 0))
        assertNull(v.zonaEm(300f, 805f, 0)) // entre o quadro e a faixa
        assertEquals(ZonaVisor.BORDA_ANTERIOR, v.zonaEm(30f, 400f, 0))
        assertEquals(ZonaVisor.PAGINA, v.zonaEm(300f, 400f, 0))
        assertEquals(ZonaVisor.BORDA_PROXIMA, v.zonaEm(580f, 400f, 0))
        // Na página em paisagem, o alto do quadro fica fora da página.
        assertNull(v.zonaEm(300f, 100f, 1))
        assertEquals(ZonaVisor.PAGINA, v.zonaEm(300f, 300f, 1))
    }

    @Test
    fun idDoElementoEChaveDaPagina() {
        val ids = listOf(IdElemento(DISP_A, 5), IdElemento(-1L, 0), IdElemento(0x7fffffffffffffffL, Long.MAX_VALUE))
        for (id in ids) {
            assertEquals(id, IdElemento.ler(id.toString()))
            assertEquals(id, Visor.idDaChave(Visor.chavePagina(id)))
        }
        for (t in listOf("", ":1", "zz:1", "a:-1", "a:", "a", "11111111111111111:1")) assertNull(t, IdElemento.ler(t))
        assertNull(Visor.idDaChave("fundo"))
        assertNull(Visor.idDaChave("visor.x.pagina"))
    }

    // ---------------------------------------------------------------- páginas

    @Test
    fun cadaPaginaMostraSoOQueEhDela() {
        val (m, v) = montar()
        val s0 = m.ed.adicionar(CANETA, linha(100f, 200f, 100f), dono = Dono(v, 0))
        val s1 = m.ed.adicionar(CANETA, linha(100f, 200f, 300f), dono = Dono(v, 1))
        val solto = m.ed.adicionar(CANETA, linha(100f, 200f, -100f))
        assertEquals(setOf(v, s0, solto), m.naTela())

        m.alteracoes.clear()
        m.ed.mudarPagina(v, 1)
        assertEquals(1, m.cena.paginaAtual(m.cena.visor(v)!!))
        assertEquals(setOf(v, s1, solto), m.naTela())
        // O visualizador é redesenhado, s0 sai e s1 entra.
        assertTrue(m.alteracoes.any { it.id == v && it.antes != null && it.antes == it.depois })
        assertTrue(m.alteracoes.any { it.id == s0 && it.antes != null && it.depois == null })
        assertTrue(m.alteracoes.any { it.id == s1 && it.antes == null && it.depois != null })

        // Fora do intervalo não muda nada; trocar de página não entra no desfazer.
        m.ed.mudarPagina(v, 9)
        assertEquals(2, m.cena.paginaAtual(m.cena.visor(v)!!))
        m.ed.mudarPagina(v, 1)
        m.ed.desfazer() // desfaz o traço solto, não a página
        assertEquals(setOf(v, s1), m.naTela())
    }

    @Test
    fun paginaDonaDoQueSeCria() {
        val (m, v) = montar()
        assertEquals(Dono(v, 0), m.cena.paginaEm(300f, 400f))
        assertNull(m.cena.paginaEm(300f, 838f)) // faixa não é página
        assertNull(m.cena.paginaEm(1000f, 1000f))
        m.ed.mudarPagina(v, 1)
        assertNull(m.cena.paginaEm(300f, 100f)) // fora da página em paisagem
        assertEquals(Dono(v, 1), m.cena.paginaEm(300f, 300f))
        // Visualizador apagado não é dono de nada.
        m.ed.apagar(listOf(v))
        assertNull(m.cena.paginaEm(300f, 300f))
    }

    @Test
    fun apagarOVisualizadorEscondeAsPaginasEDesfazerTraz() {
        val (m, v) = montar()
        val s0 = m.ed.adicionar(CANETA, linha(100f, 200f, 100f), dono = Dono(v, 0))
        m.ed.apagar(listOf(v))
        assertTrue(m.naTela().isEmpty())
        assertTrue(m.cena.elemento(s0)!!.visivel) // não foi apagado: só não aparece
        m.ed.desfazer()
        assertEquals(setOf(v, s0), m.naTela())
    }

    // ---------------------------------------------------------------- mover e duplicar

    @Test
    fun moverOVisualizadorLevaTodasAsPaginas() {
        val (m, v) = montar()
        val s0 = m.ed.adicionar(CANETA, linha(100f, 200f, 100f), dono = Dono(v, 0))
        val s1 = m.ed.adicionar(CANETA, linha(100f, 200f, 300f), dono = Dono(v, 1))
        m.ed.transformar(listOf(v), Afim.translacao(1000f, 0f))
        for (id in listOf(v, s0, s1)) assertTrue(m.cena.elemento(id)!!.limitesMundo.esq >= 990f)
        assertEquals(Dono(v, 0), m.cena.dono(s0))
        assertEquals(Dono(v, 1), m.cena.dono(s1))
        assertEquals(setOf(v, s0), m.naTela())
        m.ed.desfazer()
        for (id in listOf(v, s0, s1)) assertTrue(m.cena.elemento(id)!!.limitesMundo.esq < 990f)
    }

    @Test
    fun tirarDaPaginaSoltaEColocarNelaPrende() {
        val (m, v) = montar()
        val s0 = m.ed.adicionar(CANETA, linha(100f, 200f, 100f), dono = Dono(v, 0))
        m.ed.transformar(listOf(s0), Afim.translacao(0f, 2000f))
        assertNull(m.cena.dono(s0))
        m.ed.mudarPagina(v, 2)
        assertTrue(s0 in m.naTela()) // solto: aparece em qualquer página
        m.ed.desfazer()
        assertEquals(Dono(v, 0), m.cena.dono(s0))
        assertFalse(s0 in m.naTela()) // voltou para a página 0, que está fechada
        m.ed.refazer()
        assertNull(m.cena.dono(s0))

        val solto = m.ed.adicionar(CANETA, linha(100f, 200f, -500f))
        m.ed.transformar(listOf(solto), Afim.translacao(0f, 900f)) // começa em y = 400, na página 2
        assertEquals(Dono(v, 2), m.cena.dono(solto))
    }

    @Test
    fun duplicarOVisualizadorCopiaAsPaginas() {
        val (m, v) = montar()
        m.ed.adicionar(CANETA, linha(100f, 200f, 100f), dono = Dono(v, 0))
        m.ed.adicionar(CANETA, linha(100f, 200f, 300f), dono = Dono(v, 1))
        m.ed.mudarPagina(v, 1)
        val novos = m.ed.duplicar(listOf(v), Afim.translacao(0f, 1000f))
        val nv = novos.first { m.cena.elemento(it) is Visor }
        assertEquals(1, m.cena.paginaAtual(m.cena.visor(nv)!!))
        val filhos = m.cena.filhosDe(nv)
        assertEquals(setOf(0, 1), filhos.map { m.cena.dono(it.id)!!.pagina }.toSet())
        // A seleção nova: o visualizador e o que aparece na página aberta dele.
        assertEquals(2, novos.size)
        assertTrue(filhos.all { it.limitesMundo.topo >= 1000f })
        // O original continua com os seus.
        assertEquals(2, m.cena.filhosDe(v).size)
    }

    // ---------------------------------------------------------------- borracha, corte e toque

    @Test
    fun borrachaSoApagaDentroDaPagina() {
        val (m, v) = montar()
        val longo = m.ed.adicionar(CANETA, linha(500f, 700f, 100f, n = 21), dono = Dono(v, 0))
        // Em x = 650 o traço existe, mas está fora da página (cortado): não se apaga.
        assertEquals(0, m.ed.apagarParcial(650f, 100f, 10f))
        assertTrue(Borracha.atingidos(m.cena, 650f, 100f, 10f).isEmpty())
        assertEquals(listOf(longo), Borracha.atingidos(m.cena, 550f, 100f, 10f))
        // Dentro, os pedaços continuam sendo da página.
        assertEquals(1, m.ed.apagarParcial(550f, 100f, 10f))
        val pedacos = m.cena.todos.filter { it is Traco && it.visivel }
        assertEquals(2, pedacos.size)
        assertTrue(pedacos.all { m.cena.dono(it.id) == Dono(v, 0) })
    }

    @Test
    fun imagemDaPaginaSoSeTocaOndeAparece() {
        val (m, v) = montar()
        val im = m.ed.adicionarImagens(
            listOf(NovaImagem(FonteImagem("x.png"), 300f, 100f, Afim.translacao(500f, 100f), Dono(v, 0))),
        ).single()
        assertEquals(im, m.cena.retangularEm(550f, 150f)?.id)
        // Em x = 700 a imagem passa da borda da página: ali vale o que está embaixo (nada).
        assertNull(m.cena.retangularEm(700f, 150f))
        // No meio da página, sem nada por cima, o toque pega o visualizador.
        assertEquals(v, m.cena.retangularEm(300f, 400f)?.id)
        assertEquals(v, m.cena.visorEm(300f, 838f)?.id)
    }

    // ---------------------------------------------------------------- mescla

    @Test
    fun mesclaNaoDependeDaOrdem() {
        val (m, v) = montar()
        val s0 = m.ed.adicionar(CANETA, linha(100f, 200f, 100f), dono = Dono(v, 0))
        m.ed.adicionar(CANETA, linha(100f, 200f, 300f), dono = Dono(v, 1))
        m.ed.transformar(listOf(s0), Afim.translacao(0f, 2000f))
        m.ed.mudarPagina(v, 1)
        m.ed.transformar(listOf(v), Afim.translacao(50f, 50f))

        val esperado = m.naTela()
        val donos = m.cena.todos.associate { it.id to m.cena.dono(it.id) }
        for (ordem in listOf(m.gravados.reversed(), m.gravados.shuffled(java.util.Random(7)))) {
            val c = Cena(Aux.DISP_B)
            c.aplicarTodos(ordem)
            assertEquals(esperado, c.visiveisEm(tudo).map { it.id }.toSet())
            assertEquals(donos, c.todos.associate { it.id to c.dono(it.id) })
            assertEquals(1, c.paginaAtual(c.visor(v)!!))
        }
        assertNotNull(m.cena.visor(v))
    }
}

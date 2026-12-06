package br.caderno.modelo

import br.caderno.dados.Codec
import br.caderno.dados.Compactacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextoTest {
    private fun conteudo(texto: String = "Olá\nmundo", largura: Float = 80f, altura: Float = 60f) = ConteudoTexto(
        texto = texto,
        trechos = listOf(Trecho(0, 3, TipoTrecho.NEGRITO), Trecho(4, 9, TipoTrecho.COR, 0xFFE53935.toInt())),
        listas = listOf(ListaParagrafo(4, TipoLista.NUMERADA)),
        tamanhoFonte = 20f,
        larguraMax = 300f,
        largura = largura,
        altura = altura,
    )

    // ---------------------------------------------------------------- conteúdo

    @Test
    fun normalizarCortaTrechosForaDoTextoEListasForaDeParagrafo() {
        val c = ConteudoTexto(
            texto = "ab\ncd",
            trechos = listOf(
                Trecho(1, 99, TipoTrecho.ITALICO),
                Trecho(2, 2, TipoTrecho.NEGRITO),
                Trecho(0, 1, TipoTrecho.TAMANHO, 5),
                Trecho(0, 1, TipoTrecho.TAMANHO, 150),
            ),
            listas = listOf(ListaParagrafo(1, TipoLista.MARCADOR), ListaParagrafo(3, TipoLista.MARCADOR), ListaParagrafo(3, TipoLista.NUMERADA)),
            tamanhoFonte = Float.NaN,
            larguraMax = -1f,
        ).normalizado()
        assertEquals(listOf(Trecho(0, 1, TipoTrecho.TAMANHO, 150), Trecho(1, 5, TipoTrecho.ITALICO)), c.trechos)
        assertEquals(listOf(ListaParagrafo(3, TipoLista.MARCADOR)), c.listas)
        assertEquals(ConteudoTexto.TAMANHO_PADRAO, c.tamanhoFonte)
        assertEquals(ConteudoTexto.LARGURA_MAX_PADRAO, c.larguraMax)
    }

    @Test
    fun paragrafosENumeracao() {
        val t = "a\nb\nc\n\nd"
        assertEquals(listOf(0, 2, 4, 6, 7), ConteudoTexto.inicioDosParagrafos(t))
        assertEquals(2, ConteudoTexto.inicioDoParagrafo(t, 3))
        assertEquals(3, ConteudoTexto.fimDoParagrafo(t, 2))
        assertEquals(0, ConteudoTexto.inicioDoParagrafo(t, 0))
        val listas = listOf(
            ListaParagrafo(0, TipoLista.NUMERADA), ListaParagrafo(2, TipoLista.NUMERADA),
            ListaParagrafo(4, TipoLista.MARCADOR), ListaParagrafo(7, TipoLista.NUMERADA),
        )
        assertEquals(mapOf(0 to 1, 2 to 2, 7 to 1), ConteudoTexto.numeracao(t, listas))
    }

    @Test
    fun semCorTiraSoOsTrechosDeCor() {
        val c = conteudo().semCor()
        assertEquals(listOf(Trecho(0, 3, TipoTrecho.NEGRITO)), c.trechos)
    }

    // ---------------------------------------------------------------- arquivo

    @Test
    fun registrosDeTextoIdaEVolta() {
        val id = IdElemento(Aux.DISP_A, 7)
        val regs = listOf(
            Registro.CriaTexto(id, Versao(3, Aux.DISP_A), 12, conteudo(), Props(Afim.translacao(5f, -8f), cor = 0xFF112233.toInt())),
            Registro.AlteraTexto(id, Versao(4, Aux.DISP_B), conteudo("ç\n😀 fim", 120f, 30f).copy(trechos = listOf(Trecho(2, 4, TipoTrecho.RISCADO)), listas = emptyList())),
        )
        for (r in regs) assertEquals(r, Codec.decodificar(Codec.codificar(r)))
    }

    // ---------------------------------------------------------------- cena

    @Test
    fun conteudoMaisNovoVenceEmQualquerOrdem() {
        val id = IdElemento(Aux.DISP_A, 1)
        val cria = Registro.CriaTexto(id, Versao(1, Aux.DISP_A), 1, conteudo(largura = 50f), Props(cor = -1))
        val alt1 = Registro.AlteraTexto(id, Versao(5, Aux.DISP_B), conteudo("novo", 200f, 40f).copy(trechos = emptyList(), listas = emptyList()))
        val alt2 = Registro.AlteraTexto(id, Versao(3, Aux.DISP_A), conteudo("velho", 90f, 40f).copy(trechos = emptyList(), listas = emptyList()))
        for (ordem in listOf(listOf(cria, alt1, alt2), listOf(alt2, alt1, cria), listOf(alt1, cria, alt2))) {
            val cena = Cena(Aux.DISP_A)
            cena.aplicarTodos(ordem)
            val t = cena.caixaTexto(id)!!
            assertEquals("novo", t.conteudo.texto)
            assertEquals(Retangulo(0f, 0f, 200f, 40f), t.limitesLocais)
            assertEquals(Retangulo(0f, 0f, 200f, 40f), cena.indice.limites(id))
            assertTrue(cena.pendentesTexto().isEmpty())
        }
    }

    @Test
    fun caixaTextoEmRespeitaFolgaECamada() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo(largura = 100f, altura = 40f), Afim.translacao(10f, 10f), 0xFF000000.toInt())
        val c = ed.cena
        assertEquals(id, c.caixaTextoEm(50f, 30f, null)?.id)
        assertNull(c.caixaTextoEm(115f, 30f, null))
        assertEquals(id, c.caixaTextoEm(115f, 30f, null, folga = 6f)?.id)
        assertNull(c.caixaTextoEm(50f, 30f, "outra"))
        assertNotNull(c.retangularEm(50f, 30f))
    }

    // ---------------------------------------------------------------- editor

    @Test
    fun editarTextoDesfazERefaz() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo(), Afim.IDENTIDADE, 0xFF000000.toInt())
        val antes = ed.cena.caixaTexto(id)!!.conteudo
        val novo = conteudo("Outro texto", 150f, 30f).copy(trechos = emptyList(), listas = emptyList())
        ed.editarTexto(id, novo)
        assertEquals("Outro texto", ed.cena.caixaTexto(id)!!.conteudo.texto)
        assertEquals(listOf(id), ed.desfazer())
        assertEquals(antes, ed.cena.caixaTexto(id)!!.conteudo)
        ed.refazer()
        assertEquals(novo, ed.cena.caixaTexto(id)!!.conteudo)
        // Desfazer a edição e depois a criação apaga a caixa.
        ed.desfazer(); ed.desfazer()
        assertFalse(ed.cena.caixaTexto(id)!!.visivel)
    }

    @Test
    fun editarSemMudarNadaNaoEmpilha() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo(), Afim.IDENTIDADE, 0xFF000000.toInt())
        ed.editarTexto(id, ed.cena.caixaTexto(id)!!.conteudo)
        ed.desfazer()
        assertFalse(ed.podeDesfazer)
    }

    @Test
    fun editarLarguraEPosicaoNumPassoSo() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo(), Afim.IDENTIDADE, 0xFF000000.toInt())
        val t = ed.cena.caixaTexto(id)!!
        ed.editarTexto(id, t.conteudo.copy(larguraMax = 120f), t.props.copy(transformacao = Afim.translacao(30f, 0f)))
        assertEquals(120f, t.conteudo.larguraMax)
        assertEquals(30f, t.props.transformacao.e)
        ed.desfazer()
        assertEquals(300f, t.conteudo.larguraMax)
        assertEquals(Afim.IDENTIDADE, t.props.transformacao)
    }

    @Test
    fun recolorirCaixaTiraAsCoresDosTrechosEDesfazVolta() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo(), Afim.IDENTIDADE, 0xFF000000.toInt())
        ed.recolorir(listOf(id), 0x00FF0000)
        val t = ed.cena.caixaTexto(id)!!
        assertEquals(0xFFFF0000.toInt(), t.props.cor)
        assertTrue(t.conteudo.trechos.none { it.tipo == TipoTrecho.COR })
        ed.desfazer()
        assertEquals(0xFF000000.toInt(), t.props.cor)
        assertTrue(t.conteudo.trechos.any { it.tipo == TipoTrecho.COR })
    }

    @Test
    fun duplicarCopiaOConteudo() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo(), Afim.IDENTIDADE, 0xFF336699.toInt())
        val novos = ed.duplicar(listOf(id), Afim.translacao(24f, 24f))
        val copia = ed.cena.caixaTexto(novos.single())!!
        assertEquals(ed.cena.caixaTexto(id)!!.conteudo, copia.conteudo)
        assertEquals(0xFF336699.toInt(), copia.props.cor)
        assertEquals(24f, copia.props.transformacao.e)
    }

    @Test
    fun compactarGuardaOConteudoAtual() {
        val gravados = ArrayList<Registro>()
        val ed = Aux.editor(gravados = gravados)
        val id = ed.adicionarTexto(conteudo(), Afim.IDENTIDADE, 0xFF000000.toInt())
        ed.editarTexto(id, conteudo("um", 30f, 30f))
        ed.editarTexto(id, conteudo("dois", 40f, 30f))
        val regs = Compactacao.meusRegistros(ed.cena)
        val nova = Cena(Aux.DISP_A)
        nova.aplicarTodos(regs)
        assertEquals("dois", nova.caixaTexto(id)!!.conteudo.texto)
        assertEquals(40f, nova.caixaTexto(id)!!.largura)
        // De novo, a partir dos registros todos (o log de verdade).
        val doLog = Cena(Aux.DISP_A).apply { aplicarTodos(gravados) }
        assertEquals("dois", doLog.caixaTexto(id)!!.conteudo.texto)
    }
}

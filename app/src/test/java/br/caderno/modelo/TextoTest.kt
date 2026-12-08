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

    @Test
    fun transformacaoNovaAdaptaAoZoom() {
        val f = 24f
        assertEquals(
            Afim.translacao(100f - f * 0.1f, 200f - f * 0.7f),
            ConteudoTexto.transformacaoNova(100f, 200f, f, zoomRelativo = 1f),
        )
        val zoomIn = ConteudoTexto.transformacaoNova(100f, 200f, f, zoomRelativo = 2f)
        assertEquals(0.5f, zoomIn.escalaMedia, 1e-4f)
        assertEquals(100f, zoomIn.x(f * 0.1f, f * 0.7f), 1e-4f)
        assertEquals(200f, zoomIn.y(f * 0.1f, f * 0.7f), 1e-4f)

        val zoomOut = ConteudoTexto.transformacaoNova(100f, 200f, f, zoomRelativo = 0.25f)
        assertEquals(4f, zoomOut.escalaMedia, 1e-4f)
        assertEquals(100f, zoomOut.x(f * 0.1f, f * 0.7f), 1e-4f)
        assertEquals(200f, zoomOut.y(f * 0.1f, f * 0.7f), 1e-4f)
    }

    @Test
    fun borrachaApagaTextoNosDoisModosRespeitandoCamadaETransformacao() {
        val ed = Aux.editor()
        val tr = Afim.translacao(100f, 50f).apos(Afim.escala(2f, 0f, 0f)).apos(Afim.rotacao(Math.PI.toFloat() / 2f, 0f, 0f))
        // Largura 80, altura 60; girada 90° e escalada 2x vai de x=-20..100, y=50..210.
        val id = ed.adicionarTexto(conteudo(largura = 80f, altura = 60f), tr, 0xFF000000.toInt())

        // Fora da caixa e em outra camada não apaga.
        assertTrue(Borracha.atingidos(ed.cena, 200f, 200f, 10f).isEmpty())
        assertTrue(Borracha.atingidos(ed.cena, 50f, 100f, 5f, camada = "outra").isEmpty())
        assertEquals(0, ed.apagarParcial(50f, 100f, 5f, camada = "outra"))
        assertTrue(ed.cena.caixaTexto(id)!!.visivel)

        // Borracha de traço inteiro encontra a caixa tocada.
        assertEquals(listOf(id), Borracha.atingidos(ed.cena, 50f, 100f, 5f, camada = Camadas.BASE))

        // Borracha parcial sem cortador apaga a caixa inteira e o desfazer traz de volta.
        assertEquals(1, ed.apagarParcial(50f, 100f, 5f, camada = Camadas.BASE))
        assertFalse(ed.cena.caixaTexto(id)!!.visivel)
        ed.desfazer()
        assertTrue(ed.cena.caixaTexto(id)!!.visivel)
    }

    @Test
    fun removerIntervalosAjustaTrechosEListas() {
        val c = ConteudoTexto(
            texto = "Olá😀\nmundo\nfim",
            trechos = listOf(Trecho(0, 5, TipoTrecho.NEGRITO), Trecho(6, 11, TipoTrecho.ITALICO)),
            listas = listOf(ListaParagrafo(6, TipoLista.NUMERADA), ListaParagrafo(12, TipoLista.MARCADOR)),
        )
        // Remove "lá😀" (1..4) e a quebra entre "mundo" e "fim" (11..11): "O\nmundofim".
        val reduzido = c.removerIntervalos(listOf(1..4, 11..11))
        assertEquals("O\nmundofim", reduzido.texto)
        assertEquals(listOf(Trecho(0, 1, TipoTrecho.NEGRITO), Trecho(2, 7, TipoTrecho.ITALICO)), reduzido.trechos)
        // Lista de "mundo" (agora em 2) continua; a de "fim" (que se juntou a "mundo") deixa de ser começo de parágrafo.
        assertEquals(listOf(ListaParagrafo(2, TipoLista.NUMERADA)), reduzido.listas)

        // Apagar o parágrafo inteiro "mundo\n" (6..11) remove o marcador dele e mantém a lista de "fim" (que vira 6).
        val semSegundo = c.removerIntervalos(listOf(6..11))
        assertEquals("Olá😀\nfim", semSegundo.texto)
        assertEquals(listOf(ListaParagrafo(6, TipoLista.MARCADOR)), semSegundo.listas)
    }

    @Test
    fun apagarParcialPorCaractereEmGrupoDesfazERefazNumPasso() {
        val ed = Aux.editor()
        val id = ed.adicionarTexto(conteudo("abcd", largura = 80f, altura = 40f), Afim.IDENTIDADE, 0xFF000000.toInt())

        ed.abrirGrupo()
        assertEquals(1, ed.apagarParcial(10f, 10f, 5f) { t, _, _, _ -> t.conteudo.removerIntervalos(listOf(1..1)) })
        assertEquals("acd", ed.cena.caixaTexto(id)!!.conteudo.texto)
        assertEquals(1, ed.apagarParcial(10f, 10f, 5f) { t, _, _, _ -> t.conteudo.removerIntervalos(listOf(1..1)) })
        assertEquals("ad", ed.cena.caixaTexto(id)!!.conteudo.texto)
        ed.fecharGrupo()

        // Um único desfazer volta para "abcd"; um refazer volta para "ad".
        ed.desfazer()
        assertEquals("abcd", ed.cena.caixaTexto(id)!!.conteudo.texto)
        ed.refazer()
        assertEquals("ad", ed.cena.caixaTexto(id)!!.conteudo.texto)

        // Quando não sobra texto, a caixa é apagada; desfazer restaura ela com "ad".
        assertEquals(1, ed.apagarParcial(10f, 10f, 5f) { t, _, _, _ -> t.conteudo.removerIntervalos(listOf(0..1)) })
        assertFalse(ed.cena.caixaTexto(id)!!.visivel)
        ed.desfazer()
        assertTrue(ed.cena.caixaTexto(id)!!.visivel)
        assertEquals("ad", ed.cena.caixaTexto(id)!!.conteudo.texto)
    }

    @Test
    fun intervalosMarcadosEEdicaoEmGrupoComTraco() {
        assertTrue(ConteudoTexto.intervalosMarcados(BooleanArray(0)).isEmpty())
        assertTrue(ConteudoTexto.intervalosMarcados(booleanArrayOf(false, false)).isEmpty())
        assertEquals(listOf(0..0), ConteudoTexto.intervalosMarcados(booleanArrayOf(true, false)))
        assertEquals(
            listOf(1..2, 4..5),
            ConteudoTexto.intervalosMarcados(booleanArrayOf(false, true, true, false, true, true)),
        )

        val ed = Aux.editor()
        val traco = ed.adicionar(Aux.CANETA, Aux.linha(0f, 100f))
        val texto = ed.adicionarTexto(conteudo("abcd", largura = 80f, altura = 40f), Afim.translacao(0f, 100f), 0xFF000000.toInt())

        ed.abrirGrupo()
        assertEquals(1, ed.apagarParcial(50f, 0f, 10f))
        ed.editarTexto(texto, ed.cena.caixaTexto(texto)!!.conteudo.removerIntervalos(listOf(1..2)))
        ed.fecharGrupo()

        assertFalse(ed.cena.traco(traco)!!.visivel)
        assertEquals("ad", ed.cena.caixaTexto(texto)!!.conteudo.texto)

        // Um único desfazer restaura tanto o traço cortado quanto os caracteres apagados.
        ed.desfazer()
        assertTrue(ed.cena.traco(traco)!!.visivel)
        assertEquals("abcd", ed.cena.caixaTexto(texto)!!.conteudo.texto)

        ed.refazer()
        assertFalse(ed.cena.traco(traco)!!.visivel)
        assertEquals("ad", ed.cena.caixaTexto(texto)!!.conteudo.texto)
    }
}

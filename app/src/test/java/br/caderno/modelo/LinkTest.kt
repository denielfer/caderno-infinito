package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkTest {
    // ---------------------------------------------------------------- destino

    @Test
    fun destinoIdaEVolta() {
        val ds = listOf(
            Destino.Caderno("0b6e4c1a-9a1f-4c55-8f4e-2b0c3d9e7f10"),
            Destino.Caderno("abc", Destino.Lugar(-120.5f, 3400.25f, 0.75f)),
            Destino.Pasta("p_1"),
            Destino.Web("https://exemplo.com/a?b=c#d"),
        )
        for (d in ds) assertEquals(d, Destino.ler(d.codificar()))
        assertEquals("caderno:abc@-120.5,3400.25,0.75", ds[1].codificar())
    }

    @Test
    fun destinoInvalidoViraNull() {
        for (t in listOf(
            "", "caderno:", "caderno:a b", "caderno:abc@1,2", "caderno:abc@1,2,0", "caderno:abc@1,x,1",
            "caderno:abc@1,NaN,1", "pasta:../x", "web:javascript:alert(1)", "web:", "mapa:1", "semdoispontos",
        )) assertNull(t, Destino.ler(t))
    }

    @Test
    fun enderecoDigitadoGanhaHttpsEEsquemasEstranhosSaoRecusados() {
        assertEquals("https://exemplo.com", Destino.normalizarUrl("  exemplo.com "))
        assertEquals("https://exemplo.com:8080/x", Destino.normalizarUrl("exemplo.com:8080/x"))
        assertEquals("http://a.b/c", Destino.normalizarUrl("http://a.b/c"))
        assertEquals("HTTPS://A.B", Destino.normalizarUrl("HTTPS://A.B"))
        for (t in listOf("", "  ", "a b.com", "javascript:alert(1)", "file:///sdcard/x", "intent://x", "https://", "https:///x"))
            assertNull(t, Destino.normalizarUrl(t))
    }

    // ---------------------------------------------------------------- cartão

    private fun arvore(vararg v: Pair<String, String>) = Arvore(v.toMap())

    private val base = arrayOf(
        "no.c1.tipo" to "caderno", "no.c1.nome" to "Álgebra",
        "no.p1.tipo" to "pasta", "no.p1.nome" to "Escola",
        "no.c2.tipo" to "caderno", "no.c2.nome" to "Velho", "no.c2.mae" to "p2",
        "no.p2.tipo" to "pasta", "no.p2.nome" to "Arquivo", "no.p2.lixeira" to "123",
        "no.c3.tipo" to "caderno", "no.c3.nome" to "Apagado", "no.c3.apagado" to "1",
    )

    @Test
    fun cartaoMostraONomeAtualDoDestino() {
        val a = arvore(*base)
        assertEquals(CartaoLink(CartaoLink.Icone.CADERNO, "Álgebra", "caderno", true), CartaoLink.de("caderno:c1", a))
        assertEquals(CartaoLink.Icone.LUGAR, CartaoLink.de("caderno:c1@1,2,1", a).icone)
        assertEquals(CartaoLink(CartaoLink.Icone.PASTA, "Escola", "pasta", true), CartaoLink.de("pasta:p1", a))
        // Renomear muda o cartão.
        val renomeada = arvore(*base, "no.c1.nome" to "Cálculo")
        assertEquals("Cálculo", CartaoLink.de("caderno:c1", renomeada).titulo)
    }

    @Test
    fun cartaoDeDestinoNaLixeiraApagadoOuDesconhecidoNaoAbre() {
        val a = arvore(*base)
        // c2 está dentro de uma pasta na Lixeira.
        CartaoLink.de("caderno:c2", a).let { assertFalse(it.valido); assertEquals("na Lixeira", it.subtitulo) }
        assertFalse(CartaoLink.de("pasta:p2", a).valido)
        CartaoLink.de("caderno:c3", a).let { assertFalse(it.valido); assertEquals(CartaoLink.Icone.QUEBRADO, it.icone) }
        assertFalse(CartaoLink.de("caderno:nao-existe", a).valido)
        // Uma pasta não serve de caderno e vice-versa.
        assertFalse(CartaoLink.de("caderno:p1", a).valido)
        assertFalse(CartaoLink.de("pasta:c1", a).valido)
        assertFalse(CartaoLink.de("video:x", a).valido)
    }

    @Test
    fun cartaoDaWebMostraOSite() {
        val c = CartaoLink.de("web:https://www.exemplo.com.br/aula/3?x=1", arvore())
        assertEquals("exemplo.com.br", c.titulo)
        assertEquals("www.exemplo.com.br/aula/3?x=1", c.subtitulo)
        assertTrue(c.valido)
    }

    // ---------------------------------------------------------------- no caderno

    private fun linkEm(ed: Editor, x: Float, y: Float, d: Destino = Destino.Pasta("p1")) =
        ed.adicionarLink(d, 100f, 20f, Afim.translacao(x, y))

    @Test
    fun linkEntraPorCimaETapadoPorImagemMasNaoPorTraco() {
        val ed = Aux.editor()
        val l = linkEm(ed, 0f, 0f)
        assertEquals(l, ed.cena.linkEm(50f, 10f)!!.id)
        assertNull(ed.cena.linkEm(150f, 10f))
        // Escrever por cima não desliga o link.
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 100f, y = 10f))
        assertEquals(l, ed.cena.linkEm(50f, 10f)!!.id)
        // Uma imagem por cima tapa.
        ed.adicionarImagens(listOf(NovaImagem(FonteImagem("a".repeat(64) + ".png"), 40f, 40f, Afim.translacao(30f, -10f))))
        assertNull(ed.cena.linkEm(50f, 10f))
        assertEquals(l, ed.cena.linkEm(90f, 10f)!!.id)
        // Segurar o dedo seleciona o retangular de cima (imagem ou link).
        assertTrue(ed.cena.retangularEm(90f, 10f) is Link)
    }

    @Test
    fun linkApagaDesfazDuplicaEEntraNoLaco() {
        val ed = Aux.editor()
        val l = linkEm(ed, 0f, 0f, Destino.Web("https://a.b"))
        val laco = floatArrayOf(-10f, -10f, 200f, -10f, 200f, 40f, -10f, 40f)
        assertEquals(listOf(l), Laco.selecionar(ed.cena, laco))
        val (copia) = ed.duplicar(listOf(l), Afim.translacao(0f, 100f))
        assertEquals("web:https://a.b", (ed.cena.elemento(copia) as Link).destino)
        ed.apagar(listOf(l))
        assertNull(ed.cena.linkEm(50f, 10f))
        ed.desfazer()
        assertEquals(l, ed.cena.linkEm(50f, 10f)!!.id)
        // A borracha não apaga links.
        ed.apagarParcial(50f, 10f, 30f)
        assertTrue(ed.cena.elemento(l)!!.visivel)
        assertEquals(2, ed.limparTudo())
    }

    @Test
    fun exibicaoDoLinkFicaNumaMetaQueSobreviveAoDesfazerEADuplicar() {
        val alteracoes = ArrayList<Alteracao>()
        val ed = Editor(Cena(Aux.DISP_A), gravar = {}, aoMudar = { alteracoes += it })
        val l = linkEm(ed, 0f, 0f, Destino.Web("https://a.b"))
        val traco = ed.adicionar(Aux.CANETA, Aux.linha(0f, 100f, y = 300f))
        val chave = ExibicaoLink.chave(l)
        assertEquals(l, ExibicaoLink.idDaChave(chave))
        assertNull(ExibicaoLink.idDaChave("web.abc.titulo"))
        assertEquals(ExibicaoLink.IMAGEM, ExibicaoLink.ler("imagem"))
        assertNull(ExibicaoLink.ler(""))

        alteracoes.clear()
        // Só o link ganha a meta; o traço fica de fora.
        ed.definirExibicao(listOf(l, traco), ExibicaoLink.DADOS)
        assertEquals("dados", ed.cena.meta(chave))
        assertNull(ed.cena.meta(ExibicaoLink.chave(traco)))
        // A mudança redesenha o cartão.
        assertEquals(listOf(l), alteracoes.map { it.id })
        // Pedir o mesmo de novo não empilha nada.
        ed.definirExibicao(listOf(l), ExibicaoLink.DADOS)
        ed.desfazer()
        assertTrue(ed.cena.meta(chave).isNullOrEmpty())
        ed.refazer()
        assertEquals("dados", ed.cena.meta(chave))
        // A cópia leva o mesmo jeito de mostrar.
        val (copia) = ed.duplicar(listOf(l), Afim.translacao(0f, 100f))
        assertEquals("dados", ed.cena.meta(ExibicaoLink.chave(copia)))
        // null volta ao padrão dos Ajustes.
        ed.definirExibicao(listOf(l), null)
        assertTrue(ed.cena.meta(chave).isNullOrEmpty())
    }

    @Test
    fun cartaoNovoTemTamanhoFixoNaTela() {
        val tela = Retangulo(0f, 0f, 1000f, 800f)
        val l1 = Posicionamento.link(tela, 1f)
        assertEquals(Posicionamento.LINK_LARGURA, l1.largura, 1e-4f)
        assertEquals(500f - l1.largura / 2, l1.transformacao.e, 1e-4f)
        // Com zoom de 200%, o cartão tem metade do tamanho no mundo (o mesmo na tela).
        val l2 = Posicionamento.link(Retangulo(0f, 0f, 500f, 400f), 2f)
        assertEquals(Posicionamento.LINK_ALTURA / 2, l2.altura, 1e-4f)
        // Tela estreita: reduz para caber.
        val l3 = Posicionamento.link(Retangulo(0f, 0f, 200f, 800f), 1f)
        assertEquals(120f, l3.largura, 1e-4f)
        assertEquals(l3.largura / l3.altura, Posicionamento.LINK_LARGURA / Posicionamento.LINK_ALTURA, 1e-3f)
    }

    @Test
    fun arvoreEmOrdemTrazPastasComOQueTemDentro() {
        val a = Arvore(
            mapOf(
                "no.p1.tipo" to "pasta", "no.p1.nome" to "A",
                "no.c1.tipo" to "caderno", "no.c1.nome" to "dentro", "no.c1.mae" to "p1",
                "no.c2.tipo" to "caderno", "no.c2.nome" to "fora",
                "no.c3.tipo" to "caderno", "no.c3.nome" to "lixo", "no.c3.lixeira" to "1",
            ),
        )
        assertEquals(listOf("p1" to 0, "c1" to 1, "c2" to 0), a.tudoEmOrdem().map { it.first.id to it.second })
    }
}

package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CamadasTest {
    private val tudo = Retangulo(-1e5f, -1e5f, 1e5f, 1e5f)

    @Test
    fun cadernoSemCamadasTemSoABase() {
        val ed = Aux.editor()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        assertEquals(listOf(Camadas.BASE), ed.cena.camadas.map { it.id })
        assertEquals(Camadas.NOME_BASE, ed.cena.camadas[0].nome)
        assertEquals(Camadas.BASE, ed.cena.camadaDe(id))
    }

    @Test
    fun novaCamadaFicaAtivaPorCimaERecebeOQueForCriado() {
        val gravados = ArrayList<Registro>()
        val ed = Aux.editor(gravados = gravados)
        val embaixo = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        val c = ed.criarCamada()
        assertEquals(c, ed.camadaAtiva)
        assertEquals(listOf(Camadas.BASE, c), ed.cena.camadas.map { it.id })
        assertEquals("Camada 2", ed.cena.camada(c)!!.nome)
        val emCima = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        assertEquals(c, ed.cena.camadaDe(emCima))
        assertTrue(gravados.any { it is Registro.NaCamada && it.id == emCima && it.camada == c })
        // Na base, o elemento novo não precisa de registro de camada.
        assertFalse(gravados.any { it is Registro.NaCamada && it.id == embaixo })
    }

    @Test
    fun ordemDaCamadaVenceAAltura() {
        val ed = Aux.editor()
        val c = ed.criarCamada()
        val deCima = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.camadaAtiva = Camadas.BASE
        val criadoDepois = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        // Criado depois (z maior), mas na base: fica embaixo.
        assertEquals(listOf(criadoDepois, deCima), ed.cena.visiveisEm(tudo).map { it.id })
        ed.reordenarCamada(c, 0)
        assertEquals(listOf(deCima, criadoDepois), ed.cena.visiveisEm(tudo).map { it.id })
        assertEquals(listOf(c, Camadas.BASE), ed.cena.camadas.map { it.id })
    }

    @Test
    fun ocultarTiraDaTelaEMostrarDevolve() {
        val ed = Aux.editor()
        val c = ed.criarCamada()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.definirOculta(c, true)
        assertEquals(0, ed.cena.quantidadeVisivel)
        assertFalse(ed.cena.naTela(ed.cena.elemento(id)!!))
        ed.definirOculta(c, false)
        assertEquals(1, ed.cena.quantidadeVisivel)
    }

    @Test
    fun opacidadeETravada() {
        val ed = Aux.editor()
        val c = ed.criarCamada()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.definirOpacidade(c, 0.3f)
        ed.definirTravada(c, true)
        assertEquals(0.3f, ed.cena.opacidade(ed.cena.elemento(id)!!), 1e-6f)
        assertTrue(ed.cena.camada(c)!!.travada)
        assertFalse(ed.cena.camada(c)!!.editavel)
        // Travada continua na tela.
        assertEquals(1, ed.cena.quantidadeVisivel)
    }

    @Test
    fun borrachaELacoSoNaCamadaPedida() {
        val ed = Aux.editor()
        val base = ed.adicionar(Aux.CANETA, Aux.linha(0f, 100f))
        val c = ed.criarCamada()
        val outra = ed.adicionar(Aux.CANETA, Aux.linha(0f, 100f))
        assertEquals(listOf(outra), Borracha.atingidos(ed.cena, 50f, 0f, 5f, c))
        assertEquals(listOf(base), Borracha.atingidos(ed.cena, 50f, 0f, 5f, Camadas.BASE))
        val volta = floatArrayOf(-10f, -10f, 110f, -10f, 110f, 10f, -10f, 10f)
        assertEquals(listOf(outra), Laco.selecionar(ed.cena, volta, c))
        // Parcial: só corta o da camada, e os pedaços ficam nela.
        assertEquals(1, ed.apagarParcial(50f, 0f, 5f, c))
        assertFalse(ed.cena.traco(base)!!.props.apagado)
        val pedacos = ed.cena.visiveisEm(tudo).filter { it.id != base }
        assertEquals(2, pedacos.size)
        assertTrue(pedacos.all { ed.cena.camadaDe(it.id) == c })
    }

    @Test
    fun apagarCamadaLevaTudoEDesfazerTrazDeVolta() {
        val ed = Aux.editor()
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        val c = ed.criarCamada()
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 20f))
        assertEquals(2, ed.quantosNaCamada(c))
        assertEquals(2, ed.apagarCamada(c))
        assertNull(ed.cena.camada(c))
        assertEquals(1, ed.cena.quantidadeVisivel)
        assertEquals(Camadas.BASE, ed.camadaAtiva)
        ed.desfazer()
        assertNotNull(ed.cena.camada(c))
        assertEquals(3, ed.cena.quantidadeVisivel)
        ed.refazer()
        assertNull(ed.cena.camada(c))
        assertEquals(1, ed.cena.quantidadeVisivel)
    }

    @Test
    fun naoApagaAUltimaCamada() {
        val ed = Aux.editor()
        assertEquals(-1, ed.apagarCamada(Camadas.BASE))
        assertNotNull(ed.cena.camada(Camadas.BASE))
        // Com outra, a base pode sair.
        val c = ed.criarCamada()
        assertEquals(0, ed.apagarCamada(Camadas.BASE))
        assertEquals(listOf(c), ed.cena.camadas.map { it.id })
    }

    @Test
    fun desfazerCriarCamadaASome() {
        val ed = Aux.editor()
        val c = ed.criarCamada()
        ed.desfazer()
        assertNull(ed.cena.camada(c))
        assertEquals(Camadas.BASE, ed.cena.camadaValida(c))
    }

    @Test
    fun moverParaCamadaComDesfazer() {
        val ed = Aux.editor()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        val c = ed.criarCamada()
        ed.moverParaCamada(listOf(id), c)
        assertEquals(c, ed.cena.camadaDe(id))
        assertEquals(1, ed.quantosNaCamada(c))
        ed.desfazer()
        assertEquals(Camadas.BASE, ed.cena.camadaDe(id))
        ed.refazer()
        assertEquals(c, ed.cena.camadaDe(id))
    }

    @Test
    fun duplicarFicaNaCamadaDoOriginal() {
        val ed = Aux.editor()
        val c = ed.criarCamada()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.camadaAtiva = Camadas.BASE
        val copia = ed.duplicar(listOf(id), Afim.translacao(5f, 5f)).single()
        assertEquals(c, ed.cena.camadaDe(copia))
    }

    @Test
    fun mesclaDeDoisAparelhosIndependeDaOrdem() {
        val gravados = ArrayList<Registro>()
        val ed = Aux.editor(Aux.DISP_A, gravados)
        val c = ed.criarCamada("Rascunho")
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.definirOculta(c, true)
        val emOrdem = Cena(Aux.DISP_B).also { it.aplicarTodos(gravados) }
        val invertida = Cena(Aux.DISP_B).also { it.aplicarTodos(gravados.asReversed()) }
        for (cena in listOf(emOrdem, invertida)) {
            assertEquals(c, cena.camadaDe(id))
            assertEquals("Rascunho", cena.camada(c)!!.nome)
            assertEquals(0, cena.quantidadeVisivel)
        }
    }

    @Test
    fun camadaSoComNomeChegandoDepoisDoElemento() {
        // Registro de camada antes do Meta com o nome (sincronização fora de ordem): a camada já
        // aparece (sem nome) e ganha o nome quando ele chegar.
        val cena = Cena(Aux.DISP_B)
        val r = Aux.cria(cena, Aux.linha(0f, 10f))
        cena.aplicar(r)
        cena.aplicar(Registro.NaCamada(r.id, cena.novaVersao(), "x:1"))
        assertEquals(setOf(Camadas.BASE, "x:1"), cena.camadas.map { it.id }.toSet())
        cena.aplicar(Registro.Meta(Camadas.chave("x:1", Camadas.NOME), "Tinta", cena.novaVersao()))
        assertEquals("Tinta", cena.camada("x:1")!!.nome)
    }

    @Test
    fun chavesDeCamada() {
        assertEquals("abc:12" to Camadas.NOME, Camadas.daChave(Camadas.chave("abc:12", Camadas.NOME)))
        assertNull(Camadas.daChave("camada.x.outra"))
        assertNull(Camadas.daChave("fundo"))
        assertNull(Camadas.daChave("visor.a:1.pagina"))
        assertEquals("Camada 3", Camadas.nomeNovo(listOf("Camada 1", "Camada 2")))
        assertEquals("Camada 4", Camadas.nomeNovo(listOf("Camada 1", "Camada 3", "Camada 2")))
    }

    @Test
    fun muitasInsercoesNoMesmoLugarRenumeram() {
        val ed = Aux.editor()
        repeat(80) { ed.criarCamada(acimaDe = Camadas.BASE) }
        val ordens = ed.cena.camadas.map { it.ordem }
        assertEquals(81, ordens.size)
        assertTrue(ordens.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun opacidadeEOrdemNaoReindexamNinguem() {
        val alteracoes = ArrayList<Alteracao>()
        val ed = Editor(Cena(Aux.DISP_A), gravar = {}, aoMudar = { alteracoes += it })
        repeat(50) { ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f, y = it * 5f)) }
        val c = ed.criarCamada()
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        alteracoes.clear()
        val aparencia = ed.cena.versaoAparencia
        ed.definirOpacidade(Camadas.BASE, 0.4f)
        ed.reordenarCamada(c, 0)
        ed.renomearCamada(Camadas.BASE, "Fundo")
        ed.definirTravada(Camadas.BASE, true)
        assertTrue("só a composição muda: nenhuma alteração de elemento", alteracoes.isEmpty())
        assertTrue(ed.cena.versaoAparencia > aparencia)
        assertEquals(0.4f, ed.cena.camada(Camadas.BASE)!!.opacidade, 1e-6f)
        assertEquals(c, ed.cena.camadas.first().id)
        // Ocultar continua tirando da tela cada elemento.
        ed.definirOculta(Camadas.BASE, true)
        assertEquals(50, alteracoes.count { it.depois == null })
    }

    @Test
    fun moverDeCamadaDizDeOndeSaiu() {
        val alteracoes = ArrayList<Alteracao>()
        val ed = Editor(Cena(Aux.DISP_A), gravar = {}, aoMudar = { alteracoes += it })
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        val c = ed.criarCamada()
        alteracoes.clear()
        ed.moverParaCamada(listOf(id), c)
        val a = alteracoes.single { it.id == id && it.camadaAntes != null }
        assertEquals(Camadas.BASE, a.camadaAntes)
        assertEquals(c, ed.cena.camadaDe(id))
    }
}

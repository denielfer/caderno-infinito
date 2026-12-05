package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagemTest {
    private val foto = FonteImagem("a".repeat(64) + ".jpg")

    private fun nova(x: Float, y: Float, l: Float = 100f, a: Float = 50f, fonte: FonteImagem = foto) =
        NovaImagem(fonte, l, a, Afim.translacao(x, y))

    @Test
    fun imagemEntraPorCimaEMisturaComTracosPelaOrdem() {
        val ed = Aux.editor()
        val antes = ed.adicionar(Aux.CANETA, Aux.linha(0f, 50f, y = 10f))
        val (im) = ed.adicionarImagens(listOf(nova(0f, 0f)))
        val depois = ed.adicionar(Aux.MARCADOR, Aux.linha(0f, 50f, y = 20f))
        val ordem = ed.cena.visiveisEm(Retangulo(-10f, -10f, 200f, 200f)).map { it.id }
        assertEquals(listOf(antes, im, depois), ordem)
        assertTrue(ed.cena.elemento(im) is Imagem)
        assertNull(ed.cena.traco(im))
    }

    @Test
    fun retangularEmConsideraRotacaoEPegaADeCima() {
        val ed = Aux.editor()
        val (baixo, cima) = ed.adicionarImagens(listOf(nova(0f, 0f), nova(50f, 0f)))
        assertEquals(cima, ed.cena.retangularEm(60f, 10f)!!.id)
        assertEquals(baixo, ed.cena.retangularEm(10f, 10f)!!.id)
        assertNull(ed.cena.retangularEm(10f, 60f))
        // Girada 90° em volta da origem: (0..100, 0..50) vai para (-50..0, 0..100).
        ed.transformar(listOf(baixo), Afim.rotacao((Math.PI / 2).toFloat(), 0f, 0f))
        assertEquals(baixo, ed.cena.retangularEm(-25f, 80f)!!.id)
        assertNull(ed.cena.retangularEm(10f, 10f).takeIf { it?.id == baixo })
    }

    @Test
    fun desfazerApagaTodasAsPaginasDeUmaVez() {
        val ed = Aux.editor()
        val pdf = FonteImagem("b".repeat(64) + ".pdf", 0)
        ed.adicionarImagens((0 until 3).map { nova(0f, it * 60f, fonte = pdf.copy(pagina = it)) })
        assertEquals(3, ed.cena.quantidadeVisivel)
        ed.desfazer()
        assertEquals(0, ed.cena.quantidadeVisivel)
        ed.refazer()
        assertEquals(3, ed.cena.quantidadeVisivel)
    }

    @Test
    fun recolorirIgnoraImagemDuplicarCopiaEApagarFunciona() {
        val ed = Aux.editor()
        val t = ed.adicionar(Aux.CANETA, Aux.linha(0f, 50f))
        val (im) = ed.adicionarImagens(listOf(nova(0f, 0f)))
        ed.recolorir(listOf(t, im), 0xFFFF0000.toInt())
        assertEquals(0xFFFF0000.toInt(), ed.cena.traco(t)!!.props.cor)
        assertEquals(0, ed.cena.imagem(im)!!.props.cor)

        val copias = ed.duplicar(listOf(im, t), Afim.translacao(10f, 0f))
        assertEquals(2, copias.size)
        val copia = ed.cena.imagem(copias[1]) ?: ed.cena.imagem(copias[0])!!
        assertEquals(foto, copia.fonte)
        assertEquals(10f, copia.limitesMundo.esq, 1e-4f)
        assertTrue(copia.z > ed.cena.traco(t)!!.z) // cópias vão para cima de tudo

        ed.apagar(listOf(im))
        assertFalse(ed.cena.imagem(im)!!.visivel)
        assertEquals(3, ed.limparTudo())
        assertEquals(0, ed.cena.quantidadeVisivel)
    }

    @Test
    fun borrachaNaoApagaImagem() {
        val ed = Aux.editor()
        ed.adicionarImagens(listOf(nova(0f, 0f)))
        assertTrue(Borracha.atingidos(ed.cena, 50f, 25f, 10f).isEmpty())
        assertEquals(0, ed.apagarParcial(50f, 25f, 10f))
    }

    @Test
    fun lacoPegaImagemComMetadeDentro() {
        val ed = Aux.editor()
        val (im) = ed.adicionarImagens(listOf(nova(0f, 0f)))
        // Volta em torno de 60% da largura da imagem: pega.
        val grande = floatArrayOf(-5f, -5f, 60f, -5f, 60f, 55f, -5f, 55f)
        assertEquals(listOf(im), Laco.selecionar(ed.cena, grande))
        // Só um canto: não pega.
        val canto = floatArrayOf(-5f, -5f, 20f, -5f, 20f, 20f, -5f, 20f)
        assertTrue(Laco.selecionar(ed.cena, canto).isEmpty())
    }

    @Test
    fun alteraQueChegaAntesDaImagemEhAplicadaDepois() {
        // Sincronização: o Altera de outro aparelho chega antes do CriaImagem.
        val origem = Cena(Aux.DISP_B)
        val cria = Registro.CriaImagem(origem.novoId(), origem.novaVersao(), origem.novoZ(), foto, 10f, 10f, Props(cor = 0))
        val move = Registro.Altera(cria.id, origem.novaVersao(), Props(Afim.translacao(100f, 0f), 0))
        val c = Cena(Aux.DISP_A)
        c.aplicarTodos(listOf(move, cria))
        assertEquals(100f, c.imagem(cria.id)!!.limitesMundo.esq, 1e-4f)
        assertEquals(1, c.imagens.size)
    }

    @Test
    fun posicionamentoDeImagemENaoAmplia() {
        val vis = Retangulo(0f, 0f, 1000f, 800f)
        val pequena = Posicionamento.imagem(200, 100, 2f, vis)
        assertEquals(100f, pequena.largura, 1e-4f) // 200 px a 2x = 100 unidades
        assertEquals(450f, pequena.transformacao.e, 1e-4f) // centrada
        val grande = Posicionamento.imagem(4000, 3000, 2f, vis)
        assertEquals(600f, grande.largura, 1e-3f) // 60% da largura
        assertEquals(450f, grande.altura, 1e-3f)
    }

    @Test
    fun paginasEmpilhadasECentradas() {
        val l = Posicionamento.paginas(listOf(595f to 842f, 842f to 595f), centroX = 0f, topo = 10f)
        assertEquals(793.33f, l[0].largura, 0.01f)
        assertEquals(-l[0].largura / 2f, l[0].transformacao.e, 1e-3f)
        assertEquals(10f, l[0].transformacao.f, 1e-4f)
        assertEquals(10f + l[0].altura + Posicionamento.ESPACO_PAGINAS, l[1].transformacao.f, 1e-3f)
        assertEquals(-l[1].largura / 2f, l[1].transformacao.e, 1e-3f) // página deitada também centrada
    }
}

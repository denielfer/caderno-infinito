package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorTest {
    private val tudo = Retangulo(-1e5f, -1e5f, 1e5f, 1e5f)

    @Test
    fun adicionarDesfazerRefazer() {
        val gravados = ArrayList<Registro>()
        val ed = Aux.editor(gravados = gravados)
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        assertEquals(1, ed.cena.quantidadeVisivel)
        assertTrue(ed.podeDesfazer)
        ed.desfazer()
        assertEquals(0, ed.cena.quantidadeVisivel)
        assertTrue(ed.podeRefazer)
        ed.refazer()
        assertEquals(1, ed.cena.quantidadeVisivel)
        assertFalse(ed.cena.traco(id)!!.props.apagado)
        // Cria + Altera (desfazer) + Altera (refazer): nada é apagado do log.
        assertEquals(3, gravados.size)
        assertTrue(gravados[0] is Registro.Cria)
    }

    @Test
    fun limparTudoEhUmPassoSoDeDesfazer() {
        val ed = Aux.editor()
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        val apagado = ed.adicionar(Aux.CANETA, Aux.linha(0f, 20f))
        ed.adicionar(Aux.MARCADOR, Aux.linha(0f, 30f))
        ed.apagar(listOf(apagado))
        assertEquals(2, ed.limparTudo())
        assertEquals(0, ed.cena.quantidadeVisivel)
        assertEquals(0, ed.limparTudo()) // vazio: não empilha nada
        ed.desfazer()
        assertEquals(2, ed.cena.quantidadeVisivel)
        assertTrue(ed.cena.traco(apagado)!!.props.apagado) // o que já estava apagado continua
        ed.refazer()
        assertEquals(0, ed.cena.quantidadeVisivel)
    }

    @Test
    fun novaAcaoLimpaORefazer() {
        val ed = Aux.editor()
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.desfazer()
        ed.adicionar(Aux.CANETA, Aux.linha(0f, 20f))
        assertFalse(ed.podeRefazer)
        assertNull(ed.refazer())
    }

    @Test
    fun borrachaParcialViraPedacosEDesfazVoltaOOriginal() {
        val ed = Aux.editor()
        val id = ed.adicionar(Aux.MARCADOR, Aux.linha(0f, 100f, n = 2))
        ed.abrirGrupo()
        assertEquals(1, ed.apagarParcial(50f, 0f, 10f))
        ed.fecharGrupo()
        assertTrue(ed.cena.traco(id)!!.props.apagado)
        val pedacos = ed.cena.visiveisEm(tudo)
        assertEquals(2, pedacos.size)
        assertTrue(pedacos.all { it.z == ed.cena.traco(id)!!.z }) // pedaços ficam na mesma altura
        ed.desfazer()
        assertEquals(listOf(id), ed.cena.visiveisEm(tudo).map { it.id })
        ed.refazer()
        assertEquals(2, ed.cena.visiveisEm(tudo).size)
    }

    @Test
    fun grupoJuntaVariasEdicoesNumDesfazer() {
        val ed = Aux.editor()
        ed.adicionar(Aux.MARCADOR, Aux.linha(0f, 100f))
        ed.adicionar(Aux.MARCADOR, Aux.linha(0f, 100f, y = 40f))
        ed.abrirGrupo()
        ed.apagar(Borracha.atingidos(ed.cena, 50f, 0f, 3f))
        ed.apagar(Borracha.atingidos(ed.cena, 50f, 40f, 3f))
        ed.fecharGrupo()
        assertEquals(0, ed.cena.quantidadeVisivel)
        ed.desfazer()
        assertEquals(2, ed.cena.quantidadeVisivel)
    }

    @Test
    fun transformarCompoeEDesfaz() {
        val ed = Aux.editor()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        ed.transformar(listOf(id), Afim.translacao(5f, 0f))
        ed.transformar(listOf(id), Afim.translacao(0f, 7f))
        val tr = ed.cena.traco(id)!!.props.transformacao
        assertEquals(5f, tr.e, 0f)
        assertEquals(7f, tr.f, 0f)
        ed.desfazer()
        assertEquals(0f, ed.cena.traco(id)!!.props.transformacao.f, 0f)
    }

    @Test
    fun recolorirMantemTransparenciaDoMarcaTexto() {
        val ed = Aux.editor()
        val marca = Estilo(TipoPincel.MARCA_TEXTO, 0x66FFFF00, 20f)
        val m = ed.adicionar(marca, Aux.linha(0f, 10f))
        val c = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f, y = 30f))
        ed.recolorir(listOf(m, c), 0xFF1E5BD8.toInt())
        assertEquals(0x661E5BD8, ed.cena.traco(m)!!.props.cor)
        assertEquals(0xFF1E5BD8.toInt(), ed.cena.traco(c)!!.props.cor)
        assertEquals(0x66FFFF00, ed.cena.traco(m)!!.estilo.cor) // o estilo original não muda
    }

    @Test
    fun duplicarCriaCopiasDeslocadasPorCima() {
        val ed = Aux.editor()
        val id = ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f))
        val novos = ed.duplicar(listOf(id), Afim.translacao(24f, 24f))
        assertEquals(1, novos.size)
        val copia = ed.cena.traco(novos[0])!!
        assertEquals(24f, copia.props.transformacao.e, 0f)
        assertTrue(copia.z > ed.cena.traco(id)!!.z)
        ed.desfazer()
        assertEquals(1, ed.cena.quantidadeVisivel)
    }

    @Test
    fun corParaPincel() {
        assertEquals(0xFF123456.toInt(), Editor.corParaPincel(TipoPincel.CANETA, 0x00123456))
        assertEquals((Editor.ALFA_MARCA_TEXTO shl 24) or 0x123456, Editor.corParaPincel(TipoPincel.MARCA_TEXTO, 0xFF123456.toInt()))
    }

    @Test
    fun borrachaParcialGravaUmLotePorPonto() {
        var gravacoes = 0
        val ed = Editor(Cena(Aux.DISP_A), gravar = { gravacoes++ }, aoMudar = {})
        // Três traços verticais cruzando y = 0, na mesma coluna.
        repeat(3) { i ->
            val n = 11
            ed.adicionar(Aux.CANETA, Entradas(FloatArray(n) { i * 2f }, FloatArray(n) { -50f + 10f * it }, LongArray(n) { it * 5L }, FloatArray(n) { 0.2f }))
        }
        gravacoes = 0
        ed.abrirGrupo()
        val cortados = ed.apagarParcial(2f, 0f, 6f)
        ed.fecharGrupo()
        assertEquals(3, cortados)
        assertEquals("os três cortes numa gravação só", 1, gravacoes)
        // Um passo de desfazer devolve os três inteiros.
        ed.desfazer()
        assertEquals(3, ed.cena.quantidadeVisivel)
    }
}

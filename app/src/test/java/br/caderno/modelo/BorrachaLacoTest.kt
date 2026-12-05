package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BorrachaLacoTest {
    private fun cenaCom(vararg entradas: Pair<Entradas, Afim>): Pair<Cena, List<IdElemento>> {
        val c = Cena(Aux.DISP_A)
        val ids = entradas.map { (e, tr) ->
            val r = Aux.cria(c, e, Aux.MARCADOR, tr)
            c.aplicar(r)
            r.id
        }
        return c to ids
    }

    @Test
    fun diametroPelaPressao() {
        assertEquals(10f, Borracha.diametroPelaPressao(40f, 0f, 0.35f), 1e-4f)
        assertEquals(25f, Borracha.diametroPelaPressao(40f, 0.175f, 0.35f), 1e-4f)
        assertEquals(40f, Borracha.diametroPelaPressao(40f, 0.35f, 0.35f), 1e-4f)
        assertEquals(40f, Borracha.diametroPelaPressao(40f, 1f, 0.35f), 1e-4f) // nunca passa do escolhido
        assertEquals(40f, Borracha.diametroPelaPressao(40f, Float.NaN, 0.35f), 1e-4f) // pairando: cheio
    }

    @Test
    fun tracoInteiroSoQuandoEncosta() {
        val (c, ids) = cenaCom(Aux.linha(0f, 100f) to Afim.IDENTIDADE, Aux.linha(0f, 100f, y = 50f) to Afim.IDENTIDADE)
        assertEquals(listOf(ids[0]), Borracha.atingidos(c, 50f, 3f, 2.5f)) // meia largura 1 + raio 2,5 alcança y=3
        assertTrue(Borracha.atingidos(c, 50f, 25f, 5f).isEmpty())
    }

    @Test
    fun tracoInteiroSegueATransformacao() {
        // Linha de 0..100 em y=0, movida 200 para baixo.
        val (c, ids) = cenaCom(Aux.linha(0f, 100f) to Afim.translacao(0f, 200f))
        assertTrue(Borracha.atingidos(c, 50f, 0f, 3f).isEmpty())
        assertEquals(ids, Borracha.atingidos(c, 50f, 200f, 3f))
    }

    @Test
    fun segmentoLongoSemPontosNoMeioTambemEhAtingido() {
        val (c, ids) = cenaCom(Aux.linha(0f, 1000f, n = 2) to Afim.IDENTIDADE)
        assertEquals(ids, Borracha.atingidos(c, 500f, 0f, 2f))
    }

    @Test
    fun parcialNoMeioDivideEmDois() {
        val e = Aux.linha(0f, 100f, n = 2) // só as duas pontas: o corte precisa subdividir
        val pedacos = Borracha.cortarLocal(e, Aux.MARCADOR, 50f, 0f, 10f)!!
        assertEquals(2, pedacos.size)
        val fimEsq = pedacos[0].xs.last()
        val iniDir = pedacos[1].xs.first()
        // raio 10 + metade da meia largura (0,5): o corte fica perto de 39,5 e 60,5.
        assertTrue("fim esquerdo $fimEsq", fimEsq in 36f..40f)
        assertTrue("início direito $iniDir", iniDir in 60f..64f)
        assertEquals(0f, pedacos[0].xs.first(), 0f)
        assertEquals(100f, pedacos[1].xs.last(), 0f)
        // Pressão e tempo interpolados continuam válidos e não decrescentes.
        for (p in pedacos) {
            for (i in 1 until p.tamanho) assertTrue(p.tempos[i] >= p.tempos[i - 1])
            assertEquals(0.2f, p.pressoes!![0], 1e-6f)
        }
    }

    @Test
    fun parcialQueNaoTocaDevolveNull() {
        assertNull(Borracha.cortarLocal(Aux.linha(0f, 100f), Aux.MARCADOR, 50f, 30f, 5f))
    }

    @Test
    fun parcialQueCobreTudoDevolveListaVazia() {
        val pedacos = Borracha.cortarLocal(Aux.linha(0f, 10f), Aux.MARCADOR, 5f, 0f, 50f)
        assertNotNull(pedacos)
        assertTrue(pedacos!!.isEmpty())
    }

    @Test
    fun parcialNaPontaDeixaUmPedaco() {
        val pedacos = Borracha.cortarLocal(Aux.linha(0f, 100f), Aux.MARCADOR, 100f, 0f, 15f)!!
        assertEquals(1, pedacos.size)
        assertEquals(0f, pedacos[0].xs.first(), 0f)
        assertTrue(pedacos[0].xs.last() < 90f)
    }

    @Test
    fun lacoPegaQuemTemMaioriaDosPontosDentro() {
        val (c, ids) = cenaCom(
            Aux.linha(0f, 100f) to Afim.IDENTIDADE,          // toda dentro
            Aux.linha(80f, 300f, y = 10f) to Afim.IDENTIDADE, // só ~10% dentro
            Aux.linha(0f, 100f) to Afim.translacao(0f, 500f), // longe
        )
        val volta = floatArrayOf(-10f, -20f, 110f, -20f, 110f, 30f, -10f, 30f)
        assertEquals(listOf(ids[0]), Laco.selecionar(c, volta))
    }

    @Test
    fun lacoDeMenosDeTresPontosNaoSeleciona() {
        val (c, _) = cenaCom(Aux.linha(0f, 100f) to Afim.IDENTIDADE)
        assertTrue(Laco.selecionar(c, floatArrayOf(0f, 0f, 10f, 10f)).isEmpty())
    }
}

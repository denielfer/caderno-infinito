package br.caderno.tela

import br.caderno.modelo.Retangulo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NivelImagemTest {
    // Página A4 no mundo (793 x 1123 unidades).
    private val l = 793f
    private val a = 1123f

    @Test
    fun baseCabeNoLadoMaiorENaoPassaDaFonte() {
        val pdf = NivelImagem.base(l, a, null)
        assertEquals(NivelImagem.BASE_MAX_PX, pdf.alturaPx)
        val foto = NivelImagem.base(300f, 200f, fontePx = 150)
        assertEquals(150, foto.larguraPx) // fonte pequena: a base é a própria fonte
    }

    @Test
    fun detalheSoQuandoABaseNaoBastaESoDaParteVisivel() {
        val base = NivelImagem.base(l, a, null)
        val todaVisivel = Retangulo(-100f, -100f, l + 100f, a + 100f)
        assertNull(NivelImagem.detalhe(l, a, null, todaVisivel, necessario = 0.5f, base = base))

        // Zoom alto num canto da página.
        val canto = Retangulo(0f, 0f, 200f, 150f)
        val d = NivelImagem.detalhe(l, a, null, canto, necessario = 8f, base = base)
        assertNotNull(d)
        d!!
        assertTrue(d.regiao.esq <= 0f && d.regiao.dir >= 200f && d.regiao.base >= 150f)
        assertTrue(d.regiao.dir < l) // não renderiza a página inteira
        assertTrue(d.pixels <= NivelImagem.DETALHE_MAX_PX)
        assertEquals(8f, d.pxPorUnidade, 0.05f)
        assertTrue(NivelImagem.serve(d, l, a, null, canto, 8f))
        assertFalse(NivelImagem.serve(d, l, a, null, canto, 12f)) // zoom subiu: precisa de mais
        assertFalse(NivelImagem.serve(d, l, a, null, Retangulo(500f, 800f, 700f, 950f), 8f)) // foi para longe
    }

    @Test
    fun detalheGrandeDemaisBaixaAResolucao() {
        val base = NivelImagem.base(l, a, null)
        val d = NivelImagem.detalhe(l, a, null, Retangulo(0f, 0f, l, a), necessario = 10f, base = base)!!
        assertTrue(d.pixels <= NivelImagem.DETALHE_MAX_PX * 1.01)
        assertTrue(d.pxPorUnidade < 10f)
    }

    @Test
    fun fotoNaoPedeMaisDoQueAFonteTem() {
        // Foto de 2000 px em 500 unidades: no máximo 4 px por unidade.
        val base = NivelImagem.base(500f, 375f, 2000)
        val d = NivelImagem.detalhe(500f, 375f, 4f, Retangulo(0f, 0f, 100f, 100f), necessario = 9f, base = base)!!
        assertEquals(4f, d.pxPorUnidade, 0.05f)
        val pequena = NivelImagem.base(500f, 375f, 600)
        assertNull(NivelImagem.detalhe(500f, 375f, 1.2f, Retangulo(0f, 0f, 100f, 100f), necessario = 9f, base = pequena))
    }
}

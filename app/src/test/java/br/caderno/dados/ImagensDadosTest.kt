package br.caderno.dados

import br.caderno.modelo.Afim
import br.caderno.modelo.Cena
import br.caderno.modelo.Destino
import br.caderno.modelo.Link
import br.caderno.modelo.Editor
import br.caderno.modelo.FonteImagem
import br.caderno.modelo.IdElemento
import br.caderno.modelo.NovaImagem
import br.caderno.modelo.Props
import br.caderno.modelo.Registro
import br.caderno.modelo.Versao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class ImagensDadosTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun criaImagemIdaEVolta() {
        val regs = listOf(
            Registro.CriaImagem(IdElemento(1, 2), Versao(3, 1), 4, FonteImagem("f".repeat(64) + ".png"), 120.5f, 80f, Props(cor = 0)),
            Registro.CriaImagem(
                IdElemento(-7, 300), Versao(1L shl 40, -7), -2, FonteImagem("0".repeat(64) + ".pdf", 41), 793.3f, 1122.5f,
                Props(Afim.translacao(-10f, 5f), 0, apagado = true),
            ),
        )
        for (r in regs) assertEquals(r, Codec.decodificar(Codec.codificar(r)))
    }

    @Test(expected = FormatoInvalido::class)
    fun imagemSemTamanhoEhRecusada() {
        val r = Registro.CriaImagem(IdElemento(1, 2), Versao(3, 1), 4, FonteImagem("x"), 0f, 10f, Props(cor = 0))
        Codec.decodificar(Codec.codificar(r))
    }

    @Test
    fun compactarGuardaAsImagens() {
        val pasta = tmp.newFolder("c")
        val repo = Repositorio(pasta, 1L)
        repo.garantirCriado("c")
        val ed = Editor(Cena(1L), gravar = { repo.anexar(it) }, aoMudar = {})
        val (im) = ed.adicionarImagens(listOf(NovaImagem(FonteImagem("a".repeat(64) + ".jpg"), 10f, 20f, Afim.IDENTIDADE)))
        repeat(5) { ed.transformar(listOf(im), Afim.translacao(1f, 0f)) }
        repo.compactar(ed.cena)
        val c = Cena(1L).apply { aplicarTodos(Repositorio(pasta, 1L).carregar().registros) }
        val lida = c.imagem(im)!!
        assertEquals(5f, lida.limitesMundo.esq, 1e-4f)
        assertEquals(20f, lida.altura, 1e-4f)
        assertEquals(2, Compactacao.meusRegistros(c).size) // CriaImagem + último Altera
    }

    @Test
    fun criaLinkIdaEVoltaECompactacao() {
        val r = Registro.CriaLink(IdElemento(5, 9), Versao(7, 5), 3, "caderno:abc@1,2,0.5", 300f, 64f, Props(Afim.translacao(1f, 2f), 0))
        assertEquals(r, Codec.decodificar(Codec.codificar(r)))
        val pasta = tmp.newFolder("l")
        val repo = Repositorio(pasta, 1L)
        repo.garantirCriado("l")
        val ed = Editor(Cena(1L), gravar = { repo.anexar(it) }, aoMudar = {})
        val l = ed.adicionarLink(Destino.Pasta("p1"), 300f, 64f, Afim.IDENTIDADE)
        ed.transformar(listOf(l), Afim.translacao(10f, 0f))
        repo.compactar(ed.cena)
        val c = Cena(1L).apply { aplicarTodos(Repositorio(pasta, 1L).carregar().registros) }
        val lido = c.elemento(l) as Link
        assertEquals("pasta:p1", lido.destino)
        assertEquals(10f, lido.limitesMundo.esq, 1e-4f)
    }

    @Test(expected = FormatoInvalido::class)
    fun linkSemTamanhoEhRecusado() {
        val r = Registro.CriaLink(IdElemento(1, 2), Versao(3, 1), 4, "pasta:p", 10f, Float.NaN, Props(cor = 0))
        Codec.decodificar(Codec.codificar(r))
    }

    @Test
    fun anexosSaoPeloConteudoEValidamONome() {
        val anexos = Anexos(tmp.newFolder("caderno"))
        val bytes = ByteArray(200_000) { (it * 31).toByte() }
        val a = anexos.importar(ByteArrayInputStream(bytes), "JPG")
        val b = anexos.importar(ByteArrayInputStream(bytes), "jpg")
        assertEquals(a, b)
        assertTrue(a.endsWith(".jpg") && a.length == 64 + 4)
        assertTrue(anexos.arquivo(a)!!.readBytes().contentEquals(bytes))
        assertEquals(1, anexos.pasta.listFiles()!!.size) // nenhum temporário sobrando
        assertNull(anexos.arquivo("../caderno.json"))
        assertNull(anexos.arquivo("abc.jpg"))
        val c = anexos.importar(ByteArrayInputStream(byteArrayOf(1, 2, 3)), "p/d.f")
        assertTrue(c.endsWith(".pdf"))
        assertTrue(File(anexos.pasta, c).exists())
    }
}

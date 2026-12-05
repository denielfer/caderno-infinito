package br.caderno.dados

import br.caderno.modelo.EdicaoArvore
import br.caderno.modelo.TipoNo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SessaoArvoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun abrir(pasta: File, disp: Long): SessaoArvore {
        val s = SessaoArvore(pasta, disp) { it.run() }
        val fim = CountDownLatch(1)
        var erro: Throwable? = null
        s.abrir { erro = it; fim.countDown() }
        assertTrue(fim.await(5, TimeUnit.SECONDS))
        erro?.let { throw it }
        return s
    }

    @Test
    fun gravaEReabre() {
        val pasta = tmp.newFolder("arvore")
        val s = abrir(pasta, 1L)
        var avisos = 0
        s.aoMudar = { avisos++ }
        s.aplicar(EdicaoArvore.criar("p", TipoNo.PASTA, "Escola", null))
        s.aplicar(EdicaoArvore.criar("c", TipoNo.CADERNO, "Física", "p"))
        s.aplicar(EdicaoArvore.renomear("c", "Física I"))
        assertEquals(3, avisos)
        s.fechar()

        val r = abrir(pasta, 1L)
        assertEquals("Física I", r.arvore.no("c")!!.nome)
        assertEquals("p", r.arvore.mae("c"))
        assertTrue(File(pasta, "arvore.json").exists())
        assertNull(r.erroGravacao)
        r.fechar()
    }

    @Test
    fun mesclaOsLogsDeDoisAparelhos() {
        val pasta = tmp.newFolder("arvore")
        val a = abrir(pasta, 1L)
        a.aplicar(EdicaoArvore.criar("c", TipoNo.CADERNO, "Original", null))
        a.fechar()
        // O outro aparelho lê o mesmo conteúdo (como depois de sincronizar) e renomeia.
        val b = abrir(pasta, 2L)
        b.aplicar(EdicaoArvore.renomear("c", "Do aparelho 2"))
        b.fechar()
        // De volta ao primeiro: vale a escrita mais nova, mesmo sendo de outro arquivo.
        val a2 = abrir(pasta, 1L)
        assertEquals("Do aparelho 2", a2.arvore.no("c")!!.nome)
        assertEquals(2, File(pasta, "registros").listFiles()!!.size)
        a2.fechar()
    }

    @Test
    fun antesDeCarregarNaoGrava() {
        val s = SessaoArvore(tmp.newFolder("arvore"), 1L) { it.run() }
        s.aplicar(EdicaoArvore.criar("c", TipoNo.CADERNO, "x", null))
        assertNull(s.arvore.no("c"))
        s.fechar()
    }
}

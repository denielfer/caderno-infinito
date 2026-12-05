package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class IndiceEspacialTest {
    @Test
    fun consultaDevolveSoQuemIntersecta() {
        val ind = IndiceEspacial<Int>(100f)
        ind.inserir(1, Retangulo(0f, 0f, 10f, 10f))
        ind.inserir(2, Retangulo(500f, 500f, 510f, 510f))
        ind.inserir(3, Retangulo(-250f, -250f, -240f, -240f))
        assertEquals(setOf(1), ind.consultar(Retangulo(5f, 5f, 50f, 50f)))
        assertEquals(setOf(3), ind.consultar(Retangulo(-300f, -300f, -245f, -245f)))
        assertEquals(setOf(1, 2, 3), ind.consultar(Retangulo(-1000f, -1000f, 1000f, 1000f)))
    }

    @Test
    fun removerEReinserirAtualiza() {
        val ind = IndiceEspacial<Int>(100f)
        ind.inserir(1, Retangulo(0f, 0f, 10f, 10f))
        ind.inserir(1, Retangulo(1000f, 0f, 1010f, 10f)) // mudou de lugar
        assertTrue(ind.consultar(Retangulo(0f, 0f, 20f, 20f)).isEmpty())
        assertEquals(setOf(1), ind.consultar(Retangulo(990f, 0f, 1020f, 20f)))
        ind.remover(1)
        assertEquals(0, ind.tamanho)
        assertTrue(ind.consultar(Retangulo(-1e6f, -1e6f, 1e6f, 1e6f)).isEmpty())
    }

    @Test
    fun elementoEnormeVaiParaListaAParte() {
        val ind = IndiceEspacial<Int>(10f)
        ind.inserir(7, Retangulo(-1e6f, 0f, 1e6f, 1f))
        assertEquals(setOf(7), ind.consultar(Retangulo(500f, 0f, 501f, 1f)))
        assertTrue(ind.consultar(Retangulo(500f, 50f, 501f, 51f)).isEmpty())
        ind.remover(7)
        assertTrue(ind.consultar(Retangulo(500f, 0f, 501f, 1f)).isEmpty())
    }

    @Test
    fun igualABuscaExaustivaEmCaixasAleatorias() {
        val rnd = Random(42)
        val ind = IndiceEspacial<Int>(64f)
        val caixas = HashMap<Int, Retangulo>()
        repeat(2000) { i ->
            val x = rnd.nextFloat() * 4000f - 2000f
            val y = rnd.nextFloat() * 4000f - 2000f
            val r = Retangulo(x, y, x + rnd.nextFloat() * 300f, y + rnd.nextFloat() * 300f)
            caixas[i] = r
            ind.inserir(i, r)
        }
        repeat(500) { i -> if (i % 3 == 0) { ind.remover(i); caixas.remove(i) } }
        repeat(50) {
            val x = rnd.nextFloat() * 4000f - 2000f
            val y = rnd.nextFloat() * 4000f - 2000f
            val area = Retangulo(x, y, x + rnd.nextFloat() * 800f, y + rnd.nextFloat() * 800f)
            val esperado = caixas.filterValues { it.intersecta(area) }.keys
            assertEquals(esperado, ind.consultar(area))
        }
    }
}

package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Caderno com muita borracha: milhares de traços criados e apagados. Montar a cena a partir
 * dos registros precisa ser linear (antes, cada traço criado varria os membros da camada).
 */
class CargaGrandeTest {
    private fun registros(camadaNomeada: Boolean): List<Registro> {
        val gravados = ArrayList<Registro>()
        val ed = Aux.editor(gravados = gravados)
        val ids = ArrayList<IdElemento>()
        // A base fica só com traços apagados (o caso que era quadrático: nenhum visível nela).
        for (i in 0 until 20_000) ids += ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f, y = i * 5f, n = 4))
        ed.apagar(ids)
        ids.clear()
        if (camadaNomeada) ed.criarCamada()
        for (i in 0 until 12_000) {
            ids += ed.adicionar(Aux.CANETA, Aux.linha(0f, 10f, y = (i % 300) * 5f, n = 4))
            // A borracha apaga quase tudo logo depois: sobra 1 em cada 60.
            if (i % 60 != 0) ed.apagar(listOf(ids.last()))
        }
        return gravados
    }

    @Test
    fun montarCenaComMilharesDeApagadosELinear() {
        for (nomeada in listOf(false, true)) {
            val regs = registros(nomeada)
            val cena = Cena(Aux.DISP_B)
            val t0 = System.nanoTime()
            cena.aplicarTodos(regs)
            val ms = (System.nanoTime() - t0) / 1_000_000
            println("aplicarTodos(${regs.size} registros, camada nomeada=$nomeada): $ms ms")
            assertEquals(200, cena.quantidadeVisivel)
            assertTrue("demorou $ms ms", ms < 200)
        }
    }
}

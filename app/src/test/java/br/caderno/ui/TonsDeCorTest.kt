package br.caderno.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TonsDeCorTest {
    private fun luz(cor: Int) = TonsDeCor.argbParaHsl(cor)[2]

    private fun verificarOrdem(tons: TonsDeCor.Tons) {
        assertEquals(TonsDeCor.QUANTIDADE, tons.cores.size)
        assertEquals(tons.cores.size, tons.cores.toSet().size) // nenhum tom repetido
        for (k in 1 until tons.cores.size) {
            assertTrue("tom $k não é mais escuro que o anterior", luz(tons.cores[k]) < luz(tons.cores[k - 1]))
        }
    }

    @Test
    fun corMediaFicaNoMeio() {
        val vermelho = 0xFFD32F2F.toInt()
        val tons = TonsDeCor.gerar(vermelho)
        assertEquals(3, tons.original)
        assertEquals(vermelho, tons.cores[3])
        verificarOrdem(tons)
    }

    @Test
    fun mantemAMatiz() {
        val azul = 0xFF1E5BD8.toInt()
        val h = GeometriaAnel.argbParaHsv(azul)[0]
        for (c in TonsDeCor.gerar(azul).cores) {
            assertEquals(h, GeometriaAnel.argbParaHsv(c)[0], 3f)
        }
    }

    @Test
    fun pretoVaiParaOFimEClareia() {
        val tons = TonsDeCor.gerar(0xFF000000.toInt())
        assertEquals(6, tons.original)
        assertEquals(0xFF000000.toInt(), tons.cores.last())
        assertEquals(TonsDeCor.CLARO_MAX, luz(tons.cores.first()), 0.01f)
        verificarOrdem(tons)
    }

    @Test
    fun brancoVaiParaOComecoEEscurece() {
        val tons = TonsDeCor.gerar(0xFFFFFFFF.toInt())
        assertEquals(0, tons.original)
        assertEquals(TonsDeCor.ESCURO_MIN, luz(tons.cores.last()), 0.01f)
        verificarOrdem(tons)
    }

    @Test
    fun coresClarasEEscurasNaoRepetemTons() {
        for (cor in listOf(0xFFFFF59D, 0xFF1A1A40, 0xFF808080, 0xFFFFEB3B, 0xFF2E7D32, 0xFFF0F0F0, 0xFF202020)) {
            verificarOrdem(TonsDeCor.gerar(cor.toInt()))
        }
    }

    @Test
    fun hslIdaEVolta() {
        for (cor in listOf(0xFFD32F2F, 0xFF1E5BD8, 0xFF2E7D32, 0xFF808080, 0xFFFFEB3B)) {
            val c = cor.toInt()
            val hsl = TonsDeCor.argbParaHsl(c)
            val volta = TonsDeCor.hslParaArgb(hsl[0], hsl[1], hsl[2])
            for (desloc in intArrayOf(0, 8, 16)) {
                val a = (c shr desloc) and 0xFF
                val b = (volta shr desloc) and 0xFF
                assertTrue("canal $desloc de ${Integer.toHexString(c)}: $a vs $b", abs(a - b) <= 1)
            }
        }
    }
}

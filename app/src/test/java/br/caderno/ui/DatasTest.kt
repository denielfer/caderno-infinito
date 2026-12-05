package br.caderno.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DatasTest {
    private val zona = ZoneId.of("America/Sao_Paulo")
    private fun ms(a: Int, m: Int, d: Int, h: Int, min: Int) =
        LocalDateTime.of(a, m, d, h, min).atZone(zona).toInstant().toEpochMilli()

    private val agora = ms(2026, 12, 5, 10, 0)

    @Test
    fun hojeEOntemComHora() {
        assertEquals("hoje, 08:05", Datas.editado(ms(2026, 12, 5, 8, 5), agora, zona))
        assertEquals("ontem, 23:59", Datas.editado(ms(2026, 12, 4, 23, 59), agora, zona))
    }

    @Test
    fun maisAntigoSoADataEComAnoSeForOutro() {
        val esteAno = Datas.editado(ms(2026, 3, 2, 12, 0), agora, zona)
        assertTrue(esteAno, esteAno.startsWith("2 de mar"))
        val outroAno = Datas.editado(ms(2025, 12, 31, 12, 0), agora, zona)
        assertTrue(outroAno, outroAno.startsWith("31 de dez") && outroAno.endsWith("de 2025"))
    }

    @Test
    fun nomeDoCadernoNovo() {
        assertEquals("Sem título 05/12 10:00", Datas.nomeNovoCaderno(agora, zona))
    }
}

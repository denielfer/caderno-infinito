package br.caderno.tela

import br.caderno.tela.BotoesCaneta.Botao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BotoesCanetaTest {
    @Test
    fun focusPenMandaPageUpEPageDown() {
        assertEquals(Botao.SECUNDARIO, BotoesCaneta.botao(92, "Xiaomi Focus Pen Keyboard"))
        assertEquals(Botao.PRIMARIO, BotoesCaneta.botao(93, "Xiaomi Focus Pen Keyboard"))
    }

    @Test
    fun pageUpDeTecladoComumNaoEhCaneta() {
        assertNull(BotoesCaneta.botao(92, "Xiaomi Keyboard"))
        assertNull(BotoesCaneta.botao(93, "Logitech K380"))
        assertNull(BotoesCaneta.botao(92, null))
    }

    @Test
    fun codigosPadraoDoAndroidValemDeQualquerDispositivo() {
        assertEquals(Botao.PRIMARIO, BotoesCaneta.botao(308, null))
        assertEquals(Botao.SECUNDARIO, BotoesCaneta.botao(309, "qualquer"))
    }

    @Test
    fun botaoCurtoEhOTerceiro() {
        assertEquals(Botao.TERCEIRO, BotoesCaneta.botao(193, "Xiaomi Focus Pen Keyboard"))
        assertNull(BotoesCaneta.botao(193, "Gamepad"))
    }

    @Test
    fun outrasTeclasSaoIgnoradas() {
        assertNull(BotoesCaneta.botao(66, "Xiaomi Focus Pen Keyboard"))
    }

    @Test
    fun nomeComStylusTambemConta() {
        assertEquals(Botao.SECUNDARIO, BotoesCaneta.botao(92, "Generic USI Stylus"))
    }
}

package br.caderno

import android.view.MotionEvent
import br.caderno.FiltroDeToque.Companion.FERRAMENTA_BORRACHA
import br.caderno.FiltroDeToque.Companion.FERRAMENTA_CANETA
import br.caderno.FiltroDeToque.Companion.FERRAMENTA_DEDO
import br.caderno.FiltroDeToque.Companion.FERRAMENTA_MOUSE
import org.junit.Assert.assertEquals
import org.junit.Test

class FiltroDeToqueTest {
    @Test
    fun constantesBatemComAsDoAndroid() {
        assertEquals(MotionEvent.TOOL_TYPE_FINGER, FERRAMENTA_DEDO)
        assertEquals(MotionEvent.TOOL_TYPE_STYLUS, FERRAMENTA_CANETA)
        assertEquals(MotionEvent.TOOL_TYPE_MOUSE, FERRAMENTA_MOUSE)
        assertEquals(MotionEvent.TOOL_TYPE_ERASER, FERRAMENTA_BORRACHA)
    }

    @Test
    fun canetaDesenhaEDedoNavega() {
        val f = FiltroDeToque()
        assertEquals(Papel.DESENHO, f.papel(FERRAMENTA_CANETA, 0))
        assertEquals(Papel.DESENHO, f.papel(FERRAMENTA_BORRACHA, 0))
        assertEquals(Papel.NAVEGACAO, f.papel(FERRAMENTA_DEDO, 0))
    }

    @Test
    fun mouseDesenhaSoSeConfigurado() {
        assertEquals(Papel.DESENHO, FiltroDeToque(mouseDesenha = true).papel(FERRAMENTA_MOUSE, 0))
        assertEquals(Papel.NAVEGACAO, FiltroDeToque(mouseDesenha = false).papel(FERRAMENTA_MOUSE, 0))
    }

    @Test
    fun dedoComCanetaEncostadaEhPalma() {
        val f = FiltroDeToque()
        f.canetaEncostada = true
        assertEquals(Papel.IGNORADO, f.papel(FERRAMENTA_DEDO, 10_000))
    }

    @Test
    fun dedoLogoDepoisDaCanetaEhPalmaEDepoisVoltaANavegar() {
        val f = FiltroDeToque(bloqueioAposCanetaMs = 400)
        f.canetaVista(1_000)
        assertEquals(Papel.IGNORADO, f.papel(FERRAMENTA_DEDO, 1_399))
        assertEquals(Papel.IGNORADO, f.papel(FERRAMENTA_DEDO, 1_400))
        assertEquals(Papel.NAVEGACAO, f.papel(FERRAMENTA_DEDO, 1_401))
    }

    @Test
    fun ferramentaDesconhecidaSeComportaComoDedo() {
        val f = FiltroDeToque()
        assertEquals(Papel.NAVEGACAO, f.papel(0, 0))
        f.canetaEncostada = true
        assertEquals(Papel.IGNORADO, f.papel(0, 0))
    }
}

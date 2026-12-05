package br.caderno.dados

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModoJogoTest {
    private class Sistema(var valor: Int?, var permitido: Boolean = true) {
        fun gravar(v: Int): Boolean { if (!permitido) return false; valor = v; return true }
    }

    private class MemoriaFalsa : ModoJogo.Memoria { override var anterior: Int? = null }

    @Test
    fun ligaAoAtivarEDevolveOValorAoRestaurar() {
        val s = Sistema(0); val m = MemoriaFalsa()
        val mj = ModoJogo({ s.valor }, s::gravar, m)
        assertTrue(mj.ativar())
        assertEquals(1, s.valor)
        mj.restaurar()
        assertEquals(0, s.valor)
        assertNull(m.anterior)
    }

    @Test
    fun ajusteInexistenteVoltaComoDesligado() {
        val s = Sistema(null); val m = MemoriaFalsa()
        val mj = ModoJogo({ s.valor }, s::gravar, m)
        mj.ativar(); mj.restaurar()
        assertEquals(0, s.valor)
    }

    @Test
    fun seJaEstavaLigadoContinuaLigadoDepois() {
        val s = Sistema(1); val m = MemoriaFalsa()
        val mj = ModoJogo({ s.valor }, s::gravar, m)
        mj.ativar(); mj.restaurar()
        assertEquals(1, s.valor)
    }

    @Test
    fun appQueMorreuLigadoNaoConfundeOProprio1ComOOriginal() {
        val s = Sistema(0); val m = MemoriaFalsa()
        ModoJogo({ s.valor }, s::gravar, m).ativar()
        // Morreu sem restaurar; abre de novo (nova instância, mesma memória guardada).
        val mj = ModoJogo({ s.valor }, s::gravar, m)
        assertTrue(mj.ativar())
        mj.restaurar()
        assertEquals(0, s.valor)
    }

    @Test
    fun religaSeOSistemaZerouEnquantoEstavaFora() {
        val s = Sistema(0); val m = MemoriaFalsa()
        val mj = ModoJogo({ s.valor }, s::gravar, m)
        mj.ativar()
        s.valor = 0 // o sistema zerou
        mj.ativar()
        assertEquals(1, s.valor)
        mj.restaurar()
        assertEquals(0, s.valor)
    }

    @Test
    fun semPermissaoNaoMexeEmNada() {
        val s = Sistema(0, permitido = false); val m = MemoriaFalsa()
        val mj = ModoJogo({ s.valor }, s::gravar, m)
        assertFalse(mj.ativar())
        assertNull(m.anterior)
        mj.restaurar()
        assertEquals(0, s.valor)
    }
}

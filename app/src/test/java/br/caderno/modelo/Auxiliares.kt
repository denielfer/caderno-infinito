package br.caderno.modelo

/** Fábricas para os testes do modelo. */
object Aux {
    const val DISP_A = 0xAAAAL
    const val DISP_B = 0xBBBBL

    val CANETA = Estilo(TipoPincel.CANETA, 0xFF000000.toInt(), 4f, 0.35f)
    val MARCADOR = Estilo(TipoPincel.MARCADOR, 0xFF000000.toInt(), 2f)

    /** Linha reta horizontal de (x0, y) a (x1, y) com [n] pontos (valores na grade de 1/64). */
    fun linha(x0: Float, x1: Float, y: Float = 0f, n: Int = 11, pressao: Float? = 0.2f): Entradas {
        val xs = FloatArray(n) { x0 + (x1 - x0) * it / (n - 1) }
        val ys = FloatArray(n) { y }
        val ts = LongArray(n) { it * 5L }
        val ps = pressao?.let { p -> FloatArray(n) { p } }
        return Entradas(xs, ys, ts, ps)
    }

    fun cria(cena: Cena, entradas: Entradas, estilo: Estilo = CANETA, tr: Afim = Afim.IDENTIDADE): Registro.Cria =
        Registro.Cria(cena.novoId(), cena.novaVersao(), cena.novoZ(), estilo, entradas, Props(tr, estilo.cor))

    fun editor(disp: Long = DISP_A, gravados: MutableList<Registro> = ArrayList()): Editor =
        Editor(Cena(disp), gravar = { gravados += it }, aoMudar = {})
}

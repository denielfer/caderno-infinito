package br.caderno.dados

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Linhas de diagnóstico (tempos de abertura): vão ao logcat e a um arquivo na pasta externa do
 * app, que dá para ler pelo adb mesmo na build release (o logcat do HyperOS some com elas).
 */
object Diagnostico {
    @Volatile var arquivo: File? = null
    private const val MAX_BYTES = 256 * 1024L
    private val hora = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    fun registrar(linha: String) {
        Log.w("caderno", linha)
        val f = arquivo ?: return
        runCatching {
            synchronized(this) {
                if (f.length() > MAX_BYTES) f.delete()
                f.appendText("${hora.format(Date())} $linha\n")
            }
        }
    }
}

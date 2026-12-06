package br.caderno.tela

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Bitmaps pequenos (até [LADO_MAX] px) do que os cartões de link mostram: a imagem da página e o
 * ícone do site (anexos) e a foto do destino de um link interno. [arquivo] diz onde está cada
 * chave. Carrega em segundo plano e avisa por [aoChegar]. Tudo aqui, menos o que roda na
 * [fila], é da thread principal.
 */
class CacheMiniaturas(private val arquivo: ((String) -> File?)?, private val aoChegar: () -> Unit) {
    private val cache = object : LruCache<String, Bitmap>(ORCAMENTO_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val pedindo = HashSet<String>()
    private val falhou = HashSet<String>()
    private val principal = Handler(Looper.getMainLooper())
    private val fila: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "miniaturas").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    @Volatile private var fechado = false

    /** O bitmap de [anexo], se já carregou; senão pede e devolve null. */
    fun obter(anexo: String): Bitmap? {
        cache.get(anexo)?.let { return it }
        if (arquivo == null || fechado || anexo in pedindo || anexo in falhou) return null
        pedindo += anexo
        fila.execute {
            val bmp = if (fechado) null else runCatching { decodificar(anexo) }.getOrNull()
            principal.post {
                pedindo -= anexo
                if (fechado) return@post
                if (bmp == null) falhou += anexo else cache.put(anexo, bmp)
                aoChegar()
            }
        }
        return null
    }

    /** O arquivo de [chave] mudou (foto nova do destino): carrega de novo na próxima vez. */
    fun esquecer(chave: String) {
        cache.remove(chave)
        falhou -= chave
    }

    fun fechar() {
        fechado = true
        fila.shutdownNow()
        cache.evictAll()
    }

    private fun decodificar(anexo: String): Bitmap? {
        val arq = arquivo?.invoke(anexo)?.takeIf { it.isFile } ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(arq.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var amostra = 1
        while (maxOf(o.outWidth, o.outHeight) / (amostra * 2) >= LADO_MAX) amostra *= 2
        val bmp = BitmapFactory.decodeFile(arq.path, BitmapFactory.Options().apply { inSampleSize = amostra }) ?: return null
        val lado = maxOf(bmp.width, bmp.height)
        if (lado <= LADO_MAX) return bmp
        val f = LADO_MAX.toFloat() / lado
        return Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
            .also { if (it !== bmp) bmp.recycle() }
    }

    companion object {
        private const val LADO_MAX = 800
        private const val ORCAMENTO_BYTES = 32 * 1024 * 1024
    }
}

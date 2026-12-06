package br.caderno.tela

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.view.View

/**
 * Fotografa uma View desenhada pela GPU (a [CamadaTracos] desenha blocos como RenderNodes, que um
 * Canvas comum não aceita) num Bitmap, fora da tela: grava o desenho dela num RenderNode e o
 * renderiza numa superfície própria. Só o caderno sai na foto, sem barra, painéis nem faixas.
 */
object Fotografo {
    /**
     * A [view] reduzida para caber em [ladoMax] px no lado maior; null se ela não tem tamanho ou
     * a GPU falhou. Roda na thread principal e espera o desenho (alguns ms).
     */
    fun fotografar(view: View, ladoMax: Int): Bitmap? {
        if (view.width <= 0 || view.height <= 0) return null
        val escala = minOf(1f, ladoMax.toFloat() / maxOf(view.width, view.height))
        val w = (view.width * escala).toInt().coerceAtLeast(1)
        val h = (view.height * escala).toInt().coerceAtLeast(1)
        val leitor = ImageReader.newInstance(
            w, h, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        val no = RenderNode("foto-caderno")
        val renderizador = HardwareRenderer()
        return try {
            no.setPosition(0, 0, w, h)
            val c = no.beginRecording()
            try {
                c.scale(escala, escala)
                view.draw(c)
            } finally {
                no.endRecording()
            }
            renderizador.setSurface(leitor.surface)
            renderizador.setContentRoot(no)
            renderizador.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val imagem = leitor.acquireLatestImage() ?: return null
            imagem.use {
                val buffer = it.hardwareBuffer ?: return null
                buffer.use { hb ->
                    Bitmap.wrapHardwareBuffer(hb, ColorSpace.get(ColorSpace.Named.SRGB))
                        ?.let { hw -> hw.copy(Bitmap.Config.ARGB_8888, false).also { hw.recycle() } }
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            renderizador.destroy()
            no.discardDisplayList()
            leitor.close()
        }
    }
}

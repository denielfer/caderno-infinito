package br.caderno.tela

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import br.caderno.modelo.Visor

/**
 * Desenha a faixa de navegação de um [Visor] (‹ n / N ›) nas coordenadas locais dele (quem chama
 * já aplicou a transformação). A página em si é desenhada pelo [CacheImagens]. Tudo é
 * proporcional à altura da faixa, então redimensionar o visualizador redimensiona a faixa junto.
 */
class DesenhoVisor {
    private val fundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val botao = Paint(Paint.ANTI_ALIAS_FLAG)
    private val seta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val caminho = Path()

    /** Cor de destaque do estilo visual do app (setas). */
    var acento = 0xFF2563EB.toInt()

    /** Papel escuro (Grafite): a faixa fica escura também. */
    var escuro = false

    fun desenharFaixa(canvas: Canvas, v: Visor, pagina: Int) {
        val f = v.faixa
        val a = f.altura
        val raio = a / 2f
        fundo.color = if (escuro) 0xFF2A2D33.toInt() else 0xFFFFFFFF.toInt()
        borda.color = if (escuro) 0xFF454A52.toInt() else 0xFFD5D9E0.toInt()
        borda.strokeWidth = a * 0.03f
        rect.set(f.esq, f.topo, f.dir, f.base)
        canvas.drawRoundRect(rect, raio, raio, fundo)
        canvas.drawRoundRect(rect, raio, raio, borda)

        val b = v.larguraBotaoFaixa
        val temAnterior = pagina > 0
        val temProxima = pagina < v.numPaginas - 1
        desenharBotao(canvas, f.esq, f.topo, b, a, esquerda = true, ativo = temAnterior)
        desenharBotao(canvas, f.dir - b, f.topo, b, a, esquerda = false, ativo = temProxima)

        texto.color = if (escuro) 0xFFE8EAED.toInt() else 0xFF1F2328.toInt()
        texto.textSize = a * 0.40f
        val y = f.topo + a / 2f - (texto.descent() + texto.ascent()) / 2f
        canvas.drawText("${pagina + 1} / ${v.numPaginas}", (f.esq + f.dir) / 2f, y, texto)
    }

    private fun desenharBotao(canvas: Canvas, x: Float, y: Float, l: Float, a: Float, esquerda: Boolean, ativo: Boolean) {
        val m = a * 0.12f
        rect.set(x + m, y + m, x + l - m, y + a - m)
        botao.color = when {
            !ativo -> 0x00000000
            escuro -> CoresCartaoLink.misturar(0xFF2A2D33.toInt(), acento, 0.25f)
            else -> CoresCartaoLink.misturar(0xFFFFFFFF.toInt(), acento, 0.12f)
        }
        val r = (a - 2 * m) / 2f
        if (ativo) canvas.drawRoundRect(rect, r, r, botao)
        seta.color = if (ativo) acento else if (escuro) 0xFF5A5F68.toInt() else 0xFFC2C7CF.toInt()
        seta.strokeWidth = a * 0.07f
        val cx = x + l / 2f
        val cy = y + a / 2f
        val s = a * 0.14f
        caminho.reset()
        if (esquerda) {
            caminho.moveTo(cx + s * 0.5f, cy - s); caminho.lineTo(cx - s * 0.5f, cy); caminho.lineTo(cx + s * 0.5f, cy + s)
        } else {
            caminho.moveTo(cx - s * 0.5f, cy - s); caminho.lineTo(cx + s * 0.5f, cy); caminho.lineTo(cx - s * 0.5f, cy + s)
        }
        canvas.drawPath(caminho, seta)
    }
}

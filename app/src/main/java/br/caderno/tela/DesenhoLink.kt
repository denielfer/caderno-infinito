package br.caderno.tela

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import br.caderno.modelo.CartaoLink
import br.caderno.modelo.Link
import kotlin.math.min

/**
 * Desenha o cartão de um link nas coordenadas locais dele ((0, 0)–(largura, altura); quem chama
 * já aplicou a transformação). Tudo é proporcional à altura, então redimensionar o cartão
 * redimensiona o texto junto.
 */
class DesenhoLink {
    private val fundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val icone = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val titulo = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val subtitulo = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val caminho = Path()

    /** Cor de destaque do estilo visual do app; o cartão é tingido com ela. */
    var acento = 0xFF2563EB.toInt()

    /** Papel escuro (Grafite): o cartão fica escuro também. */
    var escuro = false

    fun desenhar(canvas: Canvas, link: Link, cartao: CartaoLink) {
        val l = link.largura
        val a = link.altura
        val p = CoresCartaoLink.de(acento, escuro, cartao.valido)
        fundo.color = p.fundo
        borda.color = p.borda
        icone.color = p.icone
        titulo.color = p.titulo
        subtitulo.color = p.subtitulo

        val raio = a * 0.18f
        borda.strokeWidth = a * 0.035f
        rect.set(borda.strokeWidth / 2, borda.strokeWidth / 2, l - borda.strokeWidth / 2, a - borda.strokeWidth / 2)
        canvas.drawRoundRect(rect, raio, raio, fundo)
        canvas.drawRoundRect(rect, raio, raio, borda)

        // Ícone num quadrado à esquerda.
        val lado = min(a * 0.5f, l * 0.3f)
        val ix = a * 0.25f
        val iy = (a - lado) / 2f
        icone.strokeWidth = lado * 0.09f
        desenharIcone(canvas, cartao.icone, ix, iy, lado)

        // Título e subtítulo, cortados com "…" se não couberem.
        val tx = ix + lado + a * 0.22f
        val largTexto = l - tx - a * 0.2f
        if (largTexto <= 0f) return
        titulo.textSize = a * 0.28f
        subtitulo.textSize = a * 0.2f
        val t = TextUtils.ellipsize(cartao.titulo, titulo, largTexto, TextUtils.TruncateAt.END).toString()
        val s = TextUtils.ellipsize(cartao.subtitulo, subtitulo, largTexto, TextUtils.TruncateAt.END).toString()
        canvas.drawText(t, tx, a * 0.46f, titulo)
        canvas.drawText(s, tx, a * 0.75f, subtitulo)
    }

    private fun desenharIcone(canvas: Canvas, tipo: CartaoLink.Icone, x: Float, y: Float, s: Float) {
        caminho.reset()
        when (tipo) {
            CartaoLink.Icone.CADERNO -> {
                rect.set(x + s * 0.15f, y + s * 0.05f, x + s * 0.85f, y + s * 0.95f)
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, icone)
                canvas.drawLine(x + s * 0.32f, y + s * 0.05f, x + s * 0.32f, y + s * 0.95f, icone)
                canvas.drawLine(x + s * 0.45f, y + s * 0.35f, x + s * 0.72f, y + s * 0.35f, icone)
                canvas.drawLine(x + s * 0.45f, y + s * 0.55f, x + s * 0.72f, y + s * 0.55f, icone)
            }
            CartaoLink.Icone.LUGAR -> {
                // Alfinete de mapa: círculo em cima, ponta embaixo.
                val cx = x + s / 2f
                caminho.moveTo(cx, y + s * 0.97f)
                caminho.cubicTo(x + s * 0.12f, y + s * 0.55f, x + s * 0.15f, y + s * 0.05f, cx, y + s * 0.05f)
                caminho.cubicTo(x + s * 0.85f, y + s * 0.05f, x + s * 0.88f, y + s * 0.55f, cx, y + s * 0.97f)
                canvas.drawPath(caminho, icone)
                canvas.drawCircle(cx, y + s * 0.38f, s * 0.12f, icone)
            }
            CartaoLink.Icone.PASTA -> {
                caminho.moveTo(x + s * 0.05f, y + s * 0.85f)
                caminho.lineTo(x + s * 0.05f, y + s * 0.18f)
                caminho.lineTo(x + s * 0.38f, y + s * 0.18f)
                caminho.lineTo(x + s * 0.48f, y + s * 0.3f)
                caminho.lineTo(x + s * 0.95f, y + s * 0.3f)
                caminho.lineTo(x + s * 0.95f, y + s * 0.85f)
                caminho.close()
                canvas.drawPath(caminho, icone)
            }
            CartaoLink.Icone.WEB -> {
                val cx = x + s / 2f; val cy = y + s / 2f; val r = s * 0.45f
                canvas.drawCircle(cx, cy, r, icone)
                rect.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
                canvas.drawOval(rect, icone)
                canvas.drawLine(cx - r, cy, cx + r, cy, icone)
            }
            CartaoLink.Icone.QUEBRADO -> {
                val cx = x + s / 2f; val cy = y + s / 2f; val r = s * 0.42f
                canvas.drawCircle(cx, cy, r, icone)
                canvas.drawLine(cx - r * 0.7f, cy + r * 0.7f, cx + r * 0.7f, cy - r * 0.7f, icone)
            }
        }
    }
}

/** As cores de um cartão de link (ARGB), a partir do acento do estilo e do papel. */
data class CoresCartaoLink(val fundo: Int, val borda: Int, val icone: Int, val titulo: Int, val subtitulo: Int) {
    companion object {
        fun de(acento: Int, escuro: Boolean, valido: Boolean): CoresCartaoLink {
            val acentoOpaco = acento or (0xFF shl 24)
            return when {
                !valido && !escuro -> CoresCartaoLink(0xFFF2F2F2.toInt(), 0xFFB8B8B8.toInt(), 0xFF9E9E9E.toInt(), 0xFF757575.toInt(), 0xFF9E9E9E.toInt())
                !valido -> CoresCartaoLink(0xFF2A2C31.toInt(), 0xFF4A4D55.toInt(), 0xFF7A7E87.toInt(), 0xFF9A9EA6.toInt(), 0xFF7A7E87.toInt())
                !escuro -> CoresCartaoLink(
                    misturar(0xFFFFFFFF.toInt(), acentoOpaco, 0.09f),
                    misturar(0xFFFFFFFF.toInt(), acentoOpaco, 0.55f),
                    acentoOpaco,
                    0xFF1D1B20.toInt(),
                    0xFF5F6368.toInt(),
                )
                else -> CoresCartaoLink(
                    misturar(0xFF24272E.toInt(), acentoOpaco, 0.16f),
                    misturar(0xFF24272E.toInt(), acentoOpaco, 0.6f),
                    misturar(acentoOpaco, 0xFFFFFFFF.toInt(), 0.3f),
                    0xFFECEDEF.toInt(),
                    0xFFA6ABB5.toInt(),
                )
            }
        }

        /** Mistura [a] e [b] (opacas): t = 0 dá [a], t = 1 dá [b]. */
        fun misturar(a: Int, b: Int, t: Float): Int {
            fun canal(desl: Int): Int {
                val x = (a shr desl) and 0xFF
                val y = (b shr desl) and 0xFF
                return (x + (y - x) * t + 0.5f).toInt().coerceIn(0, 255)
            }
            return (0xFF shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
        }
    }
}

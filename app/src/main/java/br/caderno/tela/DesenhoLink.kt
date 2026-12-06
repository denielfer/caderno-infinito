package br.caderno.tela

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import br.caderno.modelo.CartaoLink
import br.caderno.modelo.ExibicaoLink
import br.caderno.modelo.Link
import br.caderno.modelo.PreviaWeb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Desenha o cartão de um link nas coordenadas locais dele ((0, 0)–(largura, altura); quem chama
 * já aplicou a transformação). Tudo é proporcional ao tamanho do cartão, então redimensionar o
 * cartão redimensiona o texto junto. Um link da web com prévia mostra a imagem da página (ou o
 * ícone do site) na caixa da esquerda; num cartão alto ([PROPORCAO_GRANDE]), a imagem vai em
 * cima, com título, descrição e o site embaixo.
 */
class DesenhoLink {
    companion object {
        /** Abaixo desta proporção (largura / altura), um cartão com prévia usa o desenho grande. */
        const val PROPORCAO_GRANDE = 2.2f
    }

    private val fundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val profundidade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgeFundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconePreench = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val icone = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val seta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val titulo = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val subtitulo = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val rect2 = RectF()
    private val face = RectF()
    private val fonte = Rect()
    private val raios = FloatArray(8)
    private val caminho = Path()
    private val pinturaBitmap = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconePlay = Paint(Paint.ANTI_ALIAS_FLAG)

    /** O bitmap de um anexo da prévia, se já carregou ([CacheMiniaturas]). */
    var miniatura: (String) -> Bitmap? = { null }

    /** Cor de destaque do estilo visual do app; o cartão é tingido com ela. */
    var acento = 0xFF2563EB.toInt()

    /** Papel escuro (Grafite): o cartão fica escuro também. */
    var escuro = false

    /**
     * Desenha [link] nas coordenadas locais dele. [proporcao] é quanto a transformação do cartão o
     * estica na largura em relação à altura (esticado pelas alças dos lados): o cartão é desenhado
     * já com a largura e a altura que ocupa, e a escala da tela fica igual nos dois eixos, então o
     * texto e a imagem não deformam (a imagem é recortada, o texto refeito).
     */
    fun desenhar(canvas: Canvas, link: Link, cartao: CartaoLink, proporcao: Float = 1f) {
        val r = if (proporcao.isFinite() && proporcao > 0f && abs(proporcao - 1f) > 1e-3f) proporcao else 1f
        if (r == 1f) return desenharNoTamanho(canvas, cartao, link.largura, link.altura)
        val ex = max(r, 1f)
        val ey = max(1f / r, 1f)
        canvas.save()
        canvas.scale(1f / ex, 1f / ey)
        desenharNoTamanho(canvas, cartao, link.largura * ex, link.altura * ey)
        canvas.restore()
    }

    private fun desenharNoTamanho(canvas: Canvas, cartao: CartaoLink, l: Float, a: Float) {
        val p = CoresCartaoLink.de(acento, escuro, cartao.valido)
        fundo.color = p.fundo
        profundidade.color = CoresCartaoLink.misturar(p.borda, 0xFF000000.toInt(), if (escuro) 0.45f else 0.15f)
        badgeFundo.color = CoresCartaoLink.misturar(p.fundo, p.icone, if (escuro) 0.22f else 0.13f)
        iconePreench.color = CoresCartaoLink.misturar(p.fundo, p.icone, if (escuro) 0.30f else 0.20f)
        borda.color = p.borda
        icone.color = p.icone
        iconePlay.color = p.icone
        seta.color = CoresCartaoLink.misturar(p.subtitulo, p.icone, 0.35f)
        titulo.color = p.titulo
        subtitulo.color = p.subtitulo

        // Num cartão compacto a base é a altura; num grande (prévia com imagem), uma fração da largura.
        val base = min(a, l * 0.22f)
        val raio = base * 0.18f
        val espBorda = base * 0.032f
        borda.strokeWidth = espBorda
        val deslSombra = base * 0.03f
        rect.set(espBorda / 2f, espBorda / 2f + deslSombra, l - espBorda / 2f, a - espBorda / 2f)
        canvas.drawRoundRect(rect, raio, raio, profundidade)

        rect.set(espBorda / 2f, espBorda / 2f, l - espBorda / 2f, a - espBorda / 2f - deslSombra * 0.6f)
        canvas.drawRoundRect(rect, raio, raio, fundo)
        face.set(rect)

        val previa = cartao.previa
        val chaveFoto = previa?.imagem ?: cartao.miniatura
        // Sem imagem não há o que escolher: o cartão mostra os dados. O vivo (só na web) é o
        // cartão normal com um selo de tocar.
        val vivo = cartao.exibicao == ExibicaoLink.VIVO && cartao.icone == CartaoLink.Icone.WEB && cartao.valido
        val modo = when {
            chaveFoto == null -> ExibicaoLink.DADOS
            cartao.exibicao == ExibicaoLink.VIVO -> ExibicaoLink.AMBOS
            else -> cartao.exibicao
        }
        if (modo == ExibicaoLink.IMAGEM) {
            desenharSoImagem(canvas, cartao, miniatura(chaveFoto!!), raio)
            canvas.drawRoundRect(face, raio, raio, borda)
            return
        }
        if (vivo) {
            desenharMenosSelo(canvas, cartao, l, a, raio, modo, previa, chaveFoto)
            // No grande, no canto de cima à direita; no compacto, por cima da caixa da esquerda.
            val grande = previa != null && l / a < PROPORCAO_GRANDE
            val caixaLado = min(a * 0.62f, l * 0.32f)
            val r = if (grande) min(face.width(), face.height()) * 0.1f else caixaLado * 0.3f
            val sx = if (grande) face.right - r * 1.45f else a * 0.19f + caixaLado / 2f
            val sy = if (grande) face.top + r * 1.45f else a / 2f
            canvas.drawCircle(sx, sy, r, profundidade)
            canvas.drawCircle(sx, sy, r * 0.92f, fundo)
            caminho.reset()
            caminho.moveTo(sx - r * 0.3f, sy - r * 0.42f)
            caminho.lineTo(sx + r * 0.48f, sy)
            caminho.lineTo(sx - r * 0.3f, sy + r * 0.42f)
            caminho.close()
            canvas.drawPath(caminho, iconePlay)
            return
        }
        desenharMenosSelo(canvas, cartao, l, a, raio, modo, previa, chaveFoto)
    }

    /** O cartão no [modo] AMBOS ou DADOS (a face já está pintada). */
    private fun desenharMenosSelo(
        canvas: Canvas, cartao: CartaoLink, l: Float, a: Float, raio: Float,
        modo: ExibicaoLink, previa: br.caderno.modelo.PreviaWeb?, chaveFoto: String?,
    ) {
        val foto = if (modo == ExibicaoLink.DADOS) null else chaveFoto?.let(miniatura)
        val favicon = previa?.icone?.let(miniatura)
        if (previa != null && l / a < PROPORCAO_GRANDE) {
            desenharGrande(canvas, cartao, previa, foto, favicon, raio, comImagem = modo == ExibicaoLink.AMBOS && previa.imagem != null)
            canvas.drawRoundRect(face, raio, raio, borda)
            return
        }
        canvas.drawRoundRect(face, raio, raio, borda)

        // Caixa à esquerda: a imagem da página, ou o ícone do site, ou o ícone do tipo de link.
        val caixaLado = min(a * 0.62f, l * 0.32f)
        val cx = a * 0.19f
        val cy = (a - caixaLado) / 2f
        rect.set(cx, cy, cx + caixaLado, cy + caixaLado)
        val raioBadge = a * 0.14f
        if (foto != null) {
            desenharRecortada(canvas, foto, rect, raioBadge, raioBadge)
            if (previa == null) {
                // Foto do destino de um link interno: um selo com o tipo (caderno ou lugar) no canto.
                val r = caixaLado * 0.24f
                val sx = cx + caixaLado - r * 0.75f
                val sy = cy + caixaLado - r * 0.75f
                canvas.drawCircle(sx, sy, r, fundo)
                canvas.drawCircle(sx, sy, r, borda)
                val lado = r * 1.25f
                icone.strokeWidth = lado * 0.1f
                desenharIcone(canvas, cartao.icone, sx - lado / 2f, sy - lado / 2f, lado)
            }
        } else {
            canvas.drawRoundRect(rect, raioBadge, raioBadge, badgeFundo)
            if (favicon != null) {
                val lado = caixaLado * 0.6f
                rect.set(cx + (caixaLado - lado) / 2f, cy + (caixaLado - lado) / 2f, cx + (caixaLado + lado) / 2f, cy + (caixaLado + lado) / 2f)
                desenharInteira(canvas, favicon, rect)
            } else {
                val lado = caixaLado * 0.68f
                val ix = cx + (caixaLado - lado) / 2f
                val iy = cy + (caixaLado - lado) / 2f
                icone.strokeWidth = lado * 0.095f
                desenharIcone(canvas, cartao.icone, ix, iy, lado)
            }
        }

        // Seta discreta à direita para cartões válidos.
        val areaSeta = if (cartao.valido && l > a * 1.8f) a * 0.42f else 0f
        if (areaSeta > 0f) {
            val sx = l - a * 0.26f
            val sy = a * 0.5f
            val rSeta = a * 0.11f
            seta.strokeWidth = a * 0.034f
            desenharSeta(canvas, sx, sy, rSeta, externa = cartao.icone == CartaoLink.Icone.WEB)
        }

        // Título e subtítulo, cortados com "…" se não couberem.
        val tx = cx + caixaLado + a * 0.20f
        val largTexto = l - tx - a * 0.18f - areaSeta
        if (largTexto <= 0f) return
        titulo.textSize = a * 0.27f
        subtitulo.textSize = a * 0.195f
        val t = TextUtils.ellipsize(cartao.titulo, titulo, largTexto, TextUtils.TruncateAt.END).toString()
        val s = TextUtils.ellipsize(cartao.subtitulo, subtitulo, largTexto, TextUtils.TruncateAt.END).toString()
        canvas.drawText(t, tx, a * 0.45f, titulo)
        canvas.drawText(s, tx, a * 0.74f, subtitulo)
    }

    /**
     * Só a imagem: a da página ou a foto do destino cobrindo o cartão, com um selo no canto de
     * baixo (a seta de "abre fora" num link da web, o tipo num link interno) para não parecer uma
     * imagem comum. Enquanto ela carrega, o espaço tingido com o ícone.
     */
    private fun desenharSoImagem(canvas: Canvas, cartao: CartaoLink, foto: Bitmap?, raio: Float) {
        if (foto != null) {
            desenharRecortada(canvas, foto, face, raio, raio)
        } else {
            canvas.drawRoundRect(face, raio, raio, badgeFundo)
            val lado = min(face.width(), face.height()) * 0.3f
            icone.strokeWidth = lado * 0.095f
            desenharIcone(canvas, cartao.icone, face.centerX() - lado / 2f, face.centerY() - lado / 2f, lado)
        }
        val r = min(face.width(), face.height()) * 0.09f
        val sx = face.left + r * 1.5f
        val sy = face.bottom - r * 1.5f
        canvas.drawCircle(sx, sy, r, fundo)
        canvas.drawCircle(sx, sy, r, borda)
        if (cartao.icone == CartaoLink.Icone.WEB) {
            seta.strokeWidth = r * 0.16f
            desenharSeta(canvas, sx, sy, r * 0.5f, externa = true)
        } else {
            val lado = r * 1.25f
            icone.strokeWidth = lado * 0.1f
            desenharIcone(canvas, cartao.icone, sx - lado / 2f, sy - lado / 2f, lado)
        }
    }

    /**
     * Cartão grande, com a prévia da página: a imagem em cima (com a proporção do Open Graph,
     * 1,91 : 1), se [comImagem], depois o título, a descrição no espaço que sobrar e, no rodapé,
     * o ícone e o nome do site. Tudo proporcional à largura do cartão ([face] já é a frente dele).
     */
    private fun desenharGrande(
        canvas: Canvas, cartao: CartaoLink, previa: PreviaWeb, foto: Bitmap?, favicon: Bitmap?, raio: Float, comImagem: Boolean,
    ) {
        val u = face.width() / 320f
        val pad = 14f * u
        var y = face.top
        if (comImagem) {
            val hImg = min(face.width() / 1.91f, face.height() * 0.62f)
            rect.set(face.left, face.top, face.right, face.top + hImg)
            if (foto != null) {
                desenharRecortada(canvas, foto, rect, raio, 0f)
            } else {
                // Ainda carregando (ou o anexo não chegou neste aparelho): o espaço dela, tingido.
                raios.fill(0f); for (i in 0..3) raios[i] = raio
                caminho.reset(); caminho.addRoundRect(rect, raios, Path.Direction.CW)
                canvas.drawPath(caminho, badgeFundo)
                val lado = hImg * 0.32f
                icone.strokeWidth = lado * 0.095f
                desenharIcone(canvas, CartaoLink.Icone.WEB, rect.centerX() - lado / 2f, rect.centerY() - lado / 2f, lado)
            }
            val esp = borda.strokeWidth
            borda.strokeWidth = esp * 0.7f
            canvas.drawLine(face.left, face.top + hImg, face.right, face.top + hImg, borda)
            borda.strokeWidth = esp
            y = face.top + hImg
        }
        val largTexto = face.width() - 2f * pad
        if (largTexto <= 0f) return

        // Rodapé: ícone do site + domínio, e a seta de "abre fora".
        val altRodape = 30f * u
        val yRodape = face.bottom - altRodape
        val ladoIcone = 15f * u
        val iy = yRodape + (altRodape - ladoIcone) / 2f - 3f * u
        var tx = face.left + pad
        if (favicon != null) {
            rect.set(tx, iy, tx + ladoIcone, iy + ladoIcone)
            desenharInteira(canvas, favicon, rect)
            tx += ladoIcone + 6f * u
        }
        subtitulo.textSize = 11.5f * u
        val rSeta = 5f * u
        seta.strokeWidth = 1.6f * u
        if (cartao.valido) desenharSeta(canvas, face.right - pad - rSeta, iy + ladoIcone / 2f, rSeta, externa = true)
        val largDominio = face.right - pad - 3f * rSeta - tx
        if (largDominio > 0f) {
            val nome = previa.site.takeIf { it.isNotBlank() && !it.equals(cartao.subtitulo, ignoreCase = true) }
                ?.let { "$it · ${cartao.subtitulo}" } ?: cartao.subtitulo
            val d = TextUtils.ellipsize(nome, subtitulo, largDominio, TextUtils.TruncateAt.END).toString()
            canvas.drawText(d, tx, iy + ladoIcone / 2f - (subtitulo.ascent() + subtitulo.descent()) / 2f, subtitulo)
        }

        // Título e descrição entre a imagem e o rodapé.
        y += 11f * u
        val limite = yRodape - 2f * u
        titulo.textSize = 15.5f * u
        // Sem a imagem sobra espaço: o título pode ir a 3 linhas e a descrição ocupa o resto.
        val linhasTitulo = linhasQueCabem(titulo, limite - y).coerceAtMost(if (comImagem) 2 else 3)
        if (linhasTitulo <= 0) return
        val lt = layout(cartao.titulo, titulo, largTexto, linhasTitulo)
        canvas.save(); canvas.translate(face.left + pad, y); lt.draw(canvas); canvas.restore()
        y += lt.height + 4f * u
        if (previa.descricao.isBlank()) return
        subtitulo.textSize = 12.5f * u
        val linhasDesc = linhasQueCabem(subtitulo, limite - y).coerceAtMost(if (comImagem) 4 else 10)
        if (linhasDesc <= 0) return
        val ld = layout(previa.descricao, subtitulo, largTexto, linhasDesc)
        canvas.save(); canvas.translate(face.left + pad, y); ld.draw(canvas); canvas.restore()
    }

    private fun linhasQueCabem(p: TextPaint, altura: Float): Int {
        val linha = p.fontSpacing
        return if (linha <= 0f) 0 else (altura / linha).toInt()
    }

    private fun layout(texto: String, p: TextPaint, largura: Float, linhas: Int): StaticLayout =
        StaticLayout.Builder.obtain(texto, 0, texto.length, p, largura.toInt().coerceAtLeast(1))
            .setMaxLines(linhas)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()

    /** [bmp] cobrindo [r] (cortada no meio, sem distorcer), com cantos de cima [raioCima] e de baixo [raioBaixo]. */
    private fun desenharRecortada(canvas: Canvas, bmp: Bitmap, r: RectF, raioCima: Float, raioBaixo: Float) {
        val s = maxOf(r.width() / bmp.width, r.height() / bmp.height)
        val lw = r.width() / s
        val lh = r.height() / s
        val x = (bmp.width - lw) / 2f
        val yTopo = (bmp.height - lh) / 2f
        fonte.set(x.toInt(), yTopo.toInt(), (x + lw).toInt(), (yTopo + lh).toInt())
        for (i in 0..3) raios[i] = raioCima
        for (i in 4..7) raios[i] = raioBaixo
        caminho.reset(); caminho.addRoundRect(r, raios, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(caminho)
        canvas.drawBitmap(bmp, fonte, r, pinturaBitmap)
        canvas.restore()
    }

    /** [bmp] inteira dentro de [r], centrada e sem distorcer (ícones). */
    private fun desenharInteira(canvas: Canvas, bmp: Bitmap, r: RectF) {
        val s = min(r.width() / bmp.width, r.height() / bmp.height)
        val w = bmp.width * s; val h = bmp.height * s
        rect2.set(r.centerX() - w / 2f, r.centerY() - h / 2f, r.centerX() + w / 2f, r.centerY() + h / 2f)
        canvas.drawBitmap(bmp, null, rect2, pinturaBitmap)
    }

    private fun desenharSeta(canvas: Canvas, cx: Float, cy: Float, r: Float, externa: Boolean) {
        caminho.reset()
        if (externa) {
            caminho.moveTo(cx - r * 0.8f, cy + r * 0.8f)
            caminho.lineTo(cx + r * 0.8f, cy - r * 0.8f)
            caminho.moveTo(cx - r * 0.1f, cy - r * 0.8f)
            caminho.lineTo(cx + r * 0.8f, cy - r * 0.8f)
            caminho.lineTo(cx + r * 0.8f, cy + r * 0.1f)
        } else {
            caminho.moveTo(cx - r * 0.9f, cy)
            caminho.lineTo(cx + r * 0.8f, cy)
            caminho.moveTo(cx + r * 0.1f, cy - r * 0.7f)
            caminho.lineTo(cx + r * 0.8f, cy)
            caminho.lineTo(cx + r * 0.1f, cy + r * 0.7f)
        }
        canvas.drawPath(caminho, seta)
    }

    private fun desenharIcone(canvas: Canvas, tipo: CartaoLink.Icone, x: Float, y: Float, s: Float) {
        caminho.reset()
        when (tipo) {
            CartaoLink.Icone.CADERNO -> {
                rect.set(x + s * 0.14f, y + s * 0.06f, x + s * 0.86f, y + s * 0.94f)
                canvas.drawRoundRect(rect, s * 0.09f, s * 0.09f, iconePreench)
                canvas.drawRoundRect(rect, s * 0.09f, s * 0.09f, icone)
                canvas.drawLine(x + s * 0.33f, y + s * 0.06f, x + s * 0.33f, y + s * 0.94f, icone)
                canvas.drawLine(x + s * 0.46f, y + s * 0.36f, x + s * 0.73f, y + s * 0.36f, icone)
                canvas.drawLine(x + s * 0.46f, y + s * 0.56f, x + s * 0.73f, y + s * 0.56f, icone)
            }
            CartaoLink.Icone.LUGAR -> {
                val cx = x + s / 2f
                caminho.moveTo(cx, y + s * 0.96f)
                caminho.cubicTo(x + s * 0.12f, y + s * 0.55f, x + s * 0.15f, y + s * 0.06f, cx, y + s * 0.06f)
                caminho.cubicTo(x + s * 0.85f, y + s * 0.06f, x + s * 0.88f, y + s * 0.55f, cx, y + s * 0.96f)
                canvas.drawPath(caminho, iconePreench)
                canvas.drawPath(caminho, icone)
                canvas.drawCircle(cx, y + s * 0.38f, s * 0.13f, icone)
            }
            CartaoLink.Icone.PASTA -> {
                caminho.moveTo(x + s * 0.06f, y + s * 0.85f)
                caminho.lineTo(x + s * 0.06f, y + s * 0.18f)
                caminho.lineTo(x + s * 0.39f, y + s * 0.18f)
                caminho.lineTo(x + s * 0.49f, y + s * 0.31f)
                caminho.lineTo(x + s * 0.94f, y + s * 0.31f)
                caminho.lineTo(x + s * 0.94f, y + s * 0.85f)
                caminho.close()
                canvas.drawPath(caminho, iconePreench)
                canvas.drawPath(caminho, icone)
            }
            CartaoLink.Icone.WEB -> {
                val cx = x + s / 2f; val cy = y + s / 2f; val r = s * 0.44f
                canvas.drawCircle(cx, cy, r, iconePreench)
                canvas.drawCircle(cx, cy, r, icone)
                rect.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
                canvas.drawOval(rect, icone)
                canvas.drawLine(cx - r, cy, cx + r, cy, icone)
            }
            CartaoLink.Icone.QUEBRADO -> {
                val cx = x + s / 2f; val cy = y + s / 2f; val r = s * 0.42f
                canvas.drawCircle(cx, cy, r, iconePreench)
                canvas.drawCircle(cx, cy, r, icone)
                canvas.drawLine(cx - r * 0.68f, cy + r * 0.68f, cx + r * 0.68f, cy - r * 0.68f, icone)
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

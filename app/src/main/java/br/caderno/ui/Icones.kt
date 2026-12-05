package br.caderno.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.caderno.modelo.TipoPincel

@Composable
fun IconePincel(tipo: TipoPincel, corTinta: Color, modifier: Modifier = Modifier.size(22.dp)) {
    when (tipo) {
        TipoPincel.CANETA -> IconeCaneta(corTinta, modifier)
        TipoPincel.MARCADOR -> IconeMarcador(corTinta, modifier)
        TipoPincel.MARCA_TEXTO -> IconeMarcaTexto(corTinta, modifier)
        TipoPincel.LAPIS, TipoPincel.LAPIS_SEM_PRESSAO -> IconeLapis(corTinta, modifier)
    }
}

@Composable
fun IconeCaneta(corTinta: Color, modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Corpo inclinado da caneta
        val corpo = Path().apply {
            moveTo(15.5f * u, 3.5f * u)
            lineTo(20.5f * u, 8.5f * u)
            lineTo(9.5f * u, 19.5f * u)
            lineTo(4.5f * u, 14.5f * u)
            close()
        }
        drawPath(corpo, cor, style = traco)
        // Ponta triangular preenchida na cor da tinta
        val ponta = Path().apply {
            moveTo(4.5f * u, 14.5f * u)
            lineTo(9.5f * u, 19.5f * u)
            lineTo(3.5f * u, 20.5f * u)
            close()
        }
        drawPath(ponta, corTinta)
        drawPath(ponta, cor, style = Stroke(1.2f * u, join = StrokeJoin.Round))
        // Anel próximo à parte superior
        drawLine(cor, Offset(13.2f * u, 5.8f * u), Offset(18.2f * u, 10.8f * u), 1.6f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeMarcador(corTinta: Color, modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Corpo largo do marcador
        val corpo = Path().apply {
            moveTo(14.5f * u, 3f * u)
            lineTo(21f * u, 9.5f * u)
            lineTo(11f * u, 19.5f * u)
            lineTo(4.5f * u, 13f * u)
            close()
        }
        drawPath(corpo, cor, style = traco)
        // Faixa de cor no corpo
        val faixa = Path().apply {
            moveTo(11.5f * u, 6f * u)
            lineTo(18f * u, 12.5f * u)
            lineTo(15.5f * u, 15f * u)
            lineTo(9f * u, 8.5f * u)
            close()
        }
        drawPath(faixa, corTinta.copy(alpha = 0.85f))
        // Ponta firme chanfrada
        val ponta = Path().apply {
            moveTo(4.5f * u, 13f * u)
            lineTo(11f * u, 19.5f * u)
            lineTo(5.2f * u, 20.8f * u)
            lineTo(3.2f * u, 18.8f * u)
            close()
        }
        drawPath(ponta, corTinta)
        drawPath(ponta, cor, style = Stroke(1.4f * u, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeMarcaTexto(corTinta: Color, modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Faixa translúcida no papel embaixo
        drawLine(corTinta.copy(alpha = 0.55f), Offset(3.5f * u, 20f * u), Offset(18.5f * u, 20f * u), 4f * u, StrokeCap.Round)
        // Corpo do marca-texto
        val corpo = Path().apply {
            moveTo(15.5f * u, 3f * u)
            lineTo(20.5f * u, 8f * u)
            lineTo(11.5f * u, 17f * u)
            lineTo(6.5f * u, 12f * u)
            close()
        }
        drawPath(corpo, cor, style = traco)
        // Ponta chanfrada
        val ponta = Path().apply {
            moveTo(6.5f * u, 12f * u)
            lineTo(11.5f * u, 17f * u)
            lineTo(7.5f * u, 18.5f * u)
            lineTo(5f * u, 16f * u)
            close()
        }
        drawPath(ponta, corTinta.copy(alpha = 0.85f))
        drawPath(ponta, cor, style = Stroke(1.3f * u, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeLapis(corTinta: Color, modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val corpo = Path().apply {
            moveTo(16.5f * u, 3.5f * u)
            lineTo(20.5f * u, 7.5f * u)
            lineTo(8.5f * u, 19.5f * u)
            lineTo(4.5f * u, 15.5f * u)
            close()
        }
        drawPath(corpo, cor, style = traco)
        // Linha central do lápis sextavado
        drawLine(cor.copy(alpha = 0.45f), Offset(18.5f * u, 5.5f * u), Offset(6.5f * u, 17.5f * u), 1.1f * u, StrokeCap.Round)
        // Cone de madeira + pontinha do grafite
        val cone = Path().apply {
            moveTo(4.5f * u, 15.5f * u)
            lineTo(8.5f * u, 19.5f * u)
            lineTo(3.3f * u, 20.7f * u)
            close()
        }
        drawPath(cone, cor, style = Stroke(1.3f * u, join = StrokeJoin.Round))
        val grafite = Path().apply {
            moveTo(4f * u, 17.8f * u)
            lineTo(6.2f * u, 20f * u)
            lineTo(3.3f * u, 20.7f * u)
            close()
        }
        drawPath(grafite, corTinta)
    }
}

@Composable
fun IconeBorracha(modoInteiro: Boolean, modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val corpo = Path().apply {
            moveTo(14.5f * u, 4f * u)
            lineTo(20.5f * u, 10f * u)
            lineTo(10.5f * u, 20f * u)
            lineTo(5.5f * u, 20f * u)
            lineTo(3.5f * u, 18f * u)
            lineTo(4.5f * u, 14f * u)
            close()
        }
        drawPath(corpo, cor, style = traco)
        // Divisão dos dois lados da borracha
        drawLine(cor, Offset(9.2f * u, 9.3f * u), Offset(15.2f * u, 15.3f * u), 1.6f * u, StrokeCap.Round)
        // Linha da base
        drawLine(cor, Offset(8f * u, 20f * u), Offset(20.5f * u, 20f * u), 1.8f * u, StrokeCap.Round)
        if (modoInteiro) {
            // Pequeno indicador de traço inteiro no canto superior esquerdo
            drawLine(cor, Offset(3.5f * u, 4.5f * u), Offset(7.5f * u, 8.5f * u), 1.7f * u, StrokeCap.Round)
            drawLine(cor, Offset(7.5f * u, 4.5f * u), Offset(3.5f * u, 8.5f * u), 1.7f * u, StrokeCap.Round)
        }
    }
}

@Composable
fun IconeLaco(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val dash = PathEffect.dashPathEffect(floatArrayOf(3.2f * u, 2.8f * u), 0f)
        val laco = Path().apply {
            moveTo(6f * u, 9f * u)
            cubicTo(6f * u, 4.5f * u, 18.5f * u, 4.5f * u, 18.5f * u, 10.5f * u)
            cubicTo(18.5f * u, 16f * u, 10.5f * u, 18f * u, 7.5f * u, 15.5f * u)
            cubicTo(4.8f * u, 13.5f * u, 6f * u, 10.5f * u, 6f * u, 9f * u)
        }
        drawPath(laco, cor, style = Stroke(1.8f * u, cap = StrokeCap.Round, pathEffect = dash))
        // Nó / laço inferior
        drawCircle(cor, 2.2f * u, Offset(8.5f * u, 16.2f * u))
        drawLine(cor, Offset(8.5f * u, 18.2f * u), Offset(6f * u, 21f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(9.5f * u, 17.8f * u), Offset(12.5f * u, 20.5f * u), 1.8f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeMenu(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawLine(cor, Offset(4f * u, 6.5f * u), Offset(20f * u, 6.5f * u), 2f * u, StrokeCap.Round)
        drawLine(cor, Offset(4f * u, 12f * u), Offset(20f * u, 12f * u), 2f * u, StrokeCap.Round)
        drawLine(cor, Offset(4f * u, 17.5f * u), Offset(15f * u, 17.5f * u), 2f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeInserir(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(
            color = cor,
            topLeft = Offset(3.5f * u, 3.5f * u),
            size = Size(17f * u, 17f * u),
            cornerRadius = CornerRadius(4.5f * u, 4.5f * u),
            style = Stroke(1.8f * u),
        )
        drawLine(cor, Offset(12f * u, 8f * u), Offset(12f * u, 16f * u), 1.9f * u, StrokeCap.Round)
        drawLine(cor, Offset(8f * u, 12f * u), Offset(16f * u, 12f * u), 1.9f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeDesfazer(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val caminho = Path().apply {
            moveTo(9f * u, 14f * u)
            lineTo(4.5f * u, 9.5f * u)
            lineTo(9f * u, 5f * u)
            moveTo(5f * u, 9.5f * u)
            lineTo(13.5f * u, 9.5f * u)
            cubicTo(17.5f * u, 9.5f * u, 19.5f * u, 12f * u, 19.5f * u, 15f * u)
            cubicTo(19.5f * u, 17.8f * u, 17.2f * u, 19.5f * u, 14f * u, 19.5f * u)
            lineTo(10f * u, 19.5f * u)
        }
        drawPath(caminho, cor, style = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeRefazer(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val caminho = Path().apply {
            moveTo(15f * u, 14f * u)
            lineTo(19.5f * u, 9.5f * u)
            lineTo(15f * u, 5f * u)
            moveTo(19f * u, 9.5f * u)
            lineTo(10.5f * u, 9.5f * u)
            cubicTo(6.5f * u, 9.5f * u, 4.5f * u, 12f * u, 4.5f * u, 15f * u)
            cubicTo(4.5f * u, 17.8f * u, 6.8f * u, 19.5f * u, 10f * u, 19.5f * u)
            lineTo(14f * u, 19.5f * u)
        }
        drawPath(caminho, cor, style = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconePontos(colunas: Int, linhas: Int, espaco: Dp = 5.5.dp) {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(espaco * colunas, espaco * linhas)) {
        val passo = espaco.toPx()
        val r = 1.6.dp.toPx()
        for (c in 0 until colunas) for (l in 0 until linhas) {
            drawCircle(cor, r, Offset(passo * (c + 0.5f), passo * (l + 0.5f)))
        }
    }
}

@Composable
fun IconeFoco(expandir: Boolean, modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val s = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            if (expandir) {
                // Setas para fora (mostrar barra)
                moveTo(9f * u, 4f * u); lineTo(4f * u, 4f * u); lineTo(4f * u, 9f * u)
                moveTo(4f * u, 4f * u); lineTo(10f * u, 10f * u)
                moveTo(15f * u, 20f * u); lineTo(20f * u, 20f * u); lineTo(20f * u, 15f * u)
                moveTo(20f * u, 20f * u); lineTo(14f * u, 14f * u)
            } else {
                // Setas para dentro (entrar em modo foco)
                moveTo(4f * u, 10f * u); lineTo(10f * u, 10f * u); lineTo(10f * u, 4f * u)
                moveTo(10f * u, 10f * u); lineTo(4f * u, 4f * u)
                moveTo(20f * u, 14f * u); lineTo(14f * u, 14f * u); lineTo(14f * u, 20f * u)
                moveTo(14f * u, 14f * u); lineTo(20f * u, 20f * u)
            }
        }
        drawPath(p, cor, style = s)
    }
}

@Composable
fun IconeImagem(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor, Offset(3f * u, 4f * u), Size(18f * u, 16f * u), CornerRadius(3f * u, 3f * u), style = Stroke(1.8f * u))
        drawCircle(cor, 1.6f * u, Offset(8.5f * u, 9f * u))
        val montanha = Path().apply {
            moveTo(4f * u, 18f * u)
            lineTo(9.5f * u, 12.5f * u)
            lineTo(13.5f * u, 16f * u)
            lineTo(16.5f * u, 13f * u)
            lineTo(20f * u, 17f * u)
        }
        drawPath(montanha, cor, style = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeCamera(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val corpo = Path().apply {
            moveTo(4f * u, 8f * u)
            lineTo(7.5f * u, 8f * u)
            lineTo(9.2f * u, 5.5f * u)
            lineTo(14.8f * u, 5.5f * u)
            lineTo(16.5f * u, 8f * u)
            lineTo(20f * u, 8f * u)
            lineTo(20f * u, 19f * u)
            lineTo(4f * u, 19f * u)
            close()
        }
        drawPath(corpo, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawCircle(cor, 3.3f * u, Offset(12f * u, 13.5f * u), style = Stroke(1.8f * u))
    }
}

@Composable
fun IconePdf(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val folha = Path().apply {
            moveTo(5.5f * u, 3f * u)
            lineTo(14.5f * u, 3f * u)
            lineTo(18.5f * u, 7f * u)
            lineTo(18.5f * u, 21f * u)
            lineTo(5.5f * u, 21f * u)
            close()
        }
        drawPath(folha, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(14.5f * u, 3f * u), Offset(14.5f * u, 7f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(14.5f * u, 7f * u), Offset(18.5f * u, 7f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 12.5f * u), Offset(15.5f * u, 12.5f * u), 1.6f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 16f * u), Offset(13.5f * u, 16f * u), 1.6f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeColar(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor, Offset(5f * u, 5f * u), Size(14f * u, 16f * u), CornerRadius(2.5f * u, 2.5f * u), style = Stroke(1.8f * u))
        drawRoundRect(cor, Offset(9f * u, 3f * u), Size(6f * u, 3.5f * u), CornerRadius(1.2f * u, 1.2f * u), style = Stroke(1.6f * u))
        drawLine(cor, Offset(8.5f * u, 11.5f * u), Offset(15.5f * u, 11.5f * u), 1.6f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 15.5f * u), Offset(13.5f * u, 15.5f * u), 1.6f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeCentralizar(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawCircle(cor, 6.5f * u, Offset(12f * u, 12f * u), style = Stroke(1.8f * u))
        drawCircle(cor, 2f * u, Offset(12f * u, 12f * u))
        drawLine(cor, Offset(12f * u, 2.5f * u), Offset(12f * u, 5.5f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(12f * u, 18.5f * u), Offset(12f * u, 21.5f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(2.5f * u, 12f * u), Offset(5.5f * u, 12f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(18.5f * u, 12f * u), Offset(21.5f * u, 12f * u), 1.8f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeLimpar(modifier: Modifier = Modifier.size(20.dp)) {
    IconeLixeira(modifier)
}

@Composable
fun IconeAjustes(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        // Três controles deslizantes horizontais
        drawLine(cor, Offset(4f * u, 6.5f * u), Offset(20f * u, 6.5f * u), 1.8f * u, StrokeCap.Round)
        drawCircle(cor, 2.3f * u, Offset(9f * u, 6.5f * u))
        drawLine(cor, Offset(4f * u, 12f * u), Offset(20f * u, 12f * u), 1.8f * u, StrokeCap.Round)
        drawCircle(cor, 2.3f * u, Offset(15.5f * u, 12f * u))
        drawLine(cor, Offset(4f * u, 17.5f * u), Offset(20f * u, 17.5f * u), 1.8f * u, StrokeCap.Round)
        drawCircle(cor, 2.3f * u, Offset(10.5f * u, 17.5f * u))
    }
}

@Composable
fun IconeCheck(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(4.5f * u, 12.5f * u)
            lineTo(9.5f * u, 17.5f * u)
            lineTo(19.5f * u, 6.5f * u)
        }
        drawPath(p, cor, style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeFechar(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawLine(cor, Offset(6f * u, 6f * u), Offset(18f * u, 18f * u), 2f * u, StrokeCap.Round)
        drawLine(cor, Offset(18f * u, 6f * u), Offset(6f * u, 18f * u), 2f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeBuscar(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawCircle(cor, 6.5f * u, Offset(10.5f * u, 10.5f * u), style = Stroke(1.9f * u))
        drawLine(cor, Offset(15.5f * u, 15.5f * u), Offset(20.5f * u, 20.5f * u), 2f * u, StrokeCap.Round)
    }
}

@Composable
fun IconePasta(aberta: Boolean, alfa: Float = 1f, modifier: Modifier = Modifier.size(20.dp)) {
    val corBase = Color(0xFFE5A93B).copy(alpha = alfa)
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val corpo = Path().apply {
            moveTo(2.5f * u, 6f * u)
            lineTo(9f * u, 6f * u)
            lineTo(11f * u, 8.2f * u)
            lineTo(21.5f * u, 8.2f * u)
            lineTo(21.5f * u, 19f * u)
            lineTo(2.5f * u, 19f * u)
            close()
        }
        drawPath(corpo, corBase)
        if (aberta) {
            drawLine(
                Color.White.copy(alpha = 0.65f * alfa),
                Offset(3.5f * u, 11.2f * u),
                Offset(20.5f * u, 11.2f * u),
                1.3f * u,
                StrokeCap.Round,
            )
        }
    }
}

@Composable
fun IconeCaderno(destaque: Boolean = false, alfa: Float = 1f, modifier: Modifier = Modifier.size(20.dp)) {
    val cor = (if (destaque) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = 0.78f)).copy(alpha = alfa)
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val folha = Path().apply {
            moveTo(5.5f * u, 3f * u)
            lineTo(15f * u, 3f * u)
            lineTo(19f * u, 7f * u)
            lineTo(19f * u, 21f * u)
            lineTo(5.5f * u, 21f * u)
            close()
        }
        drawPath(folha, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(8.5f * u, 11.5f * u), Offset(16f * u, 11.5f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 15f * u), Offset(16f * u, 15f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 18.2f * u), Offset(13.5f * u, 18.2f * u), 1.5f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeChevron(aberta: Boolean, alfa: Float = 1f, modifier: Modifier = Modifier.size(14.dp)) {
    val cor = LocalContentColor.current.copy(alpha = 0.7f * alfa)
    val angulo by animateFloatAsState(if (aberta) 90f else 0f, label = "chevron")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        rotate(angulo) {
            val p = Path().apply {
                moveTo(9f * u, 6f * u)
                lineTo(16f * u, 12f * u)
                lineTo(9f * u, 18f * u)
            }
            drawPath(p, cor, style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun IconeLixeira(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val s = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(cor, Offset(3.5f * u, 6.5f * u), Offset(20.5f * u, 6.5f * u), 1.8f * u, StrokeCap.Round)
        drawPath(
            Path().apply {
                moveTo(9f * u, 6.5f * u); lineTo(9f * u, 3.8f * u); lineTo(15f * u, 3.8f * u); lineTo(15f * u, 6.5f * u)
            },
            cor,
            style = s,
        )
        drawPath(
            Path().apply {
                moveTo(5.5f * u, 6.5f * u); lineTo(6.8f * u, 20.5f * u); lineTo(17.2f * u, 20.5f * u); lineTo(18.5f * u, 6.5f * u)
            },
            cor,
            style = s,
        )
    }
}

@Composable
fun IconeVoltar(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(19f * u, 12f * u); lineTo(5f * u, 12f * u)
            moveTo(11f * u, 6f * u); lineTo(5f * u, 12f * u); lineTo(11f * u, 18f * u)
        }
        drawPath(p, cor, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeMaisCaderno(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(5.5f * u, 3f * u)
            lineTo(14.5f * u, 3f * u)
            lineTo(18.5f * u, 7f * u)
            lineTo(18.5f * u, 21f * u)
            lineTo(5.5f * u, 21f * u)
            close()
        }
        drawPath(p, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(12f * u, 10.5f * u), Offset(12f * u, 16.5f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(9f * u, 13.5f * u), Offset(15f * u, 13.5f * u), 1.8f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeMaisPasta(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val corpo = Path().apply {
            moveTo(3f * u, 6f * u)
            lineTo(9.5f * u, 6f * u)
            lineTo(11.5f * u, 8.2f * u)
            lineTo(21f * u, 8.2f * u)
            lineTo(21f * u, 19f * u)
            lineTo(3f * u, 19f * u)
            close()
        }
        drawPath(corpo, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(12f * u, 11f * u), Offset(12f * u, 16.5f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(9.2f * u, 13.8f * u), Offset(14.8f * u, 13.8f * u), 1.8f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeRenomear(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(15.5f * u, 4.5f * u)
            lineTo(19.5f * u, 8.5f * u)
            lineTo(8.5f * u, 19.5f * u)
            lineTo(4.5f * u, 19.5f * u)
            lineTo(4.5f * u, 15.5f * u)
            close()
        }
        drawPath(p, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeMover(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(3f * u, 6.5f * u)
            lineTo(9f * u, 6.5f * u)
            lineTo(11f * u, 8.5f * u)
            lineTo(21f * u, 8.5f * u)
            lineTo(21f * u, 19f * u)
            lineTo(3f * u, 19f * u)
            close()
        }
        drawPath(p, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(9f * u, 14f * u), Offset(15.5f * u, 14f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(13f * u, 11.5f * u), Offset(15.5f * u, 14f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(13f * u, 16.5f * u), Offset(15.5f * u, 14f * u), 1.8f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeRestaurar(modifier: Modifier = Modifier.size(18.dp)) {
    IconeDesfazer(modifier)
}

@Composable
fun IconeCanetaStylus(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val corpo = Path().apply {
            moveTo(16f * u, 3.5f * u)
            lineTo(20.5f * u, 8f * u)
            lineTo(8.5f * u, 20f * u)
            lineTo(3.5f * u, 20.5f * u)
            lineTo(4f * u, 15.5f * u)
            close()
        }
        drawPath(corpo, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(12.5f * u, 7f * u), Offset(17f * u, 11.5f * u), 1.5f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeLink(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        // Dois elos (pílulas) encaixados, inclinados.
        rotate(-45f) {
            val s = Stroke(1.8f * u)
            drawRoundRect(cor, Offset(2.5f * u, 8.5f * u), Size(11f * u, 7f * u), CornerRadius(3.5f * u, 3.5f * u), style = s)
            drawRoundRect(cor, Offset(10.5f * u, 8.5f * u), Size(11f * u, 7f * u), CornerRadius(3.5f * u, 3.5f * u), style = s)
        }
    }
}

@Composable
fun IconeWeb(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val s = Stroke(1.7f * u)
        drawCircle(cor, 9f * u, Offset(12f * u, 12f * u), style = s)
        drawOval(cor, Offset(8f * u, 3f * u), Size(8f * u, 18f * u), style = s)
        drawLine(cor, Offset(3.5f * u, 9f * u), Offset(20.5f * u, 9f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(3.5f * u, 15f * u), Offset(20.5f * u, 15f * u), 1.5f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeLugar(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val alfinete = Path().apply {
            moveTo(12f * u, 21.5f * u)
            cubicTo(7f * u, 16f * u, 5f * u, 12.5f * u, 5f * u, 9.5f * u)
            cubicTo(5f * u, 5.4f * u, 8.2f * u, 2.5f * u, 12f * u, 2.5f * u)
            cubicTo(15.8f * u, 2.5f * u, 19f * u, 5.4f * u, 19f * u, 9.5f * u)
            cubicTo(19f * u, 12.5f * u, 17f * u, 16f * u, 12f * u, 21.5f * u)
            close()
        }
        drawPath(alfinete, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawCircle(cor, 2.6f * u, Offset(12f * u, 9.5f * u), style = Stroke(1.7f * u))
    }
}

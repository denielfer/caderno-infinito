package br.caderno.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.caderno.modelo.TipoPincel

@Composable
fun IconePincel(
    tipo: TipoPincel,
    corTinta: Color,
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    when (tipo) {
        TipoPincel.CANETA -> IconeCaneta(corTinta, modifier, ativo)
        TipoPincel.MARCADOR -> IconeMarcador(corTinta, modifier, ativo)
        TipoPincel.MARCA_TEXTO -> IconeMarcaTexto(corTinta, modifier, ativo)
        TipoPincel.LAPIS, TipoPincel.LAPIS_SEM_PRESSAO -> IconeLapis(corTinta, modifier, ativo)
    }
}

@Composable
fun IconeCaneta(
    corTinta: Color,
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val tokens = LocalTokensVisual.current
    val elevacao by animateFloatAsState(if (ativo) 1f else 0f, CadernoMotion.molaIcone, label = "canetaAtiva")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dy = -1.4f * u * elevacao
        val angulo = -5f * elevacao

        if (ativo) {
            drawCircle(
                color = corTinta.copy(alpha = 0.22f * elevacao),
                radius = 3.6f * u,
                center = Offset(4.2f * u, 20.2f * u),
            )
        }

        rotate(degrees = angulo, pivot = Offset(12f * u, 12f * u)) {
            translate(top = dy) {
                // Corpo inclinado duotone
                val corpo = Path().apply {
                    moveTo(15.2f * u, 3.2f * u)
                    lineTo(20.6f * u, 8.6f * u)
                    lineTo(9.8f * u, 19.4f * u)
                    lineTo(4.4f * u, 14.0f * u)
                    close()
                }
                drawPath(corpo, cor.copy(alpha = 0.13f))
                // Faixa especular sutil no corpo
                drawLine(
                    color = Color.White.copy(alpha = if (tokens.escuro) 0.16f else 0.48f),
                    start = Offset(14.8f * u, 5.4f * u),
                    end = Offset(7.2f * u, 13.0f * u),
                    strokeWidth = 1.4f * u,
                    cap = StrokeCap.Round,
                )
                drawPath(corpo, cor, style = traco)

                // Anel metálico / colarinho
                drawLine(cor, Offset(13.2f * u, 5.2f * u), Offset(18.6f * u, 10.6f * u), 1.6f * u, StrokeCap.Round)
                // Clipe lateral discreto
                drawLine(
                    cor.copy(alpha = 0.72f),
                    Offset(17.5f * u, 4.2f * u),
                    Offset(20.8f * u, 7.5f * u),
                    1.2f * u,
                    StrokeCap.Round,
                )

                // Ponta afunilada preenchida na cor da tinta
                val ponta = Path().apply {
                    moveTo(4.4f * u, 14.0f * u)
                    lineTo(9.8f * u, 19.4f * u)
                    lineTo(3.2f * u, 20.8f * u)
                    close()
                }
                drawPath(ponta, corTinta)
                drawPath(ponta, cor, style = Stroke(1.3f * u, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
fun IconeMarcador(
    corTinta: Color,
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val tokens = LocalTokensVisual.current
    val elevacao by animateFloatAsState(if (ativo) 1f else 0f, CadernoMotion.molaIcone, label = "marcadorAtivo")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dy = -1.4f * u * elevacao
        val angulo = -5f * elevacao

        rotate(degrees = angulo, pivot = Offset(12f * u, 12f * u)) {
            translate(top = dy) {
                val corpo = Path().apply {
                    moveTo(14.5f * u, 3f * u)
                    lineTo(21f * u, 9.5f * u)
                    lineTo(11f * u, 19.5f * u)
                    lineTo(4.5f * u, 13f * u)
                    close()
                }
                drawPath(corpo, cor.copy(alpha = 0.14f))

                // Faixa larga de identificação da cor
                val faixa = Path().apply {
                    moveTo(11.4f * u, 6.1f * u)
                    lineTo(17.9f * u, 12.6f * u)
                    lineTo(14.8f * u, 15.7f * u)
                    lineTo(8.3f * u, 9.2f * u)
                    close()
                }
                drawPath(faixa, corTinta.copy(alpha = 0.85f))
                drawLine(
                    Color.White.copy(alpha = if (tokens.escuro) 0.18f else 0.45f),
                    Offset(14.0f * u, 5.2f * u),
                    Offset(7.2f * u, 12.0f * u),
                    1.3f * u,
                    StrokeCap.Round,
                )
                drawPath(corpo, cor, style = traco)

                // Ponta chanfrada firme
                val ponta = Path().apply {
                    moveTo(4.5f * u, 13f * u)
                    lineTo(11f * u, 19.5f * u)
                    lineTo(5.2f * u, 20.9f * u)
                    lineTo(3.1f * u, 18.8f * u)
                    close()
                }
                drawPath(ponta, corTinta)
                drawPath(ponta, cor, style = Stroke(1.4f * u, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
fun IconeMarcaTexto(
    corTinta: Color,
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val elevacao by animateFloatAsState(if (ativo) 1f else 0f, CadernoMotion.molaIcone, label = "marcaTextoAtivo")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val extraLargura = 2.2f * u * elevacao

        // Faixa translúcida luminosa sobre o papel
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    corTinta.copy(alpha = 0.72f),
                    corTinta.copy(alpha = 0.35f),
                ),
                startX = 3.2f * u,
                endX = (18.5f * u + extraLargura),
            ),
            start = Offset(3.4f * u, 20.2f * u),
            end = Offset(18.0f * u + extraLargura, 20.2f * u),
            strokeWidth = 4.2f * u,
            cap = StrokeCap.Round,
        )

        val dy = -1.2f * u * elevacao
        rotate(degrees = -4f * elevacao, pivot = Offset(12f * u, 12f * u)) {
            translate(top = dy) {
                val corpo = Path().apply {
                    moveTo(15.5f * u, 3f * u)
                    lineTo(20.5f * u, 8f * u)
                    lineTo(11.5f * u, 17f * u)
                    lineTo(6.5f * u, 12f * u)
                    close()
                }
                drawPath(corpo, cor.copy(alpha = 0.14f))
                val cinta = Path().apply {
                    moveTo(12.2f * u, 6.3f * u)
                    lineTo(17.2f * u, 11.3f * u)
                    lineTo(15.2f * u, 13.3f * u)
                    lineTo(10.2f * u, 8.3f * u)
                    close()
                }
                drawPath(cinta, corTinta.copy(alpha = 0.55f))
                drawPath(corpo, cor, style = traco)

                val ponta = Path().apply {
                    moveTo(6.5f * u, 12f * u)
                    lineTo(11.5f * u, 17f * u)
                    lineTo(7.4f * u, 18.6f * u)
                    lineTo(4.9f * u, 16.1f * u)
                    close()
                }
                drawPath(ponta, corTinta.copy(alpha = 0.9f))
                drawPath(ponta, cor, style = Stroke(1.3f * u, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
fun IconeLapis(
    corTinta: Color,
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val elevacao by animateFloatAsState(if (ativo) 1f else 0f, CadernoMotion.molaIcone, label = "lapisAtivo")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dy = -1.4f * u * elevacao
        val angulo = -5f * elevacao

        rotate(degrees = angulo, pivot = Offset(12f * u, 12f * u)) {
            translate(top = dy) {
                // Borrachinha no topo
                val borrachaTopo = Path().apply {
                    moveTo(17.6f * u, 2.6f * u)
                    lineTo(21.4f * u, 6.4f * u)
                    lineTo(19.9f * u, 7.9f * u)
                    lineTo(16.1f * u, 4.1f * u)
                    close()
                }
                drawPath(borrachaTopo, Color(0xFFE9788B).copy(alpha = 0.72f))
                drawPath(borrachaTopo, cor, style = Stroke(1.3f * u, join = StrokeJoin.Round))

                // Corpo sextavado com faceta clara e sombra sutil
                val corpo = Path().apply {
                    moveTo(16.1f * u, 4.1f * u)
                    lineTo(19.9f * u, 7.9f * u)
                    lineTo(8.5f * u, 19.3f * u)
                    lineTo(4.7f * u, 15.5f * u)
                    close()
                }
                drawPath(corpo, cor.copy(alpha = 0.14f))
                // Virola metálica
                val virola = Path().apply {
                    moveTo(16.1f * u, 4.1f * u)
                    lineTo(19.9f * u, 7.9f * u)
                    lineTo(18.5f * u, 9.3f * u)
                    lineTo(14.7f * u, 5.5f * u)
                    close()
                }
                drawPath(virola, cor.copy(alpha = 0.25f))
                drawLine(cor.copy(alpha = 0.5f), Offset(17.2f * u, 6.8f * u), Offset(6.6f * u, 17.4f * u), 1.1f * u, StrokeCap.Round)
                drawPath(corpo, cor, style = traco)

                // Cone de madeira
                val cone = Path().apply {
                    moveTo(4.7f * u, 15.5f * u)
                    lineTo(8.5f * u, 19.3f * u)
                    lineTo(3.2f * u, 20.8f * u)
                    close()
                }
                drawPath(cone, Color(0xFFE7C79C).copy(alpha = 0.65f))
                drawPath(cone, cor, style = Stroke(1.35f * u, join = StrokeJoin.Round))

                // Grafite na cor atual
                val grafite = Path().apply {
                    moveTo(3.9f * u, 17.9f * u)
                    lineTo(6.1f * u, 20.1f * u)
                    lineTo(3.2f * u, 20.8f * u)
                    close()
                }
                drawPath(grafite, corTinta)
            }
        }
    }
}

@Composable
fun IconeBorracha(
    modoInteiro: Boolean,
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val tokens = LocalTokensVisual.current
    val elevacao by animateFloatAsState(if (ativo) 1f else 0f, CadernoMotion.molaIcone, label = "borrachaAtiva")
    val escalaCruz by animateFloatAsState(if (modoInteiro) 1f else 0f, CadernoMotion.molaIcone, label = "modoInteiro")

    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val angulo = -6f * elevacao
        val dy = -1.0f * u * elevacao

        rotate(degrees = angulo, pivot = Offset(12f * u, 14f * u)) {
            translate(top = dy) {
                // Parte macia (ponta apagadora)
                val ponta = Path().apply {
                    moveTo(9.2f * u, 9.3f * u)
                    lineTo(15.2f * u, 15.3f * u)
                    lineTo(10.5f * u, 20f * u)
                    lineTo(5.5f * u, 20f * u)
                    lineTo(3.5f * u, 18f * u)
                    lineTo(4.5f * u, 14f * u)
                    close()
                }
                drawPath(ponta, Color(0xFFEA7B92).copy(alpha = if (ativo) 0.48f else 0.30f))

                // Cinta / corpo superior
                val capa = Path().apply {
                    moveTo(14.5f * u, 4f * u)
                    lineTo(20.5f * u, 10f * u)
                    lineTo(15.2f * u, 15.3f * u)
                    lineTo(9.2f * u, 9.3f * u)
                    close()
                }
                drawPath(capa, if (ativo) tokens.acento.copy(alpha = 0.25f) else cor.copy(alpha = 0.14f))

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
                drawLine(cor, Offset(9.2f * u, 9.3f * u), Offset(15.2f * u, 15.3f * u), 1.6f * u, StrokeCap.Round)
            }
        }
        // Linha da base fixa (superfície do papel)
        drawLine(cor.copy(alpha = 0.8f), Offset(7.5f * u, 20.2f * u), Offset(20.5f * u, 20.2f * u), 1.7f * u, StrokeCap.Round)

        if (escalaCruz > 0.02f) {
            scale(escalaCruz, pivot = Offset(5.5f * u, 6.5f * u)) {
                drawCircle(tokens.perigo.copy(alpha = 0.18f), 3.6f * u, Offset(5.5f * u, 6.5f * u))
                drawLine(cor, Offset(3.6f * u, 4.6f * u), Offset(7.4f * u, 8.4f * u), 1.7f * u, StrokeCap.Round)
                drawLine(cor, Offset(7.4f * u, 4.6f * u), Offset(3.6f * u, 8.4f * u), 1.7f * u, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun IconeLaco(
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val tokens = LocalTokensVisual.current
    val alfaPreenchimento by animateFloatAsState(if (ativo) 0.18f else 0.06f, CadernoMotion.molaSuave, label = "lacoFundo")
    val fase = if (ativo) {
        val transicao = rememberInfiniteTransition(label = "lacoMarcha")
        val f by transicao.animateFloat(
            initialValue = 0f,
            targetValue = 12f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "faseLaco",
        )
        f
    } else {
        0f
    }

    Canvas(modifier) {
        val u = size.minDimension / 24f
        val dash = PathEffect.dashPathEffect(floatArrayOf(3.2f * u, 2.8f * u), fase * u)
        val laco = Path().apply {
            moveTo(6f * u, 9f * u)
            cubicTo(6f * u, 4.5f * u, 18.5f * u, 4.5f * u, 18.5f * u, 10.5f * u)
            cubicTo(18.5f * u, 16f * u, 10.5f * u, 18f * u, 7.5f * u, 15.5f * u)
            cubicTo(4.8f * u, 13.5f * u, 6f * u, 10.5f * u, 6f * u, 9f * u)
        }
        drawPath(laco, (if (ativo) tokens.acento else cor).copy(alpha = alfaPreenchimento))
        drawPath(laco, cor, style = Stroke(1.8f * u, cap = StrokeCap.Round, pathEffect = dash))
        // Nó e pontas do laço
        drawCircle(if (ativo) tokens.acento else cor, 2.2f * u, Offset(8.5f * u, 16.2f * u))
        drawLine(cor, Offset(8.5f * u, 18.2f * u), Offset(6f * u, 21f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(9.5f * u, 17.8f * u), Offset(12.5f * u, 20.5f * u), 1.8f * u, StrokeCap.Round)
    }
}

/** Ferramenta Texto: um "T" com o cursor piscando ao lado quando ativa. */
@Composable
fun IconeTexto(
    modifier: Modifier = Modifier.size(22.dp),
    ativo: Boolean = false,
) {
    val cor = LocalContentColor.current
    val tokens = LocalTokensVisual.current
    val alfaCursor = if (ativo) {
        val transicao = rememberInfiniteTransition(label = "cursorTexto")
        val a by transicao.animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(530, easing = LinearEasing), RepeatMode.Reverse),
            label = "alfaCursor",
        )
        a
    } else {
        0f
    }
    Canvas(modifier) {
        val u = size.minDimension / 24f
        // Barra de cima e haste do T.
        drawLine(cor, Offset(4.5f * u, 5f * u), Offset(15.5f * u, 5f * u), 2.2f * u, StrokeCap.Round)
        drawLine(cor, Offset(10f * u, 5f * u), Offset(10f * u, 19f * u), 2.2f * u, StrokeCap.Round)
        // Cursor de texto ao lado.
        val corCursor = (if (ativo) tokens.acento else cor).copy(alpha = if (ativo) 0.35f + 0.65f * alfaCursor else 0.55f)
        drawLine(corCursor, Offset(18.5f * u, 9f * u), Offset(18.5f * u, 20f * u), 1.6f * u, StrokeCap.Round)
        drawLine(corCursor, Offset(16.8f * u, 9f * u), Offset(20.2f * u, 9f * u), 1.4f * u, StrokeCap.Round)
        drawLine(corCursor, Offset(16.8f * u, 20f * u), Offset(20.2f * u, 20f * u), 1.4f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeMenu(modifier: Modifier = Modifier.size(22.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor.copy(alpha = 0.08f), Offset(3f * u, 4f * u), Size(18f * u, 16f * u), CornerRadius(4f * u, 4f * u))
        drawLine(cor, Offset(5f * u, 7.2f * u), Offset(19f * u, 7.2f * u), 2f * u, StrokeCap.Round)
        drawLine(cor, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), 2f * u, StrokeCap.Round)
        drawLine(cor, Offset(5f * u, 16.8f * u), Offset(14.5f * u, 16.8f * u), 2f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeInserir(
    modifier: Modifier = Modifier.size(22.dp),
    aberto: Boolean = false,
) {
    val cor = LocalContentColor.current
    val tokens = LocalTokensVisual.current
    val rotacao by animateFloatAsState(if (aberto) 45f else 0f, CadernoMotion.molaIcone, label = "inserirRot")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(
            color = (if (aberto) tokens.acento else cor).copy(alpha = if (aberto) 0.22f else 0.11f),
            topLeft = Offset(3.5f * u, 3.5f * u),
            size = Size(17f * u, 17f * u),
            cornerRadius = CornerRadius(4.8f * u, 4.8f * u),
        )
        drawRoundRect(
            color = if (aberto) tokens.acento else cor,
            topLeft = Offset(3.5f * u, 3.5f * u),
            size = Size(17f * u, 17f * u),
            cornerRadius = CornerRadius(4.8f * u, 4.8f * u),
            style = Stroke(1.8f * u),
        )
        rotate(rotacao, pivot = Offset(12f * u, 12f * u)) {
            val corCruz = if (aberto) tokens.acento else cor
            drawLine(corCruz, Offset(12f * u, 8f * u), Offset(12f * u, 16f * u), 1.9f * u, StrokeCap.Round)
            drawLine(corCruz, Offset(8f * u, 12f * u), Offset(16f * u, 12f * u), 1.9f * u, StrokeCap.Round)
        }
    }
}

@Composable
fun IconeDesfazer(
    modifier: Modifier = Modifier.size(22.dp),
    pulso: Int = 0,
) {
    val cor = LocalContentColor.current
    val angulo = remember { Animatable(0f) }
    LaunchedEffect(pulso) {
        if (pulso > 0) {
            angulo.snapTo(-28f)
            angulo.animateTo(0f, CadernoMotion.molaIcone)
        }
    }
    Canvas(modifier) {
        val u = size.minDimension / 24f
        rotate(angulo.value, pivot = Offset(12f * u, 13f * u)) {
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
}

@Composable
fun IconeRefazer(
    modifier: Modifier = Modifier.size(22.dp),
    pulso: Int = 0,
) {
    val cor = LocalContentColor.current
    val angulo = remember { Animatable(0f) }
    LaunchedEffect(pulso) {
        if (pulso > 0) {
            angulo.snapTo(28f)
            angulo.animateTo(0f, CadernoMotion.molaIcone)
        }
    }
    Canvas(modifier) {
        val u = size.minDimension / 24f
        rotate(angulo.value, pivot = Offset(12f * u, 13f * u)) {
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
        drawRoundRect(
            cor.copy(alpha = 0.08f),
            Offset(3f * u, 3f * u),
            Size(18f * u, 18f * u),
            CornerRadius(4f * u, 4f * u),
        )
        val s = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            if (expandir) {
                moveTo(9f * u, 4.5f * u); lineTo(4.5f * u, 4.5f * u); lineTo(4.5f * u, 9f * u)
                moveTo(4.5f * u, 4.5f * u); lineTo(10f * u, 10f * u)
                moveTo(15f * u, 19.5f * u); lineTo(19.5f * u, 19.5f * u); lineTo(19.5f * u, 15f * u)
                moveTo(19.5f * u, 19.5f * u); lineTo(14f * u, 14f * u)
            } else {
                moveTo(4.5f * u, 10f * u); lineTo(10f * u, 10f * u); lineTo(10f * u, 4.5f * u)
                moveTo(10f * u, 10f * u); lineTo(4.5f * u, 4.5f * u)
                moveTo(19.5f * u, 14f * u); lineTo(14f * u, 14f * u); lineTo(14f * u, 19.5f * u)
                moveTo(14f * u, 14f * u); lineTo(19.5f * u, 19.5f * u)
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
        drawRoundRect(cor.copy(alpha = 0.12f), Offset(3f * u, 4f * u), Size(18f * u, 16f * u), CornerRadius(3.5f * u, 3.5f * u))
        val montanha = Path().apply {
            moveTo(4f * u, 18.5f * u)
            lineTo(9.5f * u, 12.5f * u)
            lineTo(13.5f * u, 16f * u)
            lineTo(16.5f * u, 13f * u)
            lineTo(20f * u, 17f * u)
            lineTo(20f * u, 19.5f * u)
            lineTo(4f * u, 19.5f * u)
            close()
        }
        drawPath(montanha, cor.copy(alpha = 0.24f))
        val contornoMontanha = Path().apply {
            moveTo(4f * u, 18f * u)
            lineTo(9.5f * u, 12.5f * u)
            lineTo(13.5f * u, 16f * u)
            lineTo(16.5f * u, 13f * u)
            lineTo(20f * u, 17f * u)
        }
        drawPath(contornoMontanha, cor, style = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(cor, 1.7f * u, Offset(8.5f * u, 9f * u))
        drawRoundRect(cor, Offset(3f * u, 4f * u), Size(18f * u, 16f * u), CornerRadius(3.5f * u, 3.5f * u), style = Stroke(1.8f * u))
    }
}

@Composable
fun IconeCamera(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val corpo = Path().apply {
            moveTo(3.5f * u, 8f * u)
            lineTo(7.5f * u, 8f * u)
            lineTo(9.2f * u, 5.5f * u)
            lineTo(14.8f * u, 5.5f * u)
            lineTo(16.5f * u, 8f * u)
            lineTo(20.5f * u, 8f * u)
            lineTo(20.5f * u, 19f * u)
            lineTo(3.5f * u, 19f * u)
            close()
        }
        drawPath(corpo, cor.copy(alpha = 0.13f))
        drawPath(corpo, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawCircle(cor.copy(alpha = 0.18f), 3.4f * u, Offset(12f * u, 13.5f * u))
        drawCircle(cor, 3.4f * u, Offset(12f * u, 13.5f * u), style = Stroke(1.8f * u))
        drawCircle(cor, 1.1f * u, Offset(17.5f * u, 10.5f * u))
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
        drawPath(folha, cor.copy(alpha = 0.12f))
        val dobra = Path().apply {
            moveTo(14.5f * u, 3f * u)
            lineTo(14.5f * u, 7f * u)
            lineTo(18.5f * u, 7f * u)
            close()
        }
        drawPath(dobra, cor.copy(alpha = 0.22f))
        drawPath(folha, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(14.5f * u, 3f * u), Offset(14.5f * u, 7f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(14.5f * u, 7f * u), Offset(18.5f * u, 7f * u), 1.5f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 12.2f * u), Offset(15.5f * u, 12.2f * u), 1.6f * u, StrokeCap.Round)
        drawLine(cor, Offset(8.5f * u, 15.8f * u), Offset(14f * u, 15.8f * u), 1.6f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeColar(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor.copy(alpha = 0.12f), Offset(5f * u, 5f * u), Size(14f * u, 16f * u), CornerRadius(2.5f * u, 2.5f * u))
        drawRoundRect(cor, Offset(5f * u, 5f * u), Size(14f * u, 16f * u), CornerRadius(2.5f * u, 2.5f * u), style = Stroke(1.8f * u))
        drawRoundRect(cor.copy(alpha = 0.22f), Offset(9f * u, 3f * u), Size(6f * u, 3.5f * u), CornerRadius(1.2f * u, 1.2f * u))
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
        drawCircle(cor.copy(alpha = 0.12f), 6.5f * u, Offset(12f * u, 12f * u))
        drawCircle(cor, 6.5f * u, Offset(12f * u, 12f * u), style = Stroke(1.8f * u))
        drawCircle(cor, 2.1f * u, Offset(12f * u, 12f * u))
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
        drawLine(cor.copy(alpha = 0.45f), Offset(4f * u, 6.5f * u), Offset(20f * u, 6.5f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(4f * u, 6.5f * u), Offset(9f * u, 6.5f * u), 1.8f * u, StrokeCap.Round)
        drawCircle(cor, 2.4f * u, Offset(9f * u, 6.5f * u))

        drawLine(cor.copy(alpha = 0.45f), Offset(4f * u, 12f * u), Offset(20f * u, 12f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(4f * u, 12f * u), Offset(15.5f * u, 12f * u), 1.8f * u, StrokeCap.Round)
        drawCircle(cor, 2.4f * u, Offset(15.5f * u, 12f * u))

        drawLine(cor.copy(alpha = 0.45f), Offset(4f * u, 17.5f * u), Offset(20f * u, 17.5f * u), 1.8f * u, StrokeCap.Round)
        drawLine(cor, Offset(4f * u, 17.5f * u), Offset(10.5f * u, 17.5f * u), 1.8f * u, StrokeCap.Round)
        drawCircle(cor, 2.4f * u, Offset(10.5f * u, 17.5f * u))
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
        drawCircle(cor.copy(alpha = 0.12f), 6.5f * u, Offset(10.5f * u, 10.5f * u))
        drawCircle(cor, 6.5f * u, Offset(10.5f * u, 10.5f * u), style = Stroke(1.9f * u))
        drawLine(cor, Offset(15.5f * u, 15.5f * u), Offset(20.5f * u, 20.5f * u), 2.1f * u, StrokeCap.Round)
    }
}

@Composable
fun IconePasta(aberta: Boolean, alfa: Float = 1f, modifier: Modifier = Modifier.size(20.dp)) {
    val abertura by animateFloatAsState(if (aberta) 1f else 0f, CadernoMotion.molaIcone, label = "pastaAberta")
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val corTraseira = Color(0xFFD28B20).copy(alpha = alfa)
        val corTopo = Color(0xFFF6C252).copy(alpha = alfa)
        val corBase = Color(0xFFE29D28).copy(alpha = alfa)

        // Aba traseira
        val traseira = Path().apply {
            moveTo(2.5f * u, 5.5f * u)
            lineTo(9.2f * u, 5.5f * u)
            lineTo(11.4f * u, 8.0f * u)
            lineTo(21.5f * u, 8.0f * u)
            lineTo(21.5f * u, 19.2f * u)
            lineTo(2.5f * u, 19.2f * u)
            close()
        }
        drawPath(traseira, corTraseira)

        // Folha espiando dentro da pasta
        val deslocFolha = -1.6f * u * abertura
        drawRoundRect(
            color = Color.White.copy(alpha = (0.72f + 0.22f * abertura) * alfa),
            topLeft = Offset(4.8f * u, 8.6f * u + deslocFolha),
            size = Size(14.4f * u, 8.5f * u),
            cornerRadius = CornerRadius(1.5f * u, 1.5f * u),
        )

        // Capa frontal com gradiente e leve inclinação quando aberta
        val deslocTopo = 1.6f * u * abertura
        val frontal = Path().apply {
            moveTo(2.5f * u + 0.6f * u * abertura, 9.6f * u + deslocTopo)
            lineTo(21.5f * u - 0.6f * u * abertura, 9.6f * u + deslocTopo)
            lineTo(21.5f * u, 19.2f * u)
            lineTo(2.5f * u, 19.2f * u)
            close()
        }
        drawPath(frontal, Brush.verticalGradient(listOf(corTopo, corBase)))
        // Filete especular na borda superior da capa frontal
        drawLine(
            Color.White.copy(alpha = 0.42f * alfa),
            Offset(3.5f * u, 10.4f * u + deslocTopo),
            Offset(20.5f * u, 10.4f * u + deslocTopo),
            1.1f * u,
            StrokeCap.Round,
        )
    }
}

@Composable
fun IconeCaderno(destaque: Boolean = false, alfa: Float = 1f, modifier: Modifier = Modifier.size(20.dp)) {
    val tokens = LocalTokensVisual.current
    val cor = if (destaque) {
        MaterialTheme.colorScheme.primary.copy(alpha = alfa)
    } else {
        LocalContentColor.current.copy(alpha = 0.82f * alfa)
    }
    val preenchimento = if (destaque) {
        tokens.acento.copy(alpha = 0.16f * alfa)
    } else {
        LocalContentColor.current.copy(alpha = 0.10f * alfa)
    }
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val capa = Path().apply {
            moveTo(5.2f * u, 3f * u)
            lineTo(15.2f * u, 3f * u)
            lineTo(19.2f * u, 7f * u)
            lineTo(19.2f * u, 21f * u)
            lineTo(5.2f * u, 21f * u)
            close()
        }
        drawPath(capa, preenchimento)
        // Lombada esquerda
        drawRect(cor.copy(alpha = 0.25f * alfa), Offset(5.2f * u, 3f * u), Size(2.8f * u, 18f * u))
        drawLine(cor.copy(alpha = 0.65f * alfa), Offset(8.0f * u, 3f * u), Offset(8.0f * u, 21f * u), 1.1f * u)
        // Canto dobrado
        val dobra = Path().apply {
            moveTo(15.2f * u, 3f * u)
            lineTo(15.2f * u, 7f * u)
            lineTo(19.2f * u, 7f * u)
            close()
        }
        drawPath(dobra, cor.copy(alpha = 0.22f * alfa))
        drawPath(capa, cor, style = Stroke(1.75f * u, join = StrokeJoin.Round))
        // Pautas do caderno
        drawLine(cor, Offset(10f * u, 11.2f * u), Offset(16.2f * u, 11.2f * u), 1.4f * u, StrokeCap.Round)
        drawLine(cor, Offset(10f * u, 14.6f * u), Offset(16.2f * u, 14.6f * u), 1.4f * u, StrokeCap.Round)
        drawLine(cor, Offset(10f * u, 18.0f * u), Offset(14.0f * u, 18.0f * u), 1.4f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeChevron(aberta: Boolean, alfa: Float = 1f, modifier: Modifier = Modifier.size(14.dp)) {
    val cor = LocalContentColor.current.copy(alpha = 0.72f * alfa)
    val angulo by animateFloatAsState(if (aberta) 90f else 0f, CadernoMotion.molaIcone, label = "chevron")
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
        val cesto = Path().apply {
            moveTo(5.5f * u, 6.5f * u)
            lineTo(6.8f * u, 20.5f * u)
            lineTo(17.2f * u, 20.5f * u)
            lineTo(18.5f * u, 6.5f * u)
            close()
        }
        drawPath(cesto, cor.copy(alpha = 0.12f))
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
        drawLine(cor.copy(alpha = 0.55f), Offset(10f * u, 10.5f * u), Offset(10.3f * u, 17f * u), 1.3f * u, StrokeCap.Round)
        drawLine(cor.copy(alpha = 0.55f), Offset(14f * u, 10.5f * u), Offset(13.7f * u, 17f * u), 1.3f * u, StrokeCap.Round)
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
        drawPath(p, cor.copy(alpha = 0.12f))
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
        drawPath(corpo, cor.copy(alpha = 0.12f))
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
        drawPath(p, cor.copy(alpha = 0.14f))
        drawPath(p, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(13.2f * u, 6.8f * u), Offset(17.2f * u, 10.8f * u), 1.5f * u, StrokeCap.Round)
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
        drawPath(p, cor.copy(alpha = 0.12f))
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
        drawPath(corpo, cor.copy(alpha = 0.14f))
        drawPath(corpo, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawLine(cor, Offset(12.5f * u, 7f * u), Offset(17f * u, 11.5f * u), 1.5f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeLink(modifier: Modifier = Modifier.size(20.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        rotate(-45f) {
            val s = Stroke(1.8f * u)
            drawRoundRect(cor.copy(alpha = 0.12f), Offset(2.5f * u, 8.5f * u), Size(11f * u, 7f * u), CornerRadius(3.5f * u, 3.5f * u))
            drawRoundRect(cor.copy(alpha = 0.12f), Offset(10.5f * u, 8.5f * u), Size(11f * u, 7f * u), CornerRadius(3.5f * u, 3.5f * u))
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
        drawCircle(cor.copy(alpha = 0.12f), 9f * u, Offset(12f * u, 12f * u))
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
        drawPath(alfinete, cor.copy(alpha = 0.16f))
        drawPath(alfinete, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawCircle(cor, 2.6f * u, Offset(12f * u, 9.5f * u), style = Stroke(1.7f * u))
    }
}

// --- Novos ícones de seção, HUD e navegação ---

@Composable
fun IconePaleta(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val paleta = Path().apply {
            moveTo(12f * u, 3f * u)
            cubicTo(6.8f * u, 3f * u, 3f * u, 7.1f * u, 3f * u, 12f * u)
            cubicTo(3f * u, 16.9f * u, 6.8f * u, 20.5f * u, 11.8f * u, 20.5f * u)
            cubicTo(13.3f * u, 20.5f * u, 14.3f * u, 19.5f * u, 14.3f * u, 18.2f * u)
            cubicTo(14.3f * u, 17.4f * u, 13.9f * u, 16.7f * u, 13.9f * u, 16f * u)
            cubicTo(13.9f * u, 15.1f * u, 14.7f * u, 14.4f * u, 15.7f * u, 14.4f * u)
            lineTo(17.5f * u, 14.4f * u)
            cubicTo(19.6f * u, 14.4f * u, 21f * u, 13f * u, 21f * u, 11f * u)
            cubicTo(21f * u, 6.3f * u, 17f * u, 3f * u, 12f * u, 3f * u)
            close()
        }
        drawPath(paleta, cor.copy(alpha = 0.16f))
        drawPath(paleta, cor, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawCircle(cor, 1.3f * u, Offset(7.8f * u, 10.5f * u))
        drawCircle(cor, 1.3f * u, Offset(11.5f * u, 7.2f * u))
        drawCircle(cor, 1.3f * u, Offset(15.8f * u, 8.8f * u))
    }
}

@Composable
fun IconeTema(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawCircle(cor.copy(alpha = 0.14f), 8f * u, Offset(12f * u, 12f * u))
        drawCircle(cor, 8f * u, Offset(12f * u, 12f * u), style = Stroke(1.8f * u))
        drawArc(
            color = cor,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(4f * u, 4f * u),
            size = Size(16f * u, 16f * u),
        )
    }
}

@Composable
fun IconeLayoutBarra(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor.copy(alpha = 0.13f), Offset(3f * u, 4.5f * u), Size(18f * u, 15f * u), CornerRadius(3f * u, 3f * u))
        drawRoundRect(cor, Offset(3f * u, 4.5f * u), Size(18f * u, 15f * u), CornerRadius(3f * u, 3f * u), style = Stroke(1.8f * u))
        drawRoundRect(cor, Offset(6f * u, 7.5f * u), Size(12f * u, 3f * u), CornerRadius(1.5f * u, 1.5f * u))
    }
}

@Composable
fun IconeDiagnostico(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor.copy(alpha = 0.13f), Offset(3f * u, 4f * u), Size(18f * u, 16f * u), CornerRadius(3.5f * u, 3.5f * u))
        drawRoundRect(cor, Offset(3f * u, 4f * u), Size(18f * u, 16f * u), CornerRadius(3.5f * u, 3.5f * u), style = Stroke(1.8f * u))
        val pulso = Path().apply {
            moveTo(5.5f * u, 12.5f * u)
            lineTo(8.5f * u, 12.5f * u)
            lineTo(10.5f * u, 8.5f * u)
            lineTo(13.5f * u, 16f * u)
            lineTo(15.5f * u, 12.5f * u)
            lineTo(18.5f * u, 12.5f * u)
        }
        drawPath(pulso, cor, style = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconeZoom(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawCircle(cor.copy(alpha = 0.14f), 6.5f * u, Offset(10.5f * u, 10.5f * u))
        drawCircle(cor, 6.5f * u, Offset(10.5f * u, 10.5f * u), style = Stroke(1.8f * u))
        drawLine(cor, Offset(15.5f * u, 15.5f * u), Offset(20.5f * u, 20.5f * u), 2f * u, StrokeCap.Round)
        drawLine(cor, Offset(8f * u, 10.5f * u), Offset(13f * u, 10.5f * u), 1.6f * u, StrokeCap.Round)
        drawLine(cor, Offset(10.5f * u, 8f * u), Offset(10.5f * u, 13f * u), 1.6f * u, StrokeCap.Round)
    }
}

@Composable
fun IconeSetaDireita(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(9.5f * u, 6.5f * u)
            lineTo(15.5f * u, 12f * u)
            lineTo(9.5f * u, 17.5f * u)
        }
        drawPath(p, cor, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

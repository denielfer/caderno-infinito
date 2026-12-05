package br.caderno.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Constantes de movimento do app para manter ritmo elástico e consistente. */
object CadernoMotion {
    val molaRapida = spring<Float>(dampingRatio = 0.62f, stiffness = 650f)
    val molaSuave = spring<Float>(dampingRatio = 0.82f, stiffness = 420f)
    val molaIcone = spring<Float>(dampingRatio = 0.55f, stiffness = 500f)

    const val duracaoTemaMs = 260
    const val duracaoGavetaMs = 280
}

/** Aplica um micro-encolhimento tátil enquanto o componente está pressionado. */
fun Modifier.escalaPressionado(
    interactionSource: InteractionSource,
    escala: Float = 0.92f,
): Modifier = composed {
    val pressionado by interactionSource.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressionado) escala else 1f,
        animationSpec = CadernoMotion.molaRapida,
        label = "escalaPressionado",
    )
    graphicsLayer {
        scaleX = s
        scaleY = s
    }
}

/** Entrada suave em mola (escala + opacidade + leve subida) para o conteúdo de diálogos. */
@Composable
fun ConteudoDialogoAnimado(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progresso = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progresso.animateTo(1f, animationSpec = CadernoMotion.molaSuave)
    }
    val deslocamentoPx = with(LocalDensity.current) { 14.dp.toPx() }
    val p = progresso.value
    Box(
        modifier.graphicsLayer {
            val s = 0.91f + 0.09f * p
            scaleX = s
            scaleY = s
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * deslocamentoPx
        },
    ) {
        content()
    }
}

/** Dois anéis concêntricos pulsando suavemente atrás de ícones de destaque. */
@Composable
fun PulsoAcento(
    cor: Color,
    modifier: Modifier = Modifier.size(38.dp),
) {
    val transicao = rememberInfiniteTransition(label = "pulsoAcento")
    val fase1 by transicao.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "anel1",
    )
    val fase2 by transicao.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, delayMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "anel2",
    )
    Canvas(modifier) {
        val base = size.minDimension / 2f
        val largura = 1.6.dp.toPx()
        for (fase in floatArrayOf(fase1, fase2)) {
            val escala = 0.7f + 0.85f * fase
            val alfa = (1f - fase) * 0.38f
            if (alfa > 0.01f) {
                drawCircle(
                    color = cor.copy(alpha = alfa),
                    radius = (base * 0.62f) * escala,
                    style = Stroke(width = largura),
                )
            }
        }
    }
}

/** Emblema ilustrado com halo concêntrico e flutuação suave para estados vazios. */
@Composable
fun EmblemaEstadoVazio(
    corAcento: Color,
    corFundo: Color,
    modifier: Modifier = Modifier,
    tamanho: Dp = 76.dp,
    icone: @Composable () -> Unit,
) {
    val transicao = rememberInfiniteTransition(label = "flutuarVazio")
    val deslocamento by transicao.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "flutuarY",
    )
    val respiracao by transicao.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "haloEscala",
    )
    val dens = LocalDensity.current
    Box(
        modifier.size(tamanho + 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val r = (tamanho.toPx() / 2f)
            drawCircle(
                color = corAcento.copy(alpha = 0.08f),
                radius = r * 1.18f * respiracao,
            )
            drawCircle(
                color = corFundo,
                radius = r,
            )
            drawCircle(
                color = corAcento.copy(alpha = 0.22f),
                radius = r,
                style = Stroke(1.2.dp.toPx()),
            )
        }
        Box(
            Modifier.offset { IntOffset(0, with(dens) { deslocamento.dp.toPx() }.roundToInt()) },
            contentAlignment = Alignment.Center,
        ) {
            icone()
        }
    }
}

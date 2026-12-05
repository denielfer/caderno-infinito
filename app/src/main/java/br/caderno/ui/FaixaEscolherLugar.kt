package br.caderno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Faixa embaixo da tela enquanto se escolhe o lugar de um link: navega-se até o lugar (pode
 * trocar de caderno pela gaveta) e toca-se em "Ligar aqui".
 */
@Composable
fun FaixaEscolherLugar(
    visivel: Boolean,
    aoSumir: () -> Unit,
    aoCancelar: () -> Unit,
    aoLigar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val transicao = remember { MutableTransitionState(false) }
    transicao.targetState = visivel
    LaunchedEffect(transicao.isIdle, transicao.currentState) {
        if (transicao.isIdle && !transicao.currentState) aoSumir()
    }

    AnimatedVisibility(
        visibleState = transicao,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        val interactionCancelar = remember { MutableInteractionSource() }
        val interactionLigar = remember { MutableInteractionSource() }
        Surface(
            modifier = Modifier.padding(16.dp).widthIn(max = 640.dp),
            shape = RoundedCornerShape(tokens.raioBarraFlutuante),
            color = tokens.superficieBarraFlutuante,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    PulsoAcento(tokens.acento, Modifier.size(34.dp))
                    CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                        IconeLugar(Modifier.size(22.dp))
                    }
                }
                Column(Modifier.weight(1f, fill = false)) {
                    Text("Escolha o lugar do link", style = MaterialTheme.typography.titleSmall, color = tokens.textoPrincipal)
                    Text(
                        "Vá até o ponto (pode trocar de caderno) e toque em Ligar aqui",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textoSecundario,
                    )
                }
                TextButton(
                    onClick = aoCancelar,
                    interactionSource = interactionCancelar,
                    modifier = Modifier.escalaPressionado(interactionCancelar, 0.94f),
                ) { Text("Cancelar", color = tokens.textoSecundario) }
                Button(
                    onClick = aoLigar,
                    interactionSource = interactionLigar,
                    shape = RoundedCornerShape(tokens.raioBotao),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.acento, contentColor = tokens.sobreAcento),
                    modifier = Modifier.escalaPressionado(interactionLigar, 0.94f),
                ) { Text("Ligar aqui", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

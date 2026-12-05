package br.caderno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay

/** Pílula discreta exibida no modo foco para restaurar a barra de ferramentas. */
@Composable
fun BotaoSairFoco(onClick: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBarraFlutuante)

    Surface(
        onClick = onClick,
        shape = forma,
        color = tokens.superficieBarraFlutuante,
        contentColor = tokens.textoPrincipal,
        shadowElevation = tokens.elevacaoFlutuante,
        border = BorderStroke(tokens.larguraBorda, tokens.borda),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .semantics { contentDescription = "Mostrar barra de ferramentas" },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                IconeFoco(expandir = true, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Barra",
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textoPrincipal,
            )
        }
    }
}

/**
 * Indicador temporário de zoom sobre o canvas. Aparece ao alterar o zoom ([EstadoApp.ultimoZoomMs])
 * e desaparece após 1,8 s; quando diferente de 100%, tocar restaura o zoom padrão.
 */
@Composable
fun IndicadorZoom(estado: EstadoApp, aoResetar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    var visivel by remember { mutableStateOf(false) }

    LaunchedEffect(estado.ultimoZoomMs) {
        if (estado.ultimoZoomMs > 0L) {
            visivel = true
            delay(1800)
            visivel = false
        } else {
            visivel = false
        }
    }

    AnimatedVisibility(
        visible = visivel,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut(),
    ) {
        val forma = RoundedCornerShape(tokens.raioBarraFlutuante)
        val podeResetar = estado.zoomPorcento != 100
        Surface(
            shape = forma,
            color = tokens.superficieBarraFlutuante,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
            modifier = Modifier
                .clip(forma)
                .then(
                    if (podeResetar) {
                        Modifier
                            .clickable(role = Role.Button, onClick = aoResetar)
                            .semantics { contentDescription = "Zoom ${estado.zoomPorcento}%. Tocar para voltar a 100%" }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${estado.zoomPorcento}%",
                    fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textoPrincipal,
                )
                if (podeResetar) {
                    Text(
                        text = "· 100%",
                        fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.acento,
                    )
                    CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                        IconeCentralizar(Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

/** Diálogo estilizado para escolher como abrir um arquivo PDF recebido. */
@Composable
fun DialogoImportarPdf(
    titulo: String?,
    aoCadernoNovo: () -> Unit,
    aoInserirAqui: () -> Unit,
    aoCancelar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaDialogo = RoundedCornerShape(tokens.raioDialogo)
    val formaIcone = RoundedCornerShape(tokens.raioBotao)

    Dialog(onDismissRequest = aoCancelar) {
        Surface(
            shape = formaDialogo,
            color = tokens.superficiePainel,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
            modifier = Modifier.widthIn(min = 280.dp, max = 380.dp),
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(formaIcone)
                            .background(tokens.containerAcento, formaIcone),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides tokens.sobreContainerAcento) {
                            IconePdf(Modifier.size(22.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = titulo ?: "Documento PDF",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textoPrincipal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Como deseja importar este documento?",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textoSecundario,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CartaoOpcaoPdf(
                        icone = { IconeMaisCaderno(Modifier.size(20.dp)) },
                        titulo = "Criar caderno novo",
                        descricao = "Abre em um caderno próprio nesta pasta",
                        onClick = aoCadernoNovo,
                    )
                    CartaoOpcaoPdf(
                        icone = { IconeInserir(Modifier.size(20.dp)) },
                        titulo = "Inserir no caderno aberto",
                        descricao = "Adiciona as páginas na área atual",
                        onClick = aoInserirAqui,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = aoCancelar) {
                        Text("Cancelar", color = tokens.textoSecundario)
                    }
                }
            }
        }
    }
}

@Composable
private fun CartaoOpcaoPdf(
    icone: @Composable () -> Unit,
    titulo: String,
    descricao: String,
    onClick: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)

    Row(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(tokens.superficieCard, forma)
            .border(tokens.larguraBorda, tokens.borda, forma)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides tokens.acento) {
            icone()
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textoPrincipal,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                text = descricao,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textoSecundario,
            )
        }
    }
}

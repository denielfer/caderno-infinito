package br.caderno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import br.caderno.modelo.LAPIS_SEM_PRESSAO_OPACIDADE
import br.caderno.modelo.TipoPincel
import kotlinx.coroutines.delay

/** Pílula discreta exibida no modo foco para restaurar a barra de ferramentas. */
@Composable
fun BotaoSairFoco(
    visivel: Boolean,
    aoSumir: () -> Unit,
    onClick: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBarraFlutuante)
    val transicao = remember { MutableTransitionState(false) }
    transicao.targetState = visivel
    LaunchedEffect(transicao.isIdle, transicao.currentState) {
        if (transicao.isIdle && !transicao.currentState) aoSumir()
    }

    AnimatedVisibility(
        visibleState = transicao,
        enter = slideInHorizontally { -it / 2 } + scaleIn(CadernoMotion.molaSuave, 0.85f) + fadeIn(),
        exit = slideOutHorizontally { -it / 2 } + scaleOut(targetScale = 0.85f) + fadeOut(),
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = forma,
            color = tokens.superficieBarraFlutuante,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
            modifier = Modifier
                .escalaPressionado(interactionSource, 0.92f)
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
}

/**
 * Pílula temporária exibida ao trocar de ferramenta ou pincel (ex.: pelos botões da caneta
 * ou no modo foco), desaparecendo sozinha após 1,1 s.
 */
@Composable
fun IndicadorFerramenta(
    estado: EstadoApp,
    ocultar: Boolean = false,
    aoMudarVisibilidade: (Boolean) -> Unit,
) {
    val tokens = LocalTokensVisual.current
    var visivel by remember { mutableStateOf(false) }
    var primeiraVez by remember { mutableStateOf(true) }
    val transicao = remember { MutableTransitionState(false) }

    LaunchedEffect(estado.ferramenta, estado.pincel, ocultar) {
        if (primeiraVez) {
            primeiraVez = false
            return@LaunchedEffect
        }
        if (ocultar) {
            visivel = false
            return@LaunchedEffect
        }
        aoMudarVisibilidade(true)
        visivel = true
        delay(1100)
        visivel = false
    }

    transicao.targetState = visivel && !ocultar
    LaunchedEffect(transicao.isIdle, transicao.currentState) {
        if (transicao.isIdle && !transicao.currentState) aoMudarVisibilidade(false)
    }

    AnimatedVisibility(
        visibleState = transicao,
        enter = slideInVertically { it / 2 } + scaleIn(CadernoMotion.molaSuave, 0.88f) + fadeIn(),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
    ) {
        val forma = RoundedCornerShape(tokens.raioBarraFlutuante)
        val nome: String
        val subtitulo: String?
        when (estado.ferramenta) {
            Ferramenta.CANETA -> {
                nome = estado.pincel.rotulo
                subtitulo = estado.pincel.rotuloVariante.takeIf { it.isNotEmpty() }
            }
            Ferramenta.BORRACHA -> {
                nome = "Borracha"
                subtitulo = estado.modoBorracha.rotulo
            }
            Ferramenta.LACO -> {
                nome = "Selecionar"
                subtitulo = null
            }
            Ferramenta.TEXTO -> {
                nome = "Texto"
                subtitulo = "escreva com a caneta"
            }
        }

        Surface(
            shape = forma,
            color = tokens.superficieBarraFlutuante,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                    when (estado.ferramenta) {
                        Ferramenta.CANETA -> {
                            val corTinta = when (estado.pincel) {
                                TipoPincel.MARCA_TEXTO -> Color(estado.cor).copy(alpha = 0.45f)
                                TipoPincel.LAPIS_SEM_PRESSAO -> Color(estado.cor).copy(alpha = LAPIS_SEM_PRESSAO_OPACIDADE)
                                else -> Color(estado.cor)
                            }
                            IconePincel(estado.pincel, corTinta, Modifier.size(20.dp), ativo = true)
                        }
                        Ferramenta.BORRACHA -> IconeBorracha(
                            modoInteiro = estado.modoBorracha == ModoBorracha.INTEIRO,
                            modifier = Modifier.size(20.dp),
                            ativo = true,
                        )
                        Ferramenta.LACO -> IconeLaco(Modifier.size(20.dp), ativo = true)
                        Ferramenta.TEXTO -> IconeTexto(Modifier.size(20.dp), ativo = true)
                    }
                }
                Text(
                    text = nome,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textoPrincipal,
                )
                if (subtitulo != null) {
                    Text(
                        text = subtitulo,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textoSecundario,
                    )
                }
                if (estado.ferramenta == Ferramenta.CANETA) {
                    val corBola = Color(estado.cor)
                    Canvas(Modifier.size(12.dp)) {
                        drawCircle(corBola)
                        drawCircle(tokens.bordaForte, style = Stroke(1.dp.toPx()))
                    }
                }
            }
        }
    }
}

/**
 * Indicador temporário de zoom sobre o canvas. Aparece ao alterar o zoom ([EstadoApp.ultimoZoomMs])
 * e desaparece após 1,8 s; quando diferente de 100%, tocar restaura o zoom padrão.
 */
/**
 * "Abrindo caderno…" enquanto o carregamento demora (só depois de um instante, para não
 * piscar nos cadernos que abrem logo).
 */
@Composable
fun IndicadorAbrindo(estado: EstadoApp) {
    val tokens = LocalTokensVisual.current
    var visivel by remember { mutableStateOf(false) }
    LaunchedEffect(estado.abrindoCaderno) {
        if (estado.abrindoCaderno) {
            delay(250)
            visivel = true
        } else {
            visivel = false
        }
    }
    AnimatedVisibility(
        visible = visivel,
        enter = scaleIn(CadernoMotion.molaSuave, 0.88f) + fadeIn(),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
    ) {
        Surface(
            shape = RoundedCornerShape(tokens.raioBarraFlutuante),
            color = tokens.superficieBarraFlutuante,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
            modifier = Modifier.semantics { contentDescription = "Abrindo o caderno" },
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = tokens.acento,
                    strokeWidth = 2.dp,
                )
                Text(
                    text = "Abrindo caderno…",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textoPrincipal,
                )
            }
        }
    }
}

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
        enter = slideInVertically { it / 3 } + scaleIn(CadernoMotion.molaSuave, 0.88f) + fadeIn(),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
    ) {
        val forma = RoundedCornerShape(tokens.raioBarraFlutuante)
        val podeResetar = estado.zoomPorcento != 100
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            shape = forma,
            color = tokens.superficieBarraFlutuante,
            contentColor = tokens.textoPrincipal,
            shadowElevation = tokens.elevacaoFlutuante,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
            modifier = Modifier
                .then(if (podeResetar) Modifier.escalaPressionado(interactionSource, 0.93f) else Modifier)
                .clip(forma)
                .then(
                    if (podeResetar) {
                        Modifier
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Button,
                                onClick = aoResetar,
                            )
                            .semantics { contentDescription = "Zoom ${estado.zoomPorcento}%. Tocar para voltar a 100%" }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Row(
                Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                    IconeZoom(Modifier.size(15.dp))
                }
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
    aoVisualizador: () -> Unit,
    aoCancelar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaDialogo = RoundedCornerShape(tokens.raioDialogo)
    val formaIcone = RoundedCornerShape(tokens.raioBotao)

    Dialog(onDismissRequest = aoCancelar) {
        ConteudoDialogoAnimado {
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
                        CartaoOpcaoPdf(
                            icone = { IconePdf(Modifier.size(20.dp)) },
                            titulo = "Inserir como visualizador",
                            descricao = "Uma página por vez, com ‹ › para trocar; o que você escreve fica em cada página",
                            onClick = aoVisualizador,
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
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        Modifier
            .escalaPressionado(interactionSource, 0.96f)
            .fillMaxWidth()
            .clip(forma)
            .background(tokens.superficieCard, forma)
            .border(tokens.larguraBorda, tokens.borda, forma)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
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
        CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario.copy(alpha = 0.65f)) {
            IconeSetaDireita(Modifier.size(16.dp))
        }
    }
}

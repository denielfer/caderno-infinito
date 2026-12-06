package br.caderno.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.caderno.Sensibilidade
import br.caderno.modelo.LAPIS_SEM_PRESSAO_OPACIDADE
import br.caderno.modelo.TipoPincel
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Barra de ferramentas. Quem decide onde ela fica (topo, coluna lateral ou pílula flutuante) e
 * quem move a View flutuante é a Activity; aqui só se lê e altera o [EstadoApp], e o que mexe
 * no caderno vai por [acoes].
 *
 * - [vertical]: coluna (lateral) em vez de linha. Se não couber, rola.
 * - [flutuante]: fundo arredondado com sombra (com uma margem em volta para a sombra não ser
 *   cortada pela View) e uma alça no começo. Arrastar a alça chama [aoArrastar] com o
 *   deslocamento em pixels da tela, medido fora da View: continua certo mesmo com a View
 *   andando junto com o dedo.
 * - Fora do modo flutuante, a barra ocupa a largura toda (linha) ou a altura toda (coluna).
 */
@Composable
fun BarraFerramentas(
    estado: EstadoApp,
    acoes: AcoesCanvas,
    vertical: Boolean,
    flutuante: Boolean,
    aoArrastar: (dx: Float, dy: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalTokensVisual.current
    var mostrarAjustes by remember { mutableStateOf(false) }
    val abrirAjustes = { mostrarAjustes = true }
    val formaFlutuante = RoundedCornerShape(tokens.raioBarraFlutuante)
    val espacoItens = if (tokens.densidadeCompacta) 2.dp else 4.dp

    val base = when {
        flutuante -> modifier
            .padding(8.dp)
            .shadow(tokens.elevacaoFlutuante, formaFlutuante)
            .clip(formaFlutuante)
            .background(tokens.superficieBarraFlutuante, formaFlutuante)
            .border(tokens.larguraBorda, tokens.borda, formaFlutuante)
        vertical -> modifier
            .fillMaxHeight()
            .background(tokens.superficieBarra)
        else -> modifier
            .fillMaxWidth()
            .background(tokens.superficieBarra)
    }

    CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
        when {
            vertical -> Column(
                base
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (tokens.densidadeCompacta) 4.dp else 6.dp,
                        vertical = if (tokens.densidadeCompacta) 6.dp else 8.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(espacoItens),
            ) {
                if (flutuante) AlcaArrastar(vertical = true, aoArrastar = aoArrastar)
                Itens(estado, acoes, vertical = true, flutuante = flutuante, abrirAjustes = abrirAjustes)
                if (estado.diagnostico) {
                    TextoDiagnostico(estado.textoDiagnostico, Modifier.widthIn(max = 88.dp).padding(top = 4.dp), 9)
                }
            }

            flutuante -> Row(
                base
                    .horizontalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (tokens.densidadeCompacta) 6.dp else 8.dp,
                        vertical = if (tokens.densidadeCompacta) 4.dp else 6.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(espacoItens),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlcaArrastar(vertical = false, aoArrastar = aoArrastar)
                Itens(estado, acoes, vertical = false, flutuante = true, abrirAjustes = abrirAjustes)
                if (estado.diagnostico) {
                    TextoDiagnostico(estado.textoDiagnostico, Modifier.widthIn(max = 220.dp).padding(start = 4.dp), 10)
                }
            }

            else -> Column(base) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(
                            horizontal = if (tokens.densidadeCompacta) 6.dp else 10.dp,
                            vertical = if (tokens.densidadeCompacta) 4.dp else 6.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(espacoItens),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Itens(estado, acoes, vertical = false, flutuante = false, abrirAjustes = abrirAjustes)
                }
                if (estado.diagnostico) {
                    TextoDiagnostico(estado.textoDiagnostico, Modifier.padding(start = 10.dp, bottom = 4.dp), 11)
                }
                HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
            }
        }
    }

    if (mostrarAjustes) DialogoAjustes(estado, acoes) { mostrarAjustes = false }
}

/** Os botões, na ordem da barra; servem tanto dentro de Row quanto de Column. */
@Composable
private fun Itens(
    estado: EstadoApp,
    acoes: AcoesCanvas,
    vertical: Boolean,
    flutuante: Boolean,
    abrirAjustes: () -> Unit,
) {
    var pulsoDesfazer by remember { mutableStateOf(0) }
    var pulsoRefazer by remember { mutableStateOf(0) }

    BotaoBarra(aoTocar = acoes::abrirArvore, vertical = vertical, descricao = "Cadernos") { IconeMenu() }
    if (!vertical && !flutuante) {
        ChipCadernoAtual(nome = estado.nomeCadernoAtual, aoTocar = acoes::abrirArvore)
    }
    Separador(vertical)
    for (g in TipoPincel.GRUPOS) BotaoPincel(estado, g, vertical)
    Separador(vertical)
    BotoesEspessura(estado, vertical)
    Separador(vertical)
    BotaoCor(estado, acoes, vertical)
    BotaoBorracha(estado, vertical)
    val lacoAtivo = estado.ferramenta == Ferramenta.LACO
    BotaoBarra(
        aoTocar = { estado.ferramenta = Ferramenta.LACO },
        selecionado = lacoAtivo,
        vertical = vertical,
        descricao = "Selecionar",
    ) { IconeLaco(ativo = lacoAtivo) }
    val textoAtivo = estado.ferramenta == Ferramenta.TEXTO
    BotaoBarra(
        aoTocar = { estado.ferramenta = Ferramenta.TEXTO },
        selecionado = textoAtivo,
        vertical = vertical,
        descricao = "Texto",
    ) { IconeTexto(ativo = textoAtivo) }
    BotaoInserir(acoes, vertical)
    Separador(vertical)
    BotaoBarra(
        aoTocar = {
            pulsoDesfazer++
            acoes.desfazer()
        },
        habilitado = estado.podeDesfazer,
        vertical = vertical,
        descricao = "Desfazer",
    ) {
        IconeDesfazer(pulso = pulsoDesfazer)
    }
    BotaoBarra(
        aoTocar = {
            pulsoRefazer++
            acoes.refazer()
        },
        habilitado = estado.podeRefazer,
        vertical = vertical,
        descricao = "Refazer",
    ) {
        IconeRefazer(pulso = pulsoRefazer)
    }
    BotaoBarra(aoTocar = { estado.modoFoco = true }, vertical = vertical, descricao = "Modo foco") {
        IconeFoco(expandir = false)
    }
    MenuMais(estado, acoes, vertical, abrirAjustes)
}

@Composable
private fun ChipCadernoAtual(nome: String, aoTocar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        Modifier
            .escalaPressionado(interactionSource, 0.95f)
            .widthIn(max = 192.dp)
            .heightIn(min = if (tokens.densidadeCompacta) 34.dp else 36.dp)
            .clip(forma)
            .background(tokens.superficieCard, forma)
            .border(tokens.larguraBorda, tokens.borda, forma)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = aoTocar)
            .semantics { contentDescription = "Caderno atual: $nome" }
            .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconeCaderno(destaque = true, alfa = 0.95f, modifier = Modifier.size(16.dp))
        AnimatedContent(
            targetState = nome,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "nomeCadernoChip",
            modifier = Modifier.weight(1f, fill = false),
        ) { texto ->
            Text(
                text = texto,
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textoPrincipal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario.copy(alpha = 0.7f)) {
            IconeSetaDireita(Modifier.size(13.dp))
        }
    }
}

// --- Pincéis ---

/**
 * Botão de um pincel ([grupo]). Com mais de uma variante (Caneta: com pressão ou marcador; Lápis:
 * com ou sem pressão), mostra indicação discreta da variante e tocar de novo abre a escolha.
 */
@Composable
private fun BotaoPincel(estado: EstadoApp, grupo: TipoPincel, vertical: Boolean) {
    val tokens = LocalTokensVisual.current
    var aberto by remember { mutableStateOf(false) }
    val variantes = grupo.variantes
    val selecionado = estado.ferramenta == Ferramenta.CANETA && estado.pincel.grupo == grupo
    val atual = estado.varianteDe[grupo] ?: grupo.variantePadrao
    val corTinta = corDoPincel(estado.cor, atual)
    val descricao = if (variantes.size > 1) "${grupo.rotulo}: ${atual.rotuloVariante}" else grupo.rotulo

    Box {
        BotaoBarra(
            aoTocar = { if (selecionado && variantes.size > 1) aberto = true else estado.escolherGrupo(grupo) },
            selecionado = selecionado,
            vertical = vertical,
            descricao = descricao,
        ) {
            if (variantes.size > 1) {
                Column(
                    modifier = Modifier.padding(bottom = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconePincel(atual, corTinta, Modifier.size(22.dp), ativo = selecionado)
                        MicroSetaMenu(alpha = if (selecionado) 0.9f else 0.5f, aberto = aberto)
                    }
                    if (selecionado || !vertical) {
                        AnimatedContent(
                            targetState = atual.rotuloVariante,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                            label = "variantePincel",
                        ) { rotulo ->
                            Text(
                                text = rotulo,
                                fontSize = if (vertical) 8.5.sp else 9.sp,
                                lineHeight = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = LocalContentColor.current.copy(alpha = if (selecionado) 0.9f else 0.68f),
                                modifier = if (vertical) Modifier.widthIn(max = 48.dp) else Modifier,
                            )
                        }
                    }
                }
            } else {
                IconePincel(atual, corTinta, Modifier.size(22.dp), ativo = selecionado)
            }
        }
        if (variantes.size > 1) {
            MenuEstilizado(expanded = aberto, onDismissRequest = { aberto = false }) {
                Column(
                    Modifier
                        .widthIn(min = 220.dp, max = 264.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = grupo.rotulo,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textoSecundario,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    for (v in variantes) {
                        val ativo = estado.pincel == v
                        val formaItem = RoundedCornerShape(tokens.raioBotao)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(formaItem)
                                .background(if (ativo) tokens.superficieCardAtivo else tokens.superficieCard, formaItem)
                                .border(
                                    width = if (ativo) 1.2.dp else tokens.larguraBorda,
                                    color = if (ativo) tokens.acento else tokens.borda,
                                    shape = formaItem,
                                )
                                .clickable(role = Role.RadioButton) {
                                    estado.escolherPincel(v)
                                    aberto = false
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CompositionLocalProvider(
                                LocalContentColor provides if (ativo) tokens.sobreContainerAcento else tokens.textoPrincipal,
                            ) {
                                IconePincel(v, corDoPincel(estado.cor, v), Modifier.size(22.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = v.rotulo,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (ativo) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (ativo) tokens.sobreContainerAcento else tokens.textoPrincipal,
                                )
                                if (v.rotuloVariante.isNotEmpty()) {
                                    Text(
                                        text = v.rotuloVariante.replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (ativo) tokens.sobreContainerAcento.copy(alpha = 0.82f) else tokens.textoSecundario,
                                    )
                                }
                            }
                            if (ativo) {
                                CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                                    IconeCheck(Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Espessura ---

@Composable
private fun BotoesEspessura(estado: EstadoApp, vertical: Boolean) {
    val tokens = LocalTokensVisual.current
    val pincel = estado.pincel
    val lista = estado.tamanhos.getValue(pincel)
    val escolhido = estado.indiceTamanho.getValue(pincel)
    var aberto by remember { mutableStateOf(false) }

    val formaGrupo = RoundedCornerShape(tokens.raioBotao)
    val padGrupo = if (tokens.densidadeCompacta) 2.dp else 3.dp
    val espaco = if (tokens.densidadeCompacta) 1.dp else 2.dp
    val tamItem = if (tokens.densidadeCompacta) 36.dp else 38.dp
    val formaItem = RoundedCornerShape((tokens.raioBotao - 3.dp).coerceAtLeast(5.dp))

    Box {
        val botoes: @Composable () -> Unit = {
            for (i in 0..2) {
                val selecionado = i == escolhido
                val fundoItem by animateColorAsState(
                    targetValue = if (selecionado) tokens.superficieCardAtivo else Color.Transparent,
                    label = "fundoEspessura$i",
                )
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .escalaPressionado(interactionSource, 0.90f)
                        .size(tamItem)
                        .clip(formaItem)
                        .background(fundoItem, formaItem)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                        ) {
                            if (selecionado) aberto = true else estado.escolherIndiceTamanho(i)
                        }
                        .semantics { contentDescription = "Espessura ${i + 1}: ${formatarDp(lista[i])}" },
                    contentAlignment = Alignment.Center,
                ) {
                    BolinhaTamanho(
                        tamanho = lista[i],
                        pincel = pincel,
                        cor = estado.cor,
                        selecionado = selecionado,
                        corAnel = tokens.acento,
                    )
                }
            }
        }

        val containerMod = Modifier
            .clip(formaGrupo)
            .background(tokens.superficieCard, formaGrupo)
            .border(tokens.larguraBorda, tokens.borda, formaGrupo)
            .padding(padGrupo)

        if (vertical) {
            Column(
                containerMod,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(espaco),
            ) { botoes() }
        } else {
            Row(
                containerMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(espaco),
            ) { botoes() }
        }

        MenuEstilizado(expanded = aberto, onDismissRequest = { aberto = false }) {
            PainelEspessura(estado)
        }
    }
}

/** Bolinha na cor atual com diâmetro proporcional à espessura (raiz, para os finos não sumirem). */
@Composable
private fun BolinhaTamanho(
    tamanho: Float,
    pincel: TipoPincel,
    cor: Int,
    selecionado: Boolean,
    corAnel: Color,
    tamanhoCanvas: Dp = 28.dp,
    diametroMaximoDp: Float = 18f,
) {
    val tokens = LocalTokensVisual.current
    val maximo = EstadoApp.faixaTamanho(pincel).endInclusive
    val diametroAlvo = (sqrt(tamanho / maximo) * diametroMaximoDp).coerceIn(3f, diametroMaximoDp)
    val diametro by animateFloatAsState(diametroAlvo, CadernoMotion.molaSuave, label = "diametroBolinha")
    val corCompose by animateColorAsState(corDoPincel(cor, pincel), tween(180), label = "corBolinha")
    val progressoAnel by animateFloatAsState(if (selecionado) 1f else 0f, CadernoMotion.molaIcone, label = "anelBolinha")
    val contorno = tokens.textoSecundario.copy(alpha = 0.45f)
    val precisaContorno = corCompose.luminance() > 0.8f || (tokens.escuro && corCompose.luminance() < 0.08f)

    Canvas(Modifier.size(tamanhoCanvas)) {
        val r = diametro.dp.toPx() / 2f
        drawCircle(corCompose, r)
        if (precisaContorno) drawCircle(contorno, r, style = Stroke(1.dp.toPx()))
        if (progressoAnel > 0.02f) {
            val raioAnel = (size.minDimension / 2f - 1.5.dp.toPx()) * (0.78f + 0.22f * progressoAnel)
            drawCircle(
                color = corAnel.copy(alpha = progressoAnel.coerceIn(0f, 1f)),
                radius = raioAnel,
                style = Stroke(1.8.dp.toPx()),
            )
        }
    }
}

@Composable
private fun PainelEspessura(estado: EstadoApp) {
    val tokens = LocalTokensVisual.current
    val pincel = estado.pincel
    val lista = estado.tamanhos.getValue(pincel)
    val indice = estado.indiceTamanho.getValue(pincel)
    val faixa = EstadoApp.faixaTamanho(pincel)
    val valor = lista[indice]
    val formaCard = RoundedCornerShape(tokens.raioBotao)
    val corPapel = Color(estado.papel.corPapel)

    Column(
        Modifier
            .width(316.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                IconePincel(pincel, corDoPincel(estado.cor, pincel), Modifier.size(20.dp))
            }
            Text(
                text = pincel.rotulo,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textoPrincipal,
                modifier = Modifier.weight(1f),
            )
            BadgeValorDp(formatarDp(valor))
        }

        // Fileira dos 3 atalhos clicáveis (permite alternar e ajustar qualquer um sem fechar o menu)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (i in 0..2) {
                val ativo = i == indice
                Row(
                    Modifier
                        .weight(1f)
                        .clip(formaCard)
                        .background(if (ativo) tokens.superficieCardAtivo else tokens.superficieCard, formaCard)
                        .border(
                            width = if (ativo) 1.4.dp else tokens.larguraBorda,
                            color = if (ativo) tokens.acento else tokens.borda,
                            shape = formaCard,
                        )
                        .clickable(role = Role.RadioButton) { estado.escolherIndiceTamanho(i) }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    BolinhaTamanho(
                        tamanho = lista[i],
                        pincel = pincel,
                        cor = estado.cor,
                        selecionado = false,
                        corAnel = tokens.acento,
                        tamanhoCanvas = 16.dp,
                        diametroMaximoDp = 12f,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = formatarDpCurto(lista[i]),
                        fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ativo) tokens.sobreContainerAcento else tokens.textoPrincipal,
                        maxLines = 1,
                    )
                }
            }
        }

        // Prévia da onda sobre o papel do caderno
        Box(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(formaCard)
                .background(corPapel, formaCard)
                .border(tokens.larguraBorda, tokens.borda, formaCard),
        ) {
            PreviaTraco(valor, pincel, estado.cor, Modifier.matchParentSize())
        }

        Slider(
            value = valor,
            onValueChange = { estado.ajustarTamanho(indice, (it * 2f).roundToInt() / 2f) },
            valueRange = faixa,
            colors = SliderDefaults.colors(
                thumbColor = tokens.acento,
                activeTrackColor = tokens.acento,
                inactiveTrackColor = tokens.borda,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        if (pincel.usaPressao) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sensibilidade à pressão",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textoSecundario,
                )
                SeletorSegmentado(
                    opcoes = Sensibilidade.entries,
                    selecionado = estado.sensibilidade,
                    rotulo = { it.rotulo },
                    aoSelecionar = estado::escolherSensibilidade,
                )
            }
        }
    }
}

/** Uma onda viva com a espessura escolhida (em dp, como no zoom 100%), na cor atual. */
@Composable
private fun PreviaTraco(tamanho: Float, pincel: TipoPincel, cor: Int, modifier: Modifier) {
    val tamanhoAnimado by animateFloatAsState(tamanho, CadernoMotion.molaSuave, label = "previaTamanho")
    val corCompose by animateColorAsState(corDoPincel(cor, pincel), tween(180), label = "previaCor")
    val transicao = rememberInfiniteTransition(label = "previaOnda")
    val fase by transicao.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "faseOnda",
    )
    Canvas(modifier) {
        val largura = tamanhoAnimado.dp.toPx().coerceAtMost(size.height)
        val margem = largura / 2f + 10.dp.toPx()
        val amplitude = ((size.height - largura) / 2f).coerceIn(0f, 10.dp.toPx())
        val meio = size.height / 2f
        val caminho = Path()
        val passos = 48
        for (k in 0..passos) {
            val x = margem + (size.width - 2 * margem) * k / passos
            val y = meio - amplitude * sin(2 * PI * k / passos + fase).toFloat()
            if (k == 0) caminho.moveTo(x, y) else caminho.lineTo(x, y)
        }
        val ponta = if (pincel == TipoPincel.MARCA_TEXTO) StrokeCap.Butt else StrokeCap.Round
        drawPath(caminho, corCompose, style = Stroke(largura, cap = ponta, join = StrokeJoin.Round))
    }
}

// --- Cor ---

@Composable
private fun BotaoCor(estado: EstadoApp, acoes: AcoesCanvas, vertical: Boolean) {
    val tokens = LocalTokensVisual.current
    val posicao = remember { Guardado<LayoutCoordinates>() }
    val cor by animateColorAsState(Color(estado.cor), tween(180), label = "corAtualBotao")
    val corSeparacao = tokens.superficieBarra
    val arcoPrismatico = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFFEF4444),
                Color(0xFFF59E0B),
                Color(0xFF10B981),
                Color(0xFF3B82F6),
                Color(0xFF8B5CF6),
                Color(0xFFEC4899),
                Color(0xFFEF4444),
            ),
        )
    }

    BotaoBarra(
        aoTocar = {
            // Mede na hora do toque: a barra flutuante pode ter andado desde o último layout.
            val c = posicao.valor
            if (c != null && c.isAttached) {
                val centro = c.boundsInWindow().center
                acoes.abrirAnelDeCores(centro.x, centro.y)
            }
        },
        modifier = Modifier.onGloballyPositioned { posicao.valor = it },
        vertical = vertical,
        descricao = "Cor",
    ) {
        Canvas(Modifier.size(26.dp)) {
            val r = size.minDimension / 2f
            drawCircle(cor, r - 3.0.dp.toPx())
            drawCircle(corSeparacao, r - 1.8.dp.toPx(), style = Stroke(1.6.dp.toPx()))
            drawCircle(
                brush = arcoPrismatico,
                radius = r - 0.7.dp.toPx(),
                alpha = 0.85f,
                style = Stroke(1.5.dp.toPx()),
            )
        }
    }
}

// --- Borracha ---

@Composable
private fun BotaoBorracha(estado: EstadoApp, vertical: Boolean) {
    var aberto by remember { mutableStateOf(false) }
    val selecionada = estado.ferramenta == Ferramenta.BORRACHA
    val rotuloModo = if (estado.modoBorracha == ModoBorracha.INTEIRO) "traço" else "parcial"

    Box {
        BotaoBarra(
            aoTocar = { if (selecionada) aberto = true else estado.ferramenta = Ferramenta.BORRACHA },
            selecionado = selecionada,
            vertical = vertical,
            descricao = "Borracha ($rotuloModo)",
        ) {
            Column(
                modifier = Modifier.padding(bottom = if (selecionada) 3.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconeBorracha(estado.modoBorracha == ModoBorracha.INTEIRO, Modifier.size(22.dp), ativo = selecionada)
                    if (selecionada) MicroSetaMenu(alpha = 0.9f, aberto = aberto)
                }
                if (selecionada) {
                    AnimatedContent(
                        targetState = rotuloModo,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                        label = "modoBorrachaRotulo",
                    ) { rotulo ->
                        Text(
                            text = rotulo,
                            fontSize = if (vertical) 8.5.sp else 9.sp,
                            lineHeight = 10.sp,
                            maxLines = 1,
                            color = LocalContentColor.current.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
        MenuEstilizado(expanded = aberto, onDismissRequest = { aberto = false }) {
            PainelBorracha(estado)
        }
    }
}

@Composable
private fun PainelBorracha(estado: EstadoApp) {
    val tokens = LocalTokensVisual.current
    val faixa = EstadoApp.FAIXA_BORRACHA
    val formaCard = RoundedCornerShape(tokens.raioBotao)
    val corPapel = Color(estado.papel.corPapel)
    val corCirculo = if (corPapel.luminance() < 0.5f) {
        Color.White.copy(alpha = 0.75f)
    } else {
        Color(0xFF18181B).copy(alpha = 0.6f)
    }

    Column(
        Modifier
            .width(316.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                IconeBorracha(estado.modoBorracha == ModoBorracha.INTEIRO, Modifier.size(20.dp))
            }
            Text(
                text = "Borracha",
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textoPrincipal,
                modifier = Modifier.weight(1f),
            )
            BadgeValorDp(formatarDp(estado.tamanhoBorracha))
        }

        SeletorSegmentado(
            opcoes = listOf(ModoBorracha.PARCIAL, ModoBorracha.INTEIRO),
            selecionado = estado.modoBorracha,
            rotulo = { it.rotulo },
            aoSelecionar = estado::escolherModoBorracha,
        )

        Row(
            Modifier
                .fillMaxWidth()
                .clip(formaCard)
                .background(tokens.superficieCard, formaCard)
                .border(tokens.larguraBorda, tokens.borda, formaCard)
                .toggleable(
                    value = estado.borrachaPelaPressao,
                    role = Role.Switch,
                    onValueChange = estado::escolherBorrachaPelaPressao,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Tamanho pela pressão",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textoPrincipal,
                )
                Text(
                    text = "Varia o diâmetro conforme a força na caneta",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textoSecundario,
                )
            }
            Switch(
                checked = estado.borrachaPelaPressao,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = tokens.sobreAcento,
                    checkedTrackColor = tokens.acento,
                ),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (estado.borrachaPelaPressao) "Tamanho máximo (pressão forte)" else "Tamanho",
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textoSecundario,
            )
            Slider(
                value = estado.tamanhoBorracha,
                onValueChange = { estado.ajustarTamanhoBorracha(it.roundToInt().toFloat()) },
                valueRange = faixa,
                colors = SliderDefaults.colors(
                    thumbColor = tokens.acento,
                    activeTrackColor = tokens.acento,
                    inactiveTrackColor = tokens.borda,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Prévia em tamanho real (1:1): círculo na cor contrastante sobre o papel do caderno.
        val diametroAnimado by animateFloatAsState(estado.tamanhoBorracha, CadernoMotion.molaSuave, label = "borrachaPrevia")
        Box(
            Modifier
                .fillMaxWidth()
                .height(faixa.endInclusive.dp + 16.dp)
                .clip(formaCard)
                .background(corPapel, formaCard)
                .border(tokens.larguraBorda, tokens.borda, formaCard),
            contentAlignment = Alignment.Center,
        ) {
            val pelaPressao = estado.borrachaPelaPressao
            Canvas(Modifier.size(diametroAnimado.dp)) {
                val raioExterno = (size.minDimension / 2f - 0.75.dp.toPx()).coerceAtLeast(1f)
                drawCircle(corCirculo, raioExterno, style = Stroke(1.3.dp.toPx()))
                if (pelaPressao) {
                    val traco = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()), 0f)
                    drawCircle(
                        color = corCirculo.copy(alpha = 0.75f),
                        radius = (raioExterno / 4f).coerceAtLeast(1f),
                        style = Stroke(1.dp.toPx(), pathEffect = traco),
                    )
                }
            }
        }
    }
}

// --- Inserir ---

@Composable
private fun BotaoInserir(acoes: AcoesCanvas, vertical: Boolean) {
    var aberto by remember { mutableStateOf(false) }

    Box {
        BotaoBarra(
            aoTocar = { aberto = true },
            selecionado = aberto,
            vertical = vertical,
            descricao = "Inserir",
        ) { IconeInserir(aberto = aberto) }
        MenuEstilizado(expanded = aberto, onDismissRequest = { aberto = false }) {
            Column(Modifier.widthIn(min = 248.dp, max = 288.dp)) {
                ItemMenuInserir(
                    icone = { IconeImagem() },
                    titulo = "Imagem…",
                    legenda = "Escolher da galeria ou arquivos",
                    aoTocar = { aberto = false; acoes.inserirImagem() },
                )
                ItemMenuInserir(
                    icone = { IconeCamera() },
                    titulo = "Foto da câmera",
                    legenda = "Fotografar e inserir no caderno",
                    aoTocar = { aberto = false; acoes.tirarFoto() },
                )
                ItemMenuInserir(
                    icone = { IconePdf() },
                    titulo = "PDF…",
                    legenda = "Importar páginas de documento",
                    aoTocar = { aberto = false; acoes.inserirPdf() },
                )
                ItemMenuInserir(
                    icone = { IconeColar() },
                    titulo = "Colar",
                    legenda = "Imagem ou PDF copiado",
                    aoTocar = { aberto = false; acoes.colar() },
                )
                ItemMenuInserir(
                    icone = { IconeLink() },
                    titulo = "Link…",
                    legenda = "Para um caderno, lugar, pasta ou site",
                    aoTocar = { aberto = false; acoes.inserirLink() },
                )
            }
        }
    }
}

@Composable
private fun ItemMenuInserir(
    icone: @Composable () -> Unit,
    titulo: String,
    legenda: String,
    aoTocar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaIcone = RoundedCornerShape((tokens.raioBotao - 2.dp).coerceAtLeast(6.dp))
    DropdownMenuItem(
        leadingIcon = {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(formaIcone)
                    .background(tokens.containerAcento.copy(alpha = 0.65f), formaIcone),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                    icone()
                }
            }
        },
        text = {
            Column {
                Text(titulo, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = tokens.textoPrincipal)
                Text(legenda, style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario)
            }
        },
        onClick = aoTocar,
    )
}

// --- Menu "⋮" ---

@Composable
private fun MenuMais(estado: EstadoApp, acoes: AcoesCanvas, vertical: Boolean, abrirAjustes: () -> Unit) {
    val tokens = LocalTokensVisual.current
    var aberto by remember { mutableStateOf(false) }
    // Quantos traços apagar; null = confirmação fechada.
    var confirmarLimpar by remember { mutableStateOf<Int?>(null) }

    Box {
        BotaoBarra(
            aoTocar = { aberto = true },
            selecionado = aberto,
            vertical = vertical,
            descricao = "Mais opções",
        ) { IconePontos(colunas = 1, linhas = 3) }
        MenuEstilizado(expanded = aberto, onDismissRequest = { aberto = false }) {
            Column(
                Modifier
                    .width(272.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                        IconePaleta(Modifier.size(15.dp))
                    }
                    Text(
                        text = "Fundo e papel",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textoSecundario,
                    )
                }

                // Grade visual 2x2 de padrões
                val padroes = listOf(Fundo.LISO, Fundo.PONTOS, Fundo.LINHAS, Fundo.QUADRICULADO)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (linha in padroes.chunked(2)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (f in linha) {
                                CartaoPadraoFundo(
                                    fundo = f,
                                    papel = estado.papel,
                                    selecionado = estado.fundo == f,
                                    aoTocar = { acoes.definirFundo(f) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Fileira de 4 swatches circulares de cor de papel
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (p in PapelFundo.entries) {
                        val selecionado = estado.papel == p
                        val corPapel = Color(p.corPapel)
                        val corCheck = if (p.escuro) Color.White else Color(0xFF18181B)
                        val interactionSource = remember { MutableInteractionSource() }
                        val escala by animateFloatAsState(
                            targetValue = if (selecionado) 1.08f else 1f,
                            animationSpec = CadernoMotion.molaIcone,
                            label = "escalaPapel${p.codigo}",
                        )
                        val corBorda by animateColorAsState(
                            targetValue = if (selecionado) tokens.acento else tokens.bordaForte,
                            label = "bordaPapel${p.codigo}",
                        )
                        Box(
                            Modifier
                                .escalaPressionado(interactionSource, 0.88f)
                                .graphicsLayer { scaleX = escala; scaleY = escala }
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(corPapel, CircleShape)
                                .border(
                                    width = if (selecionado) 2.2.dp else 1.dp,
                                    color = corBorda,
                                    shape = CircleShape,
                                )
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.RadioButton,
                                ) { acoes.definirPapel(p) }
                                .semantics { contentDescription = "Papel ${p.rotulo}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = selecionado,
                                enter = scaleIn(CadernoMotion.molaIcone) + fadeIn(),
                                exit = scaleOut() + fadeOut(),
                            ) {
                                CompositionLocalProvider(LocalContentColor provides corCheck) {
                                    IconeCheck(Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = tokens.borda)

            DropdownMenuItem(
                leadingIcon = {
                    CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                        IconeCentralizar()
                    }
                },
                text = { Text("Centralizar", color = tokens.textoPrincipal) },
                onClick = { aberto = false; acoes.centralizar() },
            )

            val tracos = acoes.quantidadeTracos()
            DropdownMenuItem(
                leadingIcon = {
                    CompositionLocalProvider(
                        LocalContentColor provides if (tracos > 0) tokens.perigo else tokens.textoSecundario,
                    ) {
                        IconeLimpar()
                    }
                },
                text = {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Limpar caderno…",
                            color = if (tracos > 0) tokens.perigo else tokens.textoSecundario,
                        )
                        if (tracos > 0) {
                            Text(
                                text = tracos.toString(),
                                fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textoSecundario,
                            )
                        }
                    }
                },
                enabled = tracos > 0,
                onClick = { aberto = false; confirmarLimpar = tracos },
            )

            DropdownMenuItem(
                leadingIcon = {
                    CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                        IconeAjustes()
                    }
                },
                text = { Text("Ajustes…", color = tokens.textoPrincipal) },
                onClick = { aberto = false; abrirAjustes() },
            )
        }
    }

    confirmarLimpar?.let { n ->
        AlertDialog(
            onDismissRequest = { confirmarLimpar = null },
            containerColor = tokens.superficiePainel,
            shape = RoundedCornerShape(tokens.raioDialogo),
            titleContentColor = tokens.textoPrincipal,
            textContentColor = tokens.textoSecundario,
            title = { Text("Limpar caderno?") },
            text = {
                Text(
                    if (n == 1) {
                        "Apaga o único item deste caderno. O Desfazer traz de volta."
                    } else {
                        "Apaga os $n itens deste caderno (traços e imagens). O Desfazer traz todos de volta."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmarLimpar = null; acoes.limparCaderno() }) {
                    Text("Limpar", color = tokens.perigo)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmarLimpar = null }) {
                    Text("Cancelar", color = tokens.textoSecundario)
                }
            },
        )
    }
}

@Composable
private fun CartaoPadraoFundo(
    fundo: Fundo,
    papel: PapelFundo,
    selecionado: Boolean,
    aoTocar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    val formaPreview = RoundedCornerShape((tokens.raioBotao - 4.dp).coerceAtLeast(4.dp))
    val corPapel by animateColorAsState(Color(papel.corPapel), tween(200), label = "cartaoPapel")
    val corPonto by animateColorAsState(Color(papel.corPonto), tween(200), label = "cartaoPonto")
    val corLinha by animateColorAsState(Color(papel.corLinha), tween(200), label = "cartaoLinha")
    val corFundo by animateColorAsState(
        if (selecionado) tokens.superficieCardAtivo else tokens.superficieCard,
        label = "cartaoFundo",
    )
    val corBorda by animateColorAsState(
        if (selecionado) tokens.acento else tokens.borda,
        label = "cartaoBorda",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier
            .escalaPressionado(interactionSource, 0.94f)
            .clip(forma)
            .background(corFundo, forma)
            .border(
                width = if (selecionado) 1.5.dp else tokens.larguraBorda,
                color = corBorda,
                shape = forma,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = aoTocar,
            )
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(formaPreview)
                .background(corPapel, formaPreview)
                .border(tokens.larguraBorda, tokens.borda, formaPreview),
        ) {
            val passo = 10.dp.toPx()
            when (fundo) {
                Fundo.LISO -> Unit
                Fundo.PONTOS -> {
                    val r = 1.2.dp.toPx()
                    var y = passo * 0.7f
                    while (y < size.height - 2.dp.toPx()) {
                        var x = passo * 0.7f
                        while (x < size.width - 2.dp.toPx()) {
                            drawCircle(corPonto, r, Offset(x, y))
                            x += passo
                        }
                        y += passo
                    }
                }
                Fundo.LINHAS -> {
                    val espessura = 1.dp.toPx()
                    var y = passo
                    while (y < size.height - 2.dp.toPx()) {
                        drawLine(corLinha, Offset(0f, y), Offset(size.width, y), espessura)
                        y += passo
                    }
                }
                Fundo.QUADRICULADO -> {
                    val espessura = 0.9.dp.toPx()
                    var y = passo
                    while (y < size.height) {
                        drawLine(corLinha, Offset(0f, y), Offset(size.width, y), espessura)
                        y += passo
                    }
                    var x = passo
                    while (x < size.width) {
                        drawLine(corLinha, Offset(x, 0f), Offset(x, size.height), espessura)
                        x += passo
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = fundo.rotulo,
                style = MaterialTheme.typography.labelMedium,
                color = if (selecionado) tokens.sobreContainerAcento else tokens.textoPrincipal,
                maxLines = 1,
            )
            AnimatedVisibility(
                visible = selecionado,
                enter = scaleIn(CadernoMotion.molaIcone) + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                    IconeCheck(Modifier.size(13.dp))
                }
            }
        }
    }
}

// --- Alça da barra flutuante ---

@Composable
private fun AlcaArrastar(vertical: Boolean, aoArrastar: (dx: Float, dy: Float) -> Unit) {
    val tokens = LocalTokensVisual.current
    val aoArrastarAtual by rememberUpdatedState(aoArrastar)
    val view = LocalView.current
    val posicao = remember { Guardado<LayoutCoordinates>() }

    // O deslocamento é medido na tela, e não nas coordenadas locais do gesto: como a View anda
    // junto com o dedo, as coordenadas locais quase não mudam e o arrasto ficaria pela metade.
    fun naTela(local: Offset): Offset {
        val c = posicao.valor ?: return Offset.Unspecified
        if (!c.isAttached) return Offset.Unspecified
        val origem = IntArray(2).also { view.getLocationOnScreen(it) }
        return c.localToRoot(local) + Offset(origem[0].toFloat(), origem[1].toFloat())
    }

    Box(
        Modifier
            .size(if (vertical) 44.dp else 28.dp, if (vertical) 28.dp else 44.dp)
            .onGloballyPositioned { posicao.valor = it }
            .semantics { contentDescription = "Arrastar a barra" }
            .pointerInput(Unit) {
                var ultimo = Offset.Unspecified
                detectDragGestures(
                    onDragStart = { ultimo = naTela(it) },
                    onDragEnd = { ultimo = Offset.Unspecified },
                    onDragCancel = { ultimo = Offset.Unspecified },
                ) { mudanca, _ ->
                    mudanca.consume()
                    val agora = naTela(mudanca.position)
                    if (ultimo.isSpecified && agora.isSpecified) {
                        aoArrastarAtual(agora.x - ultimo.x, agora.y - ultimo.y)
                    }
                    ultimo = agora
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario.copy(alpha = 0.72f)) {
            if (vertical) IconePontos(colunas = 3, linhas = 2) else IconePontos(colunas = 2, linhas = 3)
        }
    }
}

// --- Peças comuns ---

@Composable
private fun MenuEstilizado(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalTokensVisual.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(tokens.raioPainel),
        containerColor = tokens.superficiePainel,
        border = BorderStroke(tokens.larguraBorda, tokens.borda),
        tonalElevation = 0.dp,
        shadowElevation = tokens.elevacaoFlutuante,
        content = content,
    )
}

/** Botão da barra: alvo confortável e indicador ativo adaptado ao estilo visual. */
@Composable
private fun BotaoBarra(
    aoTocar: () -> Unit,
    modifier: Modifier = Modifier,
    selecionado: Boolean = false,
    habilitado: Boolean = true,
    vertical: Boolean = false,
    descricao: String? = null,
    conteudo: @Composable () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    val interactionSource = remember { MutableInteractionSource() }
    val fundo by animateColorAsState(
        targetValue = if (selecionado) tokens.containerAcento else Color.Transparent,
        label = "fundoBotaoBarra",
    )
    val corBordaAlvo = when {
        !selecionado -> Color.Transparent
        tokens.indicadorAtivo == IndicadorAtivo.PILULA_SUAVE -> tokens.acento.copy(alpha = 0.28f)
        tokens.indicadorAtivo == IndicadorAtivo.BORDA_PRECISA -> tokens.acento
        else -> Color.Transparent
    }
    val corBorda by animateColorAsState(targetValue = corBordaAlvo, label = "bordaBotaoBarra")
    val larguraBorda = when (tokens.indicadorAtivo) {
        IndicadorAtivo.PILULA_SUAVE -> 1.dp
        IndicadorAtivo.BORDA_PRECISA -> 1.2.dp
        IndicadorAtivo.TONAL_M3 -> 0.dp
    }
    val tamanhoMin = if (tokens.densidadeCompacta) 40.dp else 44.dp
    val padHorizontal = if (tokens.densidadeCompacta) 6.dp else 8.dp
    val corConteudo by animateColorAsState(
        targetValue = if (selecionado) tokens.sobreContainerAcento else tokens.textoPrincipal,
        label = "conteudoBotaoBarra",
    )
    val progressoPilula by animateFloatAsState(
        targetValue = if (selecionado) 1f else 0f,
        animationSpec = CadernoMotion.molaIcone,
        label = "pilulaAtiva",
    )

    Box(
        modifier
            .escalaPressionado(interactionSource, 0.91f)
            .sizeIn(minWidth = tamanhoMin, minHeight = tamanhoMin)
            .clip(forma)
            .background(fundo, forma)
            .then(
                if (larguraBorda > 0.dp) Modifier.border(larguraBorda, corBorda, forma) else Modifier,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = habilitado,
                role = Role.Button,
                onClick = aoTocar,
            )
            .then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)
            .padding(horizontal = padHorizontal)
            .alpha(if (habilitado) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides corConteudo) {
            conteudo()
        }
        if (progressoPilula > 0.02f) {
            val corPilula = tokens.acento.copy(alpha = progressoPilula.coerceIn(0f, 1f))
            if (vertical) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 1.5.dp)
                        .width(2.5.dp)
                        .height(14.dp * progressoPilula)
                        .clip(CircleShape)
                        .background(corPilula),
                )
            } else {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 1.5.dp)
                        .width(14.dp * progressoPilula)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(corPilula),
                )
            }
        }
    }
}

@Composable
private fun BadgeValorDp(texto: String) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    Box(
        Modifier
            .clip(forma)
            .background(tokens.superficieCard, forma)
            .border(tokens.larguraBorda, tokens.borda, forma)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = texto,
            fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textoPrincipal,
        )
    }
}

@Composable
private fun <T> SeletorSegmentado(
    opcoes: List<T>,
    selecionado: T,
    rotulo: (T) -> String,
    aoSelecionar: (T) -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaExterna = RoundedCornerShape(tokens.raioBotao)
    val formaInterna = RoundedCornerShape((tokens.raioBotao - 3.dp).coerceAtLeast(5.dp))

    Row(
        Modifier
            .fillMaxWidth()
            .clip(formaExterna)
            .background(tokens.superficieCard, formaExterna)
            .border(tokens.larguraBorda, tokens.borda, formaExterna)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (opcao in opcoes) {
            val ativo = opcao == selecionado
            val fundo by animateColorAsState(
                targetValue = if (ativo) tokens.containerAcento else Color.Transparent,
                label = "fundoSegmento",
            )
            Box(
                Modifier
                    .weight(1f)
                    .clip(formaInterna)
                    .background(fundo, formaInterna)
                    .then(
                        if (ativo && tokens.indicadorAtivo == IndicadorAtivo.BORDA_PRECISA) {
                            Modifier.border(1.dp, tokens.acento, formaInterna)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(role = Role.RadioButton) { aoSelecionar(opcao) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = rotulo(opcao),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (ativo) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (ativo) tokens.sobreContainerAcento else tokens.textoSecundario,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MicroSetaMenu(alpha: Float = 0.8f, aberto: Boolean = false) {
    val cor = LocalContentColor.current.copy(alpha = alpha)
    val rotacao by animateFloatAsState(if (aberto) 180f else 0f, CadernoMotion.molaIcone, label = "microSeta")
    Canvas(Modifier.size(7.dp, 5.dp)) {
        rotate(rotacao, pivot = Offset(size.width / 2f, size.height / 2f)) {
            val p = Path().apply {
                moveTo(0.5f, 0.5f)
                lineTo(size.width - 0.5f, 0.5f)
                lineTo(size.width / 2f, size.height - 0.5f)
                close()
            }
            drawPath(p, cor)
        }
    }
}

@Composable
private fun Separador(vertical: Boolean) {
    val cor = LocalTokensVisual.current.borda
    if (vertical) {
        Box(Modifier.padding(vertical = 3.dp).width(26.dp).height(1.dp).background(cor))
    } else {
        Box(Modifier.padding(horizontal = 3.dp).width(1.dp).height(26.dp).background(cor))
    }
}

@Composable
private fun TextoDiagnostico(texto: String, modifier: Modifier, tamanhoSp: Int) {
    Text(
        texto,
        modifier,
        fontFamily = FontFamily.Monospace,
        fontSize = tamanhoSp.sp,
        lineHeight = (tamanhoSp + 2).sp,
        color = LocalTokensVisual.current.textoSecundario,
    )
}

/** Cor do pincel como aparece no papel: o marca-texto é translúcido. */
private fun corDoPincel(cor: Int, pincel: TipoPincel): Color {
    val c = Color(cor)
    return when (pincel) {
        TipoPincel.MARCA_TEXTO -> c.copy(alpha = 0.45f)
        TipoPincel.LAPIS_SEM_PRESSAO -> c.copy(alpha = LAPIS_SEM_PRESSAO_OPACIDADE)
        else -> c
    }
}

private fun formatarDp(dp: Float): String =
    if (dp < 10f && dp != dp.toInt().toFloat()) "%.1f dp".format(dp) else "${dp.roundToInt()} dp"

private fun formatarDpCurto(dp: Float): String =
    if (dp < 10f && dp != dp.toInt().toFloat()) "%.1f".format(dp) else "${dp.roundToInt()}"

/** Guarda um valor entre recomposições sem provocar recomposição (ex.: as coordenadas de um botão). */
private class Guardado<T> {
    var valor: T? = null
}

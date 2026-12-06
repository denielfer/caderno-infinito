package br.caderno.ui

import br.caderno.modelo.ExibicaoLink
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.caderno.tela.AcaoBotao
import br.caderno.tela.BotoesCaneta
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Ajustes globais do app: estilo visual, tema, posição da barra, caneta, cópia no PC e diagnóstico. */
@Composable
fun DialogoAjustes(estado: EstadoApp, acoes: AcoesCanvas, aoFechar: () -> Unit) {
    val tokens = LocalTokensVisual.current

    Dialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ConteudoDialogoAnimado {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = 680.dp),
                shape = RoundedCornerShape(tokens.raioDialogo),
                color = tokens.superficiePainel,
                contentColor = tokens.textoPrincipal,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                shadowElevation = 16.dp,
            ) {
                Column {
                    CabecalhoAjustes(tokens = tokens, aoFechar = aoFechar)
                    HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        SecaoEstiloInterface(estado = estado, tokens = tokens)
                        SecaoAparencia(estado = estado, tokens = tokens)
                        SecaoCartoesLink(estado = estado, tokens = tokens)
                        SecaoPosicaoBarra(estado = estado, tokens = tokens)
                        SecaoCaneta(estado = estado, tokens = tokens)
                        val sinc = estado.sinc
                        val acoesSinc = estado.acoesSinc
                        if (sinc != null && acoesSinc != null) SecaoCopiaPc(sinc, acoesSinc, tokens)
                        SecaoDiagnostico(estado = estado, acoes = acoes, tokens = tokens, aoFechar = aoFechar)
                    }
                }
            }
        }
    }
}

@Composable
private fun CabecalhoAjustes(tokens: TokensVisual, aoFechar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(tokens.containerAcento, RoundedCornerShape(tokens.raioBotao)),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                IconeAjustes(Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = "Ajustes",
            modifier = Modifier.weight(1f),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textoPrincipal,
        )
        IconButton(
            onClick = aoFechar,
            modifier = Modifier.semantics { contentDescription = "Fechar ajustes" },
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                IconeFechar(Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun TituloSecao(
    texto: String,
    tokens: TokensVisual,
    icone: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icone != null) {
            CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                icone()
            }
        }
        Text(
            text = texto,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            color = tokens.textoSecundario,
        )
    }
}

@Composable
private fun SecaoEstiloInterface(estado: EstadoApp, tokens: TokensVisual) {
    Column {
        TituloSecao(
            texto = "Estilo da interface",
            tokens = tokens,
            icone = { IconePaleta(Modifier.size(16.dp)) },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (estilo in EstiloVisual.entries) {
                val selecionado = estado.estiloVisual == estilo
                val formaCard = RoundedCornerShape(tokens.raioPainel)
                val interactionSource = remember { MutableInteractionSource() }
                val corFundo by animateColorAsState(
                    if (selecionado) tokens.superficieCardAtivo else tokens.superficieCard,
                    label = "fundoEstilo${estilo.name}",
                )
                val corBorda by animateColorAsState(
                    if (selecionado) tokens.acento else tokens.borda,
                    label = "bordaEstilo${estilo.name}",
                )
                Surface(
                    modifier = Modifier
                        .escalaPressionado(interactionSource, 0.96f)
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(formaCard)
                        .selectable(
                            selected = selecionado,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { estado.escolherEstiloVisual(estilo) },
                        ),
                    shape = formaCard,
                    color = corFundo,
                    border = BorderStroke(
                        width = if (selecionado) 2.dp else tokens.larguraBorda,
                        color = corBorda,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            MiniaturaEstilo(
                                estilo = estilo,
                                escuro = tokens.escuro,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(tokens.raioBotao.coerceAtMost(12.dp))),
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                visible = selecionado,
                                enter = scaleIn(CadernoMotion.molaIcone) + fadeIn(),
                                exit = scaleOut() + fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .background(tokens.acento, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CompositionLocalProvider(LocalContentColor provides tokens.sobreAcento) {
                                        IconeCheck(Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                        Text(
                            text = estilo.rotulo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textoPrincipal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = estilo.subtitulo,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = tokens.textoSecundario,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniaturaEstilo(
    estilo: EstiloVisual,
    escuro: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (estilo) {
            EstiloVisual.ESTUDIO -> {
                val fundo = if (escuro) Color(0xFF1A1A1E) else Color(0xFFF8F6F0)
                val pilula = if (escuro) Color(0xFF28282D) else Color(0xFFFFFFFF)
                val bordaPilula = if (escuro) Color(0xFF3F3F48) else Color(0xFFE3E0D6)
                val sombra = Color.Black.copy(alpha = if (escuro) 0.35f else 0.08f)
                val acento = if (escuro) Color(0xFF60A5FA) else Color(0xFF2563EB)
                val pontoNeutro = if (escuro) Color(0xFF9CA3AF) else Color(0xFF9CA3AF)

                drawRect(fundo)
                val pw = w * 0.72f
                val ph = h * 0.44f
                val px = (w - pw) / 2f
                val py = (h - ph) / 2f
                val raio = CornerRadius(ph / 2f, ph / 2f)

                drawRoundRect(
                    color = sombra,
                    topLeft = Offset(px, py + 1.8.dp.toPx()),
                    size = Size(pw, ph),
                    cornerRadius = raio,
                )
                drawRoundRect(
                    color = pilula,
                    topLeft = Offset(px, py),
                    size = Size(pw, ph),
                    cornerRadius = raio,
                )
                drawRoundRect(
                    color = bordaPilula,
                    topLeft = Offset(px, py),
                    size = Size(pw, ph),
                    cornerRadius = raio,
                    style = Stroke(0.8.dp.toPx()),
                )

                val cy = py + ph / 2f
                drawCircle(acento, radius = ph * 0.24f, center = Offset(px + ph * 0.55f, cy))
                drawCircle(pontoNeutro.copy(alpha = 0.65f), radius = ph * 0.14f, center = Offset(px + pw * 0.45f, cy))
                drawCircle(pontoNeutro.copy(alpha = 0.45f), radius = ph * 0.14f, center = Offset(px + pw * 0.64f, cy))
                drawCircle(pontoNeutro.copy(alpha = 0.45f), radius = ph * 0.14f, center = Offset(px + pw * 0.82f, cy))
            }

            EstiloVisual.MATERIAL_YOU -> {
                val fundo = if (escuro) Color(0xFF1A1B26) else Color(0xFFEFECFA)
                val capsula = if (escuro) Color(0xFF2B2E40) else Color(0xFFE0DFF4)
                val destaqueTonal = if (escuro) Color(0xFF3B4B80) else Color(0xFFD2DCFF)
                val acento = if (escuro) Color(0xFFB4C5FF) else Color(0xFF445996)
                val secundario = if (escuro) Color(0xFFA8AEC4) else Color(0xFF585E72)

                drawRect(fundo)
                val cw = w * 0.76f
                val ch = h * 0.48f
                val cx = (w - cw) / 2f
                val cy = (h - ch) / 2f
                val raio = CornerRadius(ch / 2f, ch / 2f)

                drawRoundRect(
                    color = capsula,
                    topLeft = Offset(cx, cy),
                    size = Size(cw, ch),
                    cornerRadius = raio,
                )

                val pad = ch * 0.14f
                val dw = cw * 0.42f
                val dh = ch - pad * 2f
                drawRoundRect(
                    color = destaqueTonal,
                    topLeft = Offset(cx + pad, cy + pad),
                    size = Size(dw, dh),
                    cornerRadius = CornerRadius(dh / 2f, dh / 2f),
                )

                val midY = cy + ch / 2f
                drawCircle(acento, radius = dh * 0.28f, center = Offset(cx + pad + dw * 0.5f, midY))
                drawCircle(secundario.copy(alpha = 0.6f), radius = ch * 0.14f, center = Offset(cx + cw * 0.68f, midY))
                drawCircle(secundario.copy(alpha = 0.45f), radius = ch * 0.14f, center = Offset(cx + cw * 0.85f, midY))
            }

            EstiloVisual.TECNICO -> {
                val fundo = if (escuro) Color(0xFF14161B) else Color(0xFFFFFFFF)
                val grade = if (escuro) Color(0xFF242834) else Color(0xFFE6EAF0)
                val barra = if (escuro) Color(0xFF1E222B) else Color(0xFFF6F7F9)
                val borda = if (escuro) Color(0xFF4B5563) else Color(0xFF9CA3AF)
                val acento = if (escuro) Color(0xFF818CF8) else Color(0xFF5B5CE6)
                val traco = if (escuro) Color(0xFF9CA3AF) else Color(0xFF6B7280)

                drawRect(fundo)
                val passo = 8.dp.toPx()
                var gx = passo
                while (gx < w) {
                    drawLine(grade, Offset(gx, 0f), Offset(gx, h), 0.7.dp.toPx())
                    gx += passo
                }
                var gy = passo
                while (gy < h) {
                    drawLine(grade, Offset(0f, gy), Offset(w, gy), 0.7.dp.toPx())
                    gy += passo
                }

                val bw = w * 0.76f
                val bh = h * 0.44f
                val bx = (w - bw) / 2f
                val by = (h - bh) / 2f
                val raio = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                drawRoundRect(color = barra, topLeft = Offset(bx, by), size = Size(bw, bh), cornerRadius = raio)
                drawRoundRect(
                    color = borda,
                    topLeft = Offset(bx, by),
                    size = Size(bw, bh),
                    cornerRadius = raio,
                    style = Stroke(1.dp.toPx()),
                )

                val pad = 3.dp.toPx()
                val aw = bw * 0.28f
                val ah = bh - pad * 2f
                drawRoundRect(
                    color = acento,
                    topLeft = Offset(bx + pad, by + pad),
                    size = Size(aw, ah),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                )
                val midY = by + bh / 2f
                drawLine(
                    color = traco.copy(alpha = 0.75f),
                    start = Offset(bx + bw * 0.44f, midY),
                    end = Offset(bx + bw * 0.62f, midY),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Butt,
                )
                drawLine(
                    color = traco.copy(alpha = 0.55f),
                    start = Offset(bx + bw * 0.72f, midY),
                    end = Offset(bx + bw * 0.88f, midY),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Butt,
                )
            }
        }
    }
}

@Composable
private fun SecaoAparencia(estado: EstadoApp, tokens: TokensVisual) {
    Column {
        TituloSecao(
            texto = "Aparência",
            tokens = tokens,
            icone = { IconeTema(Modifier.size(16.dp)) },
        )
        val formaContainer = RoundedCornerShape(tokens.raioPainel)
        val formaOpcao = RoundedCornerShape((tokens.raioPainel - 4.dp).coerceAtLeast(4.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = formaContainer,
            color = tokens.superficieCard,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (modo in ModoTema.entries) {
                    val selecionado = estado.modoTema == modo
                    val interactionSource = remember { MutableInteractionSource() }
                    val corFundo by animateColorAsState(
                        if (selecionado) tokens.containerAcento else Color.Transparent,
                        label = "fundoTema${modo.name}",
                    )
                    val corBorda by animateColorAsState(
                        if (selecionado) tokens.acento.copy(alpha = 0.55f) else Color.Transparent,
                        label = "bordaTema${modo.name}",
                    )
                    Surface(
                        modifier = Modifier
                            .escalaPressionado(interactionSource, 0.95f)
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(formaOpcao)
                            .selectable(
                                selected = selecionado,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { estado.escolherModoTema(modo) },
                            ),
                        shape = formaOpcao,
                        color = corFundo,
                        border = if (selecionado) BorderStroke(1.dp, corBorda) else null,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconeModoTema(
                                modo = modo,
                                selecionado = selecionado,
                                cor = if (selecionado) tokens.acento else tokens.textoSecundario,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = modo.rotulo,
                                fontSize = 13.sp,
                                fontWeight = if (selecionado) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selecionado) tokens.sobreContainerAcento else tokens.textoSecundario,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Como os cartões de link mostram o destino, quando o link não escolheu outro jeito ("Exibir"). */
@Composable
private fun SecaoCartoesLink(estado: EstadoApp, tokens: TokensVisual) {
    Column {
        TituloSecao(texto = "Cartões de link", tokens = tokens)
        val formaContainer = RoundedCornerShape(tokens.raioPainel)
        val formaOpcao = RoundedCornerShape((tokens.raioPainel - 4.dp).coerceAtLeast(4.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = formaContainer,
            color = tokens.superficieCard,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (modo in ExibicaoLink.entries) {
                    val selecionado = estado.exibicaoLinks == modo
                    val interactionSource = remember { MutableInteractionSource() }
                    val corFundo by animateColorAsState(
                        if (selecionado) tokens.containerAcento else Color.Transparent,
                        label = "fundoExibicao${modo.name}",
                    )
                    val corBorda by animateColorAsState(
                        if (selecionado) tokens.acento.copy(alpha = 0.55f) else Color.Transparent,
                        label = "bordaExibicao${modo.name}",
                    )
                    Surface(
                        modifier = Modifier
                            .escalaPressionado(interactionSource, 0.95f)
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(formaOpcao)
                            .selectable(
                                selected = selecionado,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { estado.escolherExibicaoLinks(modo) },
                            ),
                        shape = formaOpcao,
                        color = corFundo,
                        border = if (selecionado) BorderStroke(1.dp, corBorda) else null,
                    ) {
                        Box(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = modo.rotulo,
                                fontSize = 13.sp,
                                fontWeight = if (selecionado) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selecionado) tokens.sobreContainerAcento else tokens.textoSecundario,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = "Cada link pode mudar isso em Exibir, no menu da seleção.",
            fontSize = 12.sp,
            color = tokens.textoSecundario,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
        )
    }
}

@Composable
private fun IconeModoTema(modo: ModoTema, selecionado: Boolean, cor: Color, modifier: Modifier = Modifier) {
    val angulo by animateFloatAsState(
        targetValue = when {
            !selecionado -> 0f
            modo == ModoTema.CLARO -> 30f
            modo == ModoTema.ESCURO -> -14f
            else -> 180f
        },
        animationSpec = CadernoMotion.molaIcone,
        label = "rotModoTema",
    )
    Canvas(modifier) {
        val u = size.minDimension / 24f
        rotate(angulo, pivot = Offset(12f * u, 12f * u)) {
            when (modo) {
                ModoTema.SISTEMA -> {
                    drawCircle(cor, radius = 7.5f * u, center = Offset(12f * u, 12f * u), style = Stroke(1.8f * u))
                    drawArc(
                        color = cor,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(4.5f * u, 4.5f * u),
                        size = Size(15f * u, 15f * u),
                    )
                }

                ModoTema.CLARO -> {
                    drawCircle(cor, radius = 4f * u, center = Offset(12f * u, 12f * u), style = Stroke(1.8f * u))
                    for (i in 0 until 8) {
                        val ang = (i * PI / 4.0).toFloat()
                        val cx = 12f * u
                        val cy = 12f * u
                        drawLine(
                            color = cor,
                            start = Offset(cx + cos(ang) * 6.5f * u, cy + sin(ang) * 6.5f * u),
                            end = Offset(cx + cos(ang) * 9f * u, cy + sin(ang) * 9f * u),
                            strokeWidth = 1.8f * u,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                ModoTema.ESCURO -> {
                    val exterior = Path().apply {
                        addOval(Rect(4.5f * u, 4.5f * u, 19.5f * u, 19.5f * u))
                    }
                    val recorte = Path().apply {
                        addOval(Rect(9.5f * u, 3f * u, 21.5f * u, 15f * u))
                    }
                    val lua = Path.combine(PathOperation.Difference, exterior, recorte)
                    drawPath(lua, cor)
                }
            }
        }
    }
}

@Composable
private fun SecaoPosicaoBarra(estado: EstadoApp, tokens: TokensVisual) {
    Column {
        TituloSecao(
            texto = "Posição da barra",
            tokens = tokens,
            icone = { IconeLayoutBarra(Modifier.size(16.dp)) },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (layout in LayoutBarra.entries) {
                val selecionado = estado.layoutBarra == layout
                val formaCard = RoundedCornerShape(tokens.raioPainel)
                val interactionSource = remember { MutableInteractionSource() }
                val corFundo by animateColorAsState(
                    if (selecionado) tokens.superficieCardAtivo else tokens.superficieCard,
                    label = "fundoPosicao${layout.name}",
                )
                val corBorda by animateColorAsState(
                    if (selecionado) tokens.acento else tokens.borda,
                    label = "bordaPosicao${layout.name}",
                )
                val rotuloCurto = when (layout) {
                    LayoutBarra.TOPO -> "Topo"
                    LayoutBarra.FLUTUANTE -> "Flutuante"
                    LayoutBarra.LATERAL_ESQUERDA -> "Esquerda"
                    LayoutBarra.LATERAL_DIREITA -> "Direita"
                }

                Surface(
                    modifier = Modifier
                        .escalaPressionado(interactionSource, 0.95f)
                        .weight(1f)
                        .clip(formaCard)
                        .semantics { contentDescription = layout.rotulo }
                        .selectable(
                            selected = selecionado,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { estado.escolherLayoutBarra(layout) },
                        ),
                    shape = formaCard,
                    color = corFundo,
                    border = BorderStroke(
                        width = if (selecionado) 2.dp else tokens.larguraBorda,
                        color = corBorda,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiniaturaLayoutBarra(
                            layout = layout,
                            selecionado = selecionado,
                            tokens = tokens,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                        )
                        Text(
                            text = rotuloCurto,
                            fontSize = 11.sp,
                            fontWeight = if (selecionado) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selecionado) tokens.textoPrincipal else tokens.textoSecundario,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniaturaLayoutBarra(
    layout: LayoutBarra,
    selecionado: Boolean,
    tokens: TokensVisual,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val tabletW = minOf(size.width * 0.92f, size.height * 1.48f)
        val tabletH = tabletW / 1.48f
        val left = (size.width - tabletW) / 2f
        val top = (size.height - tabletH) / 2f
        val raioTela = CornerRadius(5.dp.toPx(), 5.dp.toPx())

        drawRoundRect(
            color = tokens.fundoJanela,
            topLeft = Offset(left, top),
            size = Size(tabletW, tabletH),
            cornerRadius = raioTela,
        )
        drawRoundRect(
            color = if (selecionado) tokens.acento.copy(alpha = 0.7f) else tokens.bordaForte,
            topLeft = Offset(left, top),
            size = Size(tabletW, tabletH),
            cornerRadius = raioTela,
            style = Stroke(1.2.dp.toPx()),
        )

        val corBarra = if (selecionado) tokens.acento else tokens.textoSecundario.copy(alpha = 0.65f)
        val pad = 3.dp.toPx()
        val espessuraH = tabletH * 0.18f
        val espessuraV = tabletW * 0.15f
        val raioBarra = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())

        when (layout) {
            LayoutBarra.TOPO -> {
                drawRoundRect(
                    color = corBarra,
                    topLeft = Offset(left + pad, top + pad),
                    size = Size(tabletW - pad * 2f, espessuraH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }

            LayoutBarra.FLUTUANTE -> {
                val fw = tabletW * 0.62f
                drawRoundRect(
                    color = corBarra,
                    topLeft = Offset(left + (tabletW - fw) / 2f, top + pad * 1.4f),
                    size = Size(fw, espessuraH),
                    cornerRadius = CornerRadius(espessuraH / 2f, espessuraH / 2f),
                )
            }

            LayoutBarra.LATERAL_ESQUERDA -> {
                drawRoundRect(
                    color = corBarra,
                    topLeft = Offset(left + pad, top + pad),
                    size = Size(espessuraV, tabletH - pad * 2f),
                    cornerRadius = raioBarra,
                )
            }

            LayoutBarra.LATERAL_DIREITA -> {
                drawRoundRect(
                    color = corBarra,
                    topLeft = Offset(left + tabletW - pad - espessuraV, top + pad),
                    size = Size(espessuraV, tabletH - pad * 2f),
                    cornerRadius = raioBarra,
                )
            }
        }
    }
}

@Composable
private fun SecaoCaneta(estado: EstadoApp, tokens: TokensVisual) {
    Column {
        TituloSecao(
            texto = "Caneta (Focus Pen)",
            tokens = tokens,
            icone = { IconeCanetaStylus(Modifier.size(16.dp)) },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(tokens.raioPainel),
            color = tokens.superficieCard,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                val botoes = listOf(
                    BotoesCaneta.Botao.PRIMARIO to "Botão de baixo",
                    BotoesCaneta.Botao.SECUNDARIO to "Botão de cima",
                    BotoesCaneta.Botao.TERCEIRO to "Botão curto (3)",
                )
                botoes.forEachIndexed { i, (botao, nome) ->
                    if (i > 0) {
                        HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
                    }
                    val atalho = estado.atalhosCaneta.de(botao)
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(nome, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tokens.textoPrincipal)
                        LinhaAtalho("Clique", atalho.clique, AcaoBotao.PARA_CLIQUE, tokens) {
                            estado.escolherAtalho(botao, atalho.copy(clique = it))
                        }
                        LinhaAtalho("Segurar", atalho.segurar, AcaoBotao.PARA_SEGURAR, tokens) {
                            estado.escolherAtalho(botao, atalho.copy(segurar = it))
                        }
                    }
                }
                AnimatedVisibility(visible = !estado.atalhosCaneta.ehPadrao) {
                    Column {
                        HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            FilledTonalButton(
                                onClick = { estado.restaurarAtalhosPadrao() },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = tokens.containerAcento,
                                    contentColor = tokens.acento,
                                ),
                            ) {
                                Text("Restaurar o padrão", fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Clique"/"Segurar" e a ação escolhida, que abre a lista de ações ao tocar. */
@Composable
private fun LinhaAtalho(
    gatilho: String,
    acao: AcaoBotao,
    opcoes: List<AcaoBotao>,
    tokens: TokensVisual,
    aoEscolher: (AcaoBotao) -> Unit,
) {
    var aberto by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val formaPilula = RoundedCornerShape(50)
        Box(
            modifier = Modifier
                .clip(formaPilula)
                .background(tokens.superficiePainel, formaPilula)
                .padding(horizontal = 9.dp, vertical = 3.dp),
        ) {
            Text(gatilho, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tokens.textoPrincipal)
        }
        Spacer(Modifier.weight(1f))
        Box {
            val forma = RoundedCornerShape(tokens.raioBotao)
            Row(
                modifier = Modifier
                    .clip(forma)
                    .background(if (aberto) tokens.containerAcento else tokens.superficiePainel, forma)
                    .selectable(selected = aberto, role = Role.DropdownList, onClick = { aberto = true })
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = acao.rotulo,
                    fontSize = 13.sp,
                    color = if (acao == AcaoBotao.NADA) tokens.textoSecundario else tokens.textoPrincipal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                    IconeChevron(aberta = aberto)
                }
            }
            DropdownMenu(
                expanded = aberto,
                onDismissRequest = { aberto = false },
                shape = RoundedCornerShape(tokens.raioPainel),
                containerColor = tokens.superficiePainel,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                tonalElevation = 0.dp,
                shadowElevation = tokens.elevacaoFlutuante,
            ) {
                for (op in opcoes) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                op.rotulo,
                                fontSize = 14.sp,
                                fontWeight = if (op == acao) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (op == acao) tokens.acento else tokens.textoPrincipal,
                            )
                        },
                        trailingIcon = if (op == acao) {
                            { CompositionLocalProvider(LocalContentColor provides tokens.acento) { IconeCheck() } }
                        } else {
                            null
                        },
                        onClick = {
                            aberto = false
                            aoEscolher(op)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SecaoDiagnostico(
    estado: EstadoApp,
    acoes: AcoesCanvas,
    tokens: TokensVisual,
    aoFechar: () -> Unit,
) {
    Column {
        TituloSecao(
            texto = "Diagnóstico",
            tokens = tokens,
            icone = { IconeDiagnostico(Modifier.size(16.dp)) },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(tokens.raioPainel),
            color = tokens.superficieCard,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                LinhaInterruptor(
                    texto = "Modo diagnóstico",
                    ligado = estado.diagnostico,
                    tokens = tokens,
                ) { estado.escolherDiagnostico(it) }

                AnimatedVisibility(visible = estado.diagnostico) {
                    FilledTonalButton(
                        onClick = {
                            acoes.gerarTracosDeTeste(2000)
                            aoFechar() // fecha para visualizar os traços no caderno
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 10.dp),
                        shape = RoundedCornerShape(tokens.raioBotao),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = tokens.containerAcento,
                            contentColor = tokens.sobreContainerAcento,
                        ),
                    ) {
                        Text("Gerar 2000 traços de teste")
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaInterruptor(
    texto: String,
    ligado: Boolean,
    tokens: TokensVisual,
    aoMudar: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = ligado, role = Role.Switch, onValueChange = aoMudar),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = texto,
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            color = tokens.textoPrincipal,
        )
        Switch(
            checked = ligado,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tokens.sobreAcento,
                checkedTrackColor = tokens.acento,
                uncheckedThumbColor = tokens.textoSecundario,
                uncheckedTrackColor = tokens.superficiePainel,
                uncheckedBorderColor = tokens.bordaForte,
            ),
        )
    }
}

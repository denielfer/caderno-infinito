package br.caderno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** O que o painel mostra de uma camada. */
data class InfoCamada(
    val id: String,
    val nome: String,
    val oculta: Boolean,
    val travada: Boolean,
    val opacidade: Float,
    val miniatura: ImageBitmap?,
)

/** Estado do painel de camadas (lido pelo Compose; a MainActivity atualiza a partir do canvas). */
class EstadoCamadas(recolhido: Boolean) {
    /** De baixo para cima, como no caderno. */
    var lista by mutableStateOf<List<InfoCamada>>(emptyList())
    var ativa by mutableStateOf("")

    /** Empurrado para a direita: só a alcinha na borda. */
    var recolhido by mutableStateOf(recolhido)

    /** Pedido de apagar uma camada com conteúdo: (camada, quantos itens). */
    var confirmarApagar by mutableStateOf<Pair<InfoCamada, Int>?>(null)

    /** Escolhendo para qual camada levar a seleção. */
    var escolhendoParaSelecao by mutableStateOf(false)
}

interface AcoesCamadas {
    fun escolher(id: String)
    fun criar()
    fun definirOculta(id: String, oculta: Boolean)
    fun definirTravada(id: String, travada: Boolean)
    fun definirOpacidade(id: String, opacidade: Float)
    /** Apagar: pergunta antes se tiver conteúdo. */
    fun pedirApagar(id: String)
    fun apagar(id: String)
    /** [posicao] de baixo para cima (0 = embaixo de todas). */
    fun reordenar(id: String, posicao: Int)
    fun definirRecolhido(recolhido: Boolean)
    fun moverSelecao(id: String)
}

private val ALTURA_LINHA = 52.dp
private val MARGEM = 12.dp

/** Quanto arrastar o cartão para a direita (ou a alcinha para a esquerda) para recolher/abrir. */
private val ARRASTE_MINIMO = 48.dp

/**
 * Cartão flutuante à direita, por cima do canvas: as camadas (a de cima primeiro), cada uma com
 * miniatura, olho e cadeado. Arrastado para a direita, recua e deixa só uma alcinha na borda.
 *
 * Gestos no cartão de uma camada: tocar = ativa; dedo segurando = arrasta para reordenar; caneta
 * segurando = menu (Apagar). No olho: dedo = ocultar/mostrar; caneta = deslizador de opacidade.
 */
@Composable
fun PainelCamadas(estado: EstadoCamadas, acoes: AcoesCamadas) {
    Box(Modifier.padding(vertical = MARGEM), contentAlignment = Alignment.TopEnd) {
        AnimatedVisibility(
            visible = !estado.recolhido,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            CartaoCamadas(estado, acoes)
        }
        if (estado.recolhido) Alcinha(acoes)
    }

    estado.confirmarApagar?.let { (c, n) ->
        DialogoConfirmarApagarCamada(
            nome = c.nome,
            quantos = n,
            aoConfirmar = { estado.confirmarApagar = null; acoes.apagar(c.id) },
            aoCancelar = { estado.confirmarApagar = null },
        )
    }
    if (estado.escolhendoParaSelecao) {
        DialogoMoverParaCamada(
            camadas = estado.lista.asReversed(),
            atual = estado.ativa,
            aoEscolher = { estado.escolhendoParaSelecao = false; acoes.moverSelecao(it) },
            aoCancelar = { estado.escolhendoParaSelecao = false },
        )
    }
}

/** A lingueta na borda direita do painel recolhido: tocar ou puxar para a esquerda abre. */
@Composable
private fun Alcinha(acoes: AcoesCamadas) {
    val tokens = LocalTokensVisual.current
    val minimo = with(LocalDensity.current) { ARRASTE_MINIMO.toPx() }
    var puxado by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .padding(top = 40.dp)
            .size(22.dp, 72.dp)
            // Para o gesto de voltar do sistema não roubar o puxão.
            .systemGestureExclusion()
            .semantics { contentDescription = "Abrir o painel de camadas" }
            .clickable { acoes.definirRecolhido(false) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { d -> puxado += d },
                onDragStarted = { puxado = 0f },
                onDragStopped = { v -> if (-puxado > minimo / 2 || v < -600f) acoes.definirRecolhido(false); puxado = 0f },
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            Modifier
                .padding(end = 3.dp)
                .size(5.dp, 48.dp)
                .clip(RoundedCornerShape(50))
                .background(tokens.textoSecundario.copy(alpha = 0.55f)),
        )
    }
}

@Composable
private fun CartaoCamadas(estado: EstadoCamadas, acoes: AcoesCamadas) {
    val tokens = LocalTokensVisual.current
    val densidade = LocalDensity.current
    val alturaPx = with(densidade) { ALTURA_LINHA.toPx() }
    val minimo = with(densidade) { ARRASTE_MINIMO.toPx() }
    val escopo = rememberCoroutineScope()
    // Arraste do cartão para a direita (só para a direita).
    val empurrado = remember { Animatable(0f) }

    // A de cima primeiro, como nos programas de desenho.
    val exibidas = estado.lista.asReversed()
    var arrastando by remember { mutableStateOf<String?>(null) }
    var deslocamento by remember { mutableFloatStateOf(0f) }
    var opacidadeDe by remember { mutableStateOf<String?>(null) }
    var menuDe by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(tokens.raioPainel),
        color = tokens.superficiePainel,
        contentColor = tokens.textoPrincipal,
        shadowElevation = tokens.elevacaoFlutuante,
        border = BorderStroke(tokens.larguraBorda, tokens.borda),
        modifier = Modifier
            .padding(start = MARGEM, end = MARGEM, bottom = 4.dp)
            .offset { IntOffset(empurrado.value.roundToInt(), 0) }
            .width(152.dp)
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = arrastando == null,
                state = rememberDraggableState { d -> escopo.launch { empurrado.snapTo(max(0f, empurrado.value + d)) } },
                onDragStopped = { v ->
                    if (empurrado.value > minimo || v > 600f) {
                        acoes.definirRecolhido(true)
                    } else {
                        empurrado.animateTo(0f)
                    }
                },
            ),
    ) {
        Column {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState(), enabled = arrastando == null)
                    .padding(vertical = 4.dp),
            ) {
                exibidas.forEachIndexed { i, c ->
                    val sendoArrastada = arrastando == c.id
                    // As outras abrem espaço para a que está sendo arrastada.
                    val alvo = if (arrastando != null) {
                        val origem = exibidas.indexOfFirst { it.id == arrastando }
                        val destino = (origem + (deslocamento / alturaPx).roundToInt()).coerceIn(0, exibidas.size - 1)
                        when {
                            sendoArrastada -> deslocamento
                            i in (origem + 1)..destino -> -alturaPx
                            i in destino until origem -> alturaPx
                            else -> 0f
                        }
                    } else 0f
                    val ty by animateFloatAsState(alvo, label = "linhaCamada", animationSpec = if (sendoArrastada) snap() else spring())
                    CartaoCamada(
                        c = c,
                        ativa = c.id == estado.ativa,
                        sendoArrastada = sendoArrastada,
                        acoes = acoes,
                        aoAbrirOpacidade = { opacidadeDe = c.id },
                        aoAbrirMenu = { menuDe = c.id },
                        aoArrastar = { fase, dy ->
                            when (fase) {
                                FaseArraste.COMECO -> { arrastando = c.id; deslocamento = 0f }
                                FaseArraste.MEIO -> deslocamento += dy
                                FaseArraste.FIM -> {
                                    val origem = exibidas.indexOfFirst { it.id == c.id }
                                    val destino = (origem + (deslocamento / alturaPx).roundToInt()).coerceIn(0, exibidas.size - 1)
                                    arrastando = null
                                    deslocamento = 0f
                                    // Na lista exibida a de cima é a 0; no caderno, a 0 é a de baixo.
                                    if (origem >= 0 && destino != origem) acoes.reordenar(c.id, exibidas.size - 1 - destino)
                                }
                            }
                        },
                        modifier = Modifier
                            .zIndex(if (sendoArrastada) 1f else 0f)
                            .graphicsLayer { translationY = ty },
                        popups = {
                            if (opacidadeDe == c.id) {
                                PopupOpacidade(c, acoes, aoFechar = { opacidadeDe = null })
                            }
                            if (menuDe == c.id) {
                                PopupMenuCamada(
                                    podeApagar = exibidas.size > 1,
                                    aoApagar = { menuDe = null; acoes.pedirApagar(c.id) },
                                    aoFechar = { menuDe = null },
                                )
                            }
                        },
                    )
                }
                // Embaixo das camadas: o cartão de criar uma nova.
                CartaoNovaCamada(aoTocar = { acoes.criar() })
            }
        }
    }
}

/** Cartão do tamanho dos de camada, só com o +, contorno tracejado. */
@Composable
private fun CartaoNovaCamada(aoTocar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    val cor = tokens.textoSecundario
    Box(
        Modifier
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .fillMaxWidth()
            .height(ALTURA_LINHA - 6.dp)
            .clip(forma)
            .clickable(onClick = aoTocar)
            .semantics { contentDescription = "Nova camada" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val l = 1.4.dp.toPx()
            val raio = tokens.raioBotao.toPx()
            drawRoundRect(
                color = cor.copy(alpha = 0.45f),
                topLeft = Offset(l / 2, l / 2),
                size = Size(size.width - l, size.height - l),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(raio),
                style = Stroke(l, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
            )
        }
        CompositionLocalProvider(LocalContentColor provides cor) { IconeMais(Modifier.size(20.dp)) }
    }
}

private enum class FaseArraste { COMECO, MEIO, FIM }

private fun PointerInputChange.ehCaneta() = type == PointerType.Stylus || type == PointerType.Eraser

@Composable
private fun CartaoCamada(
    c: InfoCamada,
    ativa: Boolean,
    sendoArrastada: Boolean,
    acoes: AcoesCamadas,
    aoAbrirOpacidade: () -> Unit,
    aoAbrirMenu: () -> Unit,
    aoArrastar: (FaseArraste, Float) -> Unit,
    modifier: Modifier,
    popups: @Composable () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    val tatil = LocalHapticFeedback.current
    val fundo by animateColorAsState(
        when {
            sendoArrastada -> tokens.superficiePainel
            ativa -> tokens.containerAcento
            else -> Color.Transparent
        },
        label = "fundoCamada",
    )
    Box(modifier) {
        Row(
            Modifier
                .padding(horizontal = 6.dp, vertical = 3.dp)
                .height(ALTURA_LINHA - 6.dp)
                .graphicsLayer {
                    if (sendoArrastada) { scaleX = 1.04f; scaleY = 1.04f; shadowElevation = 12f; shape = forma; clip = true }
                }
                .clip(forma)
                .background(fundo, forma)
                .semantics {
                    contentDescription = "Camada ${c.nome}" + if (ativa) " (ativa)" else ""
                    onClick { acoes.escolher(c.id); true }
                    onLongClick("Opções da camada") { aoAbrirMenu(); true }
                }
                .pointerInput(c.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Já tratado pelo olho ou pelo cadeado.
                        if (down.isConsumed) return@awaitEachGesture
                        val caneta = down.ehCaneta()
                        var toque = false
                        var cancelou = false
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                if (ch == null) { cancelou = true; break }
                                if (ch.changedToUp()) { toque = !ch.isConsumed; if (toque) ch.consume(); break }
                                // Rolagem da lista ou arraste do cartão levaram o gesto.
                                if (ch.isConsumed || (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    cancelou = true
                                    break
                                }
                            }
                        }
                        when {
                            toque -> acoes.escolher(c.id)
                            cancelou -> Unit
                            caneta -> {
                                tatil.performHapticFeedback(HapticFeedbackType.LongPress)
                                aoAbrirMenu()
                                // Engole o resto (até soltar).
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    ev.changes.forEach { it.consume() }
                                    if (ev.changes.none { it.pressed }) break
                                }
                            }
                            else -> {
                                tatil.performHapticFeedback(HapticFeedbackType.LongPress)
                                aoArrastar(FaseArraste.COMECO, 0f)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id }
                                    if (ch == null || !ch.pressed) break
                                    aoArrastar(FaseArraste.MEIO, ch.positionChange().y)
                                    ch.consume()
                                }
                                aoArrastar(FaseArraste.FIM, 0f)
                            }
                        }
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(4.dp))
            Miniatura(c, ativa, Modifier.size(56.dp, 40.dp))
            Spacer(Modifier.width(2.dp))
            BotaoCanetaOuDedo(
                descricao = if (c.oculta) "Mostrar ${c.nome}" else "Ocultar ${c.nome}",
                aoDedo = { acoes.definirOculta(c.id, !c.oculta) },
                aoCaneta = aoAbrirOpacidade,
            ) {
                IconeOlho(aberto = !c.oculta, opacidade = c.opacidade)
            }
            BotaoCanetaOuDedo(
                descricao = if (c.travada) "Destravar ${c.nome}" else "Travar ${c.nome}",
                aoDedo = { acoes.definirTravada(c.id, !c.travada) },
                aoCaneta = { acoes.definirTravada(c.id, !c.travada) },
            ) {
                IconeCadeado(fechado = c.travada, destaque = c.travada)
            }
        }
        popups()
    }
}

/** Botão de ícone que sabe se foi tocado pela caneta ou pelo dedo (e consome o toque). */
@Composable
private fun BotaoCanetaOuDedo(descricao: String, aoDedo: () -> Unit, aoCaneta: () -> Unit, conteudo: @Composable () -> Unit) {
    val tokens = LocalTokensVisual.current
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(50))
            .semantics { contentDescription = descricao; onClick { aoDedo(); true } }
            .pointerInput(descricao) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val caneta = down.ehCaneta()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        ch.consume()
                        if (!ch.pressed) {
                            val dentro = ch.position.x in 0f..size.width.toFloat() && ch.position.y in 0f..size.height.toFloat()
                            if (dentro) { if (caneta) aoCaneta() else aoDedo() }
                            break
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) { conteudo() }
    }
}

/** Põe o popup à esquerda da âncora, centrado na altura dela, sem sair da janela. */
private class AEsquerda(private val folga: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.left - popupContentSize.width - folga).coerceAtLeast(0)
        val y = (anchorBounds.center.y - popupContentSize.height / 2)
            .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}

@Composable
private fun SuperficiePopup(conteudo: @Composable () -> Unit) {
    val tokens = LocalTokensVisual.current
    Surface(
        shape = RoundedCornerShape(tokens.raioPainel),
        color = tokens.superficiePainel,
        contentColor = tokens.textoPrincipal,
        shadowElevation = tokens.elevacaoFlutuante,
        border = BorderStroke(tokens.larguraBorda, tokens.borda),
    ) { conteudo() }
}

/** O deslizador de opacidade, ao lado do cartão da camada. Muda ao vivo, de 5 em 5%. */
@Composable
private fun PopupOpacidade(c: InfoCamada, acoes: AcoesCamadas, aoFechar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val folga = with(LocalDensity.current) { 8.dp.roundToPx() }
    var valor by remember(c.id) { mutableFloatStateOf(c.opacidade) }
    Popup(
        popupPositionProvider = remember(folga) { AEsquerda(folga) },
        onDismissRequest = aoFechar,
        properties = PopupProperties(focusable = true),
    ) {
        SuperficiePopup {
            Row(
                Modifier.width(260.dp).padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${(valor * 100f).roundToInt()}%",
                    fontSize = 14.sp,
                    color = tokens.textoPrincipal,
                    modifier = Modifier.width(44.dp),
                )
                Slider(
                    value = valor,
                    onValueChange = {
                        val v = (it * 20f).roundToInt() / 20f
                        if (v != valor) { valor = v; acoes.definirOpacidade(c.id, v) }
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = tokens.acento,
                        activeTrackColor = tokens.acento,
                        inactiveTrackColor = tokens.borda,
                    ),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Opacidade da camada ${c.nome}" },
                )
            }
        }
    }
}

/** O menu da caneta segurando no cartão. Por enquanto só Apagar. */
@Composable
private fun PopupMenuCamada(podeApagar: Boolean, aoApagar: () -> Unit, aoFechar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val folga = with(LocalDensity.current) { 8.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(folga) { AEsquerda(folga) },
        onDismissRequest = aoFechar,
        properties = PopupProperties(focusable = true),
    ) {
        SuperficiePopup {
            Column(Modifier.width(184.dp).padding(vertical = 6.dp)) {
                Text(
                    "Apagar camada",
                    color = if (podeApagar) tokens.perigo else tokens.textoSecundario,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = podeApagar, onClick = aoApagar)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/** A miniatura sobre um papel quadriculado claro (para o transparente aparecer). */
@Composable
private fun Miniatura(c: InfoCamada, ativa: Boolean, modifier: Modifier) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(6.dp)
    val alfa = if (c.oculta) 0.35f else 1f
    Box(
        modifier
            .clip(forma)
            .background(Color.White, forma)
            .border(if (ativa) 2.dp else tokens.larguraBorda, if (ativa) tokens.acento else tokens.borda, forma),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val lado = 6.dp.toPx()
            val cinza = Color(0xFFEDEFF2)
            var y = 0f
            var linha = 0
            while (y < size.height) {
                var x = if (linha % 2 == 0) 0f else lado
                while (x < size.width) {
                    drawRect(cinza, Offset(x, y), Size(lado, lado))
                    x += 2 * lado
                }
                y += lado
                linha++
            }
        }
        c.miniatura?.let {
            Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = alfa })
        }
    }
}

@Composable
private fun IconeMais(modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val s = Stroke(2.2f * u, cap = StrokeCap.Round)
        drawLine(cor, Offset(12f * u, 5f * u), Offset(12f * u, 19f * u), s.width, StrokeCap.Round)
        drawLine(cor, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), s.width, StrokeCap.Round)
    }
}

@Composable
private fun IconeOlho(aberto: Boolean, opacidade: Float = 1f, modifier: Modifier = Modifier.size(18.dp)) {
    val cor = LocalContentColor.current.copy(alpha = if (aberto) 0.85f else 0.45f)
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(2.5f * u, 12f * u)
            quadraticTo(12f * u, 2.5f * u, 21.5f * u, 12f * u)
            quadraticTo(12f * u, 21.5f * u, 2.5f * u, 12f * u)
            close()
        }
        drawPath(p, cor, style = traco)
        drawCircle(cor, 3.2f * u, Offset(12f * u, 12f * u), style = traco)
        // A pupila cheia na opacidade da camada.
        if (aberto) drawCircle(cor.copy(alpha = cor.alpha * opacidade), 3.2f * u, Offset(12f * u, 12f * u))
        if (!aberto) drawLine(cor, Offset(4f * u, 20f * u), Offset(20f * u, 4f * u), 1.8f * u, StrokeCap.Round)
    }
}

@Composable
private fun IconeCadeado(fechado: Boolean, destaque: Boolean, modifier: Modifier = Modifier.size(18.dp)) {
    val tokens = LocalTokensVisual.current
    val cor = if (destaque) tokens.acento else LocalContentColor.current.copy(alpha = 0.45f)
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val traco = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(cor, Offset(5f * u, 11f * u), Size(14f * u, 10f * u), androidx.compose.ui.geometry.CornerRadius(2f * u), style = traco)
        if (fechado) drawRoundRect(cor.copy(alpha = 0.18f), Offset(5f * u, 11f * u), Size(14f * u, 10f * u), androidx.compose.ui.geometry.CornerRadius(2f * u))
        val arco = Path().apply {
            moveTo(8f * u, 11f * u)
            lineTo(8f * u, 7.5f * u)
            quadraticTo(8f * u, 3.5f * u, 12f * u, 3.5f * u)
            quadraticTo(16f * u, 3.5f * u, 16f * u, 7.5f * u)
            if (fechado) lineTo(16f * u, 11f * u) else lineTo(16f * u, 8.5f * u)
        }
        drawPath(arco, cor, style = traco)
    }
}

@Composable
private fun DialogoConfirmarApagarCamada(nome: String, quantos: Int, aoConfirmar: () -> Unit, aoCancelar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    Dialog(onDismissRequest = aoCancelar) {
        ConteudoDialogoAnimado {
            Surface(
                shape = RoundedCornerShape(tokens.raioDialogo),
                color = tokens.superficiePainel,
                contentColor = tokens.textoPrincipal,
                shadowElevation = tokens.elevacaoFlutuante,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                modifier = Modifier.widthIn(min = 300.dp, max = 420.dp),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Apagar a camada \"$nome\"?", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (quantos == 1) "O item que está nela vai junto." else "Os $quantos itens que estão nela vão junto.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textoSecundario,
                    )
                    Text("Dá para trazer de volta com Desfazer.", style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = aoCancelar) { Text("Cancelar", color = tokens.textoSecundario) }
                        Button(
                            onClick = aoConfirmar,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.perigo, contentColor = Color.White),
                        ) { Text("Apagar") }
                    }
                }
            }
        }
    }
}

/** Para qual camada levar a seleção ([camadas]: a de cima primeiro). */
@Composable
private fun DialogoMoverParaCamada(camadas: List<InfoCamada>, atual: String, aoEscolher: (String) -> Unit, aoCancelar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    Dialog(onDismissRequest = aoCancelar) {
        ConteudoDialogoAnimado {
            Surface(
                shape = RoundedCornerShape(tokens.raioDialogo),
                color = tokens.superficiePainel,
                contentColor = tokens.textoPrincipal,
                shadowElevation = tokens.elevacaoFlutuante,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                modifier = Modifier.widthIn(min = 300.dp, max = 420.dp),
            ) {
                Column(Modifier.padding(vertical = 18.dp)) {
                    Text("Levar para a camada", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        for (c in camadas) {
                            val ehAtual = c.id == atual
                            val pode = !ehAtual && !c.travada
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = pode) { aoEscolher(c.id) }
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Miniatura(c, false, Modifier.size(52.dp, 38.dp))
                                Text(
                                    c.nome,
                                    color = if (pode) tokens.textoPrincipal else tokens.textoSecundario,
                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                when {
                                    ehAtual -> Text("atual", fontSize = 12.sp, color = tokens.textoSecundario)
                                    c.travada -> IconeCadeado(fechado = true, destaque = false)
                                    c.oculta -> CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) { IconeOlho(aberto = false) }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = aoCancelar) { Text("Cancelar", color = tokens.textoSecundario) }
                    }
                }
            }
        }
    }
}

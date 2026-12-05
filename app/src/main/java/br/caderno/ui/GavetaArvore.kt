package br.caderno.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.caderno.modelo.Arvore
import br.caderno.modelo.No
import br.caderno.modelo.TipoNo
import kotlin.math.roundToInt

/** O que a gaveta mostra; a Activity preenche e a Compose observa. */
class EstadoGaveta {
    var aberta by mutableStateOf(false)
    var arvore by mutableStateOf(Arvore(emptyMap()))
    var carregada by mutableStateOf(false)
    var cadernoAtual by mutableStateOf<String?>(null)
    var vendoLixeira by mutableStateOf(false)
    var pastasAbertas by mutableStateOf<Set<String>>(emptySet())

    /** Última edição de cada caderno (ms), lida do disco ao abrir a gaveta. */
    var editadoEm by mutableStateOf<Map<String, Long>>(emptyMap())
}

/** O que a gaveta pede à Activity. */
interface AcoesArvore {
    fun abrirCaderno(id: String)
    fun novoCaderno(mae: String?)
    fun novaPasta(mae: String?, nome: String)
    fun renomear(id: String, nome: String)
    fun mover(id: String, destino: String?)
    fun paraLixeira(id: String)
    fun restaurar(id: String)
    fun apagarDeVez(id: String)
    fun esvaziarLixeira()
    fun alternarPasta(id: String)
    fun fechar()
}

/** Resultado de uma busca na árvore de pastas e cadernos ativos. */
internal data class ResultadoBusca(val no: No, val caminhoPasta: String?)

/** Filtra os nós ativos da [arvore] cujo nome contém [consulta], ordenados como na árvore. */
internal fun filtrarArvore(arvore: Arvore, consulta: String): List<ResultadoBusca> {
    val termo = consulta.trim()
    if (termo.isEmpty()) return emptyList()
    return arvore.nos.values
        .asSequence()
        .filter { arvore.ativo(it.id) && it.nome.contains(termo, ignoreCase = true) }
        .sortedWith(Arvore.ORDEM)
        .map { no ->
            val caminho = arvore.caminho(no.id)
            ResultadoBusca(
                no = no,
                caminhoPasta = if (caminho.isEmpty()) null else caminho.joinToString(" / ") { it.nome },
            )
        }
        .toList()
}

/** Uma linha da árvore já achatada, com o nível de recuo. */
private data class Linha(val no: No, val nivel: Int)

private sealed class Dialogo {
    data class Renomear(val no: No) : Dialogo()
    data class NovaPasta(val mae: String?) : Dialogo()
    data class MoverPara(val no: No) : Dialogo()
    data class ApagarDeVez(val no: No) : Dialogo()
    data object Esvaziar : Dialogo()
}

/** Onde soltar um item arrastado: dentro de [pasta] (null = raiz). */
private data class Destino(val pasta: String?)

private fun linhasVisiveis(a: Arvore, abertas: Set<String>): List<Linha> {
    val saida = ArrayList<Linha>()
    fun visitar(mae: String?, nivel: Int) {
        for (n in a.filhos(mae)) {
            saida += Linha(n, nivel)
            if (n.tipo == TipoNo.PASTA && n.id in abertas) visitar(n.id, nivel + 1)
        }
    }
    visitar(null, 0)
    return saida
}

/**
 * Gaveta da árvore, por cima do canvas, entrando pela esquerda. Ocupa a tela toda (o resto é
 * um véu que fecha ao tocar). [aoSumir] avisa quando terminou de fechar, para a Activity
 * esconder a View e devolver os eventos ao canvas.
 */
@Composable
fun GavetaArvore(estado: EstadoGaveta, acoes: AcoesArvore, aoSumir: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val transicao = remember { MutableTransitionState(false) }
    transicao.targetState = estado.aberta
    LaunchedEffect(transicao.isIdle, transicao.currentState) {
        if (transicao.isIdle && !transicao.currentState) aoSumir()
    }

    var dialogo by remember { mutableStateOf<Dialogo?>(null) }
    var arrastando by remember { mutableStateOf<No?>(null) }
    var posDedo by remember { mutableStateOf(Offset.Zero) }
    val alvos = remember { HashMap<String, Pair<Rect, Destino>>() }

    // Lido sempre do estado atual (as funções de arrasto vivem mais que uma composição).
    fun destinoValido(): Destino? {
        val n = arrastando ?: return null
        val d = alvos.values.firstOrNull { it.first.contains(posDedo) }?.second ?: return null
        return d.takeIf { estado.arvore.podeMover(n.id, it.pasta) }
    }
    val destinoAtual = destinoValido()

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            transicao,
            enter = fadeIn(tween(CadernoMotion.duracaoGavetaMs)),
            exit = fadeOut(tween(CadernoMotion.duracaoGavetaMs)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (tokens.escuro) 0.52f else 0.36f))
                    .pointerInput(Unit) { detectTapGestures { acoes.fechar() } },
            )
        }
        AnimatedVisibility(
            transicao,
            enter = slideInHorizontally(tween(CadernoMotion.duracaoGavetaMs, easing = FastOutSlowInEasing)) { -it },
            exit = slideOutHorizontally(tween(CadernoMotion.duracaoGavetaMs, easing = FastOutSlowInEasing)) { -it },
        ) {
            val formaGaveta = RoundedCornerShape(topEnd = tokens.raioGaveta, bottomEnd = tokens.raioGaveta)
            Surface(
                Modifier.fillMaxHeight().width(368.dp),
                shape = formaGaveta,
                color = tokens.superficieGaveta,
                contentColor = tokens.textoPrincipal,
                shadowElevation = 12.dp,
            ) {
                Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                        AnimatedContent(
                            targetState = estado.vendoLixeira,
                            transitionSpec = {
                                if (targetState) {
                                    (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(200)))
                                        .togetherWith(slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(160)))
                                } else {
                                    (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(200)))
                                        .togetherWith(slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(160)))
                                }
                            },
                            label = "painelGaveta",
                        ) { vendoLixeira ->
                            if (vendoLixeira) {
                                PainelLixeira(estado, acoes, abrirDialogo = { dialogo = it })
                            } else {
                                PainelArvore(
                                    estado = estado,
                                    acoes = acoes,
                                    abrirDialogo = { dialogo = it },
                                    alvos = alvos,
                                    destinoAtual = destinoAtual,
                                    arrastando = arrastando,
                                    aoComecarArrasto = { n, p -> arrastando = n; posDedo = p },
                                    aoArrastar = { d -> posDedo += d },
                                    aoSoltar = {
                                        val n = arrastando
                                        val d = destinoValido()
                                        arrastando = null
                                        if (n != null && d != null) acoes.mover(n.id, d.pasta)
                                    },
                                    aoCancelarArrasto = { arrastando = null },
                                )
                            }
                        }
                    }
                    // Borda direita sutil separando a gaveta do canvas.
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(tokens.larguraBorda)
                            .background(tokens.borda),
                    )
                }
            }
        }

        // O item arrastado acompanha o dedo, um pouco acima para não ficar escondido.
        arrastando?.let { n ->
            val dx = with(LocalDensity.current) { 16.dp.toPx() }
            val dy = with(LocalDensity.current) { 40.dp.toPx() }
            val formaFantasma = RoundedCornerShape(tokens.raioBotao)
            val escalaArrasto by animateFloatAsState(1.04f, CadernoMotion.molaSuave, label = "escalaArrasto")
            val inclinaArrasto by animateFloatAsState(-1.5f, CadernoMotion.molaSuave, label = "inclinaArrasto")
            Row(
                Modifier
                    .offset { IntOffset((posDedo.x + dx).roundToInt(), (posDedo.y - dy).roundToInt()) }
                    .graphicsLayer {
                        scaleX = escalaArrasto
                        scaleY = escalaArrasto
                        rotationZ = inclinaArrasto
                    }
                    .shadow(12.dp, formaFantasma)
                    .clip(formaFantasma)
                    .background(tokens.superficiePainel)
                    .border(tokens.larguraBorda, tokens.bordaForte, formaFantasma)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                    if (n.tipo == TipoNo.PASTA) {
                        IconePasta(aberta = false)
                    } else {
                        IconeCaderno(destaque = n.id == estado.cadernoAtual)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        n.nome,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.textoPrincipal,
                    )
                }
            }
        }
    }

    when (val d = dialogo) {
        null -> {}
        is Dialogo.Renomear -> DialogoNome(
            titulo = "Renomear",
            inicial = d.no.nome,
            botao = "Renomear",
            tipo = d.no.tipo,
            fechar = { dialogo = null },
        ) { acoes.renomear(d.no.id, it) }
        is Dialogo.NovaPasta -> DialogoNome(
            titulo = "Nova pasta",
            inicial = "Nova pasta",
            botao = "Criar",
            tipo = TipoNo.PASTA,
            fechar = { dialogo = null },
        ) { acoes.novaPasta(d.mae, it) }
        is Dialogo.MoverPara -> DialogoMover(estado.arvore, d.no, { dialogo = null }) { acoes.mover(d.no.id, it) }
        is Dialogo.ApagarDeVez -> DialogoConfirmar(
            titulo = "Apagar de vez?",
            texto = "\"${d.no.nome}\"" + (if (d.no.tipo == TipoNo.PASTA) " e tudo o que está dentro" else "") +
                " vai ser apagado. Isso não pode ser desfeito.",
            botao = "Apagar",
            fechar = { dialogo = null },
        ) { acoes.apagarDeVez(d.no.id) }
        Dialogo.Esvaziar -> DialogoConfirmar(
            titulo = "Esvaziar a Lixeira?",
            texto = "Tudo o que está na Lixeira vai ser apagado. Isso não pode ser desfeito.",
            botao = "Esvaziar",
            fechar = { dialogo = null },
        ) { acoes.esvaziarLixeira() }
    }
}

@Composable
private fun PainelArvore(
    estado: EstadoGaveta,
    acoes: AcoesArvore,
    abrirDialogo: (Dialogo) -> Unit,
    alvos: HashMap<String, Pair<Rect, Destino>>,
    destinoAtual: Destino?,
    arrastando: No?,
    aoComecarArrasto: (No, Offset) -> Unit,
    aoArrastar: (Offset) -> Unit,
    aoSoltar: () -> Unit,
    aoCancelarArrasto: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val a = estado.arvore
    val linhas = linhasVisiveis(a, estado.pastasAbertas)
    val totalCadernos = a.cadernosAtivos().size
    val agora = remember(estado.editadoEm) { System.currentTimeMillis() }
    var busca by remember { mutableStateOf("") }
    val emBusca = busca.trim().isNotEmpty()
    val resultadosBusca = remember(a, busca) { filtrarArvore(a, busca) }

    Column(Modifier.fillMaxSize()) {
        // Cabeçalho: soltar um item aqui o leva para a raiz.
        val raizDestacada = arrastando != null && destinoAtual == Destino(null)
        val formaRaiz = RoundedCornerShape(tokens.raioBotao)
        val fundoRaiz by animateColorAsState(
            if (raizDestacada) tokens.containerAcento else tokens.superficieCard,
            label = "fundoRaiz",
        )
        val bordaRaiz by animateColorAsState(
            if (raizDestacada) tokens.acento else tokens.bordaForte,
            label = "bordaRaiz",
        )
        val interactionFechar = remember { MutableInteractionSource() }
        Column(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { alvos[CHAVE_RAIZ] = it.boundsInRoot() to Destino(null) }
                .then(
                    if (arrastando != null) {
                        Modifier
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .clip(formaRaiz)
                            .background(fundoRaiz)
                            .border(
                                width = if (raizDestacada) 1.5.dp else tokens.larguraBorda,
                                color = bordaRaiz,
                                shape = formaRaiz,
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    } else {
                        Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp)
                    },
                ),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cadernos",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textoPrincipal,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tokens.superficieCard)
                        .border(tokens.larguraBorda, tokens.borda, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = totalCadernos,
                        transitionSpec = {
                            (slideInVertically { -it / 2 } + fadeIn(tween(160)))
                                .togetherWith(slideOutVertically { it / 2 } + fadeOut(tween(120)))
                        },
                        label = "totalCadernos",
                    ) { qtd ->
                        Text(
                            qtd.toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                            color = tokens.textoSecundario,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .escalaPressionado(interactionFechar, 0.9f)
                        .size(38.dp)
                        .clip(RoundedCornerShape(tokens.raioBotao))
                        .clickable(interactionSource = interactionFechar, indication = null, onClick = acoes::fechar)
                        .semantics { contentDescription = "Fechar gaveta" },
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                        IconeFechar(Modifier.size(18.dp))
                    }
                }
            }
            if (arrastando != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Soltar aqui para mover para o início",
                    fontSize = 12.sp,
                    fontWeight = if (raizDestacada) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (raizDestacada) tokens.sobreContainerAcento else tokens.textoSecundario,
                )
            }
        }

        // Campo de busca.
        val formaBusca = RoundedCornerShape(tokens.raioBotao)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .heightIn(min = 42.dp)
                .clip(formaBusca)
                .background(tokens.superficieCard)
                .border(tokens.larguraBorda, tokens.borda, formaBusca)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                IconeBuscar(Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (busca.isEmpty()) {
                    Text(
                        "Buscar cadernos e pastas…",
                        fontSize = 14.sp,
                        color = tokens.textoSecundario,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = busca,
                    onValueChange = { busca = it },
                    singleLine = true,
                    textStyle = TextStyle(color = tokens.textoPrincipal, fontSize = 14.sp),
                    cursorBrush = SolidColor(tokens.acento),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (busca.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { busca = "" }
                        .semantics { contentDescription = "Limpar busca" },
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                        IconeFechar(Modifier.size(14.dp))
                    }
                }
            }
        }

        // Barra de criação: + Novo caderno e + Pasta.
        val formaBotao = RoundedCornerShape(tokens.raioBotao)
        val alturaBotao = if (tokens.densidadeCompacta) 38.dp else 42.dp
        val interactionNovoCaderno = remember { MutableInteractionSource() }
        val interactionNovaPasta = remember { MutableInteractionSource() }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .escalaPressionado(interactionNovoCaderno, 0.95f)
                    .weight(1f)
                    .heightIn(min = alturaBotao)
                    .clip(formaBotao)
                    .background(tokens.containerAcento.copy(alpha = if (estado.carregada) 1f else 0.5f))
                    .clickable(
                        interactionSource = interactionNovoCaderno,
                        indication = null,
                        enabled = estado.carregada,
                    ) { acoes.novoCaderno(null) }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.sobreContainerAcento) {
                    IconeMaisCaderno(Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "+ Novo caderno",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.sobreContainerAcento,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                Modifier
                    .escalaPressionado(interactionNovaPasta, 0.95f)
                    .heightIn(min = alturaBotao)
                    .clip(formaBotao)
                    .background(tokens.superficieCard.copy(alpha = if (estado.carregada) 1f else 0.5f))
                    .border(tokens.larguraBorda, tokens.borda, formaBotao)
                    .clickable(
                        interactionSource = interactionNovaPasta,
                        indication = null,
                        enabled = estado.carregada,
                    ) { abrirDialogo(Dialogo.NovaPasta(null)) }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                    IconeMaisPasta(Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "+ Pasta",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.textoPrincipal,
                        maxLines = 1,
                    )
                }
            }
        }

        HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)

        val modoLista = when {
            !estado.carregada -> 0
            emBusca -> 1
            else -> 2
        }
        AnimatedContent(
            targetState = modoLista,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "modoListaGaveta",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { modo ->
            when (modo) {
                0 -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Carregando…", fontSize = 14.sp, color = tokens.textoSecundario)
                }
                1 -> if (resultadosBusca.isEmpty()) {
                    Box(
                        Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmblemaEstadoVazio(
                                corAcento = tokens.acento,
                                corFundo = tokens.superficieCard,
                            ) {
                                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                                    IconeBuscar(Modifier.size(30.dp))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Nenhum resultado para \"${busca.trim()}\"",
                                fontSize = 14.sp,
                                color = tokens.textoSecundario,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 6.dp),
                    ) {
                        items(resultadosBusca, key = { it.no.id }) { res ->
                            val n = res.no
                            val atual = n.id == estado.cadernoAtual
                            val dataEdicao = if (n.tipo == TipoNo.CADERNO) {
                                estado.editadoEm[n.id]?.let { Datas.editado(it, agora) }
                            } else {
                                null
                            }
                            val subtitulo = listOfNotNull(res.caminhoPasta, dataEdicao)
                                .joinToString(" · ")
                                .takeIf { it.isNotEmpty() }
                            LinhaResultadoBusca(
                                no = n,
                                aberta = n.id in estado.pastasAbertas,
                                atual = atual,
                                subtitulo = subtitulo,
                                modifier = Modifier.animateItem(),
                                aoTocar = {
                                    if (n.tipo == TipoNo.PASTA) {
                                        // Expande o caminho até a pasta para deixá-la visível ao limpar a busca.
                                        val idsCaminho = a.caminho(n.id).map { it.id } + n.id
                                        for (pid in idsCaminho) {
                                            if (pid !in estado.pastasAbertas) acoes.alternarPasta(pid)
                                        }
                                        busca = ""
                                    } else {
                                        acoes.abrirCaderno(n.id)
                                    }
                                },
                            )
                        }
                    }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(linhas, key = { it.no.id }) { l ->
                        val n = l.no
                        val destinoDaLinha = Destino(if (n.tipo == TipoNo.PASTA) n.id else a.mae(n.id))
                        DisposableEffect(n.id) { onDispose { alvos.remove(n.id) } }
                        LinhaArvore(
                            no = n,
                            nivel = l.nivel,
                            aberta = n.id in estado.pastasAbertas,
                            atual = n.id == estado.cadernoAtual,
                            destacada = arrastando != null && n.tipo == TipoNo.PASTA && destinoAtual == Destino(n.id),
                            esmaecida = arrastando?.id == n.id,
                            quantidadeFilhos = if (n.tipo == TipoNo.PASTA) a.filhos(n.id).size else 0,
                            subtitulo = if (n.tipo == TipoNo.CADERNO) estado.editadoEm[n.id]?.let { Datas.editado(it, agora) } else null,
                            modifier = Modifier.animateItem(),
                            aoTocar = { if (n.tipo == TipoNo.PASTA) acoes.alternarPasta(n.id) else acoes.abrirCaderno(n.id) },
                            aoPosicionar = { r -> alvos[n.id] = r to destinoDaLinha },
                            aoComecarArrasto = { p -> aoComecarArrasto(n, p) },
                            aoArrastar = aoArrastar,
                            aoSoltar = aoSoltar,
                            aoCancelarArrasto = aoCancelarArrasto,
                        ) { fecharMenu ->
                            if (n.tipo == TipoNo.PASTA) {
                                ItemMenu("Novo caderno aqui", fecharMenu, icone = { IconeMaisCaderno() }) {
                                    acoes.novoCaderno(n.id)
                                }
                                ItemMenu("Nova pasta aqui", fecharMenu, icone = { IconeMaisPasta() }) {
                                    abrirDialogo(Dialogo.NovaPasta(n.id))
                                }
                                HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
                            }
                            ItemMenu("Renomear", fecharMenu, icone = { IconeRenomear() }) {
                                abrirDialogo(Dialogo.Renomear(n))
                            }
                            ItemMenu("Mover para…", fecharMenu, icone = { IconeMover() }) {
                                abrirDialogo(Dialogo.MoverPara(n))
                            }
                            HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
                            ItemMenu(
                                "Mover para a Lixeira",
                                fecharMenu,
                                perigo = true,
                                icone = { IconeLixeira(Modifier.size(18.dp)) },
                            ) {
                                acoes.paraLixeira(n.id)
                            }
                        }
                    }
                    if (linhas.isEmpty()) {
                        item {
                            Box(
                                Modifier.fillParentMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    EmblemaEstadoVazio(
                                        corAcento = tokens.acento,
                                        corFundo = tokens.superficieCard,
                                    ) {
                                        CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                                            IconeCaderno(destaque = true, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text("Nenhum caderno.", fontSize = 14.sp, color = tokens.textoSecundario)
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
        val naLixeira = a.lixeira().size
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { estado.vendoLixeira = true }
                .heightIn(min = 52.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                IconeLixeira(Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "Lixeira",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.textoPrincipal,
                modifier = Modifier.weight(1f),
            )
            if (naLixeira > 0) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tokens.containerPerigo)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = naLixeira,
                        transitionSpec = {
                            (slideInVertically { -it / 2 } + fadeIn(tween(160)))
                                .togetherWith(slideOutVertically { it / 2 } + fadeOut(tween(120)))
                        },
                        label = "qtdLixeira",
                    ) { qtd ->
                        Text(
                            qtd.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                            color = tokens.perigo,
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.indicadorCadernoAtual(ativo: Boolean, cor: Color): Modifier =
    if (!ativo) this else drawBehind {
        val larguraBarra = 3.dp.toPx()
        val recuoY = 6.dp.toPx()
        if (size.height > recuoY * 2) {
            drawRoundRect(
                color = cor,
                topLeft = Offset(0f, recuoY),
                size = Size(larguraBarra, size.height - recuoY * 2),
                cornerRadius = CornerRadius(larguraBarra / 2f, larguraBarra / 2f),
            )
        }
    }

@Composable
private fun LinhaResultadoBusca(
    no: No,
    aberta: Boolean,
    atual: Boolean,
    subtitulo: String?,
    modifier: Modifier = Modifier,
    aoTocar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaLinha = RoundedCornerShape(tokens.raioBotao)
    val fundo = if (atual) tokens.superficieCardAtivo else Color.Transparent
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(formaLinha)
            .background(fundo)
            .indicadorCadernoAtual(atual, tokens.acento)
            .clickable(onClick = aoTocar)
            .heightIn(min = if (subtitulo != null) 54.dp else 44.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (no.tipo == TipoNo.PASTA) {
            IconePasta(aberta = aberta)
        } else {
            IconeCaderno(destaque = atual)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                no.nome,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 14.sp,
                fontWeight = if (atual) FontWeight.SemiBold else FontWeight.Normal,
                color = if (atual) tokens.acento else tokens.textoPrincipal,
            )
            if (subtitulo != null) {
                Text(
                    subtitulo,
                    fontSize = 12.sp,
                    color = tokens.textoSecundario,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LinhaArvore(
    no: No,
    nivel: Int,
    aberta: Boolean,
    atual: Boolean,
    destacada: Boolean,
    esmaecida: Boolean,
    quantidadeFilhos: Int,
    subtitulo: String?,
    modifier: Modifier = Modifier,
    aoTocar: () -> Unit,
    aoPosicionar: (Rect) -> Unit,
    aoComecarArrasto: (Offset) -> Unit,
    aoArrastar: (Offset) -> Unit,
    aoSoltar: () -> Unit,
    aoCancelarArrasto: () -> Unit,
    menu: @Composable (fecharMenu: () -> Unit) -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val comecar by rememberUpdatedState(aoComecarArrasto)
    val arrastar by rememberUpdatedState(aoArrastar)
    val soltar by rememberUpdatedState(aoSoltar)
    val cancelar by rememberUpdatedState(aoCancelarArrasto)
    var origem by remember { mutableStateOf(Offset.Zero) }
    var menuAberto by remember { mutableStateOf(false) }

    val formaLinha = RoundedCornerShape(tokens.raioBotao)
    val fundo by animateColorAsState(
        targetValue = when {
            destacada -> tokens.containerAcento
            atual -> tokens.superficieCardAtivo
            else -> Color.Transparent
        },
        label = "fundoLinhaArvore",
    )
    val alturaMin = when {
        tokens.densidadeCompacta && subtitulo != null -> 48.dp
        tokens.densidadeCompacta -> 40.dp
        subtitulo != null -> 54.dp
        else -> 44.dp
    }

    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(formaLinha)
            .background(fundo)
            .then(
                if (destacada) {
                    Modifier.border(1.dp, tokens.acento, formaLinha)
                } else {
                    Modifier
                },
            )
            .indicadorCadernoAtual(atual && !destacada, tokens.acento)
            .drawBehind {
                if (nivel > 0) {
                    val larguraGuia = 1.dp.toPx()
                    for (i in 0 until nivel) {
                        val x = (20 + 20 * i).dp.toPx()
                        drawLine(
                            color = tokens.borda,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = larguraGuia,
                        )
                    }
                }
            }
            .onGloballyPositioned {
                origem = it.positionInRoot()
                aoPosicionar(it.boundsInRoot())
            }
            .pointerInput(no.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { o -> comecar(origem + o) },
                    onDrag = { mudanca, d ->
                        mudanca.consume()
                        arrastar(d)
                    },
                    onDragEnd = { soltar() },
                    onDragCancel = { cancelar() },
                )
            }
            .clickable(onClick = aoTocar)
            .heightIn(min = alturaMin)
            .padding(start = (12 + 20 * nivel).dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val alfa = if (esmaecida) 0.4f else 1f
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (no.tipo == TipoNo.PASTA) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                    IconeChevron(aberta, alfa)
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        if (no.tipo == TipoNo.PASTA) {
            IconePasta(aberta = aberta, alfa = alfa)
        } else {
            IconeCaderno(destaque = atual, alfa = alfa)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            Text(
                no.nome,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 14.sp,
                fontWeight = when {
                    atual -> FontWeight.SemiBold
                    no.tipo == TipoNo.PASTA -> FontWeight.Medium
                    else -> FontWeight.Normal
                },
                color = (if (atual) tokens.acento else tokens.textoPrincipal).copy(alpha = alfa),
            )
            if (subtitulo != null) {
                Text(
                    subtitulo,
                    fontSize = 12.sp,
                    color = tokens.textoSecundario.copy(alpha = alfa),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (no.tipo == TipoNo.PASTA && quantidadeFilhos > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                quantidadeFilhos.toString(),
                fontSize = 11.sp,
                fontFamily = if (tokens.usarMonoNumeros) FontFamily.Monospace else FontFamily.Default,
                color = tokens.textoSecundario.copy(alpha = alfa),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(tokens.superficieCard.copy(alpha = 0.85f * alfa))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        Box {
            Box(
                Modifier
                    .sizeIn(minWidth = 40.dp, minHeight = 40.dp)
                    .clip(RoundedCornerShape(tokens.raioBotao))
                    .clickable { menuAberto = true },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                    IconeTresPontos()
                }
            }
            DropdownMenu(
                expanded = menuAberto,
                onDismissRequest = { menuAberto = false },
                containerColor = tokens.superficiePainel,
                shape = RoundedCornerShape(tokens.raioPainel),
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
            ) {
                menu { menuAberto = false }
            }
        }
    }
}

@Composable
private fun PainelLixeira(estado: EstadoGaveta, acoes: AcoesArvore, abrirDialogo: (Dialogo) -> Unit) {
    val tokens = LocalTokensVisual.current
    val itens = estado.arvore.lixeira()
    val agora = remember { System.currentTimeMillis() }
    val interactionVoltar = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .escalaPressionado(interactionVoltar, 0.9f)
                    .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                    .clip(RoundedCornerShape(tokens.raioBotao))
                    .clickable(interactionSource = interactionVoltar, indication = null) { estado.vendoLixeira = false }
                    .semantics { contentDescription = "Voltar para cadernos" },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                    IconeVoltar()
                }
            }
            Spacer(Modifier.width(4.dp))
            Text(
                "Lixeira",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textoPrincipal,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { abrirDialogo(Dialogo.Esvaziar) }, enabled = itens.isNotEmpty()) {
                Text(
                    "Esvaziar",
                    color = if (itens.isNotEmpty()) tokens.perigo else tokens.textoSecundario.copy(alpha = 0.45f),
                )
            }
        }
        HorizontalDivider(thickness = tokens.larguraBorda, color = tokens.borda)
        if (itens.isEmpty()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmblemaEstadoVazio(
                        corAcento = tokens.textoSecundario,
                        corFundo = tokens.superficieCard,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                            IconeLixeira(Modifier.size(34.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "A Lixeira está vazia",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.textoPrincipal,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Cadernos e pastas apagados aparecem aqui.",
                        fontSize = 13.sp,
                        color = tokens.textoSecundario,
                    )
                }
            }
        } else {
            val formaCard = RoundedCornerShape(tokens.raioBotao)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(itens, key = { it.id }) { n ->
                    var menuAberto by remember { mutableStateOf(false) }
                    val interactionRestaurar = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clip(formaCard)
                            .background(tokens.superficieCard)
                            .border(tokens.larguraBorda, tokens.borda, formaCard)
                            .heightIn(min = 58.dp)
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (n.tipo == TipoNo.PASTA) {
                            IconePasta(aberta = false)
                        } else {
                            IconeCaderno(destaque = false)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
                            Text(
                                n.nome,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textoPrincipal,
                            )
                            n.lixeira?.let {
                                Text(
                                    "apagado " + Datas.editado(it, agora),
                                    fontSize = 12.sp,
                                    color = tokens.textoSecundario,
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Row(
                            Modifier
                                .escalaPressionado(interactionRestaurar, 0.93f)
                                .clip(RoundedCornerShape(tokens.raioBotao))
                                .background(tokens.containerAcento)
                                .clickable(interactionSource = interactionRestaurar, indication = null) { acoes.restaurar(n.id) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides tokens.sobreContainerAcento) {
                                IconeRestaurar(Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "Restaurar",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.sobreContainerAcento,
                                )
                            }
                        }
                        Box {
                            Box(
                                Modifier
                                    .sizeIn(minWidth = 38.dp, minHeight = 38.dp)
                                    .clip(RoundedCornerShape(tokens.raioBotao))
                                    .clickable { menuAberto = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                                    IconeTresPontos()
                                }
                            }
                            DropdownMenu(
                                expanded = menuAberto,
                                onDismissRequest = { menuAberto = false },
                                containerColor = tokens.superficiePainel,
                                shape = RoundedCornerShape(tokens.raioPainel),
                                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                            ) {
                                ItemMenu(
                                    "Apagar de vez",
                                    { menuAberto = false },
                                    perigo = true,
                                    icone = { IconeLixeira(Modifier.size(18.dp)) },
                                ) { abrirDialogo(Dialogo.ApagarDeVez(n)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemMenu(
    texto: String,
    fecharMenu: () -> Unit,
    perigo: Boolean = false,
    icone: (@Composable () -> Unit)? = null,
    aoEscolher: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val corTexto = if (perigo) tokens.perigo else tokens.textoPrincipal
    val corIcone = if (perigo) tokens.perigo else tokens.textoSecundario
    DropdownMenuItem(
        text = { Text(texto, color = corTexto, fontSize = 14.sp) },
        leadingIcon = icone?.let {
            {
                CompositionLocalProvider(LocalContentColor provides corIcone) {
                    it()
                }
            }
        },
        onClick = {
            fecharMenu()
            aoEscolher()
        },
    )
}

@Composable
private fun DialogoNome(
    titulo: String,
    inicial: String,
    botao: String,
    tipo: TipoNo,
    fechar: () -> Unit,
    confirmar: (String) -> Unit,
) {
    val tokens = LocalTokensVisual.current
    var valor by remember { mutableStateOf(TextFieldValue(inicial, TextRange(0, inicial.length))) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    AlertDialog(
        onDismissRequest = fechar,
        containerColor = tokens.superficiePainel,
        shape = RoundedCornerShape(tokens.raioDialogo),
        titleContentColor = tokens.textoPrincipal,
        textContentColor = tokens.textoSecundario,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                    if (tipo == TipoNo.PASTA) IconePasta(aberta = false) else IconeCaderno(destaque = true)
                }
                Spacer(Modifier.width(10.dp))
                Text(titulo, color = tokens.textoPrincipal)
            }
        },
        text = {
            OutlinedTextField(
                value = valor,
                onValueChange = { valor = it },
                singleLine = true,
                shape = RoundedCornerShape(tokens.raioBotao),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.acento,
                    unfocusedBorderColor = tokens.borda,
                    focusedTextColor = tokens.textoPrincipal,
                    unfocusedTextColor = tokens.textoPrincipal,
                    cursorColor = tokens.acento,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    confirmar(valor.text)
                    fechar()
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                confirmar(valor.text)
                fechar()
            }) { Text(botao, color = tokens.acento, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = fechar) { Text("Cancelar", color = tokens.textoSecundario) }
        },
    )
}

@Composable
private fun DialogoMover(a: Arvore, no: No, fechar: () -> Unit, mover: (String?) -> Unit) {
    val tokens = LocalTokensVisual.current
    val atual = a.mae(no.id)
    val opcoes = listOf<Pair<No?, Int>>(null to 0) + a.pastasEmOrdem().map { (p, nivel) -> p to nivel + 1 }
    AlertDialog(
        onDismissRequest = fechar,
        containerColor = tokens.superficiePainel,
        shape = RoundedCornerShape(tokens.raioDialogo),
        titleContentColor = tokens.textoPrincipal,
        textContentColor = tokens.textoSecundario,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                    if (no.tipo == TipoNo.PASTA) IconePasta(aberta = false) else IconeCaderno(destaque = true)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "Mover \"${no.nome}\" para",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = tokens.textoPrincipal,
                )
            }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(opcoes, key = { it.first?.id ?: CHAVE_RAIZ }) { (p, nivel) ->
                    val destino = p?.id
                    val pode = a.podeMover(no.id, destino) && destino != atual
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.raioBotao))
                            .background(if (destino == atual) tokens.superficieCard else Color.Transparent)
                            .clickable(enabled = pode) {
                                mover(destino)
                                fechar()
                            }
                            .heightIn(min = 44.dp)
                            .padding(start = (8 + 20 * nivel).dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val alfa = if (pode) 1f else 0.42f
                        IconePasta(aberta = false, alfa = alfa)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            (p?.nome ?: "Cadernos (início)") + if (destino == atual) "  (atual)" else "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = tokens.textoPrincipal.copy(alpha = alfa),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = fechar) { Text("Cancelar", color = tokens.textoSecundario) }
        },
    )
}

@Composable
private fun DialogoConfirmar(titulo: String, texto: String, botao: String, fechar: () -> Unit, confirmar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    AlertDialog(
        onDismissRequest = fechar,
        containerColor = tokens.superficiePainel,
        shape = RoundedCornerShape(tokens.raioDialogo),
        titleContentColor = tokens.textoPrincipal,
        textContentColor = tokens.textoSecundario,
        title = { Text(titulo, color = tokens.textoPrincipal) },
        text = { Text(texto, color = tokens.textoSecundario) },
        confirmButton = {
            TextButton(onClick = {
                confirmar()
                fechar()
            }) { Text(botao, color = tokens.perigo, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = fechar) { Text("Cancelar", color = tokens.textoSecundario) }
        },
    )
}

@Composable
private fun IconeTresPontos() {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(4.dp, 18.dp)) {
        val r = 1.6.dp.toPx()
        for (i in 0..2) drawCircle(cor, r, Offset(size.width / 2, size.height * (i + 0.5f) / 3f))
    }
}

private const val CHAVE_RAIZ = "#raiz"

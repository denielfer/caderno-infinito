package br.caderno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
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
        AnimatedVisibility(transicao, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .pointerInput(Unit) { detectTapGestures { acoes.fechar() } },
            )
        }
        AnimatedVisibility(
            transicao,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            Surface(
                Modifier.fillMaxHeight().width(360.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 8.dp,
            ) {
                if (estado.vendoLixeira) {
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

        // O item arrastado acompanha o dedo, um pouco acima para não ficar escondido.
        arrastando?.let { n ->
            val dx = with(LocalDensity.current) { 16.dp.toPx() }
            val dy = with(LocalDensity.current) { 40.dp.toPx() }
            Box(
                Modifier
                    .offset { IntOffset((posDedo.x + dx).roundToInt(), (posDedo.y - dy).roundToInt()) }
                    .shadow(6.dp, RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconeNo(n.tipo, aberta = false)
                    Spacer(Modifier.width(8.dp))
                    Text(n.nome, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                }
            }
        }
    }

    when (val d = dialogo) {
        null -> {}
        is Dialogo.Renomear -> DialogoNome("Renomear", d.no.nome, "Renomear", { dialogo = null }) {
            acoes.renomear(d.no.id, it)
        }
        is Dialogo.NovaPasta -> DialogoNome("Nova pasta", "Nova pasta", "Criar", { dialogo = null }) {
            acoes.novaPasta(d.mae, it)
        }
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
    val a = estado.arvore
    val linhas = linhasVisiveis(a, estado.pastasAbertas)
    val agora = remember(estado.editadoEm) { System.currentTimeMillis() }
    Column(Modifier.fillMaxSize()) {
        // Cabeçalho: soltar um item aqui o leva para a raiz.
        val raizDestacada = arrastando != null && destinoAtual == Destino(null)
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (raizDestacada) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .onGloballyPositioned { alvos[CHAVE_RAIZ] = it.boundsInRoot() to Destino(null) }
                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Cadernos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { abrirDialogo(Dialogo.NovaPasta(null)) }, enabled = estado.carregada) { Text("+ Pasta") }
            TextButton(onClick = { acoes.novoCaderno(null) }, enabled = estado.carregada) { Text("+ Caderno") }
        }
        HorizontalDivider()
        if (!estado.carregada) {
            Text("Carregando…", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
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
                    subtitulo = if (n.tipo == TipoNo.CADERNO) estado.editadoEm[n.id]?.let { Datas.editado(it, agora) } else null,
                    aoTocar = { if (n.tipo == TipoNo.PASTA) acoes.alternarPasta(n.id) else acoes.abrirCaderno(n.id) },
                    aoPosicionar = { r -> alvos[n.id] = r to destinoDaLinha },
                    aoComecarArrasto = { p -> aoComecarArrasto(n, p) },
                    aoArrastar = aoArrastar,
                    aoSoltar = aoSoltar,
                    aoCancelarArrasto = aoCancelarArrasto,
                ) { fecharMenu ->
                    if (n.tipo == TipoNo.PASTA) {
                        ItemMenu("Novo caderno aqui", fecharMenu) { acoes.novoCaderno(n.id) }
                        ItemMenu("Nova pasta aqui", fecharMenu) { abrirDialogo(Dialogo.NovaPasta(n.id)) }
                    }
                    ItemMenu("Renomear", fecharMenu) { abrirDialogo(Dialogo.Renomear(n)) }
                    ItemMenu("Mover para…", fecharMenu) { abrirDialogo(Dialogo.MoverPara(n)) }
                    ItemMenu("Mover para a Lixeira", fecharMenu) { acoes.paraLixeira(n.id) }
                }
            }
            if (estado.carregada && linhas.isEmpty()) {
                item { Text("Nenhum caderno.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        HorizontalDivider()
        val naLixeira = a.lixeira().size
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { estado.vendoLixeira = true }
                .heightIn(min = 52.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconeLixeira()
            Spacer(Modifier.width(12.dp))
            Text(if (naLixeira > 0) "Lixeira ($naLixeira)" else "Lixeira", fontSize = 15.sp)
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
    subtitulo: String?,
    aoTocar: () -> Unit,
    aoPosicionar: (Rect) -> Unit,
    aoComecarArrasto: (Offset) -> Unit,
    aoArrastar: (Offset) -> Unit,
    aoSoltar: () -> Unit,
    aoCancelarArrasto: () -> Unit,
    menu: @Composable (fecharMenu: () -> Unit) -> Unit,
) {
    val cores = MaterialTheme.colorScheme
    val comecar by rememberUpdatedState(aoComecarArrasto)
    val arrastar by rememberUpdatedState(aoArrastar)
    val soltar by rememberUpdatedState(aoSoltar)
    val cancelar by rememberUpdatedState(aoCancelarArrasto)
    var origem by remember { mutableStateOf(Offset.Zero) }
    var menuAberto by remember { mutableStateOf(false) }
    val fundo = when {
        destacada -> cores.secondaryContainer
        atual -> cores.primaryContainer.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(fundo)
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
            .heightIn(min = if (subtitulo != null) 56.dp else 48.dp)
            .padding(start = (12 + 20 * nivel).dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val alfa = if (esmaecida) 0.4f else 1f
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (no.tipo == TipoNo.PASTA) IconeSeta(aberta, alfa)
        }
        Spacer(Modifier.width(4.dp))
        IconeNo(no.tipo, aberta, alfa)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                no.nome,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 15.sp,
                color = LocalContentColor.current.copy(alpha = alfa),
            )
            if (subtitulo != null) {
                Text(subtitulo, fontSize = 12.sp, color = cores.onSurfaceVariant.copy(alpha = alfa), maxLines = 1)
            }
        }
        Box {
            Box(
                Modifier
                    .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { menuAberto = true },
                contentAlignment = Alignment.Center,
            ) { IconeTresPontos() }
            DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                menu { menuAberto = false }
            }
        }
    }
}

@Composable
private fun PainelLixeira(estado: EstadoGaveta, acoes: AcoesArvore, abrirDialogo: (Dialogo) -> Unit) {
    val itens = estado.arvore.lixeira()
    val agora = remember { System.currentTimeMillis() }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { estado.vendoLixeira = false },
                contentAlignment = Alignment.Center,
            ) { IconeVoltar() }
            Text("Lixeira", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { abrirDialogo(Dialogo.Esvaziar) }, enabled = itens.isNotEmpty()) { Text("Esvaziar") }
        }
        HorizontalDivider()
        if (itens.isEmpty()) {
            Text("A Lixeira está vazia.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(itens, key = { it.id }) { n ->
                var menuAberto by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconeNo(n.tipo, aberta = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(n.nome, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                        n.lixeira?.let {
                            Text(
                                "apagado " + Datas.editado(it, agora),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(onClick = { acoes.restaurar(n.id) }) { Text("Restaurar") }
                    Box {
                        Box(
                            Modifier
                                .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { menuAberto = true },
                            contentAlignment = Alignment.Center,
                        ) { IconeTresPontos() }
                        DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                            ItemMenu("Apagar de vez", { menuAberto = false }) { abrirDialogo(Dialogo.ApagarDeVez(n)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemMenu(texto: String, fecharMenu: () -> Unit, aoEscolher: () -> Unit) {
    DropdownMenuItem(text = { Text(texto) }, onClick = {
        fecharMenu()
        aoEscolher()
    })
}

@Composable
private fun DialogoNome(titulo: String, inicial: String, botao: String, fechar: () -> Unit, confirmar: (String) -> Unit) {
    var valor by remember { mutableStateOf(TextFieldValue(inicial, TextRange(0, inicial.length))) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(
                value = valor,
                onValueChange = { valor = it },
                singleLine = true,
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
            }) { Text(botao) }
        },
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoMover(a: Arvore, no: No, fechar: () -> Unit, mover: (String?) -> Unit) {
    val atual = a.mae(no.id)
    val opcoes = listOf<Pair<No?, Int>>(null to 0) + a.pastasEmOrdem().map { (p, nivel) -> p to nivel + 1 }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Mover \"${no.nome}\" para") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(opcoes, key = { it.first?.id ?: CHAVE_RAIZ }) { (p, nivel) ->
                    val destino = p?.id
                    val pode = a.podeMover(no.id, destino) && destino != atual
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = pode) {
                                mover(destino)
                                fechar()
                            }
                            .heightIn(min = 44.dp)
                            .padding(start = (8 + 20 * nivel).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val alfa = if (pode) 1f else 0.38f
                        IconeNo(TipoNo.PASTA, aberta = false, alfa = alfa)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            (p?.nome ?: "Cadernos (início)") + if (destino == atual) "  (atual)" else "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = LocalContentColor.current.copy(alpha = alfa),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoConfirmar(titulo: String, texto: String, botao: String, fechar: () -> Unit, confirmar: () -> Unit) {
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text(titulo) },
        text = { Text(texto) },
        confirmButton = {
            TextButton(onClick = {
                confirmar()
                fechar()
            }) { Text(botao, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}

// --- Ícones desenhados (sem depender de fonte ou da biblioteca de ícones) ---

@Composable
private fun IconeNo(tipo: TipoNo, aberta: Boolean, alfa: Float = 1f) {
    val cor = if (tipo == TipoNo.PASTA) Color(0xFFE0A526) else MaterialTheme.colorScheme.primary
    val c = cor.copy(alpha = alfa)
    Canvas(Modifier.size(22.dp)) {
        val u = size.minDimension / 24f
        if (tipo == TipoNo.PASTA) {
            val p = Path().apply {
                moveTo(2f * u, 6f * u)
                lineTo(9f * u, 6f * u)
                lineTo(11f * u, 8f * u)
                lineTo(22f * u, 8f * u)
                lineTo(22f * u, 19f * u)
                lineTo(2f * u, 19f * u)
                close()
            }
            drawPath(p, c)
            if (aberta) drawLine(Color.White.copy(alpha = 0.7f * alfa), Offset(2f * u, 11f * u), Offset(22f * u, 11f * u), 1.2f * u)
        } else {
            val p = Path().apply {
                moveTo(5f * u, 2f * u)
                lineTo(15f * u, 2f * u)
                lineTo(20f * u, 7f * u)
                lineTo(20f * u, 22f * u)
                lineTo(5f * u, 22f * u)
                close()
            }
            drawPath(p, c, style = Stroke(1.8f * u, join = StrokeJoin.Round))
            for (y in floatArrayOf(11f, 15f, 19f)) drawLine(c, Offset(8f * u, y * u), Offset(17f * u, y * u), 1.4f * u, StrokeCap.Round)
        }
    }
}

@Composable
private fun IconeSeta(aberta: Boolean, alfa: Float) {
    val cor = LocalContentColor.current.copy(alpha = 0.7f * alfa)
    Canvas(Modifier.size(12.dp)) {
        val w = size.width
        val p = Path().apply {
            if (aberta) {
                moveTo(0f, w * 0.25f); lineTo(w, w * 0.25f); lineTo(w / 2, w * 0.8f)
            } else {
                moveTo(w * 0.25f, 0f); lineTo(w * 0.8f, w / 2); lineTo(w * 0.25f, w)
            }
            close()
        }
        drawPath(p, cor)
    }
}

@Composable
private fun IconeTresPontos() {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(4.dp, 18.dp)) {
        val r = 1.8.dp.toPx()
        for (i in 0..2) drawCircle(cor, r, Offset(size.width / 2, size.height * (i + 0.5f) / 3f))
    }
}

@Composable
private fun IconeLixeira() {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val u = size.minDimension / 24f
        val s = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(cor, Offset(3f * u, 6f * u), Offset(21f * u, 6f * u), 1.8f * u, StrokeCap.Round)
        drawPath(Path().apply { moveTo(9f * u, 6f * u); lineTo(9f * u, 3f * u); lineTo(15f * u, 3f * u); lineTo(15f * u, 6f * u) }, cor, style = s)
        drawPath(Path().apply { moveTo(5f * u, 6f * u); lineTo(6.5f * u, 21f * u); lineTo(17.5f * u, 21f * u); lineTo(19f * u, 6f * u) }, cor, style = s)
    }
}

@Composable
private fun IconeVoltar() {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        val p = Path().apply {
            moveTo(20f * u, 12f * u); lineTo(4f * u, 12f * u)
            moveTo(10f * u, 6f * u); lineTo(4f * u, 12f * u); lineTo(10f * u, 18f * u)
        }
        drawPath(p, cor, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private const val CHAVE_RAIZ = "#raiz"

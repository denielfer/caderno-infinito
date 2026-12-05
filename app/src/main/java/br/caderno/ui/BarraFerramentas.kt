package br.caderno.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.text.style.TextAlign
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
    var mostrarAjustes by remember { mutableStateOf(false) }
    val abrirAjustes = { mostrarAjustes = true }
    val fundoBarra = MaterialTheme.colorScheme.surfaceContainer
    val forma = RoundedCornerShape(24.dp)
    val base = when {
        flutuante -> modifier.padding(8.dp).shadow(6.dp, forma).background(fundoBarra, forma).clip(forma)
        vertical -> modifier.fillMaxHeight().background(fundoBarra)
        else -> modifier.fillMaxWidth().background(fundoBarra)
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        when {
            vertical -> Column(
                base.verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (flutuante) AlcaArrastar(vertical = true, aoArrastar = aoArrastar)
                Itens(estado, acoes, vertical = true, abrirAjustes = abrirAjustes)
                if (estado.diagnostico) {
                    TextoDiagnostico(estado.textoDiagnostico, Modifier.widthIn(max = 88.dp).padding(top = 4.dp), 9)
                }
            }

            flutuante -> Row(
                base.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlcaArrastar(vertical = false, aoArrastar = aoArrastar)
                Itens(estado, acoes, vertical = false, abrirAjustes = abrirAjustes)
                if (estado.diagnostico) {
                    TextoDiagnostico(estado.textoDiagnostico, Modifier.widthIn(max = 220.dp).padding(start = 4.dp), 10)
                }
            }

            else -> Column(base.padding(horizontal = 8.dp, vertical = 2.dp)) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Itens(estado, acoes, vertical = false, abrirAjustes = abrirAjustes)
                }
                if (estado.diagnostico) {
                    TextoDiagnostico(estado.textoDiagnostico, Modifier.padding(start = 4.dp, bottom = 2.dp), 12)
                }
            }
        }
    }

    if (mostrarAjustes) DialogoAjustes(estado, acoes) { mostrarAjustes = false }
}

/** Os botões, na ordem da barra; servem tanto dentro de Row quanto de Column. */
@Composable
private fun Itens(estado: EstadoApp, acoes: AcoesCanvas, vertical: Boolean, abrirAjustes: () -> Unit) {
    BotaoBarra(aoTocar = acoes::abrirArvore, descricao = "Cadernos") { IconeMenu() }
    Separador(vertical)
    for (g in TipoPincel.GRUPOS) BotaoPincel(estado, g)
    Separador(vertical)
    BotoesEspessura(estado)
    Separador(vertical)
    BotaoCor(estado, acoes)
    BotaoBorracha(estado)
    BotaoBarra(
        aoTocar = { estado.ferramenta = Ferramenta.LACO },
        selecionado = estado.ferramenta == Ferramenta.LACO,
    ) { Rotulo("Selecionar") }
    BotaoInserir(acoes)
    Separador(vertical)
    BotaoBarra(aoTocar = acoes::desfazer, habilitado = estado.podeDesfazer, descricao = "Desfazer") {
        IconeSeta(paraTras = true)
    }
    BotaoBarra(aoTocar = acoes::refazer, habilitado = estado.podeRefazer, descricao = "Refazer") {
        IconeSeta(paraTras = false)
    }
    MenuMais(estado, acoes, abrirAjustes)
}

// --- Pincéis ---

/**
 * Botão de um pincel ([grupo]). Com mais de uma variante (Caneta: com pressão ou marcador; Lápis:
 * com ou sem pressão), mostra a escolhida embaixo, e tocar de novo abre a escolha.
 */
@Composable
private fun BotaoPincel(estado: EstadoApp, grupo: TipoPincel) {
    var aberto by remember { mutableStateOf(false) }
    val variantes = grupo.variantes
    val selecionado = estado.ferramenta == Ferramenta.CANETA && estado.pincel.grupo == grupo
    val atual = estado.varianteDe[grupo] ?: grupo
    Box {
        BotaoBarra(
            aoTocar = { if (selecionado && variantes.size > 1) aberto = true else estado.escolherGrupo(grupo) },
            selecionado = selecionado,
        ) {
            if (variantes.size > 1) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Rotulo(grupo.rotulo)
                    Text(atual.rotuloVariante, fontSize = 10.sp, lineHeight = 11.sp, maxLines = 1)
                }
            } else {
                Rotulo(grupo.rotulo)
            }
        }
        if (variantes.size > 1) {
            DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(grupo.rotulo, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (v in variantes) {
                            FilterChip(
                                selected = estado.pincel == v,
                                onClick = { estado.escolherPincel(v); aberto = false },
                                label = { Text(v.rotuloVariante.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- Espessura ---

@Composable
private fun BotoesEspessura(estado: EstadoApp) {
    val pincel = estado.pincel
    val lista = estado.tamanhos.getValue(pincel)
    val escolhido = estado.indiceTamanho.getValue(pincel)
    var aberto by remember { mutableStateOf(false) }
    for (i in 0..2) {
        Box {
            BotaoBarra(
                aoTocar = { if (i == escolhido) aberto = true else estado.escolherIndiceTamanho(i) },
                selecionado = i == escolhido,
                descricao = "Espessura ${i + 1}: ${formatarDp(lista[i])}",
            ) { BolinhaTamanho(lista[i], pincel, estado.cor) }
            if (i == escolhido) {
                DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
                    PainelEspessura(estado, i)
                }
            }
        }
    }
}

/** Bolinha na cor atual com diâmetro proporcional à espessura (raiz, para os finos não sumirem). */
@Composable
private fun BolinhaTamanho(tamanho: Float, pincel: TipoPincel, cor: Int) {
    val maximo = EstadoApp.faixaTamanho(pincel).endInclusive
    val diametro = (sqrt(tamanho / maximo) * 26f).coerceIn(3f, 26f).dp
    val corCompose = corDoPincel(cor, pincel)
    val contorno = LocalContentColor.current.copy(alpha = 0.35f)
    Canvas(Modifier.size(28.dp)) {
        val r = diametro.toPx() / 2f
        drawCircle(corCompose, r)
        if (corCompose.luminance() > 0.8f) drawCircle(contorno, r, style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun PainelEspessura(estado: EstadoApp, indice: Int) {
    val pincel = estado.pincel
    val faixa = EstadoApp.faixaTamanho(pincel)
    val valor = estado.tamanhos.getValue(pincel)[indice]
    Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("${pincel.rotulo}: espessura ${indice + 1}", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = valor,
                onValueChange = { estado.ajustarTamanho(indice, (it * 2f).roundToInt() / 2f) },
                valueRange = faixa,
                modifier = Modifier.weight(1f),
            )
            Text(formatarDp(valor), Modifier.width(60.dp), textAlign = TextAlign.End)
        }
        PreviaTraco(valor, pincel, estado.cor, Modifier.fillMaxWidth().height(56.dp))
        if (pincel.usaPressao) {
            Spacer(Modifier.height(8.dp))
            Text("Sensibilidade à pressão", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in Sensibilidade.entries) {
                    FilterChip(
                        selected = estado.sensibilidade == s,
                        onClick = { estado.escolherSensibilidade(s) },
                        label = { Text(s.rotulo) },
                    )
                }
            }
        }
    }
}

/** Uma onda com a espessura escolhida (em dp, como no zoom 100%), na cor atual. */
@Composable
private fun PreviaTraco(tamanho: Float, pincel: TipoPincel, cor: Int, modifier: Modifier) {
    val corCompose = corDoPincel(cor, pincel)
    Canvas(modifier) {
        val largura = tamanho.dp.toPx().coerceAtMost(size.height)
        val margem = largura / 2f + 4.dp.toPx()
        val amplitude = ((size.height - largura) / 2f).coerceIn(0f, 10.dp.toPx())
        val meio = size.height / 2f
        val caminho = Path()
        val passos = 48
        for (k in 0..passos) {
            val x = margem + (size.width - 2 * margem) * k / passos
            val y = meio - amplitude * sin(2 * PI * k / passos).toFloat()
            if (k == 0) caminho.moveTo(x, y) else caminho.lineTo(x, y)
        }
        val ponta = if (pincel == TipoPincel.MARCA_TEXTO) StrokeCap.Butt else StrokeCap.Round
        drawPath(caminho, corCompose, style = Stroke(largura, cap = ponta, join = StrokeJoin.Round))
    }
}

// --- Cor ---

@Composable
private fun BotaoCor(estado: EstadoApp, acoes: AcoesCanvas) {
    val posicao = remember { Guardado<LayoutCoordinates>() }
    val contorno = LocalContentColor.current.copy(alpha = 0.35f)
    val cor = Color(estado.cor)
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
        descricao = "Cor",
    ) {
        Canvas(Modifier.size(26.dp)) {
            val r = size.minDimension / 2f
            drawCircle(cor, r)
            drawCircle(contorno, r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        }
    }
}

// --- Borracha ---

@Composable
private fun BotaoBorracha(estado: EstadoApp) {
    var aberto by remember { mutableStateOf(false) }
    val selecionada = estado.ferramenta == Ferramenta.BORRACHA
    Box {
        BotaoBarra(
            aoTocar = { if (selecionada) aberto = true else estado.ferramenta = Ferramenta.BORRACHA },
            selecionado = selecionada,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Rotulo("Borracha")
                Text(
                    if (estado.modoBorracha == ModoBorracha.INTEIRO) "traço" else "parcial",
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    maxLines = 1,
                )
            }
        }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            PainelBorracha(estado)
        }
    }
}

@Composable
private fun PainelBorracha(estado: EstadoApp) {
    val faixa = EstadoApp.FAIXA_BORRACHA
    Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Borracha", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in ModoBorracha.entries) {
                FilterChip(
                    selected = estado.modoBorracha == m,
                    onClick = { estado.escolherModoBorracha(m) },
                    label = { Text(m.rotulo) },
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = estado.borrachaPelaPressao, role = Role.Switch, onValueChange = estado::escolherBorrachaPelaPressao),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Tamanho pela pressão", Modifier.weight(1f))
            Switch(checked = estado.borrachaPelaPressao, onCheckedChange = null)
        }
        Text(
            if (estado.borrachaPelaPressao) "Tamanho máximo (apertando forte)" else "Tamanho",
            style = MaterialTheme.typography.labelLarge,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = estado.tamanhoBorracha,
                onValueChange = { estado.ajustarTamanhoBorracha(it.roundToInt().toFloat()) },
                valueRange = faixa,
                modifier = Modifier.weight(1f),
            )
            Text(formatarDp(estado.tamanhoBorracha), Modifier.width(60.dp), textAlign = TextAlign.End)
        }
        // Prévia em tamanho real: o círculo que a borracha mostra na tela.
        val contorno = LocalContentColor.current.copy(alpha = 0.6f)
        Box(Modifier.fillMaxWidth().height(faixa.endInclusive.dp + 8.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(estado.tamanhoBorracha.dp)) {
                drawCircle(contorno, size.minDimension / 2f - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
        }
    }
}

// --- Inserir ---

@Composable
private fun BotaoInserir(acoes: AcoesCanvas) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        BotaoBarra(aoTocar = { aberto = true }) { Rotulo("Inserir") }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            DropdownMenuItem(text = { Text("Imagem…") }, onClick = { aberto = false; acoes.inserirImagem() })
            DropdownMenuItem(text = { Text("Foto da câmera") }, onClick = { aberto = false; acoes.tirarFoto() })
            DropdownMenuItem(text = { Text("PDF…") }, onClick = { aberto = false; acoes.inserirPdf() })
            DropdownMenuItem(text = { Text("Colar") }, onClick = { aberto = false; acoes.colar() })
        }
    }
}

// --- Menu "⋮" ---

@Composable
private fun MenuMais(estado: EstadoApp, acoes: AcoesCanvas, abrirAjustes: () -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    // Quantos traços apagar; null = confirmação fechada.
    var confirmarLimpar by remember { mutableStateOf<Int?>(null) }
    Box {
        BotaoBarra(aoTocar = { aberto = true }, descricao = "Mais opções") { IconePontos(colunas = 1, linhas = 3) }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            Text(
                "Fundo deste caderno",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (f in Fundo.entries) {
                DropdownMenuItem(
                    text = { Text(f.rotulo) },
                    onClick = { aberto = false; acoes.definirFundo(f) },
                    leadingIcon = { RadioButton(selected = estado.fundo == f, onClick = null) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Centralizar") }, onClick = { aberto = false; acoes.centralizar() })
            val tracos = acoes.quantidadeTracos()
            DropdownMenuItem(
                text = { Text("Limpar caderno…") },
                enabled = tracos > 0,
                onClick = { aberto = false; confirmarLimpar = tracos },
            )
            DropdownMenuItem(text = { Text("Ajustes…") }, onClick = { aberto = false; abrirAjustes() })
        }
    }
    confirmarLimpar?.let { n ->
        AlertDialog(
            onDismissRequest = { confirmarLimpar = null },
            title = { Text("Limpar caderno?") },
            text = { Text(if (n == 1) "Apaga o único item deste caderno. O Desfazer traz de volta." else "Apaga os $n itens deste caderno (traços e imagens). O Desfazer traz todos de volta.") },
            confirmButton = {
                TextButton(onClick = { confirmarLimpar = null; acoes.limparCaderno() }) {
                    Text("Limpar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmarLimpar = null }) { Text("Cancelar") } },
        )
    }
}

// --- Alça da barra flutuante ---

@Composable
private fun AlcaArrastar(vertical: Boolean, aoArrastar: (dx: Float, dy: Float) -> Unit) {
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
        if (vertical) IconePontos(colunas = 3, linhas = 2) else IconePontos(colunas = 2, linhas = 3)
    }
}

// --- Peças comuns ---

/** Botão da barra: alvo de pelo menos 44 dp, fundo destacado quando selecionado. */
@Composable
private fun BotaoBarra(
    aoTocar: () -> Unit,
    modifier: Modifier = Modifier,
    selecionado: Boolean = false,
    habilitado: Boolean = true,
    descricao: String? = null,
    conteudo: @Composable () -> Unit,
) {
    val cores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(12.dp)
    Box(
        modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .clip(forma)
            .background(if (selecionado) cores.secondaryContainer else Color.Transparent)
            .clickable(enabled = habilitado, role = Role.Button, onClick = aoTocar)
            .then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)
            .padding(horizontal = 8.dp)
            .alpha(if (habilitado) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        val corConteudo = if (selecionado) cores.onSecondaryContainer else LocalContentColor.current
        CompositionLocalProvider(LocalContentColor provides corConteudo) { conteudo() }
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(texto, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1)
}

@Composable
private fun Separador(vertical: Boolean) {
    val cor = MaterialTheme.colorScheme.outlineVariant
    if (vertical) {
        Box(Modifier.padding(vertical = 4.dp).width(28.dp).height(1.dp).background(cor))
    } else {
        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(28.dp).background(cor))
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
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Grade de pontos: a alça (2×3) e o "⋮" (1×3), desenhados para não depender da fonte. */
@Composable
private fun IconePontos(colunas: Int, linhas: Int, espaco: Dp = 6.dp) {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(espaco * colunas, espaco * linhas)) {
        val passo = espaco.toPx()
        val r = 1.6.dp.toPx()
        for (c in 0 until colunas) for (l in 0 until linhas) {
            drawCircle(cor, r, Offset(passo * (c + 0.5f), passo * (l + 0.5f)))
        }
    }
}

/** Três traços: abre a gaveta dos cadernos. */
@Composable
private fun IconeMenu() {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        for (y in floatArrayOf(6f, 12f, 18f)) {
            drawLine(cor, Offset(4f * u, y * u), Offset(20f * u, y * u), 2.2f * u, StrokeCap.Round)
        }
    }
}

/** Seta curva de desfazer (aponta para a esquerda) ou, espelhada, de refazer. */
@Composable
private fun IconeSeta(paraTras: Boolean) {
    val cor = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        val caminho = Path().apply {
            moveTo(18f * u, 19f * u)
            cubicTo(18f * u, 12f * u, 15f * u, 8f * u, 7f * u, 8f * u)
            moveTo(11f * u, 4f * u)
            lineTo(7f * u, 8f * u)
            lineTo(11f * u, 12f * u)
        }
        scale(if (paraTras) 1f else -1f, 1f) {
            drawPath(caminho, cor, style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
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

/** Guarda um valor entre recomposições sem provocar recomposição (ex.: as coordenadas de um botão). */
private class Guardado<T> {
    var valor: T? = null
}

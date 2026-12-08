package br.caderno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.caderno.modelo.TipoLista
import br.caderno.modelo.TipoTrecho
import kotlin.math.roundToInt

/** O que a barra de formatação pede. */
interface AcoesTexto {
    fun alternar(tipo: TipoTrecho)
    fun tamanho(passo: Int)
    fun lista(tipo: TipoLista)

    /** Abre o anel de cores em volta de (x, y) da janela; a cor escolhida pinta o texto. */
    fun escolherCor(x: Float, y: Float)
    fun concluir()
}

/**
 * Barra flutuante de formatação da caixa de texto em edição: em cima da caixa (embaixo, se não
 * couber). Ocupa a tela inteira sem pegar toques fora dos botões.
 */
@Composable
fun BarraFormatoTexto(estado: EstadoApp, acoes: AcoesTexto) {
    val edicao = estado.edicaoTexto
    var origem by remember { mutableStateOf(Offset.Zero) }
    var tamanhoTela by remember { mutableStateOf(IntSize.Zero) }
    var tamanhoBarra by remember { mutableStateOf(IntSize.Zero) }
    val margem = with(LocalDensity.current) { 10.dp.toPx() }
    // A última posição fica guardada para a barra sair sem pular.
    var ultima by remember { mutableStateOf(edicao) }
    if (edicao != null) ultima = edicao
    val e = ultima

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origem = it.boundsInWindow().topLeft; tamanhoTela = it.size },
    ) {
        AnimatedVisibility(
            visible = edicao != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier.offset {
                if (e == null) return@offset IntOffset.Zero
                val larg = tamanhoBarra.width.toFloat()
                val alt = tamanhoBarra.height.toFloat()
                // Presa à borda esquerda da caixa: a caixa cresce para a direita sem a barra andar.
                var y = e.topo - origem.y - alt - margem
                if (y < margem) y = e.base - origem.y + margem
                val x = (e.esq - origem.x).coerceIn(margem, (tamanhoTela.width - larg - margem).coerceAtLeast(margem))
                IntOffset(x.roundToInt(), y.coerceIn(0f, (tamanhoTela.height - alt).coerceAtLeast(0f)).roundToInt())
            },
        ) {
            val f = e?.formato
            ConteudoBarra(
                negrito = f?.negrito == true,
                italico = f?.italico == true,
                sublinhado = f?.sublinhado == true,
                riscado = f?.riscado == true,
                lista = f?.lista,
                corAtual = Color(estado.cor),
                acoes = acoes,
                modifier = Modifier.onSizeChanged { tamanhoBarra = it },
            )
        }
    }
}

@Composable
private fun ConteudoBarra(
    negrito: Boolean,
    italico: Boolean,
    sublinhado: Boolean,
    riscado: Boolean,
    lista: TipoLista?,
    corAtual: Color,
    acoes: AcoesTexto,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBarraFlutuante)
    Row(
        modifier
            .shadow(tokens.elevacaoFlutuante, forma)
            .clip(forma)
            .background(tokens.superficieBarraFlutuante, forma)
            .border(tokens.larguraBorda, tokens.borda, forma)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotaoFormato("Negrito", negrito, { acoes.alternar(TipoTrecho.NEGRITO) }) {
            Letra("B", TextStyle(fontWeight = FontWeight.Bold))
        }
        BotaoFormato("Itálico", italico, { acoes.alternar(TipoTrecho.ITALICO) }) {
            Letra("I", TextStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium))
        }
        BotaoFormato("Sublinhado", sublinhado, { acoes.alternar(TipoTrecho.SUBLINHADO) }) {
            Letra("U", TextStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium))
        }
        BotaoFormato("Riscado", riscado, { acoes.alternar(TipoTrecho.RISCADO) }) {
            Letra("S", TextStyle(textDecoration = TextDecoration.LineThrough, fontWeight = FontWeight.Medium))
        }
        Divisor()
        var centroCor by remember { mutableStateOf(Offset.Zero) }
        BotaoFormato(
            "Cor do texto", false, { acoes.escolherCor(centroCor.x, centroCor.y) },
            modifier = Modifier.onGloballyPositioned { centroCor = it.boundsInWindow().center },
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(corAtual)
                    .border(1.dp, tokens.bordaForte, CircleShape),
            )
        }
        Divisor()
        BotaoFormato("Diminuir letra", false, { acoes.tamanho(-1) }) { Letra("A", TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium), sufixo = "−") }
        BotaoFormato("Aumentar letra", false, { acoes.tamanho(+1) }) { Letra("A", TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium), sufixo = "+") }
        Divisor()
        BotaoFormato("Lista com marcadores", lista == TipoLista.MARCADOR, { acoes.lista(TipoLista.MARCADOR) }) { IconeListaMarcador() }
        BotaoFormato("Lista numerada", lista == TipoLista.NUMERADA, { acoes.lista(TipoLista.NUMERADA) }) { IconeListaNumerada() }
        Divisor()
        BotaoFormato("Concluir", false, acoes::concluir) { IconeConcluir() }
    }
}

@Composable
private fun BotaoFormato(
    descricao: String,
    ligado: Boolean,
    aoTocar: () -> Unit,
    modifier: Modifier = Modifier,
    conteudo: @Composable () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape((tokens.raioBotao - 2.dp).coerceAtLeast(6.dp))
    val fundo by animateColorAsState(if (ligado) tokens.containerAcento else Color.Transparent, label = "fundoFormato")
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier
            .escalaPressionado(interactionSource, 0.88f)
            .size(if (tokens.densidadeCompacta) 36.dp else 40.dp)
            .clip(forma)
            .background(fundo, forma)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = aoTocar)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides if (ligado) tokens.sobreContainerAcento else tokens.textoPrincipal,
        ) { conteudo() }
    }
}

@Composable
private fun Letra(letra: String, estilo: TextStyle, sufixo: String? = null) {
    val cor = androidx.compose.material3.LocalContentColor.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text(letra, style = estilo.merge(TextStyle(color = cor, fontSize = if (estilo.fontSize.isSpecified()) estilo.fontSize else 17.sp)))
        if (sufixo != null) Text(sufixo, style = TextStyle(color = cor, fontSize = 11.sp, fontWeight = FontWeight.Bold))
    }
}

private fun androidx.compose.ui.unit.TextUnit.isSpecified() = this != androidx.compose.ui.unit.TextUnit.Unspecified

@Composable
private fun Divisor() {
    val tokens = LocalTokensVisual.current
    Spacer(Modifier.padding(horizontal = 4.dp).width(tokens.larguraBorda.coerceAtLeast(1.dp)).height(22.dp).background(tokens.borda))
}

@Composable
private fun IconeListaMarcador() {
    val cor = androidx.compose.material3.LocalContentColor.current
    Canvas(Modifier.size(20.dp)) {
        val u = size.minDimension / 24f
        for (i in 0..2) {
            val y = (6f + 6f * i) * u
            drawCircle(cor, 1.6f * u, Offset(5f * u, y))
            drawLine(cor, Offset(9.5f * u, y), Offset(20f * u, y), 1.8f * u, StrokeCap.Round)
        }
    }
}

@Composable
private fun IconeListaNumerada() {
    val cor = androidx.compose.material3.LocalContentColor.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("1.", style = TextStyle(color = cor, fontSize = 11.sp, fontWeight = FontWeight.Bold))
        Canvas(Modifier.size(width = 12.dp, height = 18.dp)) {
            val u = size.height / 18f
            for (i in 0..2) {
                val y = (4f + 5f * i) * u
                drawLine(cor, Offset(2f * u, y), Offset(size.width, y), 1.6f * u, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun IconeConcluir() {
    val tokens = LocalTokensVisual.current
    Canvas(Modifier.size(20.dp)) {
        val u = size.minDimension / 24f
        drawLine(tokens.acento, Offset(5f * u, 12.5f * u), Offset(10f * u, 17.5f * u), 2.4f * u, StrokeCap.Round)
        drawLine(tokens.acento, Offset(10f * u, 17.5f * u), Offset(19.5f * u, 7f * u), 2.4f * u, StrokeCap.Round)
    }
}

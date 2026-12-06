package br.caderno.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import br.caderno.modelo.Destino

/** Um item da lista "Inserir link": pasta ou caderno, com a profundidade na árvore. */
data class ItemDestinoLink(val id: String, val nome: String, val nivel: Int, val pasta: Boolean, val atual: Boolean)

/** Em que passo está o Inserir → Link… (null = nenhum diálogo aberto). */
sealed class PassoLink {
    /** Escolher o destino: endereço da web ou um item da árvore. */
    data class Escolher(val itens: List<ItemDestinoLink>) : PassoLink()

    /** Escolhido um caderno: o caderno inteiro ou um lugar dentro dele. */
    data class CadernoOuLugar(val id: String, val nome: String, val atual: Boolean) : PassoLink()

    /** Digitar o endereço da web ([inicial] vem da área de transferência, se tiver um). */
    data class Endereco(val inicial: String) : PassoLink()

    /** Buscando a prévia de [url] (título e imagem da página) antes de pôr o cartão. */
    data class Buscando(val url: String, val host: String) : PassoLink()
}

/** O que os diálogos de link pedem de volta. */
interface AcoesDialogoLink {
    fun escolherWeb()
    fun escolherItem(item: ItemDestinoLink)
    fun linkCaderno(id: String)
    fun escolherLugar(id: String)
    fun linkWeb(url: String)
    /** Não esperar a prévia: o cartão entra já (e ganha a prévia quando ela chegar). */
    fun inserirSemPrevia(url: String)
    fun cancelar()
}

@Composable
fun DialogoLink(passo: PassoLink, acoes: AcoesDialogoLink) {
    val tokens = LocalTokensVisual.current
    Dialog(onDismissRequest = acoes::cancelar) {
        ConteudoDialogoAnimado {
            Surface(
                shape = RoundedCornerShape(tokens.raioDialogo),
                color = tokens.superficiePainel,
                contentColor = tokens.textoPrincipal,
                shadowElevation = tokens.elevacaoFlutuante,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                modifier = Modifier.widthIn(min = 280.dp, max = 420.dp),
            ) {
                AnimatedContent(
                    targetState = passo,
                    transitionSpec = {
                        val avancando = initialState is PassoLink.Escolher && targetState !is PassoLink.Escolher
                        if (avancando) {
                            (slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(200)))
                                .togetherWith(slideOutHorizontally(tween(180)) { -it / 4 } + fadeOut(tween(150)))
                        } else {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        }
                    },
                    label = "passoLink",
                ) { p ->
                    when (p) {
                        is PassoLink.Escolher -> ConteudoEscolherDestino(p.itens, acoes)
                        is PassoLink.CadernoOuLugar -> ConteudoCadernoOuLugar(p, acoes)
                        is PassoLink.Endereco -> ConteudoEndereco(p.inicial, acoes)
                        is PassoLink.Buscando -> ConteudoBuscando(p, acoes)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConteudoEscolherDestino(itens: List<ItemDestinoLink>, acoes: AcoesDialogoLink) {
    val tokens = LocalTokensVisual.current
    MolduraConteudoLink(
        icone = { IconeLink(Modifier.size(22.dp)) },
        titulo = "Inserir link",
        subtitulo = "Para onde o link leva?",
        aoCancelar = acoes::cancelar,
    ) {
        CartaoOpcaoLink(
            icone = { IconeWeb() },
            titulo = "Endereço da web",
            descricao = "Abre uma página no navegador",
            onClick = acoes::escolherWeb,
        )
        Text(
            "Cadernos e pastas",
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textoSecundario,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
        )
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(itens, key = { it.id }) { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.raioBotao))
                        .background(if (item.atual) tokens.superficieCard else Color.Transparent)
                        .clickable(role = Role.Button) { acoes.escolherItem(item) }
                        .heightIn(min = 44.dp)
                        .padding(start = (8 + 20 * item.nivel).dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(LocalContentColor provides tokens.textoPrincipal) {
                        if (item.pasta) IconePasta(aberta = false) else IconeCaderno(destaque = item.atual)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        item.nome,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = tokens.textoPrincipal,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.atual) {
                        Spacer(Modifier.width(8.dp))
                        Text("este", style = MaterialTheme.typography.labelSmall, color = tokens.acento)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConteudoCadernoOuLugar(passo: PassoLink.CadernoOuLugar, acoes: AcoesDialogoLink) {
    MolduraConteudoLink(
        icone = { IconeCaderno(destaque = true, modifier = Modifier.size(22.dp)) },
        titulo = passo.nome,
        subtitulo = if (passo.atual) "Um link para um lugar deste caderno" else "O link abre o caderno inteiro ou um lugar dele?",
        aoCancelar = acoes::cancelar,
    ) {
        // Link para o próprio caderno inteiro não leva a lugar nenhum.
        if (!passo.atual) {
            CartaoOpcaoLink(
                icone = { IconeCaderno() },
                titulo = "O caderno inteiro",
                descricao = "Abre onde ele parou",
                onClick = { acoes.linkCaderno(passo.id) },
            )
        }
        CartaoOpcaoLink(
            icone = { IconeLugar() },
            titulo = "Um lugar dentro dele",
            descricao = "Você vai até o ponto e toca em Ligar aqui",
            onClick = { acoes.escolherLugar(passo.id) },
        )
    }
}

@Composable
private fun ConteudoEndereco(inicial: String, acoes: AcoesDialogoLink) {
    val tokens = LocalTokensVisual.current
    var valor by remember { mutableStateOf(TextFieldValue(inicial, TextRange(0, inicial.length))) }
    val url = Destino.normalizarUrl(valor.text)
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val inserir = { if (url != null) acoes.linkWeb(url) }

    MolduraConteudoLink(
        icone = { IconeWeb(Modifier.size(22.dp)) },
        titulo = "Endereço da web",
        subtitulo = "O link abre no navegador",
        aoCancelar = acoes::cancelar,
        confirmar = {
            val interactionInserir = remember { MutableInteractionSource() }
            Button(
                onClick = inserir,
                enabled = url != null,
                interactionSource = interactionInserir,
                shape = RoundedCornerShape(tokens.raioBotao),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.acento, contentColor = tokens.sobreAcento),
                modifier = Modifier.escalaPressionado(interactionInserir, 0.94f),
            ) { Text("Inserir", fontWeight = FontWeight.SemiBold) }
        },
    ) {
        OutlinedTextField(
            value = valor,
            onValueChange = { valor = it },
            singleLine = true,
            placeholder = { Text("exemplo.com/pagina", color = tokens.textoSecundario) },
            shape = RoundedCornerShape(tokens.raioBotao),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = tokens.acento,
                unfocusedBorderColor = tokens.borda,
                focusedTextColor = tokens.textoPrincipal,
                unfocusedTextColor = tokens.textoPrincipal,
                cursorColor = tokens.acento,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { inserir() }),
            modifier = Modifier.fillMaxWidth().focusRequester(foco),
        )
        Text(
            when {
                valor.text.isBlank() -> "Pode colar ou digitar; o https:// é posto sozinho."
                url == null -> "Esse endereço não é válido."
                else -> "Abre $url"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (valor.text.isNotBlank() && url == null) tokens.perigo else tokens.textoSecundario,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun ConteudoBuscando(p: PassoLink.Buscando, acoes: AcoesDialogoLink) {
    val tokens = LocalTokensVisual.current
    MolduraConteudoLink(
        icone = { IconeWeb(Modifier.size(22.dp)) },
        titulo = "Buscando a prévia",
        subtitulo = p.host,
        aoCancelar = acoes::cancelar,
        confirmar = {
            TextButton(onClick = { acoes.inserirSemPrevia(p.url) }) {
                Text("Inserir sem esperar", color = tokens.acento, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 4.dp),
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), color = tokens.acento, strokeWidth = 2.dp)
            Text(
                "Lendo o título e a imagem da página…",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textoSecundario,
            )
        }
    }
}

/** Moldura interna dos diálogos de link, no mesmo desenho do diálogo de importar PDF. */
@Composable
private fun MolduraConteudoLink(
    icone: @Composable () -> Unit,
    titulo: String,
    subtitulo: String,
    aoCancelar: () -> Unit,
    confirmar: (@Composable () -> Unit)? = null,
    conteudo: @Composable () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaIcone = RoundedCornerShape(tokens.raioBotao)
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(40.dp).clip(formaIcone).background(tokens.containerAcento, formaIcone),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.sobreContainerAcento) { icone() }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    titulo,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textoPrincipal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { conteudo() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = aoCancelar) { Text("Cancelar", color = tokens.textoSecundario) }
            if (confirmar != null) {
                Spacer(Modifier.width(8.dp))
                confirmar()
            }
        }
    }
}

@Composable
private fun CartaoOpcaoLink(icone: @Composable () -> Unit, titulo: String, descricao: String, onClick: () -> Unit) {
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
        CompositionLocalProvider(LocalContentColor provides tokens.acento) { icone() }
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall, color = tokens.textoPrincipal)
            Spacer(Modifier.size(2.dp))
            Text(descricao, style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario)
        }
        CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario.copy(alpha = 0.65f)) {
            IconeSetaDireita(Modifier.size(16.dp))
        }
    }
}

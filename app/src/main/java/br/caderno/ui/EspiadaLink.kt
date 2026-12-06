package br.caderno.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** O que a espiada de um link mostra (a imagem chega depois, em [EstadoEspiada.imagem]). */
data class Espiada(
    val tipo: TipoEspiada,
    val titulo: String,
    val subtitulo: String,
    val descricao: String = "",
    /** Numa pasta: o que tem dentro (nome, é pasta?), até alguns itens. */
    val itens: List<Pair<String, Boolean>> = emptyList(),
    /** Numa pasta: quantos itens ficaram de fora da lista. */
    val mais: Int = 0,
    /** Há uma imagem para mostrar (enquanto ela carrega, fica o espaço dela). */
    val comImagem: Boolean = false,
    /** Proporção (largura / altura) do espaço da imagem. */
    val proporcao: Float = 1.6f,
    /** Texto no lugar da imagem quando não há foto (ex.: caderno ainda não aberto neste aparelho). */
    val semImagem: String? = null,
)

enum class TipoEspiada { CADERNO, LUGAR, PASTA, WEB, QUEBRADO }

class EstadoEspiada {
    var atual by mutableStateOf<Espiada?>(null)
    var imagem by mutableStateOf<ImageBitmap?>(null)
}

/** Cartão flutuante da espiada: o destino de um link sem sair de onde se está. */
@Composable
fun EspiadaLink(e: Espiada, imagem: ImageBitmap?) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioPainel)
    Surface(
        shape = forma,
        color = tokens.superficiePainel,
        contentColor = tokens.textoPrincipal,
        shadowElevation = tokens.elevacaoFlutuante,
        border = BorderStroke(tokens.larguraBorda, tokens.borda),
        modifier = Modifier.width(320.dp),
    ) {
        Column {
            if (e.comImagem) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(e.proporcao.coerceIn(1f, 2.2f)).background(tokens.superficieCard),
                    contentAlignment = Alignment.Center,
                ) {
                    if (imagem != null) {
                        Image(imagem, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                        when (e.tipo) {
                            TipoEspiada.CADERNO -> IconeCaderno(modifier = Modifier.size(18.dp))
                            TipoEspiada.LUGAR -> IconeLugar(Modifier.size(18.dp))
                            TipoEspiada.PASTA -> IconePasta(aberta = true, modifier = Modifier.size(18.dp))
                            TipoEspiada.WEB -> IconeWeb(Modifier.size(18.dp))
                            TipoEspiada.QUEBRADO -> Unit
                        }
                    }
                    Text(
                        e.titulo,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (e.subtitulo.isNotBlank()) {
                    Text(e.subtitulo, style = MaterialTheme.typography.labelMedium, color = tokens.textoSecundario, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (e.descricao.isNotBlank()) {
                    Text(e.descricao, style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                e.semImagem?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario)
                }
                if (e.itens.isNotEmpty()) {
                    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for ((nome, pasta) in e.itens) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompositionLocalProvider(LocalContentColor provides tokens.textoSecundario) {
                                    if (pasta) IconePasta(aberta = false, modifier = Modifier.size(16.dp))
                                    else IconeCaderno(modifier = Modifier.size(16.dp))
                                }
                                Text(nome, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (e.mais > 0) {
                            Text("e mais ${e.mais}", style = MaterialTheme.typography.labelSmall, color = tokens.textoSecundario)
                        }
                    }
                } else if (e.tipo == TipoEspiada.PASTA) {
                    Text("Pasta vazia", style = MaterialTheme.typography.bodySmall, color = tokens.textoSecundario)
                }
            }
        }
    }
}

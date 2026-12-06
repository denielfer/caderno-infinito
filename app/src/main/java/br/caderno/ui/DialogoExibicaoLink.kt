package br.caderno.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import br.caderno.modelo.ExibicaoLink
import br.caderno.modelo.IdElemento

/**
 * Os links selecionados ([ids]) e como eles mostram o destino agora: [atual] é a escolha comum a
 * todos (null: seguem os Ajustes, ou cada um está de um jeito).
 */
data class EscolhaExibicao(val ids: List<IdElemento>, val atual: ExibicaoLink?, val todosNoPadrao: Boolean)

/** "Exibir" do menu da seleção: só a imagem, só os dados, os dois, vivo, ou o padrão dos Ajustes. */
@Composable
fun DialogoExibicaoLink(
    escolha: EscolhaExibicao,
    padrao: ExibicaoLink,
    aoEscolher: (ExibicaoLink?) -> Unit,
    aoCancelar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    Dialog(onDismissRequest = aoCancelar) {
        ConteudoDialogoAnimado {
            Surface(
                shape = RoundedCornerShape(tokens.raioDialogo),
                color = tokens.superficiePainel,
                contentColor = tokens.textoPrincipal,
                shadowElevation = tokens.elevacaoFlutuante,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                modifier = Modifier.widthIn(min = 280.dp, max = 380.dp),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (escolha.ids.size == 1) "Como mostrar o link" else "Como mostrar os ${escolha.ids.size} links",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Imagem e dados valem quando o destino tem imagem (a da página ou a foto do caderno).",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textoSecundario,
                    )
                    OpcaoExibicao(
                        titulo = "Como nos Ajustes",
                        descricao = "Hoje: ${padrao.rotulo.lowercase()}",
                        selecionada = escolha.todosNoPadrao,
                    ) { aoEscolher(null) }
                    for (e in ExibicaoLink.entries) {
                        OpcaoExibicao(
                            titulo = e.rotulo,
                            descricao = when (e) {
                                ExibicaoLink.AMBOS -> "A imagem, o título e a descrição"
                                ExibicaoLink.IMAGEM -> "Só a imagem, ocupando o cartão"
                                ExibicaoLink.DADOS -> "Título, descrição e site, sem a imagem"
                                ExibicaoLink.VIVO -> "Links da web: tocar no cartão toca o vídeo ou abre a página ali mesmo"
                            },
                            selecionada = !escolha.todosNoPadrao && escolha.atual == e,
                        ) { aoEscolher(e) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = aoCancelar) { Text("Cancelar", color = tokens.textoSecundario) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpcaoExibicao(titulo: String, descricao: String, selecionada: Boolean, onClick: () -> Unit) {
    val tokens = LocalTokensVisual.current
    val forma = RoundedCornerShape(tokens.raioBotao)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(if (selecionada) tokens.containerAcento else tokens.superficieCard, forma)
            .border(if (selecionada) 1.5.dp else tokens.larguraBorda, if (selecionada) tokens.acento else tokens.borda, forma)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                titulo,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selecionada) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selecionada) tokens.sobreContainerAcento else tokens.textoPrincipal,
            )
            Text(descricao, style = MaterialTheme.typography.bodySmall, color = if (selecionada) tokens.sobreContainerAcento.copy(alpha = 0.8f) else tokens.textoSecundario)
        }
        if (selecionada) Text("✓", color = tokens.acento, fontWeight = FontWeight.Bold)
    }
}

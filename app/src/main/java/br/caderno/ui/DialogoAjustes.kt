package br.caderno.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Ajustes do app (não do caderno): posição da barra, botões da caneta e modo diagnóstico. */
@Composable
fun DialogoAjustes(estado: EstadoApp, acoes: AcoesCanvas, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
        title = { Text("Ajustes") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TituloSecao("Posição da barra")
                Column(Modifier.selectableGroup()) {
                    for (l in LayoutBarra.entries) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .selectable(
                                    selected = estado.layoutBarra == l,
                                    role = Role.RadioButton,
                                    onClick = { estado.escolherLayoutBarra(l) },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = estado.layoutBarra == l, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(l.rotulo)
                        }
                    }
                }

                TituloSecao("Botões da caneta")
                LinhaInterruptor("Inverter os botões", estado.trocarBotoesCaneta) { estado.escolherTrocarBotoes(it) }
                Text(
                    "Normal: botão de baixo alterna a borracha e o de cima abre o anel de cores.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                TituloSecao("Diagnóstico")
                LinhaInterruptor("Modo diagnóstico", estado.diagnostico) { estado.escolherDiagnostico(it) }
                if (estado.diagnostico) {
                    OutlinedButton(
                        onClick = {
                            acoes.gerarTracosDeTeste(2000)
                            aoFechar() // para ver o resultado no caderno
                        },
                    ) { Text("Gerar 2000 traços de teste") }
                }
            }
        },
    )
}

@Composable
private fun TituloSecao(texto: String) {
    Text(
        texto,
        Modifier.padding(top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun LinhaInterruptor(texto: String, ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = ligado, role = Role.Switch, onValueChange = aoMudar),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f))
        Switch(checked = ligado, onCheckedChange = null)
    }
}

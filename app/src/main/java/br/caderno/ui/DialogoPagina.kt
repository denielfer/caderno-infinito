package br.caderno.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

/**
 * Escolher a página de um visualizador de PDF: deslizador de 1 a [total] e campo para digitar o
 * número. [atual] e o valor de [aoEscolher] contam a partir de 0.
 */
@Composable
fun DialogoEscolherPagina(
    atual: Int,
    total: Int,
    aoEscolher: (Int) -> Unit,
    aoCancelar: () -> Unit,
) {
    val tokens = LocalTokensVisual.current
    val formaDialogo = RoundedCornerShape(tokens.raioDialogo)
    // Número mostrado, de 1 a total.
    var numero by remember { mutableStateOf(atual + 1) }
    var texto by remember { mutableStateOf((atual + 1).toString()) }

    fun ir() = aoEscolher((numero - 1).coerceIn(0, total - 1))

    Dialog(onDismissRequest = aoCancelar) {
        ConteudoDialogoAnimado {
            Surface(
                shape = formaDialogo,
                color = tokens.superficiePainel,
                contentColor = tokens.textoPrincipal,
                shadowElevation = tokens.elevacaoFlutuante,
                border = BorderStroke(tokens.larguraBorda, tokens.borda),
                modifier = Modifier.widthIn(min = 300.dp, max = 400.dp),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Ir para a página", style = MaterialTheme.typography.titleMedium, color = tokens.textoPrincipal)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = texto,
                            onValueChange = { novo ->
                                val so = novo.filter { it.isDigit() }.take(6)
                                texto = so
                                so.toIntOrNull()?.let { numero = it.coerceIn(1, total) }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { ir() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = tokens.acento,
                                unfocusedBorderColor = tokens.borda,
                                cursorColor = tokens.acento,
                                focusedTextColor = tokens.textoPrincipal,
                                unfocusedTextColor = tokens.textoPrincipal,
                            ),
                            modifier = Modifier.width(110.dp),
                        )
                        Text("de $total", style = MaterialTheme.typography.bodyLarge, color = tokens.textoSecundario)
                    }
                    if (total > 1) {
                        Slider(
                            value = numero.toFloat(),
                            onValueChange = {
                                numero = it.roundToInt().coerceIn(1, total)
                                texto = numero.toString()
                            },
                            valueRange = 1f..total.toFloat(),
                            steps = if (total <= 60) (total - 2).coerceAtLeast(0) else 0,
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.acento,
                                activeTrackColor = tokens.acento,
                                inactiveTrackColor = tokens.borda,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = aoCancelar) { Text("Cancelar", color = tokens.textoSecundario) }
                        Button(
                            onClick = { ir() },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.acento, contentColor = tokens.sobreAcento),
                        ) { Text("Ir") }
                    }
                }
            }
        }
    }
}

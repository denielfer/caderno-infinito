package br.caderno.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Faixa embaixo da tela enquanto se escolhe o lugar de um link: navega-se até o lugar (pode
 * trocar de caderno pela gaveta) e toca-se em "Ligar aqui".
 */
@Composable
fun FaixaEscolherLugar(aoCancelar: () -> Unit, aoLigar: () -> Unit) {
    val tokens = LocalTokensVisual.current
    Surface(
        modifier = Modifier.padding(16.dp).widthIn(max = 640.dp),
        shape = RoundedCornerShape(tokens.raioBarraFlutuante),
        color = tokens.superficieBarraFlutuante,
        contentColor = tokens.textoPrincipal,
        shadowElevation = tokens.elevacaoFlutuante,
        border = BorderStroke(tokens.larguraBorda, tokens.borda),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.acento) {
                IconeLugar(Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f, fill = false)) {
                Text("Escolha o lugar do link", style = MaterialTheme.typography.titleSmall, color = tokens.textoPrincipal)
                Text(
                    "Vá até o ponto (pode trocar de caderno) e toque em Ligar aqui",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textoSecundario,
                )
            }
            TextButton(onClick = aoCancelar) { Text("Cancelar", color = tokens.textoSecundario) }
            Button(
                onClick = aoLigar,
                shape = RoundedCornerShape(tokens.raioBotao),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.acento, contentColor = tokens.sobreAcento),
            ) { Text("Ligar aqui", fontWeight = FontWeight.SemiBold) }
        }
    }
}

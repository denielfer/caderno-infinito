package br.caderno.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.caderno.sinc.AcoesSinc
import br.caderno.sinc.EnderecoHub
import br.caderno.sinc.EstadoSinc
import br.caderno.sinc.TextosSinc
import kotlinx.coroutines.delay

/**
 * Ajustes > "Cópia no PC": parear com o Hub (endereço + código de 6 números), ver quando foi a
 * última cópia, sincronizar agora e desligar.
 */
@Composable
fun SecaoCopiaPc(sinc: EstadoSinc, acoes: AcoesSinc, tokens: TokensVisual) {
    Column {
        Row(
            modifier = Modifier.padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.acento) { IconeComputador(Modifier.size(16.dp)) }
            Text(
                text = "Cópia no PC",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                color = tokens.textoSecundario,
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(tokens.raioPainel),
            color = tokens.superficieCard,
            border = BorderStroke(tokens.larguraBorda, tokens.borda),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (sinc.ligada) Ligada(sinc, acoes, tokens) else Desligada(sinc, acoes, tokens)
            }
        }
    }
}

@Composable
private fun Ligada(sinc: EstadoSinc, acoes: AcoesSinc, tokens: TokensVisual) {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            agora = System.currentTimeMillis()
            delay(20_000)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "Ligada · PC ${sinc.endereco?.let { EnderecoHub.paraMostrar(it) } ?: ""}",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.textoPrincipal,
        )
        Text(
            if (sinc.sincronizando) "Copiando…" else TextosSinc.ultimaCopia(sinc.ultimaSincEm, agora),
            fontSize = 13.sp,
            color = tokens.textoSecundario,
        )
        sinc.erro?.let { Text(it, fontSize = 13.sp, color = tokens.perigo) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = { acoes.sincronizarAgora() },
            enabled = !sinc.sincronizando,
            shape = RoundedCornerShape(tokens.raioBotao),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = tokens.containerAcento,
                contentColor = tokens.sobreContainerAcento,
            ),
        ) {
            if (sinc.sincronizando) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = tokens.sobreContainerAcento,
                )
                Spacer(Modifier.size(8.dp))
            }
            Text("Sincronizar agora")
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { acoes.desligar() }) { Text("Desligar", color = tokens.perigo) }
    }
}

@Composable
private fun Desligada(sinc: EstadoSinc, acoes: AcoesSinc, tokens: TokensVisual) {
    var endereco by remember { mutableStateOf(sinc.endereco?.let { EnderecoHub.paraMostrar(it) } ?: "") }
    var codigo by remember { mutableStateOf("") }
    val parear = { if (!sinc.pareando) acoes.parear(endereco, codigo) }
    Text(
        "Guarda uma cópia de todos os cadernos no Hub do PC, pela rede de casa. Se o tablet for " +
            "trocado ou o app reinstalado, é só parear de novo que tudo volta.",
        fontSize = 13.sp,
        color = tokens.textoSecundario,
    )
    sinc.erro?.let { Text(it, fontSize = 13.sp, color = tokens.perigo) }
    val cores = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.acento,
        unfocusedBorderColor = tokens.borda,
        focusedTextColor = tokens.textoPrincipal,
        unfocusedTextColor = tokens.textoPrincipal,
        focusedLabelColor = tokens.acento,
        unfocusedLabelColor = tokens.textoSecundario,
        cursorColor = tokens.acento,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = endereco,
            onValueChange = { endereco = it },
            singleLine = true,
            label = { Text("Endereço do PC") },
            placeholder = { Text("192.168.0.10", color = tokens.textoSecundario) },
            shape = RoundedCornerShape(tokens.raioBotao),
            colors = cores,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.weight(1.4f),
        )
        OutlinedTextField(
            value = codigo,
            onValueChange = { t -> codigo = t.filter { it.isDigit() }.take(6) },
            singleLine = true,
            label = { Text("Código") },
            placeholder = { Text("000000", color = tokens.textoSecundario) },
            shape = RoundedCornerShape(tokens.raioBotao),
            colors = cores,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { parear() }),
            modifier = Modifier.weight(1f),
        )
    }
    Text(
        "No Hub do PC: Sincronização de celulares > Parear um celular > Gerar código.",
        fontSize = 12.sp,
        color = tokens.textoSecundario,
    )
    sinc.erroPareamento?.let { Text(it, fontSize = 13.sp, color = tokens.perigo) }
    FilledTonalButton(
        onClick = parear,
        enabled = !sinc.pareando && endereco.isNotBlank() && codigo.length == 6,
        shape = RoundedCornerShape(tokens.raioBotao),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = tokens.acento,
            contentColor = tokens.sobreAcento,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (sinc.pareando) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = tokens.sobreAcento)
            Spacer(Modifier.size(8.dp))
            Text("Pareando…")
        } else {
            Text("Parear")
        }
    }
}

/** Um monitor (a cópia fica no PC). */
@Composable
fun IconeComputador(modifier: Modifier = Modifier.size(16.dp)) {
    val cor = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(cor.copy(alpha = 0.13f), Offset(3f * u, 4f * u), Size(18f * u, 12.5f * u), CornerRadius(2.5f * u, 2.5f * u))
        drawRoundRect(cor, Offset(3f * u, 4f * u), Size(18f * u, 12.5f * u), CornerRadius(2.5f * u, 2.5f * u), style = Stroke(1.8f * u))
        drawLine(cor, Offset(12f * u, 16.5f * u), Offset(12f * u, 20f * u), strokeWidth = 1.8f * u)
        drawLine(cor, Offset(8f * u, 20f * u), Offset(16f * u, 20f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    }
}

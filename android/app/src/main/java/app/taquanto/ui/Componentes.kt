package app.taquanto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.taquanto.R
import app.taquanto.dominio.Formato
import app.taquanto.ui.tema.EstiloPreco
import java.time.DateTimeException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Preço de encarte: reais grandes e centavos no alto. O leitor de tela ouve o valor inteiro. */
@Composable
fun Preco(valor: Double, tamanho: TextUnit, modifier: Modifier = Modifier, cor: Color = LocalContentColor.current) {
    val partes = Formato.partes(valor)
    val falado = Formato.reais(valor)
    Row(modifier.clearAndSetSemantics { contentDescription = falado }) {
        val menor = EstiloPreco.copy(fontSize = tamanho * 0.46f, lineHeight = tamanho * 0.62f, color = cor)
        Text("R$ ", style = menor)
        Text(partes.reais, style = EstiloPreco.copy(fontSize = tamanho, lineHeight = tamanho, color = cor))
        Text(",${partes.centavos}", style = menor)
    }
}

@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier.semantics { heading() },
        style = MaterialTheme.typography.displaySmall,
    )
}

@Composable
fun Subtitulo(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Tela vazia que diz o que fazer em seguida. */
@Composable
fun Recado(
    titulo: String,
    texto: String,
    modifier: Modifier = Modifier,
    botao: String? = null,
    aoTocar: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            texto,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (botao != null) Button(onClick = aoTocar, Modifier.padding(top = 12.dp)) { Text(botao) }
    }
}

private val hora = DateTimeFormatter.ofPattern("HH:mm")
private val dia = DateTimeFormatter.ofPattern("dd/MM")

/** "hoje às 13:02", no fuso do celular. */
@Composable
fun quando(iso: String): String? {
    val momento = try {
        OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault())
    } catch (e: DateTimeException) {
        return null
    }
    val hoje = LocalDate.now()
    return when (momento.toLocalDate()) {
        hoje -> stringResource(R.string.quando_hoje, momento.format(hora))
        hoje.minusDays(1) -> stringResource(R.string.quando_ontem, momento.format(hora))
        else -> stringResource(R.string.quando_dia, momento.format(dia), momento.format(hora))
    }
}

/** Mostra a mensagem uma vez e avisa o ViewModel que ela já foi vista. */
@Composable
fun AvisoUmaVez(aviso: String?, mostrar: suspend (String) -> Unit, aoMostrar: () -> Unit) {
    val mostrarAtual by rememberUpdatedState(mostrar)
    val aoMostrarAtual by rememberUpdatedState(aoMostrar)
    LaunchedEffect(aviso) {
        if (aviso != null) {
            mostrarAtual(aviso)
            aoMostrarAtual()
        }
    }
}

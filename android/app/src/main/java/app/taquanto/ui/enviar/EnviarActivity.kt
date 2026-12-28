package app.taquanto.ui.enviar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.taquanto.R
import app.taquanto.ui.Recado
import app.taquanto.ui.Titulo
import app.taquanto.ui.tema.TaQuantoTema

/** Recebe imagens e PDFs compartilhados por outros apps, como o WhatsApp. */
class EnviarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val arquivos = arquivosCompartilhados(intent)
        setContent {
            TaQuantoTema {
                Scaffold { margens -> EnviarTela(arquivos, ::finish, Modifier.padding(margens)) }
            }
        }
    }

    private fun arquivosCompartilhados(intent: Intent): List<Uri> {
        val uris = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        // Só conteúdo que outro app compartilhou; nunca um caminho de arquivo direto.
        return uris.filter { it.scheme == "content" }
    }
}

@Composable
private fun EnviarTela(
    arquivos: List<Uri>,
    aoFechar: () -> Unit,
    modifier: Modifier = Modifier,
    vm: EnviarViewModel = viewModel(factory = EnviarViewModel.Fabrica),
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            estado.carregando -> Unit
            arquivos.isEmpty() -> Recado(
                stringResource(R.string.enviar_sem_arquivo), "",
                botao = stringResource(R.string.enviar_fechar), aoTocar = aoFechar,
            )
            estado.enviado -> Recado(
                stringResource(R.string.enviar_feito_titulo), stringResource(R.string.enviar_feito_texto),
                botao = stringResource(R.string.enviar_fechar), aoTocar = aoFechar,
            )
            estado.mercados.isEmpty() -> Recado(
                stringResource(R.string.conectar_titulo), stringResource(R.string.enviar_sem_servidor),
                botao = stringResource(R.string.enviar_fechar), aoTocar = aoFechar,
            )
            else -> Escolha(estado, arquivos, vm)
        }
    }
}

@Composable
private fun Escolha(estado: EnviarEstado, arquivos: List<Uri>, vm: EnviarViewModel) {
    Titulo(stringResource(R.string.enviar_titulo))
    Text(
        pluralStringResource(R.plurals.enviar_paginas, arquivos.size, arquivos.size),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(Modifier.selectableGroup()) {
        estado.mercados.forEach { mercado ->
            val escolhido = estado.escolhido == mercado.id
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .selectable(escolhido, role = Role.RadioButton, onClick = { vm.escolher(mercado.id) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                RadioButton(selected = escolhido, onClick = null)
                Text(mercado.nome, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    estado.erro?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    Button(
        onClick = { vm.enviar(arquivos) },
        enabled = estado.escolhido != null && !estado.enviando,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(if (estado.enviando) R.string.enviar_enviando else R.string.enviar_botao))
    }
}

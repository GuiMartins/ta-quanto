package app.taquanto.ui.ajustes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.taquanto.R
import app.taquanto.dados.ImagensDoWhatsApp
import app.taquanto.ui.Subtitulo
import app.taquanto.ui.Titulo

@Composable
fun AjustesTela(
    modifier: Modifier = Modifier,
    vm: AjustesViewModel = viewModel(factory = AjustesViewModel.Fabrica),
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    val foco = LocalFocusManager.current
    val conectar = { foco.clearFocus(); vm.conectar() }

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Titulo(stringResource(R.string.ajustes_titulo))

        Subtitulo(stringResource(R.string.ajustes_servidor), Modifier.padding(top = 8.dp))
        val erro = estado.erro
        OutlinedTextField(
            value = estado.endereco,
            onValueChange = vm::mudarEndereco,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ajustes_endereco)) },
            placeholder = { Text(stringResource(R.string.ajustes_endereco_dica)) },
            singleLine = true,
            isError = erro != null,
            supportingText = if (erro != null) { { Text(erro) } } else null,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next,
            ),
        )
        OutlinedTextField(
            value = estado.codigo,
            onValueChange = vm::mudarCodigo,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ajustes_codigo)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { conectar() }),
        )
        Button(
            onClick = { conectar() },
            enabled = estado.endereco.isNotBlank() && !estado.conectando && !estado.conectado,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(
                    when {
                        estado.conectando -> R.string.ajustes_conectando
                        estado.conectado -> R.string.ajustes_conectado
                        else -> R.string.ajustes_conectar
                    },
                ),
            )
        }

        Subtitulo(stringResource(R.string.ajustes_precos), Modifier.padding(top = 20.dp))
        Opcao(R.string.ajustes_clube, R.string.ajustes_clube_texto, estado.usarClube, vm::usarClube)

        Subtitulo(stringResource(R.string.ajustes_encartes), Modifier.padding(top = 20.dp))
        val contexto = LocalContext.current
        var permitido by remember { mutableStateOf(ImagensDoWhatsApp.permitido(contexto)) }
        var recusado by remember { mutableStateOf(false) }
        // A permissão pode mudar nos ajustes do Android enquanto o app está aberto.
        LifecycleResumeEffect(Unit) {
            permitido = ImagensDoWhatsApp.permitido(contexto)
            onPauseOrDispose {}
        }
        val pedirFotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { aceitou ->
            permitido = aceitou
            recusado = !aceitou
            if (aceitou) vm.encartesAutomaticos(true)
        }
        Opcao(
            R.string.ajustes_whatsapp,
            if (recusado && !permitido) R.string.ajustes_whatsapp_recusado else R.string.ajustes_whatsapp_texto,
            estado.encartesAutomaticos && permitido,
        ) { ligado ->
            if (ligado && !permitido) pedirFotos.launch(ImagensDoWhatsApp.PERMISSAO) else vm.encartesAutomaticos(ligado)
        }

        Text(
            stringResource(R.string.ajustes_aviso),
            Modifier.padding(top = 20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Opcao(@StringRes titulo: Int, @StringRes texto: Int, ligada: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(ligada, role = Role.Switch, onValueChange = aoMudar)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(titulo), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(texto),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = ligada, onCheckedChange = null)
    }
}

package app.taquanto.ui.ajustes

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.taquanto.R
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
        Row(
            Modifier.fillMaxWidth()
                .toggleable(estado.usarClube, role = Role.Switch, onValueChange = vm::usarClube)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ajustes_clube), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.ajustes_clube_texto),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = estado.usarClube, onCheckedChange = null)
        }

        Text(
            stringResource(R.string.ajustes_aviso),
            Modifier.padding(top = 20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

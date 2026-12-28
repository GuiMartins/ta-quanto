package app.taquanto.ui.mercados

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.taquanto.R
import app.taquanto.dominio.Mercado
import app.taquanto.ui.AvisoUmaVez
import app.taquanto.ui.Recado
import app.taquanto.ui.Titulo
import app.taquanto.ui.quando

/** Tipos aceitos pelo seletor de arquivos do Android. */
private val TiposDeEncarte = arrayOf("image/*", "application/pdf")

@Composable
fun MercadosTela(
    aoAvisar: suspend (String) -> Unit,
    irParaAjustes: () -> Unit,
    modifier: Modifier = Modifier,
    vm: MercadosViewModel = viewModel(factory = MercadosViewModel.Fabrica),
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    var enviandoPara by rememberSaveable { mutableStateOf<String?>(null) }
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        enviandoPara?.let { vm.enviar(it, uris) }
        enviandoPara = null
    }

    LifecycleStartEffect(vm) {
        vm.acompanhar()
        onStopOrDispose { }
    }
    AvisoUmaVez(estado.aviso, aoAvisar, vm::dispensarAviso)

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp, 28.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Titulo(stringResource(R.string.mercados_titulo)) }
        if (!estado.configurado || estado.mercados.isEmpty()) {
            item {
                Recado(
                    stringResource(R.string.conectar_titulo),
                    stringResource(R.string.mercados_vazio),
                    botao = stringResource(R.string.conectar_botao),
                    aoTocar = irParaAjustes,
                )
            }
        } else {
            item {
                Text(
                    stringResource(R.string.mercados_explicacao),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Button(onClick = { vm.atualizar() }, enabled = !estado.ocupado, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_atualizar), contentDescription = null, Modifier.size(20.dp))
                    Text(
                        stringResource(if (estado.ocupado) R.string.mercados_atualizando else R.string.mercados_atualizar),
                        Modifier.padding(start = 8.dp),
                    )
                }
            }
            items(estado.mercados, key = { it.mercado.id }) { item ->
                CartaoMercado(
                    item,
                    podeEnviar = !estado.ocupado,
                    aoLigar = { vm.ligar(item.mercado.id, it) },
                    aoEnviar = {
                        enviandoPara = item.mercado.id
                        seletor.launch(TiposDeEncarte)
                    },
                )
            }
        }
    }
}

@Composable
private fun CartaoMercado(item: MercadoItem, podeEnviar: Boolean, aoLigar: (Boolean) -> Unit, aoEnviar: () -> Unit) {
    val mercado = item.mercado
    val comErro = mercado.estado == Mercado.Estado.ERRO
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(mercado.nome, style = MaterialTheme.typography.titleMedium)
                    Text(
                        resumo(mercado),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val descricao = stringResource(R.string.mercados_comparar, mercado.nome)
                Switch(item.ligado, aoLigar, Modifier.semantics { contentDescription = descricao })
            }
            if (mercado.estado == Mercado.Estado.ATUALIZANDO) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            listOf(mercado.mensagem, mercado.observacao).filter { it.isNotBlank() }.distinct().forEachIndexed { i, texto ->
                Text(
                    texto,
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (comErro && i == 0) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = aoEnviar, enabled = podeEnviar, contentPadding = PaddingValues(end = 12.dp)) {
                Icon(painterResource(R.drawable.ic_enviar), contentDescription = null, Modifier.size(20.dp))
                Text(stringResource(R.string.mercados_enviar), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun resumo(mercado: Mercado): String {
    val total = if (mercado.total == 0) stringResource(R.string.mercados_sem_ofertas)
    else pluralStringResource(R.plurals.mercados_ofertas, mercado.total, mercado.total)
    val data = mercado.atualizadoEm?.let { quando(it) } ?: return total
    return "$total, ${stringResource(R.string.mercados_quando, data)}"
}

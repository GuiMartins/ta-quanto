package app.taquanto.ui.buscar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.taquanto.R
import app.taquanto.dominio.Comparacao
import app.taquanto.dominio.Formato
import app.taquanto.dominio.LinhaComparacao
import app.taquanto.dominio.Medida
import app.taquanto.dominio.Oferta
import app.taquanto.ui.AvisoUmaVez
import app.taquanto.ui.Preco
import app.taquanto.ui.Recado
import app.taquanto.ui.Subtitulo
import app.taquanto.ui.Titulo
import app.taquanto.ui.tema.Etiqueta

private val Margem = 20.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuscarTela(
    aoAvisar: suspend (String) -> Unit,
    irParaMercados: () -> Unit,
    irParaAjustes: () -> Unit,
    modifier: Modifier = Modifier,
    vm: BuscarViewModel = viewModel(factory = BuscarViewModel.Fabrica),
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    val consulta by vm.consulta.collectAsStateWithLifecycle()

    LifecycleStartEffect(vm) {
        vm.renovar(silencioso = true)
        onStopOrDispose { }
    }
    AvisoUmaVez(estado.aviso, aoAvisar, vm::dispensarAviso)

    PullToRefreshBox(estado.renovando, { vm.renovar(silencioso = false) }, modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (consulta.isEmpty()) {
                item(key = "titulo") {
                    Titulo(stringResource(R.string.buscar_titulo), Modifier.padding(Margem, 28.dp, Margem, 4.dp))
                }
            }
            item(key = "campo") {
                CampoDeBusca(consulta, vm::buscar, vm::lembrar, Modifier.padding(horizontal = Margem, vertical = 12.dp))
            }
            val comparacao = estado.comparacao
            when {
                estado.carregando -> Unit
                !estado.configurado -> item {
                    Recado(
                        stringResource(R.string.conectar_titulo),
                        stringResource(R.string.conectar_texto),
                        botao = stringResource(R.string.conectar_botao),
                        aoTocar = irParaAjustes,
                    )
                }
                estado.totalOfertas == 0 -> item {
                    Recado(
                        stringResource(R.string.buscar_nada_carregado_titulo),
                        stringResource(R.string.buscar_nada_carregado_texto),
                        botao = stringResource(R.string.buscar_ver_mercados),
                        aoTocar = irParaMercados,
                    )
                }
                comparacao == null -> item {
                    Inicio(estado, { vm.buscar(it); vm.lembrar() }, vm::esquecerBuscas)
                }
                comparacao.todas.isEmpty() -> item {
                    Recado(stringResource(R.string.buscar_nada_titulo), stringResource(R.string.buscar_nada_texto))
                }
                else -> resultados(comparacao, estado, vm)
            }
        }
    }
}

@Composable
private fun CampoDeBusca(texto: String, aoMudar: (String) -> Unit, aoBuscar: () -> Unit, modifier: Modifier) {
    val foco = LocalFocusManager.current
    TextField(
        value = texto,
        onValueChange = aoMudar,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.buscar_dica)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
        trailingIcon = {
            if (texto.isNotEmpty()) {
                IconButton(onClick = { aoMudar("") }) {
                    Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.buscar_limpar))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Search,
        ),
        keyboardActions = KeyboardActions(onSearch = { aoBuscar(); foco.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Inicio(estado: BuscarEstado, aoEscolher: (String) -> Unit, aoEsquecer: () -> Unit) {
    Column(Modifier.padding(horizontal = Margem)) {
        Text(
            pluralStringResource(R.plurals.buscar_ofertas, estado.totalOfertas, estado.totalOfertas),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        if (estado.recentes.isEmpty()) {
            Subtitulo(stringResource(R.string.buscar_comece))
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                stringArrayResource(R.array.sugestoes).forEach { sugestao ->
                    SuggestionChip(onClick = { aoEscolher(sugestao) }, label = { Text(sugestao) })
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Subtitulo(stringResource(R.string.buscar_recentes), Modifier.weight(1f))
                TextButton(onClick = aoEsquecer) { Text(stringResource(R.string.buscar_recentes_apagar)) }
            }
            estado.recentes.forEach { busca ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { aoEscolher(busca) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_historico),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(busca, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun LazyListScope.resultados(comparacao: Comparacao, estado: BuscarEstado, vm: BuscarViewModel) {
    item(key = "filtros") { Filtros(comparacao, estado.tamanho, vm) }

    val medida = comparacao.porMedida.takeIf { comparacao.ordenadoPorMedida }
    comparacao.linhas.firstOrNull()?.let { primeira ->
        item(key = "etiqueta") {
            EtiquetaVencedora(primeira, medida, estado.usarClube, Modifier.padding(horizontal = Margem))
        }
    }
    val outras = comparacao.linhas.drop(1)
    if (outras.isNotEmpty()) {
        item(key = "outros") {
            Surface(
                Modifier.fillMaxWidth().padding(Margem, 12.dp, Margem, 0.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Column {
                    outras.forEachIndexed { i, linha ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LinhaMercado(linha, medida, estado.usarClube)
                    }
                }
            }
        }
    }
    if (comparacao.semOferta.isNotEmpty()) {
        item(key = "sem-oferta") {
            Text(
                stringResource(R.string.buscar_sem_oferta, comparacao.semOferta.joinToString { it.nome }),
                Modifier.padding(horizontal = Margem, vertical = 14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (comparacao.todas.size > comparacao.linhas.size) {
        val nomes = estado.mercados.associate { it.id to it.nome }
        item(key = "todas") {
            Subtitulo(stringResource(R.string.buscar_todas), Modifier.padding(Margem, 20.dp, Margem, 4.dp))
        }
        items(comparacao.todas, key = { it.id }) { oferta ->
            LinhaOferta(oferta, nomes[oferta.mercadoId].orEmpty(), estado.usarClube)
        }
    }
}

@Composable
private fun Filtros(comparacao: Comparacao, tamanho: String?, vm: BuscarViewModel) {
    val medida = comparacao.porMedida
    val podeMedir = medida != null && (comparacao.ordenadoPorMedida || comparacao.tamanhos.isNotEmpty())
    if (comparacao.tamanhos.isEmpty() && !podeMedir) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = Margem),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        if (medida != null && podeMedir) {
            item {
                FilterChip(
                    selected = comparacao.ordenadoPorMedida,
                    onClick = { vm.compararPorMedida(!comparacao.ordenadoPorMedida) },
                    label = {
                        Text(
                            if (medida == Medida.Tipo.UNIDADE) stringResource(R.string.buscar_por_unidade)
                            else stringResource(R.string.buscar_por_medida, medida.sufixo),
                        )
                    },
                )
            }
        }
        if (comparacao.tamanhos.isNotEmpty()) {
            item {
                FilterChip(
                    selected = tamanho == null,
                    onClick = { vm.escolherTamanho(null) },
                    label = { Text(stringResource(R.string.buscar_todos_tamanhos)) },
                )
            }
            items(comparacao.tamanhos) { opcao ->
                FilterChip(
                    selected = tamanho == opcao,
                    onClick = { vm.escolherTamanho(if (tamanho == opcao) null else opcao) },
                    label = { Text(opcao) },
                )
            }
        }
    }
}

/** A etiqueta de gôndola: o único amarelo da tela é o preço que vale a pena. */
@Composable
private fun EtiquetaVencedora(linha: LinhaComparacao, medida: Medida.Tipo?, usarClube: Boolean, modifier: Modifier) {
    val mercado = linha.mercado.nome
    val descricao = stringResource(R.string.oferta_mais_barato, mercado)
    Surface(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        color = Etiqueta.fundo,
        contentColor = Etiqueta.texto,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)) {
            Text(
                mercado,
                Modifier.semantics { contentDescription = descricao },
                style = MaterialTheme.typography.titleLarge,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Preco(linha.oferta.precoPara(usarClube), 76.sp)
                Spacer(Modifier.weight(1f))
                if (medida != null) {
                    Text(
                        porMedida(linha.valor, medida),
                        Modifier.padding(bottom = 10.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Text(linha.oferta.nome, style = MaterialTheme.typography.bodyLarge)
            Detalhes(linha.oferta, usarClube, linha.mercado.observacao, Etiqueta.textoSuave)
        }
    }
}

@Composable
private fun LinhaMercado(linha: LinhaComparacao, medida: Medida.Tipo?, usarClube: Boolean) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(linha.mercado.nome, style = MaterialTheme.typography.titleMedium)
            Text(
                linha.oferta.nome,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Detalhes(linha.oferta, usarClube, linha.mercado.observacao, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Preco(linha.oferta.precoPara(usarClube), 36.sp)
            val diferenca = stringResource(R.string.oferta_diferenca, Formato.reais(linha.diferenca))
            Text(
                when {
                    linha.diferenca < 0.005 -> stringResource(R.string.oferta_mesmo_preco)
                    medida != null -> "$diferenca/${medida.sufixo}"
                    else -> diferenca
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LinhaOferta(oferta: Oferta, mercado: String, usarClube: Boolean) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = Margem, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(oferta.nome, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                mercado,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box { Preco(oferta.precoPara(usarClube), 26.sp) }
    }
}

/** Preço por kg, validade, clube e condições: o que pode mudar a decisão. */
@Composable
private fun Detalhes(oferta: Oferta, usarClube: Boolean, observacao: String, cor: Color) {
    val partes = buildList {
        val clube = oferta.precoClube
        if (clube != null) {
            if (usarClube) {
                add(stringResource(R.string.oferta_preco_clube))
                add(stringResource(R.string.oferta_normal, Formato.reais(oferta.preco)))
            } else {
                add(stringResource(R.string.oferta_clube, Formato.reais(clube)))
            }
        }
        if (oferta.condicao.isNotBlank()) add(oferta.condicao)
        oferta.validoAte?.let { add(stringResource(R.string.oferta_ate, Formato.diaMes(it))) }
        if (observacao.isNotBlank()) add(observacao)
    }
    if (partes.isEmpty()) return
    Text(
        partes.joinToString(" · "),
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = cor,
    )
}

@Composable
private fun porMedida(valor: Double, medida: Medida.Tipo): String =
    stringResource(R.string.oferta_por, Formato.reais(valor), medida.sufixo)

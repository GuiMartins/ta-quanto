package app.taquanto.ui.buscar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.taquanto.dados.Ajustes
import app.taquanto.dados.ErroServidor
import app.taquanto.dados.Preferencias
import app.taquanto.dados.Repositorio
import app.taquanto.dominio.Comparacao
import app.taquanto.dominio.Comparador
import app.taquanto.dominio.Criterios
import app.taquanto.dominio.Mercado
import app.taquanto.ui.fabrica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class BuscarEstado(
    val carregando: Boolean = true,
    val configurado: Boolean = true,
    val mercados: List<Mercado> = emptyList(),
    val totalOfertas: Int = 0,
    val recentes: List<String> = emptyList(),
    val usarClube: Boolean = false,
    val tamanho: String? = null,
    /** null enquanto não há busca. */
    val comparacao: Comparacao? = null,
    val renovando: Boolean = false,
    val aviso: String? = null,
)

class BuscarViewModel(
    private val repositorio: Repositorio,
    private val preferencias: Preferencias,
) : ViewModel() {

    private data class Tela(
        val consulta: String = "",
        val tamanho: String? = null,
        val porMedida: Boolean? = null,
        val renovando: Boolean = false,
        val aviso: String? = null,
    )

    private val tela = MutableStateFlow(Tela())

    /** Separado do resto para o campo de texto responder na hora. */
    private val _consulta = MutableStateFlow("")
    val consulta: StateFlow<String> = _consulta

    val estado: StateFlow<BuscarEstado> =
        combine(repositorio.estado, preferencias.ajustes, tela) { dados, ajustes, tela ->
            montar(dados, ajustes, tela)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuscarEstado())

    private fun montar(dados: Repositorio.Estado, ajustes: Ajustes, tela: Tela): BuscarEstado {
        val hoje = LocalDate.now().toString()
        val mercados = dados.retrato?.mercados.orEmpty().filter { it.id !in ajustes.mercadosDesligados }
        val ids = mercados.mapTo(mutableSetOf()) { it.id }
        val ofertas = dados.retrato?.ofertas.orEmpty()
        return BuscarEstado(
            carregando = !dados.carregado,
            configurado = ajustes.configurado,
            mercados = mercados,
            totalOfertas = ofertas.count { it.mercadoId in ids && (it.validoAte == null || it.validoAte >= hoje) },
            recentes = ajustes.buscasRecentes,
            usarClube = ajustes.usarClube,
            tamanho = tela.tamanho,
            comparacao = tela.consulta.trim().takeIf { it.length >= 2 }?.let {
                Comparador.comparar(
                    ofertas, mercados, Criterios(it, ajustes.usarClube, tela.tamanho, tela.porMedida), hoje,
                )
            },
            renovando = tela.renovando,
            aviso = tela.aviso,
        )
    }

    fun buscar(texto: String) {
        _consulta.value = texto
        tela.update { it.copy(consulta = texto, tamanho = null, porMedida = null) }
    }

    fun lembrar() {
        viewModelScope.launch { preferencias.lembrarBusca(_consulta.value) }
    }

    fun esquecerBuscas() {
        viewModelScope.launch { preferencias.esquecerBuscas() }
    }

    fun escolherTamanho(tamanho: String?) = tela.update { it.copy(tamanho = tamanho, porMedida = null) }

    fun compararPorMedida(ligado: Boolean) = tela.update { it.copy(porMedida = ligado) }

    fun dispensarAviso() = tela.update { it.copy(aviso = null) }

    /** Ao abrir o app a renovação é silenciosa: fora de casa a cópia guardada resolve. */
    fun renovar(silencioso: Boolean) {
        if (tela.value.renovando) return
        viewModelScope.launch {
            if (!preferencias.ajustes.first().configurado) return@launch
            tela.update { it.copy(renovando = !silencioso) }
            try {
                repositorio.sincronizar()
            } catch (e: ErroServidor) {
                if (!silencioso) tela.update { it.copy(aviso = e.message) }
            } finally {
                tela.update { it.copy(renovando = false) }
            }
        }
    }

    companion object {
        val Fabrica = fabrica { BuscarViewModel(it.repositorio, it.preferencias) }
    }
}

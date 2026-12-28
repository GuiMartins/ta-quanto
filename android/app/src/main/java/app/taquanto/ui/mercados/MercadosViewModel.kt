package app.taquanto.ui.mercados

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.taquanto.dados.ErroServidor
import app.taquanto.dados.Preferencias
import app.taquanto.dados.Repositorio
import app.taquanto.dominio.Mercado
import app.taquanto.ui.fabrica
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MercadosEstado(
    val mercados: List<MercadoItem> = emptyList(),
    val configurado: Boolean = true,
    val ocupado: Boolean = false,
    val aviso: String? = null,
)

data class MercadoItem(val mercado: Mercado, val ligado: Boolean)

class MercadosViewModel(
    private val repositorio: Repositorio,
    private val preferencias: Preferencias,
) : ViewModel() {

    private data class Tela(val ocupado: Boolean = false, val aviso: String? = null)

    private val tela = MutableStateFlow(Tela())
    private var acompanhamento: Job? = null

    val estado: StateFlow<MercadosEstado> =
        combine(repositorio.estado, preferencias.ajustes, tela) { dados, ajustes, tela ->
            MercadosEstado(
                mercados = dados.retrato?.mercados.orEmpty()
                    .map { MercadoItem(it, it.id !in ajustes.mercadosDesligados) },
                configurado = ajustes.configurado,
                ocupado = tela.ocupado || dados.retrato?.atualizando == true,
                aviso = tela.aviso,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MercadosEstado())

    fun ligar(id: String, ligado: Boolean) {
        viewModelScope.launch { preferencias.ligarMercado(id, ligado) }
    }

    fun atualizar(mercadoId: String? = null) = executar { repositorio.atualizarEncartes(mercadoId) }

    fun enviar(mercadoId: String, arquivos: List<Uri>) {
        if (arquivos.isEmpty()) return
        executar("Encarte enviado. A leitura leva alguns minutos.") {
            repositorio.enviarEncarte(mercadoId, arquivos)
        }
    }

    fun dispensarAviso() = tela.update { it.copy(aviso = null) }

    /** Se o servidor já estava lendo encartes quando a tela abriu, acompanha até o fim. */
    fun acompanhar() {
        if (acompanhamento?.isActive == true) return
        acompanhamento = viewModelScope.launch {
            try {
                repositorio.acompanhar()
            } catch (e: ErroServidor) {
                tela.update { it.copy(aviso = e.message) }
            }
        }
    }

    private fun executar(sucesso: String? = null, acao: suspend () -> Unit) {
        if (tela.value.ocupado) return
        tela.update { it.copy(ocupado = true) }
        viewModelScope.launch {
            try {
                acao()
                tela.update { it.copy(aviso = sucesso) }
                acompanhar()
            } catch (e: ErroServidor) {
                tela.update { it.copy(aviso = e.message) }
            } finally {
                tela.update { it.copy(ocupado = false) }
            }
        }
    }

    companion object {
        val Fabrica = fabrica { MercadosViewModel(it.repositorio, it.preferencias) }
    }
}

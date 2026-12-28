package app.taquanto.ui.enviar

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.taquanto.dados.ErroServidor
import app.taquanto.dados.Repositorio
import app.taquanto.dominio.Mercado
import app.taquanto.ui.fabrica
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EnviarEstado(
    val mercados: List<Mercado> = emptyList(),
    val escolhido: String? = null,
    val enviando: Boolean = false,
    val enviado: Boolean = false,
    val erro: String? = null,
    val carregando: Boolean = true,
)

class EnviarViewModel(private val repositorio: Repositorio) : ViewModel() {
    private val tela = MutableStateFlow(EnviarEstado())

    val estado: StateFlow<EnviarEstado> =
        combine(repositorio.estado, tela) { dados, tela ->
            tela.copy(
                // Quem depende de envio vem primeiro.
                mercados = dados.retrato?.mercados.orEmpty().sortedBy { it.automatico },
                carregando = !dados.carregado,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EnviarEstado())

    fun escolher(id: String) = tela.update { it.copy(escolhido = id, erro = null) }

    fun enviar(arquivos: List<Uri>) {
        val mercado = tela.value.escolhido ?: return
        if (tela.value.enviando || arquivos.isEmpty()) return
        tela.update { it.copy(enviando = true, erro = null) }
        viewModelScope.launch {
            try {
                repositorio.enviarEncarte(mercado, arquivos)
                tela.update { it.copy(enviando = false, enviado = true) }
            } catch (e: ErroServidor) {
                tela.update { it.copy(enviando = false, erro = e.message) }
            }
        }
    }

    companion object {
        val Fabrica = fabrica { EnviarViewModel(it.repositorio) }
    }
}

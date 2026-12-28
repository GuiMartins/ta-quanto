package app.taquanto.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.taquanto.dados.Conexao
import app.taquanto.dados.ErroServidor
import app.taquanto.dados.Preferencias
import app.taquanto.dados.Repositorio
import app.taquanto.ui.fabrica
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AjustesEstado(
    val endereco: String = "",
    val codigo: String = "",
    val usarClube: Boolean = false,
    val encartesAutomaticos: Boolean = false,
    val conectando: Boolean = false,
    val erro: String? = null,
    val conectado: Boolean = false,
)

class AjustesViewModel(
    private val repositorio: Repositorio,
    private val preferencias: Preferencias,
    private val agendarEncartes: (Boolean) -> Unit,
) : ViewModel() {
    private val _estado = MutableStateFlow(AjustesEstado())
    val estado: StateFlow<AjustesEstado> = _estado.asStateFlow()

    init {
        viewModelScope.launch {
            val salvos = preferencias.ajustes.first()
            _estado.update {
                it.copy(
                    endereco = salvos.conexao.endereco,
                    codigo = salvos.conexao.codigo,
                    usarClube = salvos.usarClube,
                    encartesAutomaticos = salvos.encartesAutomaticos,
                    conectado = salvos.configurado,
                )
            }
        }
    }

    fun mudarEndereco(texto: String) = _estado.update { it.copy(endereco = texto, erro = null, conectado = false) }

    fun mudarCodigo(texto: String) = _estado.update { it.copy(codigo = texto, erro = null, conectado = false) }

    fun usarClube(ligado: Boolean) {
        _estado.update { it.copy(usarClube = ligado) }
        viewModelScope.launch { preferencias.usarClube(ligado) }
    }

    fun encartesAutomaticos(ligado: Boolean) {
        _estado.update { it.copy(encartesAutomaticos = ligado) }
        viewModelScope.launch {
            preferencias.encartesAutomaticos(ligado)
            agendarEncartes(ligado)
        }
    }

    fun conectar() {
        val atual = _estado.value
        if (atual.conectando || atual.endereco.isBlank()) return
        _estado.update { it.copy(conectando = true, erro = null) }
        viewModelScope.launch {
            try {
                repositorio.conectar(Conexao(atual.endereco, atual.codigo))
                _estado.update { it.copy(conectando = false, conectado = true) }
                if (_estado.value.encartesAutomaticos) agendarEncartes(true)
            } catch (e: ErroServidor) {
                _estado.update { it.copy(conectando = false, erro = e.message) }
            }
        }
    }

    companion object {
        val Fabrica = fabrica { AjustesViewModel(it.repositorio, it.preferencias, it::agendarEncartes) }
    }
}

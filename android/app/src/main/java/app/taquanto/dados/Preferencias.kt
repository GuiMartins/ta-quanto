package app.taquanto.dados

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ajustes")

data class Ajustes(
    val conexao: Conexao = Conexao("", ""),
    val usarClube: Boolean = false,
    val mercadosDesligados: Set<String> = emptySet(),
    val buscasRecentes: List<String> = emptyList(),
    val encartesAutomaticos: Boolean = false,
) {
    val configurado: Boolean get() = conexao.endereco.isNotBlank()
}

class Preferencias(private val contexto: Context) {
    private object Chaves {
        val endereco = stringPreferencesKey("endereco")
        val codigo = stringPreferencesKey("codigo")
        val usarClube = booleanPreferencesKey("usar_clube")
        val desligados = stringSetPreferencesKey("mercados_desligados")
        val recentes = stringPreferencesKey("buscas_recentes")
        val encartes = booleanPreferencesKey("encartes_automaticos")
        val ultimaImagem = longPreferencesKey("ultima_imagem")
    }

    val ajustes: Flow<Ajustes> = contexto.dataStore.data.map { p ->
        Ajustes(
            conexao = Conexao(p[Chaves.endereco].orEmpty(), p[Chaves.codigo].orEmpty()),
            usarClube = p[Chaves.usarClube] ?: false,
            mercadosDesligados = p[Chaves.desligados].orEmpty(),
            buscasRecentes = p[Chaves.recentes].orEmpty().lines().filter { it.isNotBlank() },
            encartesAutomaticos = p[Chaves.encartes] ?: false,
        )
    }

    suspend fun salvarConexao(conexao: Conexao) {
        contexto.dataStore.edit {
            it[Chaves.endereco] = conexao.endereco.trim()
            it[Chaves.codigo] = conexao.codigo.trim()
        }
    }

    suspend fun usarClube(ligado: Boolean) {
        contexto.dataStore.edit { it[Chaves.usarClube] = ligado }
    }

    suspend fun encartesAutomaticos(ligado: Boolean) {
        contexto.dataStore.edit { it[Chaves.encartes] = ligado }
    }

    /** Hora, em segundos, da última imagem do WhatsApp já conferida. */
    suspend fun ultimaImagem(): Long = contexto.dataStore.data.first()[Chaves.ultimaImagem] ?: 0L

    suspend fun lembrarImagem(recebidaEm: Long) {
        contexto.dataStore.edit { it[Chaves.ultimaImagem] = recebidaEm }
    }

    suspend fun ligarMercado(id: String, ligado: Boolean) {
        contexto.dataStore.edit {
            val atuais = it[Chaves.desligados].orEmpty()
            it[Chaves.desligados] = if (ligado) atuais - id else atuais + id
        }
    }

    suspend fun lembrarBusca(texto: String) {
        val busca = texto.replace('\n', ' ').trim()
        if (busca.isEmpty()) return
        contexto.dataStore.edit {
            val anteriores = it[Chaves.recentes].orEmpty().lines()
                .filter { b -> b.isNotBlank() && !b.equals(busca, ignoreCase = true) }
            it[Chaves.recentes] = (listOf(busca) + anteriores).take(MAXIMO_RECENTES).joinToString("\n")
        }
    }

    suspend fun esquecerBuscas() {
        contexto.dataStore.edit { it.remove(Chaves.recentes) }
    }

    private companion object {
        const val MAXIMO_RECENTES = 8
    }
}

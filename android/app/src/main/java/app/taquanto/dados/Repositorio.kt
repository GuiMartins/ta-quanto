package app.taquanto.dados

import android.content.ContentResolver
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** Fonte única das ofertas: mostra a cópia guardada e renova pelo servidor. */
class Repositorio(
    private val servidor: Servidor,
    private val preferencias: Preferencias,
    private val json: Json,
    private val resolver: ContentResolver,
    pasta: File,
    escopo: CoroutineScope,
) {
    private val arquivo = AtomicFile(File(pasta, "retrato.json"))
    private val trava = Mutex()
    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado.asStateFlow()

    data class Estado(val carregado: Boolean = false, val retrato: Retrato? = null)

    private val leituraInicial = escopo.launch {
        val guardado = withContext(Dispatchers.IO) { lerArquivo() }
        _estado.value = Estado(carregado = true, retrato = guardado)
    }

    suspend fun sincronizar() = trava.withLock {
        leituraInicial.join()
        val conexao = preferencias.ajustes.first().conexao
        if (conexao.endereco.isBlank()) return@withLock
        guardar(servidor.retrato(conexao))
    }

    /** Só salva o endereço depois que ele responde. */
    suspend fun conectar(conexao: Conexao) = trava.withLock {
        leituraInicial.join()
        val novo = servidor.retrato(conexao)
        preferencias.salvarConexao(conexao)
        guardar(novo)
    }

    suspend fun atualizarEncartes(mercadoId: String? = null) {
        servidor.pedirAtualizacao(preferencias.ajustes.first().conexao, mercadoId)
        sincronizar()
    }

    suspend fun enviarEncarte(mercadoId: String, arquivos: List<Uri>) {
        servidor.enviarEncarte(preferencias.ajustes.first().conexao, mercadoId, arquivos, resolver)
        // O envio já deu certo; se a cópia não renovar agora, renova depois.
        try {
            sincronizar()
        } catch (e: IOException) {
            Log.w("TaQuanto", "Encarte enviado, mas a cópia local não foi renovada", e)
        }
    }

    /** Consulta de tempos em tempos enquanto o servidor estiver lendo encartes. */
    suspend fun acompanhar() {
        repeat(CONSULTAS_MAXIMAS) {
            if (_estado.value.retrato?.atualizando != true) return
            delay(INTERVALO_MS)
            sincronizar()
        }
    }

    private suspend fun guardar(novo: RetratoJson) {
        withContext(Dispatchers.IO) {
            val saida = arquivo.startWrite()
            try {
                saida.write(json.encodeToString(RetratoJson.serializer(), novo).toByteArray())
                arquivo.finishWrite(saida)
            } catch (e: IOException) {
                arquivo.failWrite(saida)
                Log.w("TaQuanto", "Não deu para guardar a cópia local", e)
            }
        }
        _estado.value = Estado(carregado = true, retrato = novo.paraDominio())
    }

    private fun lerArquivo(): Retrato? = try {
        json.decodeFromString<RetratoJson>(arquivo.readFully().decodeToString()).paraDominio()
    } catch (e: IOException) {
        null // primeira vez
    } catch (e: SerializationException) {
        Log.w("TaQuanto", "Cópia local ilegível; será baixada de novo", e)
        null
    }

    private companion object {
        const val INTERVALO_MS = 5_000L
        const val CONSULTAS_MAXIMAS = 120
    }
}

package app.taquanto

import android.app.Application
import app.taquanto.dados.Preferencias
import app.taquanto.dados.ProcurarEncartesWorker
import app.taquanto.dados.Repositorio
import app.taquanto.dados.Servidor
import app.taquanto.dados.SincronizarWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json

/** Cria uma vez as dependências do app. */
class TaQuantoApp : Application() {
    private val json = Json { ignoreUnknownKeys = true }
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val preferencias by lazy { Preferencias(this) }
    val repositorio by lazy {
        Repositorio(Servidor(json), preferencias, json, contentResolver, filesDir, escopo)
    }

    override fun onCreate() {
        super.onCreate()
        SincronizarWorker.agendar(this)
    }

    fun agendarEncartes(ligado: Boolean) =
        if (ligado) ProcurarEncartesWorker.agendar(this) else ProcurarEncartesWorker.cancelar(this)
}

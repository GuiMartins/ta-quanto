package app.taquanto.dados

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.taquanto.TaQuantoApp
import app.taquanto.dominio.ReconhecedorDeEncarte
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Procura encartes entre as imagens novas do WhatsApp e manda só eles ao servidor. */
class ProcurarEncartesWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val app = applicationContext as TaQuantoApp
        val ajustes = app.preferencias.ajustes.first()
        if (!ajustes.encartesAutomaticos || !ajustes.configurado) return Result.success()
        if (!ImagensDoWhatsApp.permitido(app)) return Result.success()

        val agora = System.currentTimeMillis() / 1000
        // Folga: não separa imagens que chegam juntas nem lê uma que ainda está baixando.
        val ate = agora - FOLGA_S
        val desde = maxOf(app.preferencias.ultimaImagem(), agora - ALCANCE_S)
        var enviados = 0
        ImagensDoWhatsApp(app).use { imagens ->
            val novas = imagens.recebidas(desde, ate)
            for ((i, imagem) in novas.withIndex()) {
                val mercado = ReconhecedorDeEncarte.mercado(imagens.texto(imagem))
                if (mercado != null) {
                    try {
                        // Uma por vez: reenviar a mesma imagem substitui, não duplica.
                        app.repositorio.enviarEncarte(mercado, listOf(imagem.uri))
                        enviados++
                    } catch (e: IOException) {
                        // Fora de casa. A próxima rodada continua desta imagem.
                        Log.i(MARCA, "Servidor fora de alcance; o encarte fica para a próxima rodada")
                        return Result.success()
                    }
                }
                // Só avança quando acabou o segundo: duas imagens podem ter a mesma hora.
                if (novas.getOrNull(i + 1)?.recebidaEm != imagem.recebidaEm) {
                    app.preferencias.lembrarImagem(imagem.recebidaEm)
                }
            }
            Log.i(MARCA, "Imagens novas: ${novas.size}; encartes enviados: $enviados")
        }
        return Result.success()
    }

    companion object {
        private const val MARCA = "TaQuanto"
        private const val NOME = "procurar-encartes"
        private const val FOLGA_S = 60L
        private const val ALCANCE_S = 7 * 24 * 3600L

        /** A primeira rodada é logo; as outras, de hora em hora. */
        fun agendar(contexto: Context) {
            val pedido = PeriodicWorkRequestBuilder<ProcurarEncartesWorker>(1, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build(),
                )
                .build()
            WorkManager.getInstance(contexto)
                .enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, pedido)
        }

        fun cancelar(contexto: Context) {
            WorkManager.getInstance(contexto).cancelUniqueWork(NOME)
        }
    }
}

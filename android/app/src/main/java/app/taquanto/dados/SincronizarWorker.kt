package app.taquanto.dados

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.taquanto.TaQuantoApp
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Renova a cópia local em segundo plano, para ela estar em dia dentro do mercado. */
class SincronizarWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        try {
            (applicationContext as TaQuantoApp).repositorio.sincronizar()
        } catch (e: IOException) {
            // Fora de casa o servidor não responde. Normal: a próxima rodada tenta de novo.
        }
        return Result.success()
    }

    companion object {
        fun agendar(contexto: Context) {
            val pedido = PeriodicWorkRequestBuilder<SincronizarWorker>(4, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(contexto)
                .enqueueUniquePeriodicWork("sincronizar", ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}

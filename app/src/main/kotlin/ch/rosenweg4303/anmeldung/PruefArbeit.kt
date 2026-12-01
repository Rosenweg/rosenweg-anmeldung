package ch.rosenweg4303.anmeldung

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Taeglich pruefen, ob Rosenweg Geraet aufgetaucht ist (falls PACKAGE_ADDED nicht ankam). */
class PruefArbeit(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        Stilllegung.pruefen(applicationContext, synchron = true)
        return Result.success()
    }

    companion object {
        const val NAME = "geraet-pruefen"

        /** Taegliche Pruefung einplanen (bleibt bestehen, falls schon geplant). */
        fun planen(c: Context) {
            try {
                androidx.work.WorkManager.getInstance(c).enqueueUniquePeriodicWork(
                    NAME, androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                    androidx.work.PeriodicWorkRequestBuilder<PruefArbeit>(1, java.util.concurrent.TimeUnit.DAYS).build(),
                )
            } catch (e: Exception) {
                android.util.Log.w("Anmeldung", "Pruefung planen: ${e.javaClass.simpleName}")
            }
        }
    }
}

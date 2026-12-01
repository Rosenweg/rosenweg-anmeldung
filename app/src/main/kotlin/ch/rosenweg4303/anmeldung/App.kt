package ch.rosenweg4303.anmeldung

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Rosenweg Geraet da? Dann stilllegen (laeuft im Hintergrund). Sonst taeglich nachsehen.
        if (!Stilllegung.pruefen(this)) {
            try {
                WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                    PruefArbeit.NAME, ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<PruefArbeit>(1, TimeUnit.DAYS).build(),
                )
            } catch (e: Exception) {
                android.util.Log.w("Anmeldung", "Pruefung planen: ${e.javaClass.simpleName}")
            }
        }
    }
}

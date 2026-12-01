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
    }
}

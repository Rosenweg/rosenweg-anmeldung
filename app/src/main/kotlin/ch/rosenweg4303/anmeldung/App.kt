package ch.rosenweg4303.anmeldung

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Rosenweg Geraet da? Dann stilllegen (laeuft im Hintergrund). Sonst taeglich nachsehen.
        if (!Stilllegung.pruefen(this)) PruefArbeit.planen(this)
    }
}

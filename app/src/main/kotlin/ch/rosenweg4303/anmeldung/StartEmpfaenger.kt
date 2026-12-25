package ch.rosenweg4303.anmeldung

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Start, App-Update und Paket-Broadcast von Rosenweg Geraet (PACKAGE_ADDED nur fuer dessen Paket,
 * siehe Manifest): Rosenweg Geraet erkennen und sich stilllegen. Ob Manifest-Empfang von
 * PACKAGE_ADDED ab Android 8 ankommt, haengt vom Hersteller ab; die taegliche [PruefArbeit], der
 * App-Start und jeder Provider-Aufruf pruefen ohnehin nach.
 */
class StartEmpfaenger : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val offen = goAsync()
        Thread({
            try {
                val geraet = Stilllegung.pruefen(c, synchron = true)
                if (!geraet && i.action == Intent.ACTION_MY_PACKAGE_REPLACED) AkkuAusnahme.erinnern(c)
            } finally {
                offen.finish()
            }
        }, "anmeldung-start").start()
    }
}

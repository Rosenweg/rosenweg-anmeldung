package ch.rosenweg4303.anmeldung

import android.content.Context

/** Verdrahtung: ein [Dienst] je Prozess (Provider, Oberflaeche und Stilllegung teilen sich den Zwischenspeicher). */
object Dienste {
    @Volatile private var dienst: Dienst? = null

    fun von(context: Context): Dienst = dienst ?: synchronized(this) {
        dienst ?: run {
            val c = context.applicationContext
            val haupt = HauptAndroid(c)
            Dienst(haupt, ServerHttp(c, haupt), NcSpeicherPrefs(c), EntzogenPrefs(c)).also { dienst = it }
        }
    }
}

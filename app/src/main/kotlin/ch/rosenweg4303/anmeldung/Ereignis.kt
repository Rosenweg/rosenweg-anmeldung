package ch.rosenweg4303.anmeldung

import android.content.Context
import android.content.Intent

/**
 * Broadcasts an die Rosenweg-Apps (Empfaenger brauchen die Berechtigung ANMELDUNG, nur Rosenweg-
 * Signatur). Sie tragen die `sitzung`-Marke; die Apps lesen danach `zustand` neu. Implizite
 * Broadcasts erreichen nur zur Laufzeit registrierte Empfaenger - Apps, die nicht laufen, fragen
 * beim naechsten Start (`zustand`).
 */
object Ereignis {
    const val ANGEMELDET = "ch.rosenweg4303.anmeldung.ANGEMELDET"
    const val ABGEMELDET = "ch.rosenweg4303.anmeldung.ABGEMELDET"
    const val BERECHTIGUNG = "ch.rosenweg4303.permission.ANMELDUNG"

    /** Welche Aktion gehoert zum Wechsel? null = nichts zu melden. */
    fun aktion(letzteMarke: String?, marke: String, angemeldet: Boolean): String? = when {
        letzteMarke == marke -> null
        angemeldet -> ANGEMELDET
        else -> ABGEMELDET
    }

    /** Hat sich der Zustand seit dem letzten Mal geaendert, den Apps Bescheid geben. */
    fun abgleichen(c: Context) {
        val ctx = c.applicationContext
        val h = HauptAndroid(ctx)
        val prefs = ctx.getSharedPreferences("anmeldung_app", Context.MODE_PRIVATE)
        val marke = h.marke()
        val a = aktion(prefs.getString("gesendet", null), marke, h.angemeldet()) ?: return
        prefs.edit().putString("gesendet", marke).apply()
        ctx.sendBroadcast(Intent(a).putExtra("sitzung", marke), BERECHTIGUNG)
    }
}

package ch.rosenweg4303.anmeldung

import android.app.KeyguardManager
import android.content.Context
import ch.rosenweg4303.cloud.KartenSitzung
import ch.rosenweg4303.cloud.RosenwegAnmeldung
import java.security.MessageDigest

/** [Haupt] auf der Anmeldung der Bibliothek ch.rosenweg4303:cloud (Karte/QR: [KartenSitzung], Konto: [RosenwegAnmeldung]). */
class HauptAndroid(context: Context) : Haupt {
    private val c = context.applicationContext
    private val prefs = c.getSharedPreferences("anmeldung_app", Context.MODE_PRIVATE)

    override fun angemeldet() = RosenwegAnmeldung.angemeldet(c)

    override fun name(): String? = RosenwegAnmeldung.name(c)?.takeIf { it.isNotEmpty() }

    override fun email(): String? = RosenwegAnmeldung.email(c)?.takeIf { it.isNotEmpty() }

    override fun mitSitzung() = RosenwegAnmeldung.mitKarte(c)

    override fun weg(): String =
        if (mitSitzung()) KartenSitzung.weg(c) ?: "mit Karte" else "mit Rosenweg-Konto"

    override fun bildschirmsperre(): Boolean =
        (c.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

    override fun geraetDa() = Stilllegung.geraetDa(c)

    override fun marke(): String {
        // Die Sitzungs-Id der Karte steht nur in den Einstellungen der Bibliothek; hier nur gehasht
        val kartenId = c.getSharedPreferences("rosenweg_anmeldung_karte", Context.MODE_PRIVATE).getString("sitzung", "") ?: ""
        val roh = listOf(angemeldet(), weg(), email().orEmpty(), kartenId, RosenwegAnmeldung.angemeldetUm(c), prefs.getLong("zaehler", 0))
            .joinToString("|")
        return MessageDigest.getInstance("SHA-256").digest(roh.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    }

    override fun markeWechseln() {
        prefs.edit().putLong("zaehler", prefs.getLong("zaehler", 0) + 1).apply()
    }

    override fun abmelden() = RosenwegAnmeldung.abmelden(c)

    /** Sitzungs-Id der Haupt-Sitzung am Server (Karte/QR), sonst null. */
    fun sitzungsId(): String? =
        c.getSharedPreferences("rosenweg_anmeldung_karte", Context.MODE_PRIVATE).getString("sitzung", null)
}

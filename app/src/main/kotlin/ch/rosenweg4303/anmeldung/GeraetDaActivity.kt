package ch.rosenweg4303.anmeldung

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import ch.rosenweg4303.cloud.RosenwegStil

/**
 * Rueckfall (Plan 2.5, Schicht 3): Rosenweg Geraet ist da, diese App wird nicht gebraucht. Ohne
 * Device Owner kann sie sich nicht still entfernen, nur die Person fragen (Systemdialog). Der
 * Dialog kommt nur, solange dieser Schirm vorne ist (also entsperrt), nie aus dem Hintergrund.
 */
class GeraetDaActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Rosenweg-Design (cloud RosenwegStil)
        val inhalt = RosenwegStil.seite(this, "Rosenweg Anmeldung")
        inhalt.addView(RosenwegStil.karte(this).apply {
            addView(RosenwegStil.text(context, Stilllegung.MELDUNG, unten = 0))
        })
        inhalt.addView(RosenwegStil.knopf(this, "App jetzt entfernen") { entfernen() })
        // Einmal gleich fragen, solange die Person davor sitzt
        if (b == null) entfernen()
    }

    private fun entfernen() {
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            // Systemdialog nicht verfuegbar: Einstellungen -> Apps
        }
    }
}

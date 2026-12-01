package ch.rosenweg4303.anmeldung

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import ch.rosenweg4303.cloud.Rand

/**
 * Rueckfall (Plan 2.5, Schicht 3): Rosenweg Geraet ist da, diese App wird nicht gebraucht. Ohne
 * Device Owner kann sie sich nicht still entfernen, nur die Person fragen (Systemdialog). Der
 * Dialog kommt nur, solange dieser Schirm vorne ist (also entsperrt), nie aus dem Hintergrund.
 */
class GeraetDaActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        title = "Rosenweg Anmeldung"
        val inhalt = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = "Rosenweg Anmeldung"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setPadding(0, 0, 0, dp(16))
            })
            addView(TextView(context).apply {
                text = Stilllegung.MELDUNG
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(0, 0, 0, dp(24))
            })
            addView(Button(context).apply {
                text = "App jetzt entfernen"
                setOnClickListener { entfernen() }
            })
        }
        Rand.anwenden(inhalt, dp(24), dp(24), dp(24), dp(24))
        setContentView(inhalt)
        Rand.leistenSymbole(this)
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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

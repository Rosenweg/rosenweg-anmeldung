package ch.rosenweg4303.anmeldung

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ch.rosenweg4303.cloud.Rand
import ch.rosenweg4303.cloud.RosenwegAnmeldeSchirm
import java.io.IOException

/**
 * Rosenweg Anmeldung: einmal anmelden (Karte, Rosenweg-Konto oder QR, der gemeinsame Schirm aus
 * commons-rosenweg), dann sind alle Rosenweg-Apps auf diesem Handy angemeldet. Hier: wer ist
 * angemeldet, die Liste "Apps auf diesem Handy" (Zugang entziehen/zulassen) und Abmelden.
 * Voraussetzung ist eine Bildschirmsperre (Plan Entscheid 7).
 */
class HauptActivity : Activity() {
    private val haupt by lazy { HauptAndroid(this) }
    private val dienst by lazy { Dienste.von(this) }
    private lateinit var inhalt: LinearLayout
    private var schirmGezeigt = false
    @Volatile private var beschaeftigt = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        title = "Rosenweg Anmeldung"
        inhalt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.TOP }
        Rand.anwenden(inhalt, dp(24), dp(24), dp(24), dp(24))
        setContentView(ScrollView(this).apply { addView(inhalt) })
        Rand.leistenSymbole(this)
    }

    override fun onResume() {
        super.onResume()
        if (Stilllegung.pruefen(this)) {
            startActivity(Intent(this, GeraetDaActivity::class.java))
            finish()
            return
        }
        Ereignis.abgleichen(this)
        inhalt.removeAllViews()
        inhalt.addView(titel("Rosenweg Anmeldung"))
        when {
            !haupt.bildschirmsperre() -> sperreFehlt()
            !haupt.angemeldet() -> nichtAngemeldet()
            else -> angemeldet()
        }
    }

    // ─── Zustaende ──────────────────────────────────────────────────────────

    private fun sperreFehlt() {
        inhalt.addView(text("Bitte zuerst eine Bildschirmsperre einrichten (PIN, Muster oder Passwort). " +
            "Ohne Sperre meldet diese App nicht an: wer das Handy findet, hätte sonst Zugang zu allen Rosenweg-Apps."))
        inhalt.addView(knopf("Bildschirmsperre einrichten") {
            try { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } catch (e: Exception) { /* egal */ }
        })
    }

    private fun nichtAngemeldet() {
        if (!schirmGezeigt) {
            schirmGezeigt = true
            // Gemeinsamer Anmeldeschirm; kein Nextcloud-Zugang fuer diese App selbst
            startActivity(Intent(this, RosenwegAnmeldeSchirm::class.java)
                .putExtra(RosenwegAnmeldeSchirm.EXTRA_NEXTCLOUD, false)
                .putExtra(RosenwegAnmeldeSchirm.EXTRA_ZURUECK_SCHLIESST_APP, true))
            return
        }
        inhalt.addView(text("Einmal anmelden, dann sind alle Rosenweg-Apps auf diesem Handy angemeldet."))
        inhalt.addView(knopf("Anmelden") { schirmGezeigt = false; onResume() })
    }

    private fun angemeldet() {
        val wer = haupt.name() ?: haupt.email() ?: "Rosenweg-Konto"
        inhalt.addView(text("Angemeldet als $wer (${haupt.weg()}).", 18f))
        inhalt.addView(text("Alle Rosenweg-Apps auf diesem Handy nutzen diese Anmeldung. Abmelden gilt für alle.",
            bottom = 24))
        inhalt.addView(titel("Apps auf diesem Handy", 18f))
        val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        liste.addView(text("Wird geladen …"))
        inhalt.addView(liste)
        inhalt.addView(knopf("Abmelden") { abmeldenFragen() })
        // Play-Fassung: kein Updater (UpdaterBruecke), Google Play aktualisiert
        if (UpdaterBruecke.VORHANDEN) inhalt.addView(knopf("Nach Updates suchen") { UpdaterBruecke.jetztPruefen(this) })
        ladeListe(liste)
    }

    // ─── Liste der Apps ─────────────────────────────────────────────────────

    /**
     * Installierte Rosenweg-Apps ausser dieser (Paket -> Name), erkannt an ihrer Kennung
     * ([Aufrufer.KENNUNGEN]): "ist Rosenweg-App" aus cloud (ab 0.15.3, auch Play-Fassungen), dazu
     * als Rueckfall die Kennung des Updaters fuer Apps mit aelterem cloud.
     */
    private fun installierteApps(): Map<String, String> {
        val pm = packageManager
        val m = HashMap<String, String>()
        val pakete = Aufrufer.KENNUNGEN
            .flatMap { k -> pm.queryBroadcastReceivers(Intent(k), 0).mapNotNull { it.activityInfo?.packageName } }
            .distinct()
            .filter { Aufrufer.erlaubt(it, packageName) }
        for (p in pakete) {
            m[p] = try { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() } catch (e: Exception) { p }
        }
        return m
    }

    private fun ladeListe(liste: LinearLayout) {
        Thread {
            val apps = installierteApps()
            val zeilen = dienst.zeilen(apps)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                liste.removeAllViews()
                if (zeilen.isEmpty()) liste.addView(text("Keine weiteren Rosenweg-Apps gefunden."))
                for (z in zeilen) liste.addView(zeile(z))
            }
        }.start()
    }

    private fun zeile(z: AppZeile): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(6))
        addView(ImageView(context).apply {
            try { setImageDrawable(packageManager.getApplicationIcon(z.paket)) } catch (e: Exception) { /* ohne Symbol */ }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply { text = z.name; setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) })
            addView(TextView(context).apply {
                text = when {
                    z.entzogen -> "Zugang entzogen"
                    z.zuletztMs != null -> "zuletzt " + DateUtils.getRelativeTimeSpanString(z.zuletztMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                    else -> "Zugang erlaubt"
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                alpha = 0.7f
            })
        })
        addView(Button(context).apply {
            text = if (z.entzogen) "Zulassen" else "Entziehen"
            setOnClickListener { if (z.entzogen) zulassen(z) else entziehenFragen(z) }
        })
    }

    private fun entziehenFragen(z: AppZeile) {
        AlertDialog.Builder(this)
            .setMessage("Zugang für ${z.name} entziehen? Die App wird abgemeldet und ihr Nextcloud-Passwort sofort widerrufen. " +
                "Bis du es wieder zulässt, bekommt sie nichts mehr. Ihre Daten bleiben auf dem Handy.")
            .setPositiveButton("Entziehen") { _, _ -> im(Hintergrund("Zugang entzogen") { dienst.entziehen(z.paket, z.name) }) }
            .setNegativeButton("Abbrechen", null).show()
    }

    private fun zulassen(z: AppZeile) = im(Hintergrund("Zugang zugelassen") { dienst.zulassen(z.paket) })

    // ─── Abmelden ───────────────────────────────────────────────────────────

    private fun abmeldenFragen() {
        AlertDialog.Builder(this)
            .setMessage("Von Rosenweg Anmeldung abmelden? Alle Rosenweg-Apps auf diesem Handy verlieren ihren Zugang, " +
                "die Nextcloud-Passwörter werden widerrufen. Die Daten auf dem Handy bleiben.")
            .setPositiveButton("Abmelden") { _, _ -> abmelden(false) }
            .setNegativeButton("Abbrechen", null).show()
    }

    private fun abmelden(erzwingen: Boolean) {
        if (beschaeftigt) return
        beschaeftigt = true
        Thread {
            val erg = try { dienst.abmelden(erzwingen) } catch (e: Exception) { Dienst.AbmeldeErgebnis.NETZ_FEHLT }
            runOnUiThread {
                beschaeftigt = false
                if (isFinishing) return@runOnUiThread
                if (erg == Dienst.AbmeldeErgebnis.NETZ_FEHLT) {
                    AlertDialog.Builder(this)
                        .setMessage("Keine Verbindung zum Rosenweg: die Zugänge der Apps lassen sich jetzt nicht widerrufen. " +
                            "Trotzdem abmelden? Sie verlieren dann spätestens nach 5 Minuten den Zugang; Nextcloud-Passwörter " +
                            "widerrufst du auf rosenweg4303.ch/smartphones.")
                        .setPositiveButton("Trotzdem abmelden") { _, _ -> abmelden(true) }
                        .setNegativeButton("Abbrechen", null).show()
                } else {
                    if (erg == Dienst.AbmeldeErgebnis.UNVOLLSTAENDIG) {
                        AlertDialog.Builder(this)
                            .setMessage("Abgemeldet, aber nicht alles ist widerrufen: Nextcloud-Passwörter dieses Handys " +
                                "sind noch gültig. Bitte auf rosenweg4303.ch/smartphones widerrufen.")
                            .setPositiveButton("OK", null).show()
                    } else {
                        Toast.makeText(this, "Abgemeldet", Toast.LENGTH_SHORT).show()
                    }
                    schirmGezeigt = false
                    onResume()
                }
            }
        }.start()
    }

    // ─── Hilfen ─────────────────────────────────────────────────────────────

    /** Aktion mit Netz im Hintergrund, Meldung, Liste neu. */
    private inner class Hintergrund(val ok: String, val tun: () -> Unit)

    private fun im(h: Hintergrund) {
        if (beschaeftigt) return
        beschaeftigt = true
        Thread {
            val meldung = try {
                h.tun()
                h.ok
            } catch (e: ServerFehler) {
                e.message ?: "Fehlgeschlagen"
            } catch (e: IOException) {
                "Keine Verbindung zum Rosenweg"
            }
            runOnUiThread {
                beschaeftigt = false
                if (isFinishing) return@runOnUiThread
                Toast.makeText(this, meldung, Toast.LENGTH_LONG).show()
                Ereignis.abgleichen(this)
                onResume()
            }
        }.start()
    }

    private fun titel(t: String, sp: Float = 22f) = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(8), 0, dp(12))
    }

    private fun text(t: String, sp: Float = 16f, bottom: Int = 16) = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setPadding(0, 0, 0, dp(bottom))
    }

    private fun knopf(t: String, klick: () -> Unit) = Button(this).apply { text = t; setOnClickListener { klick() } }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

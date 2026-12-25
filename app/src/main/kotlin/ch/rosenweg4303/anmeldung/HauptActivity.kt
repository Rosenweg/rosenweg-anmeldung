package ch.rosenweg4303.anmeldung

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Toast
import ch.rosenweg4303.cloud.RosenwegAnmeldeSchirm
import ch.rosenweg4303.cloud.RosenwegStil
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
        // Rosenweg-Design wie die Flutter-Apps (cloud RosenwegStil): Kopf mit Abzeichen, Karten, Pillen-Knoepfe
        inhalt = RosenwegStil.seite(this, "Rosenweg Anmeldung", "Einmal anmelden für alle Rosenweg-Apps")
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
        when {
            !haupt.bildschirmsperre() -> sperreFehlt()
            !haupt.angemeldet() -> nichtAngemeldet()
            else -> angemeldet()
        }
    }

    // ─── Zustaende ──────────────────────────────────────────────────────────

    private fun sperreFehlt() {
        inhalt.addView(RosenwegStil.warnkarte(this,
            "Bitte zuerst eine Bildschirmsperre einrichten (PIN, Muster oder Passwort). " +
            "Ohne Sperre meldet diese App nicht an: wer das Handy findet, hätte sonst Zugang zu allen Rosenweg-Apps."))
        inhalt.addView(RosenwegStil.knopf(this, "Bildschirmsperre einrichten") {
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
        inhalt.addView(RosenwegStil.text(this,
            "Einmal anmelden, dann sind alle Rosenweg-Apps auf diesem Handy angemeldet.", unten = 16))
        inhalt.addView(RosenwegStil.knopf(this, "Anmelden") { schirmGezeigt = false; onResume() })
    }

    private fun angemeldet() {
        val wer = haupt.name() ?: haupt.email() ?: "Rosenweg-Konto"
        inhalt.addView(RosenwegStil.karte(this).apply {
            addView(RosenwegStil.text(context, "Angemeldet als", sp = 14f, leise = true, unten = 2))
            addView(RosenwegStil.text(context, wer, sp = 20f, unten = 2))
            addView(RosenwegStil.text(context, haupt.weg(), sp = 14f, leise = true, unten = 10))
            addView(RosenwegStil.text(context,
                "Alle Rosenweg-Apps auf diesem Handy nutzen diese Anmeldung. Abmelden gilt für alle.",
                sp = 14f, leise = true, unten = 0))
        })
        if (AkkuAusnahme.erteilt(this)) {
            AkkuAusnahme.meldungWeg(this)
        } else {
            val wo = if (BuildConfig.ROSENWEG_PLAY) {
                " In der Liste «Alle Apps» wählen und Rosenweg Anmeldung ausnehmen."
            } else {
                ""
            }
            inhalt.addView(RosenwegStil.warnkarte(this, "Ausnahme vom Akku-Sparen fehlt. ${AkkuAusnahme.WARUM}$wo"))
            inhalt.addView(RosenwegStil.knopf(this, "Ausnahme erlauben") { AkkuAusnahme.fragen(this) })
        }
        inhalt.addView(RosenwegStil.ueberschrift(this, "Apps auf diesem Handy"))
        val liste = RosenwegStil.karte(this)
        liste.addView(RosenwegStil.text(this, "Wird geladen …", leise = true, unten = 0))
        inhalt.addView(liste)
        inhalt.addView(RosenwegStil.knopf(this, "Abmelden", RosenwegStil.Art.UMRANDET) { abmeldenFragen() })
        // Play-Fassung: kein Updater (UpdaterBruecke), Google Play aktualisiert
        if (UpdaterBruecke.VORHANDEN) {
            val suchen = RosenwegStil.knopf(this, "Nach Updates suchen", RosenwegStil.Art.TEXT) {
                UpdaterBruecke.jetztPruefen(this)
            }
            suchen.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(KNOPF_HOEHE_DP))
                .apply { gravity = Gravity.CENTER_HORIZONTAL }
            inhalt.addView(suchen)
        }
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
                if (zeilen.isEmpty()) {
                    liste.addView(RosenwegStil.text(this,
                        "Keine weiteren Rosenweg-Apps gefunden.", leise = true, unten = 0))
                }
                zeilen.forEachIndexed { i, z ->
                    if (i > 0) liste.addView(RosenwegStil.trenner(this))
                    liste.addView(zeile(z))
                }
            }
        }.start()
    }

    private fun zeile(z: AppZeile): LinearLayout {
        val symbol = try { packageManager.getApplicationIcon(z.paket) } catch (e: Exception) { null }
        val stand = when {
            z.entzogen -> "Zugang entzogen"
            z.zuletztMs != null -> "zuletzt " + DateUtils.getRelativeTimeSpanString(z.zuletztMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            else -> "Zugang erlaubt"
        }
        val knopf = RosenwegStil.knopf(this, if (z.entzogen) "Zulassen" else "Entziehen", RosenwegStil.Art.TEXT) {
            if (z.entzogen) zulassen(z) else entziehenFragen(z)
        }
        return RosenwegStil.zeile(this, symbol, z.name, stand, knopf)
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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val KNOPF_HOEHE_DP = 44
    }
}

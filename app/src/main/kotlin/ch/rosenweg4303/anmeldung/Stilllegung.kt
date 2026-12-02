package ch.rosenweg4303.anmeldung

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.work.WorkManager
import ch.rosenweg4303.cloud.RosenwegAnmeldeSchirm
import ch.rosenweg4303.cloud.RosenwegAnmeldungActivity
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Rosenweg Geraet erkennen (Plan "Rosenweg Anmeldung", 2.5): auf einem geteilten Telefon haelt Geraet
 * alle Zugaenge, diese App darf dort nichts anbieten. Erkannt wird am Provider
 * ch.rosenweg4303.telefon.anlage oder am Paket ch.rosenweg4303.telefon - aber NUR, wenn das Paket
 * (bzw. das Paket, dem der Provider gehoert) dieselbe Signatur hat wie diese App. Sonst koennte
 * jede beliebige App mit diesem Namen oder dieser Authority die Begleit-App stilllegen. Ein Handy
 * mit Firmen-MDM ([DevicePolicyManager.isDeviceManaged]) allein ist KEIN Treffer (Fehlalarm).
 */
object GeraetErkennung {
    const val AUTHORITY = "ch.rosenweg4303.telefon.anlage"

    fun erkannt(providerDa: Boolean, paketDa: Boolean) = providerDa || paketDa

    /** Ergebnis von [PackageManager.checkSignatures]: nur ein Treffer zaehlt (nicht installiert = nein). */
    fun gleicheSignatur(code: Int) = code == PackageManager.SIGNATURE_MATCH

    fun erkannt(c: Context): Boolean {
        val pm = c.packageManager
        val provider = try {
            pm.resolveContentProvider(AUTHORITY, 0)?.packageName?.let { gleicheSignatur(pm.checkSignatures(c.packageName, it)) } ?: false
        } catch (e: Exception) {
            false
        }
        val paket = try { gleicheSignatur(pm.checkSignatures(c.packageName, Aufrufer.GERAET)) } catch (e: Exception) { false }
        return erkannt(provider, paket)
    }
}

/**
 * Stilllegen, sobald Geraet da ist: Zugaenge am Server beenden (Haupt-Sitzung, Kind-Tokens,
 * Nextcloud-Passwoerter), dann die eigenen Komponenten abschalten
 * ([PackageManager.setComponentEnabledSetting], darf jede App fuer sich): Provider, Oberflaeche
 * und der Ruecksprung der Anmeldung. So findet keine andere App den Provider mehr, auch wenn das
 * Paket noch eine Weile installiert ist. Rueckfall: Meldung und Deinstallations-Rueckfrage
 * ([GeraetDaActivity]) - ohne Device Owner kann sich eine App nicht still entfernen.
 *
 * Geraet selbst entfernt die App still (Sperrliste, android-sip-rosenweg Gerät .86); das hier ist
 * die zweite Schicht. Aufruf: App-Start, BOOT_COMPLETED, PACKAGE_ADDED (Geraet), taeglich
 * ([PruefArbeit]) und bei jedem Provider-Aufruf.
 */
object Stilllegung {
    private const val TAG = "AnmeldungStill"
    private const val KANAL = "geraet_da"
    private val laeuft = AtomicBoolean(false)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("anmeldung_still", Context.MODE_PRIVATE)

    /** Rosenweg Geraet (mit Rosenweg-Signatur) ist jetzt da. Immer frisch geprueft, nichts bleibt kleben. */
    fun geraetDa(c: Context): Boolean = GeraetErkennung.erkannt(c)

    /**
     * Pruefen und, falls Geraet da ist, stilllegen (im Hintergrund, kehrt sofort zurueck; mit
     * [synchron] erst nach dem Aufraeumen - nur aus Hintergrund-Threads).
     * @return true = Geraet ist da (der Aufrufer bietet nichts an)
     */
    @JvmOverloads
    fun pruefen(c: Context, synchron: Boolean = false): Boolean {
        val ctx = c.applicationContext
        if (!geraetDa(ctx)) {
            // Geraet ist (nicht mehr) da oder die Erkennung war falsch: wieder einschalten
            if (prefs(ctx).getBoolean("erkannt", false) || prefs(ctx).getBoolean("aufgeraeumt", false)) wiederEinschalten(ctx)
            return false
        }
        prefs(ctx).edit().putBoolean("erkannt", true).apply()   // erst nach bestandener Signaturpruefung
        if (!prefs(ctx).getBoolean("aufgeraeumt", false) && laeuft.compareAndSet(false, true)) {
            val arbeit = Runnable { try { aufraeumen(ctx) } finally { laeuft.set(false) } }
            if (synchron) arbeit.run() else Thread(arbeit, "anmeldung-stilllegen").start()
        }
        return true
    }

    private fun aufraeumen(c: Context) {
        Log.i(TAG, "Rosenweg Geraet erkannt: lege mich still")
        try {
            // Zugaenge beenden, auch ohne Netz (dann direkt bei der Nextcloud und lokal)
            Dienste.von(c).abmelden(erzwingen = true)
        } catch (e: Exception) {
            Log.w(TAG, "Abmelden: ${e.javaClass.simpleName}")
        }
        abschalten(c)
        try { WorkManager.getInstance(c).cancelUniqueWork(PruefArbeit.NAME) } catch (e: Exception) { /* egal */ }
        hinweis(c)
        prefs(c).edit().putBoolean("aufgeraeumt", true).apply()
    }

    /** Komponenten wieder einschalten, Merker loeschen, Tagespruefung neu planen. */
    private fun wiederEinschalten(c: Context) {
        Log.i(TAG, "Rosenweg Geraet nicht (mehr) da: schalte mich wieder ein")
        schalten(c, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        prefs(c).edit().remove("erkannt").remove("aufgeraeumt").apply()
        try { c.getSystemService(NotificationManager::class.java)?.cancel(1) } catch (e: Exception) { /* egal */ }
        PruefArbeit.planen(c)
    }

    /** Provider, Oberflaeche und Ruecksprung ausschalten (ohne die App zu beenden). */
    fun abschalten(c: Context) = schalten(c, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)

    private fun schalten(c: Context, zustand: Int) {
        val pm = c.packageManager
        val komponenten = listOf(
            AnmeldungProvider::class.java, HauptActivity::class.java,
            RosenwegAnmeldeSchirm::class.java, RosenwegAnmeldungActivity::class.java,
        )
        for (k in komponenten) {
            try {
                pm.setComponentEnabledSetting(ComponentName(c, k), zustand, PackageManager.DONT_KILL_APP)
            } catch (e: Exception) {
                Log.w(TAG, "${k.simpleName}: ${e.javaClass.simpleName}")
            }
        }
    }

    /** Meldung "Dieses Telefon wird von Rosenweg Geraet verwaltet ..." (nur mit Benachrichtigungsrecht). */
    private fun hinweis(c: Context) {
        try {
            if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(KANAL, "Rosenweg Gerät", NotificationManager.IMPORTANCE_LOW))
            val pi = PendingIntent.getActivity(
                c, 0, Intent(c, GeraetDaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            nm.notify(1, android.app.Notification.Builder(c, KANAL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Rosenweg Anmeldung wird nicht gebraucht")
                .setContentText(MELDUNG)
                .setStyle(android.app.Notification.BigTextStyle().bigText(MELDUNG))
                .setContentIntent(pi).setAutoCancel(true).build())
        } catch (e: Exception) {
            Log.w(TAG, "Meldung: ${e.javaClass.simpleName}")
        }
    }

    const val MELDUNG = "Dieses Telefon wird von Rosenweg Gerät verwaltet. Rosenweg Anmeldung wird nicht gebraucht und kann entfernt werden."
}

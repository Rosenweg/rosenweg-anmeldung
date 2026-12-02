package ch.rosenweg4303.anmeldung

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.Log
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Schnittstelle der Begleit-App fuer die Rosenweg-Apps auf privaten Handys, dieselbe Form wie der
 * Provider von Rosenweg Geraet (content://ch.rosenweg4303.telefon.anlage), nur mit eigener Authority
 * (zwei Apps mit gleicher Authority lassen sich nicht zusammen installieren):
 *
 *   content://ch.rosenweg4303.anmeldung.zugang
 *   call("zustand")          -> {angemeldet, name, email, weg, sitzung, zugang_entzogen}
 *   call("zugang_token")     -> {token, bis (ms), sitzung}  Kind-Token, 5 Minuten, nur fuer den Aufrufer
 *   call("nextcloud_konto")  -> {server, benutzer, app_passwort, sitzung}  App-Passwort je Aufruferpaket
 *   call("anmeldung_anfordern") -> {intent: PendingIntent} oeffnet die Anmeldung dieser App
 *   Fehler: {fehler, grund} (siehe [Dienst]); Rosenweg Geraet da: {geraet_da: true}
 *
 * Schutz: Signatur-Berechtigung ch.rosenweg4303.permission.ANMELDUNG (eigene, weil das gleiche
 * Deklarieren von ANLAGE durch zwei Apps auf Android 8-15 ungetestet ist, Plan Entscheid 5), dazu
 * dieselbe Signatur der UID und genau ein Paket ch.rosenweg4303.* je UID. Das Paket des Aufrufers
 * kommt vom Binder, nie aus den Extras. Hoechstens ein Aufruf zur Zeit je Prozess.
 */
class AnmeldungProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        // call() prueft die Berechtigung des Providers nicht von selbst
        if (c.checkCallingPermission(Ereignis.BERECHTIGUNG) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("Nur Rosenweg-Apps")
        }
        val paket = aufrufer(c) ?: throw SecurityException("Nur Rosenweg-Apps mit derselben Signatur")
        if (Stilllegung.pruefen(c)) return Bundle().apply { putBoolean("geraet_da", true) }
        // Eigener Thread: ruft eine App vom Haupt-Thread, gaebe Android dessen StrictMode ueber Binder mit
        return try {
            EXEC.submit(Callable { antwort(c, method, paket) }).get(40, TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.w(TAG, "$method: ${e.javaClass.simpleName}")
            Bundle().apply { putString("fehler", "Rosenweg Anmeldung antwortet nicht"); putString("grund", "zeit") }
        }
    }

    private fun antwort(c: Context, method: String, paket: String): Bundle {
        val d = Dienste.von(c)
        return when (method) {
            "zustand" -> d.zustand(paket).zuBundle()
            "zugang_token" -> d.zugangToken(paket).zuBundle()
            "nextcloud_konto" -> d.nextcloudKonto(paket, appName(c, paket)).zuBundle()
            "anmeldung_anfordern" -> Bundle().apply {
                putParcelable("intent", PendingIntent.getActivity(
                    c, 1, Intent(c, HauptActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            else -> Bundle()
        }
    }

    /** Das Paket des Aufrufers, wenn es ein Rosenweg-Paket mit derselben Signatur ist, sonst null. */
    private fun aufrufer(c: Context): String? {
        val pm = c.packageManager
        val uid = Binder.getCallingUid()
        if (pm.checkSignatures(Process.myUid(), uid) != PackageManager.SIGNATURE_MATCH) return null
        return Aufrufer.eindeutig(pm.getPackagesForUid(uid)?.toList(), callingPackage, c.packageName)
    }

    /** Name der aufrufenden App fuer den Namen des Nextcloud-App-Passworts (Rueckfall: Paketname). */
    private fun appName(c: Context, paket: String): String = try {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(paket, 0)).toString()
    } catch (e: Exception) {
        paket
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        const val TAG = "AnmeldungProvider"
        val EXEC = Executors.newSingleThreadExecutor { r -> Thread(r, "anmeldung-provider") }
    }
}

/** Antwort des [Dienst] als Bundle (String, Boolean, Long). */
fun Map<String, Any?>.zuBundle(): Bundle = Bundle().also { b ->
    for ((k, v) in this) {
        when (v) {
            null -> {}
            is Boolean -> b.putBoolean(k, v)
            is Long -> b.putLong(k, v)
            is Int -> b.putLong(k, v.toLong())
            else -> b.putString(k, v.toString())
        }
    }
}

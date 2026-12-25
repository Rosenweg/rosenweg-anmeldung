// detekt: Systemdienste und fremde Einstellungs-Seiten scheitern je Hersteller anders - dann eben
// ohne Frage bzw. Meldung.
@file:Suppress("TooGenericExceptionCaught")

package ch.rosenweg4303.anmeldung

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * Ausnahme vom Akku-Sparen (Entscheid Stefan 25.12.2026). Im Schlafzustand (Doze) hat eine App kein
 * Netz, auch dann nicht, wenn eine andere sie gerade ruft. Klingelt der Wecker der Rosenweg Uhr auf
 * dem Sperrbildschirm, bleibt der Schlafzustand bis zum Entsperren; die Uhr bekam von hier kein neues
 * Token (`grund: netz`), und Schlummern/Abstellen kam auf den anderen Geraeten nicht an. Mit der
 * Ausnahme hat diese App auch dann Netz. Sie tut dadurch nicht mehr: Netz nur, wenn eine Rosenweg-App
 * etwas braucht.
 *
 * APK: Systemfrage fuer genau diese App (REQUEST_IGNORE_BATTERY_OPTIMIZATIONS). Play-Fassung: das Recht
 * ist dort eingeschraenkt und fehlt (src/play/AndroidManifest.xml), es oeffnet sich die Liste des Systems.
 */
object AkkuAusnahme {
    private const val TAG = "AnmeldungAkku"
    private const val KANAL = "akku"
    private const val MELDUNG_ID = 2

    fun erteilt(c: Context): Boolean = try {
        c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) ?: true
    } catch (e: Exception) {
        Log.w(TAG, "Stand: ${e.javaClass.simpleName}")
        true
    }

    @SuppressLint("BatteryLife")   // nur APK ausserhalb von Google Play, siehe oben
    fun fragen(a: Activity) {
        val liste = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val wege = if (BuildConfig.ROSENWEG_PLAY) listOf(liste) else listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", a.packageName, null)),
            liste,   // manche Hersteller haben die direkte Frage nicht
        )
        for (i in wege) {
            try {
                a.startActivity(i)
                return
            } catch (e: Exception) {
                Log.w(TAG, "${i.action}: ${e.javaClass.simpleName}")
            }
        }
    }

    /** Nach einem Update: angemeldet, aber ohne Ausnahme -> einmal melden (nur mit Benachrichtigungsrecht). */
    fun erinnern(c: Context) {
        try {
            if (erteilt(c) || !HauptAndroid(c).angemeldet()) return
            if (!darfMelden(c)) return
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(KANAL, "Akku-Ausnahme", NotificationManager.IMPORTANCE_DEFAULT)
            )
            val pi = PendingIntent.getActivity(
                c, MELDUNG_ID, Intent(c, HauptActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            nm.notify(MELDUNG_ID, Notification.Builder(c, KANAL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Ausnahme vom Akku-Sparen nötig")
                .setContentText(WARUM)
                .setStyle(Notification.BigTextStyle().bigText(WARUM))
                .setContentIntent(pi).setAutoCancel(true).build())
        } catch (e: Exception) {
            Log.w(TAG, "Meldung: ${e.javaClass.simpleName}")
        }
    }

    private fun darfMelden(c: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun meldungWeg(c: Context) {
        c.getSystemService(NotificationManager::class.java)?.cancel(MELDUNG_ID)
    }

    const val WARUM = "Im Schlafzustand haben die Rosenweg-Apps sonst keine Anmeldung. Dann kommt zum Beispiel " +
        "Schlummern oder Abstellen eines Weckers vom Sperrbildschirm nicht auf deinen anderen Geräten an."
}

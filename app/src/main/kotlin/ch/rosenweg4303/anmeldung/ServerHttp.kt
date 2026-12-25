package ch.rosenweg4303.anmeldung

import android.content.Context
import android.os.Build
import android.util.Log
import ch.rosenweg4303.cloud.KartenSitzung
import ch.rosenweg4303.cloud.RosenwegAnmeldung
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** [ServerApi] gegen die Haupt-API (rosenweg4303.ch) und die Anlage (pbx.rosenweg4303.ch). */
class ServerHttp(context: Context, private val haupt: HauptAndroid) : ServerApi {
    private val c = context.applicationContext
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(70, TimeUnit.SECONDS).build()
    private val json = "application/json; charset=utf-8".toMediaType()

    /** Zugang der Haupt-Anmeldung. Wirft [ServerFehler] (nicht angemeldet) oder [IOException] (Netz). */
    private fun token(): String =
        RosenwegAnmeldung.zugangsToken(c) ?: throw ServerFehler("Bitte zuerst anmelden", 401, "nicht-angemeldet")

    private fun aufrufen(basis: String, methode: String, pfad: String, body: JSONObject?): Pair<Int, JSONObject> {
        val rb = Request.Builder().url(basis + pfad)
            .header("Authorization", "Bearer ${token()}")
            .header("Accept", "application/json")
            // Anmeldung mit dem Rosenweg-Konto (Authentik): der Server erkennt die Begleit-App an diesem Kopf
            .header("X-Rosenweg-App", "${c.packageName.removeSuffix(".debug")}/${BuildConfig.VERSION_NAME}")
        when (methode) {
            "GET" -> rb.get()
            else -> rb.post((body ?: JSONObject()).toString().toRequestBody(json))
        }
        http.newCall(rb.build()).execute().use { r ->
            val j = try { JSONObject(r.body?.string().orEmpty()) } catch (e: Exception) { JSONObject() }
            if (r.code == 401) RosenwegAnmeldung.zugangUngueltig()
            return r.code to j
        }
    }

    private fun pruefen(status: Int, j: JSONObject, ok: Int = 200): JSONObject {
        if (status == ok) return j
        throw ServerFehler(j.optString("error").ifEmpty { "Anlage antwortet nicht ($status)" }, status, j.optString("grund").ifEmpty { null })
    }

    override fun ableiten(paket: String): Abgeleitet {
        val body = JSONObject().put("app", paket).put("geraet_kennung", KartenSitzung.geraetKennung(c))
        val (s, j) = try {
            aufrufen(API, "POST", "/api/apps/sitzung/ableiten", body)
        } catch (e: IOException) {
            // Der Aufrufer sieht nur "netz". Der Grund (Name nicht aufloesbar, Zeit, Verbindung) steht hier
            Log.w(TAG, "ableiten: ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
        pruefen(s, j)
        val bis = try { Instant.parse(j.getString("zugang_bis")).toEpochMilli() } catch (e: Exception) {
            System.currentTimeMillis() + j.optLong("expires_in", 300) * 1000
        }
        val zugang = j.optString("zugang")
        if (zugang.isEmpty()) throw ServerFehler("Antwort des Servers unvollstaendig", 502, "server")
        return Abgeleitet(zugang, bis)
    }

    override fun nextcloud(paket: String, appName: String): NcKonto {
        val geraet = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.distinct().joinToString(" ")
        val body = JSONObject().put("app", paket).put("app_name", appName).put("geraet", geraet)
            .put("geraet_kennung", KartenSitzung.geraetKennung(c))
        val (s, j) = aufrufen(ANLAGE, "POST", "/api/telefon/privat/nextcloud", body)
        pruefen(s, j)
        val server = j.optString("server").trimEnd('/')
        val benutzer = j.optString("benutzer")
        val pw = j.optString("app_passwort")
        if (server != NEXTCLOUD || benutzer.isEmpty() || pw.isEmpty()) throw ServerFehler("Antwort der Anlage unvollstaendig", 502, "server")
        return NcKonto(server, benutzer, pw)
    }

    override fun entziehen(paket: String) {
        val (s, j) = aufrufen(API, "POST", "/api/apps/sitzung/zugang-entziehen", JSONObject().put("app", paket))
        pruefen(s, j)
    }

    override fun zulassen(paket: String) {
        val (s, j) = aufrufen(API, "POST", "/api/apps/sitzung/zugang-zulassen", JSONObject().put("app", paket))
        pruefen(s, j)
    }

    override fun nextcloudAlleWiderrufen() {
        val (s, j) = aufrufen(ANLAGE, "POST", "/api/telefon/privat/nextcloud/widerrufen",
            JSONObject().put("geraet_kennung", KartenSitzung.geraetKennung(c)))
        pruefen(s, j)
    }

    override fun nextcloudEinzelnWiderrufen(konto: NcKonto, appName: String): Boolean = try {
        // OCS: das App-Passwort loescht sich selbst. 401 = schon ungueltig = erledigt.
        val rq = Request.Builder().url("${konto.server}/ocs/v2.php/core/apppassword")
            .header("Authorization", Credentials.basic(konto.benutzer, konto.appPasswort))
            .header("OCS-APIRequest", "true").delete().build()
        http.newCall(rq).execute().use { it.code in 200..299 || it.code == 401 }
    } catch (e: IOException) {
        false
    }

    /** Aktive Kind-Zeilen der Person: (App, letzte Benutzung, Eltern-Id). */
    private fun kindZeilen(): List<Triple<String, Long?, String?>> {
        val (s, j) = aufrufen(API, "GET", "/api/apps/sitzungen", null)
        pruefen(s, j)
        val l = j.optJSONArray("sitzungen") ?: return emptyList()
        return (0 until l.length()).map { l.getJSONObject(it) }
            .filter { it.optString("art") == "abgeleitet" && it.isNull("revoked_at") }
            .map { z ->
                val zuletzt = try { Instant.parse(z.optString("last_used_at")).toEpochMilli() } catch (e: Exception) { null }
                Triple(z.optString("app"), zuletzt, z.optString("eltern_id").ifEmpty { null })
            }
    }

    override fun kinderOhneElternBeenden() {
        for ((app, _, eltern) in kindZeilen()) {
            if (eltern != null || app.isEmpty()) continue
            // Entziehen beendet das Kind-Token, Zulassen hebt die Sperre gleich wieder auf
            entziehen(app)
            zulassen(app)
        }
    }

    override fun zuletztBenutzt(): Map<String, Long> {
        val eigene = haupt.sitzungsId()
        val m = HashMap<String, Long>()
        for ((app, zuletzt, eltern) in kindZeilen()) {
            if (zuletzt == null || eltern != eigene) continue
            m[app] = maxOf(m[app] ?: 0L, zuletzt)
        }
        return m
    }

    companion object {
        private const val TAG = "AnmeldungServer"
        const val API = "https://rosenweg4303.ch"
        const val ANLAGE = "https://pbx.rosenweg4303.ch"
        const val NEXTCLOUD = "https://nextcloud.rosenweg4303.ch"
    }
}

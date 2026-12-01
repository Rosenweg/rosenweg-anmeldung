package ch.rosenweg4303.anmeldung

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Nextcloud-App-Passwoerter je App: AES-256-GCM mit einem Schluessel aus dem Android-Keystore
 * (nicht exportierbar, bleibt auf dem Handy). Beim Abmelden geloescht.
 */
class NcSpeicherPrefs(context: Context) : NcSpeicher {
    private val prefs = context.applicationContext.getSharedPreferences("anmeldung_nextcloud", Context.MODE_PRIVATE)

    override fun holen(paket: String): NcKonto? {
        val roh = prefs.getString(PRAEFIX + paket, null) ?: return null
        return entschluesseln(roh) ?: run {
            prefs.edit().remove(PRAEFIX + paket).apply()
            null
        }
    }

    override fun setzen(paket: String, konto: NcKonto) {
        prefs.edit().putString(PRAEFIX + paket, verschluesseln(konto)).apply()
    }

    override fun entfernen(paket: String): NcKonto? {
        val k = holen(paket)
        prefs.edit().remove(PRAEFIX + paket).apply()
        return k
    }

    override fun alle(): Map<String, NcKonto> = prefs.all.keys.filter { it.startsWith(PRAEFIX) }
        .mapNotNull { key -> holen(key.removePrefix(PRAEFIX))?.let { key.removePrefix(PRAEFIX) to it } }.toMap()

    override fun leeren() {
        prefs.edit().clear().apply()
    }

    override fun besitzer(): String? = prefs.getString(BESITZER, null)

    override fun besitzerSetzen(email: String?) {
        prefs.edit().apply { if (email == null) remove(BESITZER) else putString(BESITZER, email) }.apply()
    }

    private fun verschluesseln(k: NcKonto): String {
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.ENCRYPT_MODE, schluessel())
        val klartext = JSONObject().put("s", k.server).put("b", k.benutzer).put("p", k.appPasswort).toString()
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(c.doFinal(klartext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun entschluesseln(s: String): NcKonto? = try {
        val (iv, daten) = s.split(":", limit = 2)
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.DECRYPT_MODE, schluessel(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        val j = JSONObject(String(c.doFinal(Base64.decode(daten, Base64.NO_WRAP)), Charsets.UTF_8))
        NcKonto(j.getString("s"), j.getString("b"), j.getString("p"))
    } catch (e: Exception) {
        Log.w("NcSpeicher", "Passwort nicht lesbar: ${e.javaClass.simpleName}")   // Schluessel weg: neu holen
        null
    }

    private fun schluessel(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    private companion object {
        const val ALIAS = "rosenweg_anmeldung_nextcloud"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PRAEFIX = "app_"
        const val BESITZER = "besitzer"
    }
}

/** Entzogene Apps (Paketnamen), app-privat. Nicht geheim. */
class EntzogenPrefs(context: Context) : EntzogenSpeicher {
    private val prefs = context.applicationContext.getSharedPreferences("anmeldung_entzogen", Context.MODE_PRIVATE)

    override fun entzogen(paket: String) = paket in alle()

    override fun hinzu(paket: String) {
        prefs.edit().putStringSet(KEY, alle() + paket).apply()
    }

    override fun weg(paket: String) {
        prefs.edit().putStringSet(KEY, alle() - paket).apply()
    }

    override fun alle(): Set<String> = HashSet(prefs.getStringSet(KEY, emptySet()) ?: emptySet())

    override fun leeren() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY = "pakete"
    }
}

package ch.rosenweg4303.anmeldung

import java.io.IOException

/** App-Passwort der Rosenweg-Nextcloud fuer genau eine App auf diesem Handy. */
data class NcKonto(val server: String, val benutzer: String, val appPasswort: String) {
    override fun toString() = "NcKonto($benutzer@$server)" // Passwort nie in Logs
}

/** Kurzlebiger Zugang (Kind-Token) fuer eine App; [bisMs] = Ablauf in Millisekunden seit 1970. */
data class Abgeleitet(val token: String, val bisMs: Long) {
    override fun toString() = "Abgeleitet(bis=$bisMs)" // Token nie in Logs
}

/** Eine App mit ihrem Zustand fuer die Liste "Apps auf diesem Handy". */
data class AppZeile(val paket: String, val name: String, val entzogen: Boolean, val zuletztMs: Long?)

/** Antwort des Servers mit Text fuer die Person; [grund] ist die maschinenlesbare Kennung (z.B. zugang-entzogen). */
class ServerFehler(meldung: String, val status: Int, val grund: String? = null) : Exception(meldung)

/** Der Teil des Servers, den die Begleit-App braucht (Website app-karte.js, pbx/api/app.py). */
interface ServerApi {
    /** POST /api/apps/sitzung/ableiten. Wirft [ServerFehler] oder [IOException]. */
    fun ableiten(paket: String): Abgeleitet

    /** POST /api/telefon/privat/nextcloud: neues App-Passwort fuer [paket] (mit Geraetekennung). */
    fun nextcloud(paket: String, appName: String): NcKonto

    /** POST /api/apps/sitzung/zugang-entziehen. */
    fun entziehen(paket: String)

    /** POST /api/apps/sitzung/zugang-zulassen. */
    fun zulassen(paket: String)

    /** POST /api/telefon/privat/nextcloud/widerrufen: alle App-Passwoerter dieses Handys. */
    fun nextcloudAlleWiderrufen()

    /** Das App-Passwort selbst bei der Nextcloud widerrufen (OCS). true = widerrufen (oder schon ungueltig). */
    fun nextcloudEinzelnWiderrufen(konto: NcKonto, appName: String): Boolean

    /**
     * Anmeldung mit dem Rosenweg-Konto (ohne Eltern-Zeile am Server): die abgeleiteten Zugaenge
     * aller Apps beenden. Bei einer Karten-/QR-Sitzung erledigt der Server das beim Abmelden.
     */
    fun kinderOhneElternBeenden()

    /** Zuletzt benutzt je App (aus GET /api/apps/sitzungen, nur Kinder dieser Haupt-Sitzung). */
    fun zuletztBenutzt(): Map<String, Long>
}

/** Die Haupt-Anmeldung dieser App (Karte, QR oder Rosenweg-Konto) samt Zustand des Handys. */
interface Haupt {
    fun angemeldet(): Boolean
    fun name(): String?
    fun email(): String?
    /** "mit Karte", "mit QR-Code" oder "mit Rosenweg-Konto". */
    fun weg(): String
    /** true, wenn die Anmeldung ueber eine Karten-/QR-Sitzung (mit Eltern-Zeile am Server) laeuft. */
    fun mitSitzung(): Boolean
    /** Bildschirmsperre gesetzt (KeyguardManager.isDeviceSecure)? Voraussetzung fuer alles (Entscheid 7). */
    fun bildschirmsperre(): Boolean
    /** Rosenweg Geraet verwaltet dieses Telefon: diese App bietet nichts an. */
    fun geraetDa(): Boolean
    /** Wechselt mit jeder An-/Abmeldung und jedem Entziehen/Zulassen. */
    fun marke(): String
    fun markeWechseln()
    /** Haupt-Anmeldung lokal beenden (und am Server, im Hintergrund). */
    fun abmelden()
}

/** Verschluesselter Speicher der Nextcloud-App-Passwoerter je Aufruferpaket. */
interface NcSpeicher {
    fun holen(paket: String): NcKonto?
    fun setzen(paket: String, konto: NcKonto)
    fun entfernen(paket: String): NcKonto?
    fun alle(): Map<String, NcKonto>
    fun leeren()
    /** E-Mail der Person, der die gespeicherten Passwoerter gehoeren. */
    fun besitzer(): String?
    fun besitzerSetzen(email: String?)
}

/** Apps, deren Zugang die Person entzogen hat (lokal; die Nextcloud kennt die Sperre nicht). */
interface EntzogenSpeicher {
    fun entzogen(paket: String): Boolean
    fun hinzu(paket: String)
    fun weg(paket: String)
    fun alle(): Set<String>
    fun leeren()
}

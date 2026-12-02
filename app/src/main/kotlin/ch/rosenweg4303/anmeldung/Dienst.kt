package ch.rosenweg4303.anmeldung

import java.io.IOException

/**
 * Das Verhalten des Providers, ohne Android: Antworten fuer `zustand`, `zugang_token` und
 * `nextcloud_konto` sowie Zugang entziehen/zulassen und Abmelden. Der Provider
 * ([AnmeldungProvider]) prueft vorher den Aufrufer (Berechtigung, Signatur, Paket) und uebergibt
 * nur das gepruefte Paket.
 *
 * Antworten sind Schluessel -> Wert (String, Boolean, Long); [AnmeldungProvider] macht daraus ein
 * Bundle. Fehler: `fehler` (Text fuer die Person) und `grund` (maschinenlesbar): geraet_da,
 * keine_bildschirmsperre, nicht_angemeldet, zugang_entzogen, kein_api_zugang, netz, server.
 */
class Dienst(
    private val haupt: Haupt,
    private val server: ServerApi,
    private val nc: NcSpeicher,
    private val entzogen: EntzogenSpeicher,
    private val jetzt: () -> Long = System::currentTimeMillis,
    private val kinder: KindTokenCache = KindTokenCache(jetzt),
) {
    /** Marke, zu der [kinder] gehoert: wechselt sie (An-/Abmeldung), ist alles Zwischengespeicherte ungueltig. */
    private var kinderMarke: String? = null

    /** Ergebnis von [abmelden]. */
    enum class AbmeldeErgebnis {
        /** Alles widerrufen, abgemeldet. */
        FERTIG,
        /** Widerruf nicht vollstaendig, nicht erzwungen: nichts Lokales geaendert, die Person wird gefragt. */
        NETZ_FEHLT,
        /** Erzwungen abgemeldet, aber Nextcloud-Passwoerter konnten nicht widerrufen werden (Portal). */
        UNVOLLSTAENDIG,
    }

    // ─── Vorbedingungen ─────────────────────────────────────────────────────

    /** null = alles in Ordnung, sonst die Fehlerantwort. */
    private fun vorbedingung(): Map<String, Any?>? {
        if (haupt.geraetDa()) return mapOf("geraet_da" to true, "grund" to "geraet_da")
        if (!haupt.bildschirmsperre()) {
            return fehler("Bitte zuerst eine Bildschirmsperre einrichten.", "keine_bildschirmsperre")
        }
        if (!haupt.angemeldet()) {
            nc.leeren()
            kinder.leeren()
            return fehler("Bitte zuerst in der Rosenweg Anmeldung anmelden.", "nicht_angemeldet")
        }
        val marke = haupt.marke()
        if (marke != kinderMarke) {
            kinder.leeren()
            kinderMarke = marke
        }
        val email = haupt.email()?.lowercase()
        if (nc.besitzer() != email) {   // andere Person: die Passwoerter der vorigen gehoeren ihr nicht
            nc.leeren()
            nc.besitzerSetzen(email)
        }
        return null
    }

    private fun fehler(text: String, grund: String, status: Int? = null): Map<String, Any?> =
        buildMap {
            put("fehler", text)
            put("grund", grund)
            if (status != null) put("status", status.toLong())
        }

    private fun serverFehler(e: ServerFehler): Map<String, Any?> {
        val grund = e.grund?.replace('-', '_')
        if (grund == "zugang_entzogen") return fehler(e.message ?: "Zugang entzogen", "zugang_entzogen", e.status)
        if (e.status == 401) return fehler("Anmeldung abgelaufen – bitte neu anmelden.", "nicht_angemeldet", e.status)
        return fehler(e.message ?: "Anlage antwortet nicht", grund ?: "server", e.status)
    }

    private val netz get() = fehler("Keine Verbindung zum Rosenweg", "netz")

    // ─── Methoden des Providers ─────────────────────────────────────────────

    /** `zustand`: wer ist angemeldet, und hat die Person dieser App den Zugang entzogen? */
    fun zustand(paket: String): Map<String, Any?> {
        if (haupt.geraetDa()) return mapOf("geraet_da" to true, "angemeldet" to false, "grund" to "geraet_da")
        val sperre = haupt.bildschirmsperre()
        val an = sperre && haupt.angemeldet()
        return buildMap {
            put("angemeldet", an)
            put("sitzung", haupt.marke())
            if (an) {
                haupt.name()?.let { put("name", it) }
                haupt.email()?.let { put("email", it) }
                put("weg", haupt.weg())
                put("zugang_entzogen", entzogen.entzogen(paket))
            } else {
                put("grund", if (!sperre) "keine_bildschirmsperre" else "nicht_angemeldet")
            }
        }
    }

    /** `zugang_token`: Kind-Token (5 Minuten) nur fuer [paket]. */
    @Synchronized
    fun zugangToken(paket: String): Map<String, Any?> {
        vorbedingung()?.let { return it }
        if (entzogen.entzogen(paket)) return fehler("Der Zugang dieser App wurde entzogen.", "zugang_entzogen")
        val marke = haupt.marke()
        val a = kinder.holen(paket) ?: try {
            server.ableiten(paket).also { kinder.setzen(paket, it) }
        } catch (e: ServerFehler) {
            if (e.grund?.replace('-', '_') == "zugang_entzogen") entzogen.hinzu(paket)
            return serverFehler(e)
        } catch (e: IOException) {
            return netz
        }
        return mapOf("token" to a.token, "bis" to a.bisMs, "sitzung" to marke)
    }

    /** `nextcloud_konto`: App-Passwort je Aufruferpaket; einmal geholt, dann aus dem verschluesselten Speicher. */
    @Synchronized
    fun nextcloudKonto(paket: String, appName: String): Map<String, Any?> {
        vorbedingung()?.let { return it }
        if (entzogen.entzogen(paket)) return fehler("Der Zugang dieser App wurde entzogen.", "zugang_entzogen")
        val k = nc.holen(paket) ?: try {
            server.nextcloud(paket, appName).also { nc.setzen(paket, it) }
        } catch (e: ServerFehler) {
            return serverFehler(e)
        } catch (e: IOException) {
            return netz
        }
        return mapOf("server" to k.server, "benutzer" to k.benutzer, "app_passwort" to k.appPasswort, "sitzung" to haupt.marke())
    }

    // ─── Liste "Apps auf diesem Handy" ──────────────────────────────────────

    /** Zeilen fuer die Oberflaeche. [apps] = installierte Rosenweg-Apps (Paket -> Name). */
    fun zeilen(apps: Map<String, String>): List<AppZeile> {
        val zuletzt = try { server.zuletztBenutzt() } catch (e: Exception) { emptyMap() }
        return apps.entries.sortedBy { it.value.lowercase() }
            .map { (p, n) -> AppZeile(p, n, entzogen.entzogen(p), zuletzt[p]) }
    }

    /**
     * Zugang einer App entziehen: Server sperrt und beendet ihr Kind-Token, das Nextcloud-Passwort
     * wird sofort widerrufen, die App bekommt nichts mehr, bis die Person es zulaesst.
     * Wirft [ServerFehler] oder [IOException]; dann bleibt lokal alles beim Alten.
     */
    @Synchronized
    fun entziehen(paket: String, appName: String) {
        server.entziehen(paket)
        entzogen.hinzu(paket)
        kinder.entfernen(paket)
        nc.entfernen(paket)?.let { server.nextcloudEinzelnWiderrufen(it, appName) }
        haupt.markeWechseln()
    }

    /** Zugang einer App wieder zulassen (sie holt sich Zugaenge beim naechsten Mal neu). */
    @Synchronized
    fun zulassen(paket: String) {
        server.zulassen(paket)
        entzogen.weg(paket)
        haupt.markeWechseln()
    }

    // ─── Abmelden ───────────────────────────────────────────────────────────

    /**
     * Alles widerrufen und abmelden: Sperren aufheben (sie gehoeren zur Anmeldung), alle
     * Nextcloud-Passwoerter dieses Handys, bei der Anmeldung mit dem Rosenweg-Konto die Kind-Tokens;
     * dann lokal und am Server (Kaskade auf die Kinder). Jeder Fehler eines Schritts (Netz ODER
     * Antwort des Servers) zaehlt als nicht widerrufen. Scheitert der Server-Widerruf der
     * Nextcloud-Passwoerter, wird jedes einzeln bei der Nextcloud widerrufen; was auch so
     * uebrig bleibt, wird nie still vergessen: ohne [erzwingen] geschieht nichts Lokales
     * ([AbmeldeErgebnis.NETZ_FEHLT], die Person wird gefragt), mit [erzwingen] meldet das Ergebnis
     * [AbmeldeErgebnis.UNVOLLSTAENDIG], damit die Person es erfaehrt.
     * Die Daten der Apps (Galerie-Cache, Dateien) bleiben auf dem Handy: privates Handy (Entscheid 13).
     */
    @Synchronized
    fun abmelden(erzwingen: Boolean): AbmeldeErgebnis {
        var offen = false      // ein Schritt am Server ging nicht durch
        var ncRest = false     // Nextcloud-Passwoerter, die nicht widerrufen werden konnten
        if (haupt.angemeldet()) {
            for (p in entzogen.alle()) offen = !schritt { server.zulassen(p) } || offen
            val ncAlle = schritt { server.nextcloudAlleWiderrufen() }
            if (!ncAlle) {
                // Server-Widerruf gescheitert: jedes Passwort direkt bei der Nextcloud widerrufen
                for ((paket, k) in nc.alle()) {
                    if (server.nextcloudEinzelnWiderrufen(k, "Rosenweg")) nc.entfernen(paket) else ncRest = true
                }
                offen = true
            }
            if (!haupt.mitSitzung()) offen = !schritt { server.kinderOhneElternBeenden() } || offen
            if ((offen || ncRest) && !erzwingen) return AbmeldeErgebnis.NETZ_FEHLT
        }
        nc.leeren()
        nc.besitzerSetzen(null)
        entzogen.leeren()
        kinder.leeren()
        haupt.abmelden()
        haupt.markeWechseln()
        return if (ncRest) AbmeldeErgebnis.UNVOLLSTAENDIG else AbmeldeErgebnis.FERTIG
    }

    /** Schritt am Server; false bei jedem Fehler (Netz oder Antwort des Servers). */
    private inline fun schritt(tun: () -> Unit): Boolean = try {
        tun()
        true
    } catch (e: IOException) {
        false
    } catch (e: ServerFehler) {
        false
    }
}

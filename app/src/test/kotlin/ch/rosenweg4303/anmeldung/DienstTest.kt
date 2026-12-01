package ch.rosenweg4303.anmeldung

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DienstTest {
    private lateinit var haupt: FalscheHaupt
    private lateinit var server: FalscherServer
    private lateinit var nc: FalscherNc
    private lateinit var entzogen: FalscheEntzogen
    private lateinit var dienst: Dienst
    private var uhr = 1_000_000L

    private val galerie = "ch.rosenweg4303.gallery"
    private val salz = "ch.rosenweg4303.salz"

    @Before
    fun vorbereiten() {
        haupt = FalscheHaupt()
        server = FalscherServer()
        nc = FalscherNc()
        entzogen = FalscheEntzogen()
        dienst = Dienst(haupt, server, nc, entzogen, { uhr })
    }

    // ─── zustand ────────────────────────────────────────────────────────────

    @Test
    fun zustandAngemeldet() {
        val z = dienst.zustand(salz)
        assertEquals(true, z["angemeldet"])
        assertEquals("Erika Muster", z["name"])
        assertEquals("mit Karte", z["weg"])
        assertEquals(false, z["zugang_entzogen"])
        assertTrue((z["sitzung"] as String).isNotEmpty())
    }

    @Test
    fun zustandOhneAnmeldungUndOhneSperre() {
        haupt.an = false
        assertEquals("nicht_angemeldet", dienst.zustand(salz)["grund"])
        haupt.an = true
        haupt.sperre = false
        val z = dienst.zustand(salz)
        assertEquals(false, z["angemeldet"])
        assertEquals("keine_bildschirmsperre", z["grund"])
    }

    @Test
    fun geraetDaBietetNichtsAn() {
        haupt.geraet = true
        assertEquals(mapOf("geraet_da" to true, "angemeldet" to false, "grund" to "geraet_da"), dienst.zustand(salz))
        assertEquals(true, dienst.zugangToken(salz)["geraet_da"])
        assertEquals(true, dienst.nextcloudKonto(galerie, "Galerie")["geraet_da"])
        assertTrue(server.protokoll.isEmpty())
    }

    @Test
    fun zustandMarkeWechseltBeimEntziehen() {
        val vorher = dienst.zustand(salz)["sitzung"]
        dienst.entziehen(salz, "Salz")
        assertFalse(vorher == dienst.zustand(salz)["sitzung"])
        assertEquals(true, dienst.zustand(salz)["zugang_entzogen"])
        assertEquals(false, dienst.zustand(galerie)["zugang_entzogen"])
    }

    // ─── zugang_token ───────────────────────────────────────────────────────

    @Test
    fun zugangTokenWirdZwischengespeichertBisVorlauf() {
        val a = dienst.zugangToken(salz)
        assertEquals("rw_app_1", a["token"])
        assertEquals(server.jetzt + 300_000L, a["bis"])
        assertEquals("rw_app_1", dienst.zugangToken(salz)["token"])
        assertEquals(1, server.abgeleitet)
        // gleich vor Ablauf (weniger als 60 s): neues Token
        uhr = server.jetzt + 300_000L - 30_000L
        assertEquals("rw_app_2", dienst.zugangToken(salz)["token"])
        assertEquals(2, server.abgeleitet)
    }

    @Test
    fun zugangTokenJeAppEigenes() {
        assertEquals("rw_app_1", dienst.zugangToken(salz)["token"])
        assertEquals("rw_app_2", dienst.zugangToken("ch.rosenweg4303.profil")["token"])
    }

    @Test
    fun zugangTokenOhneAnmeldungHatKeinenServerAufruf() {
        haupt.an = false
        val a = dienst.zugangToken(salz)
        assertEquals("nicht_angemeldet", a["grund"])
        assertNull(a["token"])
        assertTrue(server.protokoll.isEmpty())
    }

    @Test
    fun zugangTokenOhneBildschirmsperre() {
        haupt.sperre = false
        assertEquals("keine_bildschirmsperre", dienst.zugangToken(salz)["grund"])
        assertEquals("keine_bildschirmsperre", dienst.nextcloudKonto(galerie, "Galerie")["grund"])
        assertTrue(server.protokoll.isEmpty())
    }

    @Test
    fun zugangTokenNetzFehler() {
        server.netz = true
        assertEquals("netz", dienst.zugangToken(salz)["grund"])
    }

    @Test
    fun serverSagtZugangEntzogen() {
        server.fehler = ServerFehler("Zugang entzogen", 403, "zugang-entzogen")
        assertEquals("zugang_entzogen", dienst.zugangToken(salz)["grund"])
        server.fehler = null
        // jetzt auch lokal gemerkt: kein weiterer Aufruf
        val n = server.protokoll.size
        assertEquals("zugang_entzogen", dienst.zugangToken(salz)["grund"])
        assertEquals(n, server.protokoll.size)
    }

    @Test
    fun serverKeinApiZugangFuerFossifyApps() {
        server.fehler = ServerFehler("Diese App bekommt kein API-Token", 403, "kein-api-zugang")
        val a = dienst.zugangToken(galerie)
        assertEquals("kein_api_zugang", a["grund"])
        assertEquals(403L, a["status"])
    }

    @Test
    fun server401IstNichtAngemeldet() {
        server.fehler = ServerFehler("abgelaufen", 401, "abgelaufen")
        assertEquals("nicht_angemeldet", dienst.zugangToken(salz)["grund"])
    }

    @Test
    fun anderePersonLeertDenZwischenspeicher() {
        assertEquals("rw_app_1", dienst.zugangToken(salz)["token"])
        haupt.mail = "hans@rosenweg4303.ch"
        assertEquals("rw_app_2", dienst.zugangToken(salz)["token"])
    }

    // ─── nextcloud_konto ────────────────────────────────────────────────────

    @Test
    fun nextcloudKontoEinmalHolenDannAusSpeicher() {
        val k = dienst.nextcloudKonto(galerie, "Rosenweg Galerie")
        assertEquals("erika", k["benutzer"])
        assertEquals("pw-$galerie-1", k["app_passwort"])
        assertEquals("https://nextcloud.rosenweg4303.ch", k["server"])
        dienst.nextcloudKonto(galerie, "Rosenweg Galerie")
        assertEquals(1, server.ncAusgestellt)
        // je Aufruferpaket ein eigenes Passwort
        assertEquals("pw-ch.rosenweg4303.notes-2", dienst.nextcloudKonto("ch.rosenweg4303.notes", "Notizen")["app_passwort"])
        assertEquals("nextcloud $galerie Rosenweg Galerie", server.protokoll.first { it.startsWith("nextcloud") })
    }

    @Test
    fun nextcloudKontoGehoertDerPerson() {
        dienst.nextcloudKonto(galerie, "Galerie")
        haupt.mail = "hans@rosenweg4303.ch"
        dienst.nextcloudKonto(galerie, "Galerie")
        assertEquals(2, server.ncAusgestellt)
    }

    @Test
    fun nextcloudKontoServerFehler() {
        server.fehler = ServerFehler("Zu viele Anfragen", 429, "gebremst")
        val a = dienst.nextcloudKonto(galerie, "Galerie")
        assertEquals("gebremst", a["grund"])
        assertEquals("Zu viele Anfragen", a["fehler"])
        assertNull(a["server"])
    }

    // ─── Entziehen und Zulassen ─────────────────────────────────────────────

    @Test
    fun entziehenSperrtWiderruftPasswortUndVergisstToken() {
        dienst.zugangToken(salz)
        dienst.nextcloudKonto(salz, "Salz")
        dienst.entziehen(salz, "Salz")
        assertTrue("entziehen $salz" in server.protokoll)
        assertTrue("nc-einzeln pw-$salz-1" in server.protokoll)
        assertNull(nc.holen(salz))
        assertEquals("zugang_entzogen", dienst.zugangToken(salz)["grund"])
        assertEquals("zugang_entzogen", dienst.nextcloudKonto(salz, "Salz")["grund"])
        // andere Apps sind nicht betroffen
        assertEquals("rw_app_2", dienst.zugangToken("ch.rosenweg4303.profil")["token"])
    }

    @Test
    fun entziehenOhneNetzAendertNichts() {
        server.netz = true
        try {
            dienst.entziehen(salz, "Salz")
            throw AssertionError("erwartet: IOException")
        } catch (e: java.io.IOException) {
            // richtig
        }
        assertFalse(entzogen.entzogen(salz))
    }

    @Test
    fun zulassenGibtFrei() {
        dienst.entziehen(salz, "Salz")
        dienst.zulassen(salz)
        assertTrue("zulassen $salz" in server.protokoll)
        assertEquals("rw_app_1", dienst.zugangToken(salz)["token"])
    }

    // ─── Abmelden ───────────────────────────────────────────────────────────

    @Test
    fun abmeldenWiderruftAllesUndRaeumtAuf() {
        dienst.zugangToken(salz)
        dienst.nextcloudKonto(galerie, "Galerie")
        dienst.entziehen(salz, "Salz")
        assertEquals(Dienst.AbmeldeErgebnis.FERTIG, dienst.abmelden(false))
        assertTrue("nc-alle-widerrufen" in server.protokoll)
        assertTrue("zulassen $salz" in server.protokoll)   // Sperren gehoeren zur Anmeldung
        assertFalse("kinder-beenden" in server.protokoll)  // Karten-Sitzung: der Server kaskadiert
        assertEquals(1, haupt.abgemeldet)
        assertTrue(nc.alle().isEmpty())
        assertTrue(entzogen.alle().isEmpty())
        // Reihenfolge: erst am Server widerrufen, dann lokal abmelden
        assertEquals(false, haupt.an)
    }

    @Test
    fun abmeldenMitRosenwegKontoBeendetKinder() {
        haupt.mitSitz = false
        dienst.abmelden(false)
        assertTrue("kinder-beenden" in server.protokoll)
    }

    @Test
    fun abmeldenOhneNetzFragtNach() {
        dienst.nextcloudKonto(galerie, "Galerie")
        server.netz = true
        assertEquals(Dienst.AbmeldeErgebnis.NETZ_FEHLT, dienst.abmelden(false))
        assertEquals(0, haupt.abgemeldet)
        // das Passwort wurde wenigstens direkt bei der Nextcloud widerrufen und ist damit weg
        assertTrue(server.protokoll.any { it.startsWith("nc-einzeln") })
        assertTrue(nc.alle().isEmpty())
        // erzwungen: lokal abmelden
        assertEquals(Dienst.AbmeldeErgebnis.FERTIG, dienst.abmelden(true))
        assertEquals(1, haupt.abgemeldet)
        assertTrue(nc.alle().isEmpty())
    }

    @Test
    fun abmeldenServerFehlerWiderruftPasswoerterEinzeln() {
        dienst.nextcloudKonto(galerie, "Galerie")
        dienst.nextcloudKonto(salz, "Salz")
        server.alleFehler = ServerFehler("Widerruf fehlgeschlagen", 502)
        // Serverfehler ist kein Erfolg, aber jedes Passwort wird direkt bei der Nextcloud widerrufen
        assertEquals(Dienst.AbmeldeErgebnis.NETZ_FEHLT, dienst.abmelden(false))
        assertTrue(server.protokoll.any { it.startsWith("nc-einzeln") })
        // schon widerrufene Passwoerter sind aus dem Speicher
        assertTrue(nc.alle().isEmpty())
        assertEquals(0, haupt.abgemeldet)   // die Person wird gefragt statt Erfolg zu melden
        assertEquals(Dienst.AbmeldeErgebnis.FERTIG, dienst.abmelden(true))
        assertEquals(1, haupt.abgemeldet)
    }

    @Test
    fun abmeldenPasswortNichtWiderrufbarBleibtImSpeicher() {
        dienst.nextcloudKonto(galerie, "Galerie")
        server.alleFehler = ServerFehler("Widerruf fehlgeschlagen", 502)
        server.einzelnOk = false
        assertEquals(Dienst.AbmeldeErgebnis.NETZ_FEHLT, dienst.abmelden(false))
        assertEquals(1, nc.alle().size)   // nicht vergessen
        assertEquals(0, haupt.abgemeldet)
        // erzwungen: abgemeldet, aber ehrlich "unvollstaendig"
        assertEquals(Dienst.AbmeldeErgebnis.UNVOLLSTAENDIG, dienst.abmelden(true))
        assertEquals(1, haupt.abgemeldet)
    }

    @Test
    fun abmeldenServerFehlerBeimZulassenOderKinderIstNichtErfolg() {
        dienst.entziehen(salz, "Salz")
        server.fehler = null
        server.kinderFehler = ServerFehler("kaputt", 500)
        haupt.mitSitz = false
        assertEquals(Dienst.AbmeldeErgebnis.NETZ_FEHLT, dienst.abmelden(false))
        assertEquals(0, haupt.abgemeldet)
        assertEquals(Dienst.AbmeldeErgebnis.FERTIG, dienst.abmelden(true))
    }

    // ─── Liste ──────────────────────────────────────────────────────────────

    @Test
    fun zeilenSortiertMitZustand() {
        entzogen.hinzu(salz)
        server.zuletzt = mapOf(galerie to 42L)
        val z = dienst.zeilen(mapOf(salz to "Salz", galerie to "Galerie"))
        assertEquals(listOf("Galerie", "Salz"), z.map { it.name })
        assertEquals(42L, z[0].zuletztMs)
        assertTrue(z[1].entzogen)
    }

    @Test
    fun zeilenAuchWennDerServerNichtAntwortet() {
        server.netz = true
        assertEquals(1, dienst.zeilen(mapOf(salz to "Salz")).size)
    }
}

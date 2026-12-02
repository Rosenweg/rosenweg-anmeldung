package ch.rosenweg4303.anmeldung

import java.io.IOException

class FalscheHaupt : Haupt {
    var an = true
    var sperre = true
    var geraet = false
    var mitSitz = true
    var nameWert: String? = "Erika Muster"
    var mail: String? = "erika@rosenweg4303.ch"
    var zaehler = 0
    var abgemeldet = 0
    override fun angemeldet() = an
    override fun name() = nameWert
    override fun email() = mail
    override fun weg() = "mit Karte"
    override fun mitSitzung() = mitSitz
    override fun bildschirmsperre() = sperre
    override fun geraetDa() = geraet
    override fun marke() = "m$zaehler$an$mail"
    override fun markeWechseln() { zaehler++ }
    override fun abmelden() { abgemeldet++; an = false }
}

class FalscherServer : ServerApi {
    val protokoll = mutableListOf<String>()
    var abgeleitet = 0
    var ncAusgestellt = 0
    var netz = false
    var fehler: ServerFehler? = null
    var jetzt = 1_000_000L
    var laufzeitMs = 300_000L
    var zuletzt: Map<String, Long> = emptyMap()
    /** Nur der Sammel-Widerruf der Nextcloud-Passwoerter scheitert (Serverfehler) */
    var alleFehler: ServerFehler? = null
    /** Nur das Beenden der Kind-Tokens (Konto-Anmeldung) scheitert */
    var kinderFehler: ServerFehler? = null
    var einzelnOk = true

    private fun pruefe() {
        if (netz) throw IOException("kein Netz")
        fehler?.let { throw it }
    }

    override fun ableiten(paket: String): Abgeleitet {
        protokoll += "ableiten $paket"; pruefe(); abgeleitet++
        return Abgeleitet("rw_app_$abgeleitet", jetzt + laufzeitMs)
    }

    override fun nextcloud(paket: String, appName: String): NcKonto {
        protokoll += "nextcloud $paket $appName"; pruefe(); ncAusgestellt++
        return NcKonto("https://nextcloud.rosenweg4303.ch", "erika", "pw-$paket-$ncAusgestellt")
    }

    override fun entziehen(paket: String) { protokoll += "entziehen $paket"; pruefe() }
    override fun zulassen(paket: String) { protokoll += "zulassen $paket"; pruefe() }
    override fun nextcloudAlleWiderrufen() { protokoll += "nc-alle-widerrufen"; pruefe(); alleFehler?.let { throw it } }
    override fun nextcloudEinzelnWiderrufen(konto: NcKonto, appName: String): Boolean {
        protokoll += "nc-einzeln ${konto.appPasswort}"
        return einzelnOk
    }
    override fun kinderOhneElternBeenden() { protokoll += "kinder-beenden"; pruefe(); kinderFehler?.let { throw it } }
    override fun zuletztBenutzt(): Map<String, Long> { pruefe(); return zuletzt }
}

class FalscherNc : NcSpeicher {
    private val karte = HashMap<String, NcKonto>()
    private var wer: String? = null
    override fun holen(paket: String) = karte[paket]
    override fun setzen(paket: String, konto: NcKonto) { karte[paket] = konto }
    override fun entfernen(paket: String) = karte.remove(paket)
    override fun alle(): Map<String, NcKonto> = HashMap(karte)
    override fun leeren() = karte.clear()
    override fun besitzer() = wer
    override fun besitzerSetzen(email: String?) { wer = email }
}

class FalscheEntzogen : EntzogenSpeicher {
    private val menge = HashSet<String>()
    override fun entzogen(paket: String) = paket in menge
    override fun hinzu(paket: String) { menge += paket }
    override fun weg(paket: String) { menge -= paket }
    override fun alle(): Set<String> = HashSet(menge)
    override fun leeren() = menge.clear()
}

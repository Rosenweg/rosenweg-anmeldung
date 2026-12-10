package ch.rosenweg4303.anmeldung

/** Welche Pakete die Begleit-App bedient. Das Paket kommt vom Binder, nie aus den Extras. */
object Aufrufer {
    /** Wie auf dem Server (ABLEITEN_ZIEL_RE): ch.rosenweg4303.<name>[.<teil>...]. */
    private val PAKET = Regex("^ch\\.rosenweg4303\\.[a-z][a-z0-9_]*(\\.[a-z0-9_]+){0,4}$")

    /** Rosenweg Geraet selbst: hat seinen eigenen Provider und nutzt diese App nie. */
    const val GERAET = "ch.rosenweg4303.telefon"

    /**
     * Kennungen, an denen "Apps auf diesem Handy" die Rosenweg-Apps erkennt (Broadcast-Aktionen,
     * im Manifest unter <queries>). Zuerst "ist Rosenweg-App" aus cloud (ab 0.15.3, auch in den
     * Play-Fassungen ohne Updater), dann als Rueckfall die Kennung des Updaters (ab 0.1.8) fuer
     * Apps mit aelterem cloud.
     */
    val KENNUNGEN = listOf("ch.rosenweg4303.IST_ROSENWEG_APP", "ch.rosenweg4303.ROSENWEG_APP")

    /** Darf [paket] Zugaenge verlangen? Nicht diese App selbst, nicht Rosenweg Geraet. */
    fun erlaubt(paket: String?, eigenes: String): Boolean =
        paket != null && paket != eigenes && paket != GERAET && PAKET.matches(paket)

    /**
     * Das eine Paket der UID, das auf der Liste steht. [pakete] = getPackagesForUid; sind es
     * mehrere (gemeinsame UID), ist der Aufrufer nicht eindeutig und wird abgelehnt.
     */
    fun eindeutig(pakete: List<String>?, gemeldet: String?, eigenes: String): String? {
        if (pakete == null || pakete.size != 1) return null
        val p = pakete[0]
        return if (p == gemeldet && erlaubt(p, eigenes)) p else null
    }
}

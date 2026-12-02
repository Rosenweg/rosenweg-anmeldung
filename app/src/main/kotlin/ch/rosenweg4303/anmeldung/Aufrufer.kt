package ch.rosenweg4303.anmeldung

/** Welche Pakete die Begleit-App bedient. Das Paket kommt vom Binder, nie aus den Extras. */
object Aufrufer {
    /** Wie auf dem Server (ABLEITEN_ZIEL_RE): ch.rosenweg4303.<name>[.<teil>...]. */
    private val PAKET = Regex("^ch\\.rosenweg4303\\.[a-z][a-z0-9_]*(\\.[a-z0-9_]+){0,4}$")

    /** Rosenweg Geraet selbst: hat seinen eigenen Provider und nutzt diese App nie. */
    const val GERAET = "ch.rosenweg4303.telefon"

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

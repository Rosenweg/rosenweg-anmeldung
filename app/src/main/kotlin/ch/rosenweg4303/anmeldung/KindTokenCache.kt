package ch.rosenweg4303.anmeldung

/**
 * Kind-Tokens (5 Minuten, je App) zwischenspeichern: mehrere Aufrufe einer App in kurzer Zeit
 * brauchen nicht je einen Server-Aufruf. Vorlauf 60 s: ein Token, das gleich ablaeuft, wird
 * nicht mehr ausgeliefert. Nur im Speicher.
 */
class KindTokenCache(private val jetzt: () -> Long = System::currentTimeMillis) {
    private val karte = HashMap<String, Abgeleitet>()

    @Synchronized
    fun holen(paket: String): Abgeleitet? {
        val a = karte[paket] ?: return null
        if (jetzt() >= a.bisMs - VORLAUF_MS) {
            karte.remove(paket)
            return null
        }
        return a
    }

    @Synchronized
    fun setzen(paket: String, a: Abgeleitet) {
        karte[paket] = a
    }

    @Synchronized
    fun entfernen(paket: String) {
        karte.remove(paket)
    }

    @Synchronized
    fun leeren() = karte.clear()

    companion object {
        const val VORLAUF_MS = 60_000L
    }
}

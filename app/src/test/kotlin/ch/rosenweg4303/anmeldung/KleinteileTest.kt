package ch.rosenweg4303.anmeldung

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AufruferTest {
    private val ich = "ch.rosenweg4303.anmeldung"

    @Test
    fun rosenwegPaketeSindErlaubt() {
        assertTrue(Aufrufer.erlaubt("ch.rosenweg4303.gallery", ich))
        assertTrue(Aufrufer.erlaubt("ch.rosenweg4303.salz", ich))
        assertTrue(Aufrufer.erlaubt("ch.rosenweg4303.phone.debug", ich))
    }

    @Test
    fun fremdeUndKaputteSindAbgelehnt() {
        assertFalse(Aufrufer.erlaubt(null, ich))
        assertFalse(Aufrufer.erlaubt("com.evil.app", ich))
        assertFalse(Aufrufer.erlaubt("ch.rosenweg4303", ich))
        assertFalse(Aufrufer.erlaubt("ch.rosenweg4303.", ich))
        assertFalse(Aufrufer.erlaubt("ch.rosenweg4303.Salz", ich))
        assertFalse(Aufrufer.erlaubt("ch.rosenweg43030.salz", ich))
        assertFalse(Aufrufer.erlaubt("xch.rosenweg4303.salz", ich))
    }

    @Test
    fun einSelbstUndGeraetNie() {
        assertFalse(Aufrufer.erlaubt(ich, ich))
        assertFalse(Aufrufer.erlaubt("ch.rosenweg4303.telefon", ich))
    }

    @Test
    fun aufruferMussEindeutigSein() {
        assertEquals("ch.rosenweg4303.salz", Aufrufer.eindeutig(listOf("ch.rosenweg4303.salz"), "ch.rosenweg4303.salz", ich))
        // gemeldetes Paket gehoert nicht zur UID
        assertNull(Aufrufer.eindeutig(listOf("ch.rosenweg4303.salz"), "ch.rosenweg4303.profil", ich))
        // gemeinsame UID mit einer fremden App
        assertNull(Aufrufer.eindeutig(listOf("ch.rosenweg4303.salz", "com.evil.app"), "ch.rosenweg4303.salz", ich))
        assertNull(Aufrufer.eindeutig(null, "ch.rosenweg4303.salz", ich))
        assertNull(Aufrufer.eindeutig(emptyList(), null, ich))
    }

    @Test
    fun kennungenZuerstCloudDannUpdater() {
        assertEquals(listOf("ch.rosenweg4303.IST_ROSENWEG_APP", "ch.rosenweg4303.ROSENWEG_APP"), Aufrufer.KENNUNGEN)
    }

    /** Ohne <queries> sieht die App die anderen ab Android 11 nicht: jede Kennung muss dort stehen. */
    @Test
    fun kennungenStehenImManifest() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        for (k in Aufrufer.KENNUNGEN) assertTrue(k, manifest.contains("<action android:name=\"$k\" />"))
    }
}

class KindTokenCacheTest {
    private var uhr = 0L
    private val cache = KindTokenCache { uhr }

    @Test
    fun gueltigBisEineMinuteVorAblauf() {
        cache.setzen("p", Abgeleitet("t", 300_000))
        assertEquals("t", cache.holen("p")?.token)
        uhr = 239_999
        assertEquals("t", cache.holen("p")?.token)
        uhr = 240_000
        assertNull(cache.holen("p"))
    }

    @Test
    fun entfernenUndLeeren() {
        cache.setzen("a", Abgeleitet("1", 300_000))
        cache.setzen("b", Abgeleitet("2", 300_000))
        cache.entfernen("a")
        assertNull(cache.holen("a"))
        assertEquals("2", cache.holen("b")?.token)
        cache.leeren()
        assertNull(cache.holen("b"))
    }

    @Test
    fun tokenStehtNieImText() {
        assertFalse(Abgeleitet("geheim123", 1).toString().contains("geheim123"))
        assertFalse(NcKonto("s", "b", "geheim123").toString().contains("geheim123"))
    }
}

class GeraetErkennungTest {
    @Test
    fun providerOderPaketGenuegt() {
        assertTrue(GeraetErkennung.erkannt(providerDa = true, paketDa = false))
        assertTrue(GeraetErkennung.erkannt(providerDa = false, paketDa = true))
        assertTrue(GeraetErkennung.erkannt(providerDa = true, paketDa = true))
    }

    @Test
    fun nurGleicheSignaturZaehlt() {
        // Eine fremde App mit dem Paketnamen oder der Authority von Geraet loest nichts aus
        assertTrue(GeraetErkennung.gleicheSignatur(android.content.pm.PackageManager.SIGNATURE_MATCH))
        assertFalse(GeraetErkennung.gleicheSignatur(android.content.pm.PackageManager.SIGNATURE_NO_MATCH))
        assertFalse(GeraetErkennung.gleicheSignatur(android.content.pm.PackageManager.SIGNATURE_UNKNOWN_PACKAGE))
        assertFalse(GeraetErkennung.gleicheSignatur(android.content.pm.PackageManager.SIGNATURE_NEITHER_SIGNED))
        assertFalse(GeraetErkennung.gleicheSignatur(android.content.pm.PackageManager.SIGNATURE_FIRST_NOT_SIGNED))
    }

    @Test
    fun nichtsDaIstKeinTreffer() {
        // auch ein Handy mit Firmen-MDM (isDeviceManaged) ist ohne Provider/Paket kein Treffer
        assertFalse(GeraetErkennung.erkannt(providerDa = false, paketDa = false))
    }
}

class EreignisTest {
    @Test
    fun meldetNurBeiWechsel() {
        assertNull(Ereignis.aktion("a", "a", true))
        assertEquals(Ereignis.ANGEMELDET, Ereignis.aktion(null, "a", true))
        assertEquals(Ereignis.ANGEMELDET, Ereignis.aktion("a", "b", true))
        assertEquals(Ereignis.ABGEMELDET, Ereignis.aktion("a", "b", false))
    }

    @Test
    fun namenDerEreignisse() {
        assertEquals("ch.rosenweg4303.anmeldung.ANGEMELDET", Ereignis.ANGEMELDET)
        assertEquals("ch.rosenweg4303.anmeldung.ABGEMELDET", Ereignis.ABGEMELDET)
        assertEquals("ch.rosenweg4303.permission.ANMELDUNG", Ereignis.BERECHTIGUNG)
    }
}

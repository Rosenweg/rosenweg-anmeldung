package ch.rosenweg4303.anmeldung

import android.content.Context

/**
 * Play-Fassung (-ProsenwegPlay=true): ohne Rosenweg Updater, Google Play aktualisiert die App selbst.
 * Gegenstueck mit Updater: src/apk.
 */
object UpdaterBruecke {
    const val VORHANDEN = false

    @Suppress("UNUSED_PARAMETER", "UnusedParameter")
    fun jetztPruefen(c: Context) = Unit
}

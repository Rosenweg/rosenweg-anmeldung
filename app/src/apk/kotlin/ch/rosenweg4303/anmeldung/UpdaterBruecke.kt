package ch.rosenweg4303.anmeldung

import android.content.Context
import ch.rosenweg4303.updater.RosenwegUpdater

/** APK-Fassung: der Rosenweg Updater ist in der App. Gegenstueck ohne Updater: src/play. */
object UpdaterBruecke {
    /** Knopf "Nach Updates suchen" zeigen */
    const val VORHANDEN = true

    fun jetztPruefen(c: Context) = RosenwegUpdater.jetztPruefen(c)
}

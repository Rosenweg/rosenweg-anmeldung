# Tests

## Lokal (JVM)

`./gradlew :app:testDebugUnitTest`: `DienstTest` (Antworten des Providers: Zustand, Kind-Token mit Zwischenspeicher und Vorlauf, Nextcloud-Passwort je App, Entziehen/Zulassen, Abmelden mit und ohne Netz, Bildschirmsperre, Gerät da, andere Person), `AufruferTest`, `KindTokenCacheTest`, `GeraetErkennungTest`, `EreignisTest`.

## Emulator (Android-Dauertest, CT 149) und echte Geräte

Nicht automatisiert, hier fehlt der Server (Welle 1) bzw. Zwei-App-Aufbau mit Rosenweg-Signatur:

1. **Berechtigung/Signatur:** zwei Testpakete `ch.rosenweg4303.test1` (Rosenweg-Schlüssel, mit `uses-permission ANMELDUNG`) und `ch.rosenweg4303.test2` (anderer Schlüssel): das erste bekommt Antworten, das zweite `SecurityException`. Aufruf ohne `uses-permission`: `SecurityException`. Debug-Bau (`.debug`): nichts.
2. **Ohne Anmeldung / mit Anmeldung (Konto `apptest`) / Abmelden:** `zustand` vor und nach dem Anmelden; nach „Abmelden“ meldet `zustand` `angemeldet=false`, `zugang_token` und `nextcloud_konto` liefern `nicht_angemeldet`; Nextcloud-Passwörter sind am Server widerrufen (`/api/telefon/privat/nextcloud/widerrufen`).
3. **Zugang entziehen/zulassen** je Testpaket; Entziehen: `zugang_entzogen`, Passwort am Server widerrufen.
4. **Bildschirmsperre:** Sperre entfernen: `zustand` meldet `keine_bildschirmsperre`, App zeigt den Hinweis.
5. **Gerät-Attrappe plus Begleit-App:** Paket mit Provider `ch.rosenweg4303.telefon.anlage` installieren: Begleit-App legt sich still (Komponenten aus, Provider antwortet nicht mehr, Zugänge beendet), Meldung erscheint; umgekehrt Begleit-App zuerst, dann Attrappe installieren (`PACKAGE_ADDED` am Manifest-Empfänger, sonst spätestens der Tageslauf oder der nächste Start).
6. **Echtes Gerät mit Rosenweg Gerät (Device Owner):** Begleit-App per adb installieren (`DISALLOW_INSTALL_APPS`: schlägt fehl), mit Gerät .86 wird sie entfernt.
7. **Berechtigung ANMELDUNG:** Installation und Update einer der beiden Apps mit Berechtigung (Android 8 bis 15), Deinstallation der Begleit-App (die anderen Apps verlieren die Berechtigung, Rückfall auf eigene Anmeldung).
8. **Dauertest:** `apps.json` bekommt die Begleit-App; `anmelden-begleit.yaml`: einmal in der Begleit-App anmelden, dann ohne eigenen Schirm in Salz/Profil/VM (setzt Welle 4 voraus); „Abmelden“ bringt alle Apps zurück auf den Anmeldeschirm. Die Authentik-Richtlinie `apptest-nur-ct149` gilt auch hier (Anwendung `rosenweg-apps`).
9. **Akku-Ausnahme und Schlafzustand:** Ausnahme erlauben (Karte in der App), 5 Minuten warten, `dumpsys deviceidle force-idle`, dann `zugang_token` aus einer anderen Rosenweg-App: Token statt `netz`. Ohne Ausnahme: `netz`. Mit der Rosenweg Uhr: Wecker auf dem Sperrbildschirm schlummern und beim zweiten Klingeln abstellen, ohne zu entsperren; das andere Gerät hört auf.

# Rosenweg Anmeldung

Einmal anmelden, dann sind alle Rosenweg-Apps auf diesem Handy angemeldet. Begleit-App für **private Android-Handys** (Paket `ch.rosenweg4303.anmeldung`, Gruppenfarbe Bewohner, Zeichen Schlüssel). Auf **geteilten Telefonen** gehört sie nie: dort hält Rosenweg Gerät alle Zugänge und entfernt diese App still (Sperrliste in `android-sip-rosenweg`, Gerät .86).

Plan und Entscheide: Website `docs/plans/rosenweg-anmeldung-sso.md` (Abschnitte 2 und 5, Welle 3).

## Was die App tut

- **Anmelden** mit dem gemeinsamen Anmeldeschirm aus `commons-rosenweg` (`ch.rosenweg4303:anmeldeschirm`, eingebunden über `cloud`): Rosenweg-Karte (NFC), Rosenweg-Konto (Authentik, PKCE) oder QR-Code vom Portal. Die Haupt-Sitzung bleibt in dieser App (Schlüssel im Android-Keystore, Erneuern per Unterschrift) und verlässt sie nie.
- **Bildschirmsperre ist Voraussetzung** (`KeyguardManager.isDeviceSecure`, Entscheid 7): ohne Sperre keine Anmeldung, und fällt sie weg, liefert der Provider nichts mehr.
- **Provider** `content://ch.rosenweg4303.anmeldung.zugang` für die anderen Rosenweg-Apps, siehe [docs/schnittstelle.md](docs/schnittstelle.md): `zustand`, `zugang_token` (Kind-Token, 5 Minuten, nur für das aufrufende Paket), `nextcloud_konto` (ein App-Passwort je Aufruferpaket), `anmeldung_anfordern`.
- **Apps auf diesem Handy:** Liste der installierten Rosenweg-Apps mit „Zugang entziehen“ und „Zulassen“. Entziehen sperrt am Server, beendet das Kind-Token und widerruft das Nextcloud-Passwort sofort.
- **Abmelden** widerruft alles: Sperren, alle Nextcloud-Passwörter dieses Handys (`/api/telefon/privat/nextcloud/widerrufen`), bei der Konto-Anmeldung alle Kind-Tokens, dann die Haupt-Sitzung (der Server kaskadiert). Daten der Apps (Galerie-Cache, Dateien) bleiben auf dem Handy.
- **Rosenweg Gerät erkennen** (Start, Boot, `PACKAGE_ADDED`, täglich über WorkManager, jeder Provider-Aufruf): Provider `ch.rosenweg4303.telefon.anlage` oder Paket `ch.rosenweg4303.telefon`, jeweils nur mit derselben Signatur wie diese App (sonst könnte jede App sie stilllegen); wird Gerät nicht mehr erkannt, schaltet sich die App wieder ein. Dann beendet die App ihre Zugänge, schaltet Provider, Oberfläche und Rücksprung ab (`setComponentEnabledSetting`) und bietet nur noch die Deinstallations-Rückfrage an (`GeraetDaActivity`).

## Schutz der Schnittstelle

Berechtigung `ch.rosenweg4303.permission.ANMELDUNG` (Signatur), zusätzlich dieselbe Signatur der aufrufenden UID und genau ein Paket `ch.rosenweg4303.*` je UID; das Paket kommt vom Binder, nie aus den Extras. Eigene Berechtigung statt `ANLAGE` von Rosenweg Gerät, weil das doppelte Deklarieren auf Android 8 bis 15 ungetestet ist (Plan, Entscheid 5). Die Apps (`commons-rosenweg`, Welle 4) brauchen dafür ein `uses-permission`.

## Bauen und testen

JDK 21 oder 17, Android-SDK (`ANDROID_HOME`). Die Rosenweg-Bibliotheken kommen aus GitHub Packages von `commons-rosenweg` (`gpr.user` und `gpr.key` in `~/.gradle/gradle.properties`, in Actions `GITHUB_TOKEN`) oder lokal aus `mavenLocal` (`./gradlew publishToMavenLocal` in `commons-rosenweg`).

```
./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:detekt :app:assembleDebug
```

Unit-Tests (`app/src/test`) prüfen das Verhalten des Providers ohne Android (`Dienst`, `Aufrufer`, `KindTokenCache`, Geräte-Erkennung). Emulator-Tests: [docs/tests.md](docs/tests.md).

## Release

Version in `gradle.properties` (`VERSION_NAME`, `VERSION_CODE`) hochzählen und auf `main` mergen: `release.yml` baut die Release-APK, signiert sie mit dem Rosenweg-Schlüssel und legt das GitHub-Release an, `apps.yml` schickt sie an `/apps` (Register-Eintrag `anmeldung` mit `nur_privat: true`, Website `data/apps-register.json`). Debug-Bauten tragen `.debug` im Paketnamen und eine andere Signatur: Rosenweg-Apps bedienen sie nie.

## Logo

Aus dem Baukasten von `rosenweg-basis` (`werkzeug/logo/erzeugen.sh`, Zeichen Schlüssel, Gruppe bewohner). Das Zeichen liegt in `assets/logo/zeichen/schluessel.svg` und gehört nach `rosenweg-basis/werkzeug/logo/zeichen/`.

Lizenz: GPL-3.0-or-later.

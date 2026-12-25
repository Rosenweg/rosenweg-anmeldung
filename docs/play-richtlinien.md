# Rosenweg Anmeldung und Google Play

Stand: 10.12.2026. Ab 0.1.1 baut die CI beim Release neben der APK ein AAB für Google Play
(Gradle `-ProsenwegPlay=true` in einem eigenen Lauf; Rosenweg/Website `android-release.yml`,
`play: true` und `play_argumente` in `.github/workflows/release.yml`) und lädt es als Entwurf in die
Spur *Interner Test*, sobald die App (ch.rosenweg4303.anmeldung) in der Play Console besteht. Vorher
endet der Job mit einer Warnung, das AAB liegt als Artefakt `rosenweg-anmeldung-play` am Lauf
(erster Upload von Hand).

## Was die Play-Fassung weglässt

- **Rosenweg Updater** (`ch.rosenweg4303:updater`, kam über `cloud`): mit `-ProsenwegPlay=true` für
  alle Konfigurationen ausgeschlossen. Kein `REQUEST_INSTALL_PACKAGES`, keine Update-Seite, kein Knopf
  „Nach Updates suchen“ (`UpdaterBruecke` in `src/apk` bzw. `src/play`). `src/play/AndroidManifest.xml`
  entfernt das Recht zusätzlich.
- **`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`**: bei Google Play eingeschränkt, `src/play/AndroidManifest.xml`
  entfernt es. Der Knopf „Ausnahme erlauben“ öffnet dort nur die Liste des Systems
  (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, braucht kein Recht).
- `BuildConfig.ROSENWEG_PLAY` ist `true`.

Dafür ist `cloud` von 0.14.0 auf 0.15.2 gehoben (ab 0.15.2 ruft cloud den Updater nur per Name auf),
und die App fragt die Kennungen selbst ab (`<queries>`), statt sie vom Updater zu erben (siehe
„Apps auf diesem Handy“ unten).

## Angaben in der Play Console (Richtlinien → App-Inhalte)

1. Keine eingeschränkten Rechte. `REQUEST_DELETE_PACKAGES` (Deinstallations-Rückfrage, wenn Rosenweg
   Gerät da ist) braucht keine Erklärung.
2. **Datensicherheit**: Anmeldedaten (Rosenweg-Konto, Karte), Haupt-Sitzung im Android-Keystore,
   App-Passwörter der Nextcloud; Übertragung nur an den Rosenweg-Server, verschlüsselt.
3. **Prüfzugang**: Ohne Rosenweg-Konto sieht der Prüfer nur den Anmeldeschirm. Für die Prüfung ein
   Vorführkonto oder eine Vorführung nötig (wie beim Messenger), sonst lehnt Google ab.

## Signatur (Pflicht)

Der Provider ist mit der Signatur-Berechtigung `ch.rosenweg4303.permission.ANMELDUNG` geschützt. Er
geht mit den anderen Apps nur, wenn alle denselben Schlüssel tragen: Bei *Play App Signing* den
Rosenweg-Schlüssel hochladen (PEPK), nicht den Google-Schlüssel.

## Apps auf diesem Handy

Die Liste erkennt die anderen Rosenweg-Apps an ihrer Kennung (`Aufrufer.KENNUNGEN`):

| Kennung | kommt aus | heisst |
|---|---|---|
| `ch.rosenweg4303.IST_ROSENWEG_APP` | `cloud` ab 0.15.3 | ist Rosenweg-App, auch Play-Fassungen ohne Updater |
| `ch.rosenweg4303.ROSENWEG_APP` | `updater` ab 0.1.8 | hat den Rosenweg Updater; Rückfall für Apps mit älterem `cloud` |

Die Kennung aus `cloud` löst nichts aus (kein Update, keine Installation). Play-Fassungen anderer
Apps erscheinen in der Liste, sobald sie mit `cloud` 0.15.3 oder neuer gebaut sind.

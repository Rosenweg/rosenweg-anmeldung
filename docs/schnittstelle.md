# Schnittstelle für die Rosenweg-Apps

Provider `content://ch.rosenweg4303.anmeldung.zugang` (eigene Authority, nicht die von Rosenweg Gerät: zwei Apps mit gleicher Authority lassen sich nicht zusammen installieren). Aufruf mit `ContentResolver.call(uri, methode, null, null)`. Das Paket des Aufrufers bestimmt der Provider selbst (Binder).

Voraussetzung in der aufrufenden App: `<uses-permission android:name="ch.rosenweg4303.permission.ANMELDUNG" />` und `<queries><provider android:authorities="ch.rosenweg4303.anmeldung.zugang" /></queries>`.

| Methode | Antwort |
|---|---|
| `zustand` | `angemeldet` (bool), `sitzung` (Marke, wechselt bei An-/Abmelden, Entziehen, Zulassen), bei angemeldet `name`, `email`, `weg` („mit Karte“, „mit QR-Code“, „mit Rosenweg-Konto“), `zugang_entzogen` (bool, für den Aufrufer); sonst `grund` |
| `zugang_token` | `token` (`rw_app_…`), `bis` (ms seit 1970, 5 Minuten), `sitzung`. Gilt nur für das aufrufende Paket und den Geltungsbereich `app_pfade` des Servers. Fossify-Forks bekommen keines (`kein_api_zugang`, nur Nextcloud) |
| `nextcloud_konto` | `server`, `benutzer`, `app_passwort`, `sitzung`: ein App-Passwort je Aufruferpaket, verschlüsselt in der Begleit-App abgelegt |
| `anmeldung_anfordern` | `intent`: `PendingIntent`, öffnet die Anmeldung (Apps ohne Anmeldung) |

Fehler: `fehler` (Text für die Person) und `grund`: `geraet_da` (dieses Telefon gehört Rosenweg Gerät, diese App bietet nichts an), `keine_bildschirmsperre`, `nicht_angemeldet`, `zugang_entzogen`, `kein_api_zugang`, `gebremst`, `netz`, `server`, `zeit`. Ein leeres Bundle: Methode unbekannt oder App zu alt.

`netz` kann auch kommen, wenn die rufende App selbst Netz hat. Beobachtet mit der Rosenweg Uhr, während das Gerät im Schlafzustand (Doze) war. Wann genau das eintritt, etwa beim Klingeln auf dem Sperrbildschirm, ist nicht belegt und wird noch gemessen. Aufrufer versuchen es später nochmals.

Broadcasts `ch.rosenweg4303.anmeldung.ANGEMELDET` und `ABGEMELDET` (Extra `sitzung`), Empfänger brauchen die Berechtigung `ANMELDUNG`. Implizite Broadcasts erreichen nur zur Laufzeit registrierte Empfänger; Apps, die nicht laufen, lesen `zustand` beim Start.

Rangfolge in den Apps (Welle 4): Rosenweg Gerät > Rosenweg Anmeldung > eigene Anmeldung.

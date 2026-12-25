# Änderungen

## 0.3.1

- Akku-Ausnahme aus 0.3.0 zurückgenommen (Entscheid Stefan, 25.12.2026): keine Abfrage, kein Recht `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, keine Meldung.
- Scheitert die Token-Anfrage am Netz, steht der Grund im Geräteprotokoll (`AnmeldungServer`).

## 0.3.0

- Fragt nach der Ausnahme vom Akku-Sparen (Karte „Ausnahme erlauben“, Meldung nach dem Update). Ohne sie hat die App im Schlafzustand kein Netz und gibt den Rosenweg-Apps kein Token: Schlummern und Abstellen der Rosenweg Uhr vom Sperrbildschirm kam so nicht auf den anderen Geräten an.

## 0.1.1

- Play-Fassung (`-ProsenwegPlay=true`) ohne Rosenweg Updater, cloud 0.15.2.
- „Apps auf diesem Handy“ erkennt die Rosenweg-Apps an der Kennung `ch.rosenweg4303.IST_ROSENWEG_APP` aus `cloud` (ab 0.15.3, auch Play-Fassungen), Rückfall auf die Updater-Kennung `ch.rosenweg4303.ROSENWEG_APP`.

## 0.1.0

- Erste Fassung (Welle 3 des Plans „Rosenweg Anmeldung“): Anmeldeschirm, Provider `ch.rosenweg4303.anmeldung.zugang` (`zustand`, `zugang_token`, `nextcloud_konto`, `anmeldung_anfordern`), Liste „Apps auf diesem Handy“, Abmelden, Bildschirmsperre als Voraussetzung, Stilllegung bei Rosenweg Gerät.

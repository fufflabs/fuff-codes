# Android-Oberflächentests

Das Skript baut aus den aktuellen Quellen eine kurzlebige Test-App mit der Paketkennung `id.fuff.tests.codes`, separatem Android Keystore, lokaler Testdateiablage und eigener temporärer Signatur. Sie hat kein Internetrecht und keinen Launcher-Eintrag. Der Testcode ist außerhalb von `src/` abgelegt und kommt nicht in die veröffentlichte APK. Die Release-Schlüssel werden nicht benötigt.

Verwende einen **separaten, entsperrten Android-Emulator** ab API 30. Die Tests erzeugen bekannte, fiktive TOTP-Einträge. Sie schreiben in die Zwischenablage des Emulators und löschen die Test-App am Ende. Auf einem Emulator mit gemeinsam genutzter Zwischenablage kann auch der Inhalt der Host-Zwischenablage ersetzt werden. Deaktiviere die Synchronisation oder verwende einen isolierten Emulator.

## Ausführung

Neben den im [Hauptdokument](../../README.md) aufgeführten Build-Werkzeugen benötigst du `adb` im Suchpfad, OpenSSL, sed und tar. Ersetze die Seriennummer im Beispiel durch die aus `adb devices`.

```sh
export ANDROID_SERIAL=emulator-5554
./tests/android/run.sh
```

Du kannst gezielt einzelne Abläufe auswählen und mit `FUFF_TEST_IMAGES` Ansichten der Testdaten zur Kontrolle speichern.

```sh
FUFF_TEST_IMAGES=/tmp/fuff-codes-bilder ./tests/android/run.sh standard compact sheets
./tests/android/run.sh links flows organize privacy files
```

| Ablauf | Prüft |
| --- | --- |
| `links` | PKCE-Anfrage, minimale Freigabe, Statusprüfung, Abbruch, möglicher Browserwechsel und neue Anfrage ohne Wiederverwendung einer Antwort |
| `standard` | Anmeldung als erste Aktion, fünf Stationen für leere Tresore, Hinzufügen, drei Tabs, Menüs, Großansicht und ausgeblendete Codes |
| `flows` | Einrichten mit 8 Stellen und SHA-256, Tipps, Suche ohne Treffer, erneutes Tippen auf „Codes“ bei leerer Liste, Filter, Bearbeiten, Löschbestätigung, Kontoverbindung trennen und Neustart |
| `organize` | Gruppe umbenennen und auflösen, Erhalt aller Einträge, Favoriten, Schalter und wiederholte Tab-Wechsel |
| `compact` | Freier Bereich oberhalb der Tab-Leiste, Erreichbarkeit der letzten Zeilen und der Tour-Schaltflächen in allen sieben Stationen für vorhandene Codes |
| `privacy` | Automatisches Verdecken nach zehn Sekunden, Löschfrist für die Zwischenablage und dauerhafte Einstellung |
| `sheets` | Kurze und lange Ziehbewegung, erweitertes Formular, Zurück und Schließen |
| `motion` | Separater Test mit eingeschalteten Android-Animatoren. Prüft unterbrochene Tab-Wechsel, die letzte Auswahl, die Einführung und das Umschalten auf reduzierte Bewegung im selben Fenster. |
| `files` | Lokal generiertes QR-Bild, verschlüsselter Export, Dateiprüfung, Vorschau ohne Änderungen und bestätigter Import |
| `auth` | Separater interaktiver Test mit Android-Gerätesperre. Erfordert Bestätigungen im Systemdialog und ist daher im Standardlauf ausgenommen. |

Die zusätzliche Kontrolle auf 320 dp Breite und bei 135 Prozent Systemschrift erfolgt auf einem dafür eingerichteten Emulator. Der Testlauf verändert die Auflösung und Schriftgröße nicht. Bei Software-Emulation kann die Schlüsselableitung für Backups mehrere Minuten dauern.

## Den Wechsel zu Fuff ID prüfen

Für den vollständigen Ablauf brauchst du zwei mit demselben Testzertifikat signierte Test-Apps und eine getrennte Fuff-ID-Testinstanz mit einem eigenen Testkonto. Verwende für die Testinstanz eine eigene Datenbank, eine eigene HTTPS-Adresse und den dazu registrierten Rücksprung. Trage die Testpakete und die Adresse in den getrennten Testkopien beider Apps ein. Die Paket- und Signaturprüfung bleibt eingeschaltet. Die oben beschriebenen Oberflächentests laufen unabhängig von dieser Einrichtung.

1. Öffne Fuff Codes mit einem leeren Tresor. Vor der Anmeldung darf nur „Mit Fuff ID anmelden“ aktiv sein.
2. Starte die Anmeldung und melde dich in Fuff ID an. Kontrolliere „Offizielle Fuff-App“ und den bestätigten Vertrauensstatus. Klappe „Welche Daten werden geteilt?“ auf und prüfe Anmeldestatus und Benutzername.
3. Wähle „Zulassen“. Bestätige den Zugriff für diese Anfrage. Fuff Codes soll automatisch im ersten Schritt der Einführung geöffnet werden.
4. Prüfe serverseitig den einmaligen Austausch des Autorisierungscodes, den Profilabruf und den Widerruf von Zugriffs- und Aktualisierungstoken. Protokolliere keine Anmeldedaten, Codes, Weiterleitungsadressen mit Parametern oder Tokens.
5. Überspringe die Einführung. Trenne die Verbindung zum Testserver und starte Fuff Codes neu. Der Profilname muss erhalten bleiben. Die abgeschlossene Einführung darf nicht wieder beginnen.
6. Verbinde den Testserver wieder. Wähle im Profil „Profil aktualisieren“ und in Fuff ID „Ablehnen“. Es darf kein weiterer Token-Austausch stattfinden. Name und Zeitpunkt der letzten Aktualisierung bleiben erhalten.
7. Brich eine neue Anfrage in Fuff ID mit der Android-Zurück-Taste ab. Der Wechsel in den Browser erfolgt erst nach Auswahl von „Im Browser anmelden“. Dort erscheint kein natives Prüfzeichen.

## Grenzen

Die Test-App verwendet einen lokalen Profilnamen und einen privaten ContentProvider. Die Dateitests übergeben das Ergebnis der Android-Dateiauswahl an die echte App-Logik. Für den Kontowechsel mit einem realen Fuff-ID-Konto, die optische Erkennung über eine physische Kamera, das Licht, die Fingerabdruck-Hardware und herstellerspezifische Android-Dialoge ist eine zusätzliche Geräteprüfung sinnvoll. Die gespeicherten Testansichten stammen aus der View-Hierarchie. Sie enthalten keine Systemdialoge. Je nach Renderer kann der vom System erzeugte Unschärfeeffekt fehlen.

# Fuff Codes für Android

Fuff Codes erzeugt zeitbasierte Einmalcodes (TOTP) direkt auf dem Gerät. Die App setzt Android 11 oder neuer voraus. Die Paketkennung ist `id.fuff.authenticator`, die aktuelle Version ist 0.7.6.

## Einstieg

1. **Mit Fuff ID anmelden.** Bei einer neuen Installation ist die Anmeldung die einzige Aktion. Android öffnet die passende, gleich signierte Fuff-ID-App oder übergibt den Vorgang an den Browser. Schließt sich die Fuff-ID-App vorzeitig, kannst du die Anmeldung erneut starten oder „Im Browser anmelden“ wählen. Nach der Freigabe kehrst du zu Fuff Codes zurück.
2. **Ersten Dienst einrichten.** Tippe auf „Code hinzufügen“. Scanne den Einrichtungs-QR-Code des Dienstes, wähle ein Bild auf dem Gerät oder gib den Base32-Schlüssel ein. Prüfe Dienst und Konto vor dem Speichern. Bestätige anschließend den ersten Code beim Dienst.
3. **Code verwenden.** Tippe auf die Zahl zum Kopieren. Der Ring zeigt die verbleibenden Sekunden. Ab fünf Sekunden wechselt er die Farbe. Über die drei Punkte kannst du einen Code vergrößern, bearbeiten, als Favorit markieren oder entfernen.
4. **Zugang sichern.** Aktiviere die App-Sperre und erstelle unter „Einstellungen → Backups“ eine verschlüsselte Datei. Prüfe die Datei vor einem Gerätewechsel und bewahre Passwort und Datei getrennt auf.

Die Einführung zeigt bei leerem Tresor fünf Stationen. Kopieren und Filtern folgen beim ersten gespeicherten Code. Mit „Überspringen“ beendest du auch die späteren Tipps. Unter „Hilfe und Einführung“ oder über Fuffel neben der Tab-Leiste kannst du die Tour jederzeit erneut ansehen.

## Countdown und Ziffern ab 0.7.4

Der Ring läuft kontinuierlich ab. Restsekunden und geänderte Codeziffern rollen nach unten. Beim Kopieren gilt sofort der aktuelle Code. „Bewegung reduzieren“ schaltet die Übergänge aus.

## Kartengesten ab 0.7.3

- Halte den Dienstnamen gedrückt, ziehe die angehobene Karte und lasse sie am Ziel los. Am Rand scrollt die Liste weiter. „Eigene Reihenfolge“ speichert die Positionen im verschlüsselten Tresor. Eine aktive Suche oder ein Filter verschiebt nur die angezeigten Einträge.
- Wische den Kartenkopf nach rechts und tippe auf „Bearbeiten“.
- Wische nach links und tippe auf „Löschen“. Bestätige den Eintrag und lege den Finger auf den Sensor. Auch im Menü ist dafür ein eingerichteter Fingerabdruck erforderlich. Ohne Fingerabdruck bleibt der Eintrag erhalten.
- Die Zahl bleibt zum Kopieren oder Aufdecken reserviert.

## Was ist neu in 0.7.0?

| Bereich | Funktionen |
| --- | --- |
| Codes | Lokale Suche über mehrere Wörter, Filter nach Gruppen und Favoriten, vier Sortierungen, Einträge in Großansicht und Restzeitring |
| Einrichten | Kamera mit optionalem Licht, QR-Bildimport, manuelle Eingabe mit optionalen TOTP-Parametern und Erkennung doppelter Schlüssel mit gleichen Parametern |
| Profil | Verbindungsstatus, antippbare Anzahl der Codes und Favoriten, Profil aktualisieren, Konto verwalten und Verbindung trennen |
| Privatsphäre | Codes verdecken, zehn Sekunden einzeln anzeigen, Kontonamen in der Liste verbergen und Frist der Zwischenablage wählen |
| Organisation | Gruppen beim Einrichten oder Bearbeiten zuweisen, unter „Einstellungen → Gruppen“ umbenennen oder ohne Verlust der Codes auflösen |
| Backups | Zeitpunkt der letzten Sicherung und Änderungen seitdem, Datei ohne Import prüfen, Vorschau und Zusammenführen ohne Überschreiben |
| Bedienung | Schwebende Tab-Leiste, eigene Hilfe, kontextbezogene Einführung, skalierbare Schrift, optional weniger Bewegung und Haptik |

Die [Entwurfsentscheidungen und Quellen](docs/gestaltung.md) erklären die Navigation, den Vergleich mit Apple und PayPal sowie die Android-spezifischen Anpassungen.

## Codes mit Fuffel organisieren

Öffne im Tab „Codes“ die Wolke und wähle „Codes sortieren und Gruppen erstellen“. Fuffel schlägt auf dem Gerät passende Gruppen und einheitliche Dienstnamen vor. Es verwendet feste Regeln für bekannte Dienste und bereits gruppierte Konten. Wähle die gewünschten Änderungen, prüfe die Vorschau und tippe auf „Auswahl übernehmen“. Die Einmalcodes und ihre Einrichtungsschlüssel bleiben erhalten.

## Codes aus einer anderen App übernehmen

Unter „Einstellungen → Backups → Datei importieren“ kannst du JSON-Dateien aus Proton Authenticator auswählen. Ist der Export verschlüsselt, fragt Fuff Codes nach seinem Export-Passwort. Die Datei wird lokal geöffnet. Die Vorschau zeigt neue Einmalcodes und überspringt vorhandene sowie nicht unterstützte Einträge, etwa Steam-Codes.

Microsoft Authenticator stellt Einmalcodes über sein Cloud-Backup wieder her. Für den Umzug zu Fuff Codes öffnest du beim jeweiligen Dienst die Einstellungen für die Zwei-Faktor-Anmeldung. Richte dort die Authentifizierungs-App neu ein und scanne den Einrichtungscode. Der Microsoft-Passwortexport enthält Anmeldepasswörter.

## Datenschutz und Wiederherstellung

- Die Anmeldung nutzt OAuth mit PKCE (S256), einem zufälligen Statuswert und dem Umfang `openid profile picture`. Der Server liefert Konto-ID und Benutzernamen. Lokal bleiben der Name, das Profilbild und der Zeitpunkt der Verbindung. Die App versucht, erhaltene Tokens anschließend zu widerrufen, und speichert sie nicht dauerhaft.
- Fuff ID prüft das aufrufende Paket, die Signatur und die Anfrage. Der direkte Rückweg funktioniert ab Fuff ID 1.0.28. Ab 1.0.29 erscheint die Kennzeichnung „Offizielle Fuff-App“ im Freigabedialog. Im Browser fehlt diese Kennzeichnung.
- Die Einmalcodes funktionieren nach der Einrichtung offline. Der Tresor liegt verschlüsselt im privaten No-Backup-Verzeichnis. Sein AES-256-GCM-Schlüssel liegt im Android Keystore. Die App-Sperre schützt die Oberfläche mit starker Android-Biometrie oder der Gerätesperre. Sie erzeugt keinen weiteren Verschlüsselungsschlüssel.
- Der geheime Einrichtungsschlüssel wird beim Bearbeiten nicht angezeigt. Der Zugriff auf Kamera und einzelne Dateien erfolgt erst bei der jeweiligen Aktion. Die App markiert kopierte Codes als sensibel und versucht, sie nach 10, 20 oder 30 Sekunden, spätestens bei ihrem Ablauf, zu löschen. Android kann dies im Hintergrund verhindern. Bei Rückkehr prüft die App, ob noch derselbe Zwischenablageeintrag aktiv ist. Nach Prozessende ist die Löschung nicht garantiert.
- Ein Backup ist eine separat exportierte Datei mit AES-GCM, zufälligem Salz und PBKDF2-HMAC-SHA-256 (600.000 Durchläufe, 256 Bit). Das Passwort für eine neue Datei muss mindestens zwölf Zeichen haben. Der Import prüft die Datei vor der Vorschau. Doppelte IDs und identische TOTP-Parameter mit gleichem Schlüssel werden übersprungen.
- Auf einem neuen Gerät meldest du dich zunächst mit Fuff ID an. Dann wählst du „Datei importieren“ und gibst das Backup-Passwort ein. Eine Anmeldung allein überträgt keine Codes. Wenn Fuff ID selbst in diesem Tresor liegt, halte für die Erstanmeldung eine unabhängige Anmeldemethode oder deine Fuff-ID-Wiederherstellungscodes bereit.
- Die Kontoverbindung lässt sich trennen, während lokale Codes verfügbar bleiben. Der Tresor ist gerätegebunden. Ein späterer Kontowechsel auf demselben Android-Profil erstellt keinen separaten Tresor.

**Beim Update die bestehende Installation behalten.** Eine Deinstallation oder „Daten löschen“ entfernt die lokale Kopie und ihren Schlüssel. Die 0.7.0-Version liest ältere Tresore und verschlüsselte Dateien ohne das optionale Gruppenfeld. Installiere nur signaturkompatible Updates. Prüfe vor dem Wechsel auf ein anderes Gerät, ob eine Sicherung lesbar ist.

## Bauen und prüfen

Du benötigst JDK 17, Android Platform 34, die Android Build Tools mit `aapt2`, `zipalign` und `lib/apksigner.jar` sowie Bash, curl und zip.

| Variable | Wert |
| --- | --- |
| `ANDROID_PLATFORM_JAR` | Pfad zu `platforms/android-34/android.jar` |
| `ANDROID_BUILD_TOOLS` | Verzeichnis der Android Build Tools |
| `FUFF_SIGNING_DIR` | Externer Ordner mit `key.pkcs8` und `cert.pem` ausschließlich für den signierten App-Build |
| `ZXING_JAR`, `R8_JAR`, `JSON_JAR`, `BCPROV_JAR` | Optionale lokale Kopien der in den Skripten per SHA-256 geprüften Abhängigkeiten |

```sh
./test.sh
./build.sh
```

Der Build erzeugt `dist/Fuff-Codes.apk`. Die Tests prüfen unter anderem die [Referenzwerte aus RFC 6238](https://www.rfc-editor.org/rfc/rfc6238#appendix-B), Base32, Suche, Gruppenzuordnung, Kompatibilität, verschlüsselte Backups, falsche Passwörter und manipulierte Dateien. Die [Android-Tests](tests/android/README.md) verwenden eine eigene Test-ID und einen temporären Schlüssel.

## Komponenten

- `MainActivity` koordiniert das Entsperren, die Kontoverbindung und das Speichern. `AccountLink` enthält den OAuth-Ablauf.
- `CodesPage`, `CodeFace`, `CodeEditor` und `Codes` verwalten die Liste, Benutzereingaben und lokale Filter.
- `FuffUi`, `Dock`, `Sheets`, `HomePages`, `TourOverlay` und `Emblem` stellen die gemeinsame Oberfläche bereit.
- `Totp`, `Entry`, `Vault`, `Transfers` und `Scanner` kapseln Einmalcodes, Datenformat und Datenaustausch.

Die Lizenzen für [Lucide](assets/licenses/Lucide-LICENSE.txt) und [ZXing](assets/licenses/ZXing-LICENSE.txt) sind in der App unter „Über Fuff Codes“ verfügbar.

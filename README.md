# Fuff Codes

Eigenständige Android-App ab Android 11. Die App erzeugt TOTP-Codes offline, scannt lokale Einrichtungs-QR-Codes und akzeptiert manuell eingegebene Base32-Schlüssel. Der Tresor liegt im privaten No-Backup-Verzeichnis. Sein AES-GCM-Schlüssel liegt im Android Keystore. Die optionale App-Sperre nutzt Android-Biometrie oder die Gerätesperre.

Ein Gerätewechsel erfolgt über eine explizit exportierte, passwortgeschützte Datei. Die Dateien verwenden AES-GCM und eine mit PBKDF2-HMAC-SHA-256 abgeleitete Schlüssellänge von 256 Bit. Import prüft die Authentizität der Datei, bevor Einträge angezeigt oder gespeichert werden. Vorhandene Einträge mit gleicher ID oder gleichen TOTP-Parametern bleiben erhalten.

Die Paketkennung lautet `id.fuff.authenticator`. Neue leere Installationen beginnen mit der Fuff-ID-Anmeldung. Danach erklärt die Einführung in sieben Schritten Einmalcodes, Sicherung und App-Sperre. Bestehende Tresore bleiben nutzbar. Der Backup-Import steht nach der Kontoverbindung zur Verfügung. Die Anmeldung öffnet einen verifizierten Android App Link oder den Systembrowser. Fuff ID gibt nur die Konto-ID und den Benutzernamen frei. Die App speichert den Benutzernamen auf dem Gerät. Der Einmalcode-Tresor ist unabhängig von der Kontoverbindung.

Für den Rücksprung direkt aus der Fuff-ID-App ist Fuff ID ab 1.0.29 vorgesehen. Der verifizierte HTTPS-Rücksprung und die Rücksprungseite sind auf dem Fuff-ID-Server hinterlegt. Fuff ID zeigt „Offizielle Fuff-App“ nach Prüfung des Android-Aufrufers und seiner Signatur. Im Browser erscheint dieses Badge nicht.

## Bauen

Wie beim bestehenden Android-Build sind JDK 17, Android Platform 34 und die Android Build Tools erforderlich. Setze `ANDROID_PLATFORM_JAR`, `ANDROID_BUILD_TOOLS` und `FUFF_SIGNING_DIR`, dann führe `./build.sh` aus. Die signierte APK liegt in `dist/Fuff-Codes.apk`.

Die JVM-Tests unter `tests/` benötigen für den Backup-Test zusätzlich eine eigenständige `org.json`-Implementierung. Die Referenzwerte stammen aus [RFC 6238, Anhang B](https://www.rfc-editor.org/rfc/rfc6238#appendix-B). Kamera, Android Keystore, Biometrie und Dateiauswahl benötigen für die Abnahme ein Android-Gerät.

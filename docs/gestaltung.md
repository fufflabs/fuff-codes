# Gestaltung von Fuff Codes 0.7.0

Die häufigste Aufgabe ist, einen Dienst zu finden und den aktuellen Code zu verwenden. Die Gestaltung richtet sich nach dieser Reihenfolge. Die Android-App verwendet eigene Ansichten, Fuffel, die Android-Systemschrift und skalierbare Lucide-Symbole.

## Was sich gegenüber 0.6.0 ändert

| Aufgabe | Bisher | Jetzt | Bezug |
| --- | --- | --- | --- |
| Anmelden | Markenleiste, Überschrift und Button wiederholten die Anmeldung | Eine mittige Einstiegsansicht, eine beschriftete Hauptaktion, Rückkehr aus Fuff ID und sichtbarer Verbindungsstatus | [PayPal-Anmeldeablauf](https://developer.paypal.com/log-in/how-it-works/), [Apple Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons) |
| Code finden | Breite Bearbeiten-Taste pro Karte, viel Platz für Zusatztext | Ziffern in zwei Gruppen, Restzeit als Zahl im Ring, Bearbeitung im Kontextmenü, Suchfeld und Filter nebeneinander | [PayPal-App und Bildschirmbeispiele](https://apps.apple.com/de/app/id283646709), [Apple Search fields](https://developer.apple.com/design/human-interface-guidelines/search-fields), [Google Authenticator](https://support.google.com/accounts/answer/1066447?hl=de) |
| Zwischen Bereichen wechseln | Die Wolke lag teilweise auf Bedienelementen | Drei beständige Ziele mit Text und Symbol. Fuffel hat einen separaten Platz neben der Navigation. Die Liste behält ihre Position. Ein erneuter Tipp auf den aktiven Tab führt zum Anfang. | [Apple Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars), [Layout](https://developer.apple.com/design/human-interface-guidelines/layout) |
| Einen Vorgang abschließen | Viele gleich gewichtete Aktionen | Ein Dialog zur Zeit, Titel und Schließen bleiben über dem Formular. Auf Unterseiten führt Zurück zum vorherigen Schritt. Änderungen und Löschungen werden explizit bestätigt. | [Apple Sheets](https://developer.apple.com/design/human-interface-guidelines/sheets), [Feedback](https://developer.apple.com/design/human-interface-guidelines/feedback) |
| Einstieg | Feste Zahl von Erklärungen vor dem ersten Code | Fünf kurze Stationen bei leerem Tresor. Zwei kontextbezogene Tipps folgen erst bei einem vorhandenen Eintrag. Der Fokus folgt dem echten Bedienelement. Überspringen ist dauerhaft verfügbar. | [Apple Onboarding](https://developer.apple.com/design/human-interface-guidelines/onboarding), [Writing](https://developer.apple.com/design/human-interface-guidelines/writing) |
| Backup prüfen | Datei exportieren oder importieren | Separater Integritätstest und Abgleich mit dem aktuellen Tresor vor einem Gerätewechsel. Die Vorschau zeigt nur neue Einträge. | [Apple Privacy](https://developer.apple.com/design/human-interface-guidelines/privacy), [Feedback](https://developer.apple.com/design/human-interface-guidelines/feedback) |

Die öffentlich sichtbaren PayPal-Beispiele zeigen eine klare Zahlenhierarchie, gruppierte Auswahlzeilen und eine separate, kontrastreiche Hauptaktion. Fuff Codes verwendet dieses Prinzip für Einmalcodes und Aufgaben. Es gibt hier weder einen Zahlungsdienst noch eine Verbindung mit PayPal.

## Bewegung und Bedienbarkeit

- Die [Apple-Empfehlungen für Bewegung](https://developer.apple.com/design/human-interface-guidelines/motion) geben den Zweck der Übergänge vor. Die folgenden Werte sind Entscheidungen für diese Android-App.
- Der beim Tab-Wechsel markierte Bereich gleitet in 270 ms, der Seiteninhalt erscheint mit einem kurzen seitlichen Versatz in 245 ms. Bei einem schnellen erneuten Wechsel beginnt die Markierung an ihrer aktuellen Position.
- Das erste Menü öffnet in 285 ms, ein Wechsel innerhalb eines Menüs in 185 ms. Ein kurzes Ziehen am Kopf springt zurück. Eine längere Bewegung nach unten schließt das Menü. Schließen und die Android-Zurück-Taste bleiben bedienbar.
- Die Fokusmarkierung der Tour wechselt in 350 ms Position und Größe. Fuffel folgt einem Bogen und endet an der Hilfetaste. Ab Android 12 nutzt die App einen RenderEffect hinter der markierten Ansicht. Android 11 verwendet die Abdunklung mit derselben Kontur.
- Unter „Darstellung und Bewegung“ lassen sich zusätzliche Bewegung, Fuffel und das haptische Kopierfeedback getrennt abschalten. Deaktivierte Android-Animatoren werden berücksichtigt. Der Funktionsumfang bleibt erhalten.
- Häufige Aktionen haben mindestens 48 dp große Trefferflächen. Die Oberfläche verwendet Text in sp und vom System skalierte Schrift. Die Ziffern skalieren bei wenig Platz innerhalb ihrer Zeile. Ausgewählte Tabs, Schalter und die Restzeit sind auch ohne die Farbe unterscheidbar. Siehe [Android Accessibility](https://developer.android.com/guide/topics/ui/accessibility/apps), [Apple Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility) und [Typography](https://developer.apple.com/design/human-interface-guidelines/typography).
- Die Kamera wird erst beim Tippen auf „QR-Code scannen“ angefragt. Ein Bild lässt sich stattdessen einzeln auswählen. Die Oberfläche gibt keine geheimen Schlüssel an die Hilfe weiter.

## Prüfen

Die [Testanleitung](../tests/android/README.md) beschreibt reproduzierbare Bedienabläufe. Bei visuellen Vergleichen sind besonders das kleinste unterstützte Testfenster, erhöhte Systemschrift, die sichtbare Tastatur und der Übergang vom letzten Tour-Schritt zur Hilfetaste wichtig. Die Werte oben dokumentieren Entwurfsentscheidungen. Die App hat keine Zertifizierung durch Apple oder PayPal.

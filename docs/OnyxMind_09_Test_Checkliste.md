# Onyx Mind – Schritt 9: Tests und Fehlerbehebung

**Datum:** 2026-11-29  
**Verbindliche Referenz:** `03_Entwicklungsplan.md`, insbesondere Abschnitte 12–15  
**Ausgangsbasis:** freigegebener Schritt 8  
**Umfang:** Stabilität, RAM, Downloads, Offline-Chat, Streaming und Abbruch

## 1. Ergebnislegende und Grenzen

- **[x] Bestanden:** Der genannte Test wurde in dieser Session tatsächlich ausgeführt und bestanden.
- **[ ] Ausstehend:** Der Test wurde nicht ausgeführt; ein Haken bedeutet keine Vermutung über das Ergebnis.
- **Host-Test:** Ausführung auf Linux mit der produktiven JNI-/C++-Integration und einer realen GGUF-Datei. Das ist kein Android- oder Zielgerätetest.
- **JVM-Test:** Ausführung in einem isolierten Kotlin-JVM-Harness. Android-DataStore, Room auf Android, Compose und System-Jobs werden dadurch nicht als gerätegeprüft bewertet.
- **Nicht verfügbar:** Android SDK, vollständiger APK-Build, Instrumented-Testlauf und Xiaomi Redmi Note 13 Pro.

Diese Checkliste ist daher **keine Geräte-, Performance-, Thermik- oder Release-Freigabe**.

## 2. Tatsächlich ausgeführte Prüfungen

### 2.1 JVM-Regressionen

**Ergebnis:** 92 registrierte Tests; **91 bestanden**, 0 Fehler, 0 Errors, 1 erwartungsgemäß ohne konfigurierten realen Modellpfad übersprungen. Der übersprungene reale Test wurde anschließend separat ausgeführt und bestanden.

- [x] **Stabilität:** Chat-Wiederherstellung, mehrere Chats, Prozessabbruch-Reconciliation und ungültige Statusübergänge.
- [x] **RAM:** fehlende Messung, kein Modell, nicht verfügbare Datei, System-Low-Memory, Low-Memory-Schwelle und verfügbarer RAM unter der Modell-Dateigröße.
- [x] **RAM/Laufzeit:** blockierende Preflight-Ergebnisse erreichen die Native-Schicht nicht; Native-Allocation-Fehler erzeugen keinen Bereit-Status und keinen Handle-Verlust.
- [x] **Download-Speicher:** mindestens 256 MiB Reserve, fünf Prozent bei sehr großen Dateien und korrekte Restanforderung nach bereits geschriebenen Bytes.
- [x] **Download-Fortschritt:** reale Byte-/Zeitstichproben, keine ETA ohne Geschwindigkeit und null Sekunden nach Abschluss.
- [x] **Download-/Dateiprüfung:** GGUF-Versionen 1–3, falsche Magic-Werte, kurze und beschädigte Dateien, kanonische Pfadprüfung und Ablehnung temporärer Dateien.
- [x] **Transfer-Reconciliation:** verwaiste `.part`-Dateien werden entfernt; aktive Download-Dateien, neue Dateien nach dem Start-Snapshot und fertige Modelle bleiben geschützt.
- [x] **Streaming:** verlustfreie Reihenfolge, kurze Render-Intervalle, begrenzte Warteschlange, große Tokenströme und UTF-8 über Native-Schrittgrenzen.
- [x] **Abbruch:** Stopp während des Ladens, während eines Native-Aufrufs, beim App-Hintergrund, beim Modellwechsel und beim Chatwechsel.
- [x] **Späte Ereignisse:** verspätete Tokens und alte Generation-IDs werden verworfen; nach Stopp ist eine neue Generierung möglich.
- [x] **Fehlerzustände:** Teilantworten bleiben bei Stopp oder Fehler erhalten; leere Antworten werden nicht als erfolgreicher Text dargestellt.

### 2.2 Native-Smoke-Test

**Ergebnis:** bestanden; abschließend `active-model-handles=0`.

- [x] Fehlende Modelldatei erzeugt `LoadFailed` statt eines Handles.
- [x] Leere GGUF-Datei wird kontrolliert abgelehnt.
- [x] Abgeschnittene GGUF-Datei wird kontrolliert abgelehnt.
- [x] Datei mit beschädigter Magic-Signatur wird kontrolliert abgelehnt.
- [x] Leere und NUL-enthaltene Pfade werden vor dem Laden abgelehnt.
- [x] Unbekannte Generierungs-Handles und ungültige Handle-Werte führen zu definierten Ergebnissen.
- [x] Entladen unbekannter Handles ist idempotent; keine aktiven Modelle bleiben zurück.

### 2.3 Reale GGUF-Pipeline ohne externes Netzwerk

**Ergebnis:** bestanden in **1 Minute 45 Sekunden** auf dem Host.

- [x] Reale Qwen2.5-1.5B-Q4_K_M-Datei über die produktive JNI-/Runtime-Kette geladen.
- [x] Direkte Generierung erzeugt zusammenhängenden Text und ein konsistentes Abschlussereignis.
- [x] Zwei Chat-Generierungen nach sichtbarem Text gestoppt; keine weiteren sichtbaren Tokens nach Stopp.
- [x] Neuer Verlauf verwendet die vorherige Nutzer- und Teilantwort.
- [x] Kontextkürzung entfernt ältere Nachrichten und erhält den anschließenden Generierungsabschluss.
- [x] **Zwei zusätzliche Entlade-/Ladezyklen** erfolgreich; Endzustand nach Abschluss wieder `NotLoaded`.
- [x] Test lief in einem separaten Linux-Netzwerk-Namespace ausschließlich mit Loopback und Gradle im Offline-Modus. Es bestand keine externe Netzwerkschnittstelle.

## 3. Gezielte Korrekturen und Testverstärkungen

- [x] **ETA-Test korrigiert:** 6.000 verbleibende Bytes bei 4.000 Bytes/Sekunde ergeben aufgerundet 2 Sekunden. Die alte Erwartung von 1.500 war ein falscher Millisekunden-/Sekunden-Vergleich. Der produktive `TransferProgressTracker` blieb unverändert.
- [x] **Reale Stabilitätsprüfung erweitert:** Der vorhandene reale Pipeline-Test prüft jetzt zusätzlich zwei vollständige Entlade-/Ladezyklen.
- [x] **Native Dateifehlerprüfung erweitert:** Der Smoke-Test prüft jetzt leere, abgeschnittene und beschädigte GGUF-Dateien sowie die anschließende Handle-Freiheit.
- [x] **Keine unnötige Produktivänderung:** Anwendungscode, Design, Modellkatalog, Download-Implementierung, RAM-Regeln und Native-Produktivcode bleiben unverändert.

## 4. Ausstehende Android- und Geräte-Checkliste

### 4.1 Build und allgemeine Stabilität

- [ ] Vollständigen Android-Build mit konfiguriertem SDK ausführen: Unit-Tests, Lint, Debug-APK und Native-`arm64-v8a`-Build.
- [ ] Alle vorhandenen `androidTest`-Suiten ausführen: Room-Downloads, Room-Chats, SAF-/Dateiablage, Manifest, DataStore-Modellauswahl, JNI und Navigation.
- [ ] Fünf Bildschirme, System-Zurück, Rotation/Konfigurationswechsel und Prozesswiederherstellung prüfen.
- [ ] Wiederholte Folge aus Laden, Generieren, Stoppen, Entladen und Modellwechsel auf dem Redmi durchführen.
- [ ] Logcat auf Abstürze, ANRs, Native-Fehler sowie versehentlich protokollierte Chat-Inhalte/System-Prompts prüfen.

### 4.2 RAM und Speicher auf dem Redmi Note 13 Pro

- [ ] Android-/HyperOS-Version, Gesamt-RAM, freien RAM und freien internen Speicher vor dem Test dokumentieren.
- [ ] Vor dem Laden und während der Generierung App-Heap, Native-Heap und Systemspeicher erfassen.
- [ ] Verhalten bei anderen speicherintensiven Apps und bei Low-Memory-Zustand prüfen.
- [ ] Zu wenig RAM muss den Ladevorgang blockieren; kein Modell darf danach als bereit erscheinen.
- [ ] Kontextoptionen 2.048, 4.096 und 8.192 nur pro tatsächlich getestetem Modell bewerten; keine pauschale 8.192-Freigabe ableiten.
- [ ] Ladezeit, Time to First Token, Tokenrate, Spitzen-RAM und Speicher nach Entladen ohne vorab erfundene Zielwerte messen.
- [ ] Längeren Dauertest mit thermischem Status und sichtbarer Drosselung durchführen.

### 4.3 Downloads

- [ ] Geprüftes Katalogmodell vollständig über WLAN herunterladen und nach Neustart als verfügbar erkennen.
- [ ] Speichermangel vor dem Start und während der Übertragung erzeugt eine blockierende, nachvollziehbare Meldung.
- [ ] Hintergrundwechsel und UI-Navigation beenden den System-Job nicht allein durch den Ansichtswechsel.
- [ ] Netzwerkverlust und Netzwerkwechsel erzeugen keinen falschen Status „Verfügbar“.
- [ ] Abbruch in `Queued`, `Downloading` und `Verifying` prüfen; temporäre Daten und Endstatus abgleichen.
- [ ] Sichere HTTPS-Redirects sowie blockierte HTTP-/unsichere Redirects prüfen.
- [ ] Inhaltslängenabweichung, abgeschnittene Antwort, Größenüberschreitung, Hash-Abweichung und ungültige GGUF-Datei prüfen.
- [ ] Jobabbruch durch das System und Prozessneustart reconciliieren; keine unvollständige Datei darf aktiviert werden.
- [ ] Download mit verweigerter Notification-Berechtigung prüfen; In-App-Status muss weiterhin wahrheitsgemäß funktionieren.
- [ ] Nur einen gleichzeitigen Download zulassen und einen zweiten Start verständlich blockieren.

### 4.4 Offline-Chat und Datenschutz

- [ ] Nach erfolgreichem Download Flugmodus aktivieren, App-Prozess beenden und App neu starten.
- [ ] Modell nach RAM-Preflight laden und mindestens zwei Antworten vollständig im Flugmodus erzeugen.
- [ ] Netzwerkverkehr während des Chats kontrollieren; keine Cloud-, Analytics- oder Tracking-Verbindung zulassen.
- [ ] Verlauf und Einstellungen nach Offline-Neustart prüfen.
- [ ] Bestätigen, dass `allowBackup=false` und die fünf bestehenden Berechtigungen unverändert bleiben.

### 4.5 Streaming und Abbruch

- [ ] Sichtbares Streaming mit kurzen und langen Antworten prüfen; UI und Navigation müssen bedienbar bleiben.
- [ ] Stopp während Laden, Prefill und Token-Streaming auslösen und Abbruchlatenz messen.
- [ ] Nach Stopp keine weiteren Tokens derselben Generation akzeptieren; nicht leere Teilantwort als abgebrochen speichern.
- [ ] Direkt nach Stopp erneut chatten; kein App-Neustart darf erforderlich sein.
- [ ] Display-Sperre und App-Hintergrund während Generierung prüfen; kontrollierter Stopp und persistierter Endstatus sind erforderlich.
- [ ] Erzwungenen Prozessstopp während Streaming durchführen; nach Neustart muss die Nachricht als unterbrochen markiert sein.
- [ ] Modell- und Chatwechsel während Streaming prüfen; späte Ereignisse dürfen nicht im neuen Chat erscheinen.
- [ ] Lange Texte, vergrößerte Systemschrift, Kontrast, Fokusreihenfolge und Touch-Ziele prüfen.

## 5. Bewertung

Die verfügbaren JVM-, Native- und realen Host-Prüfungen sind nach der gezielten Testkorrektur bestanden. Der Offline-Host-Test belegt die lokale Inferenz ohne externes Netzwerk auf dieser Plattform. Die Android-End-to-End-, RAM-, Thermik-, Download-System- und UI-Abnahme auf dem Redmi Note 13 Pro bleibt ausdrücklich ausstehend.

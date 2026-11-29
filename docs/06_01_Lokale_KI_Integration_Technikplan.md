# Onyx Mind – Schritt 6.1: Technischer Plan für die lokale KI-Integration

**Status:** Planung zur Prüfung, noch keine Native- oder Inferenzimplementierung  
**Verbindliche Referenzen:** `03_Entwicklungsplan.md`, `04_Modelliste.md`, freigegebener Projektstand aus Schritt 5  
**Änderungsgrenze:** Keine Änderung an Design, Modell-Auswahl, Download, Import oder RAM-Preflight-Policy

## 1. Ziel und Abgrenzung

Schritt 6 soll GGUF-Modelle vollständig lokal auf dem Android-Gerät ausführen. Dafür werden der offizielle `llama.cpp`-Quellcode, eine eigene JNI-Brücke und eine C++-Sitzungsverwaltung in die vorhandene App integriert.

Der fachliche Umfang umfasst:

- eine verfügbare GGUF-Datei aus dem App-privaten Modellverzeichnis laden;
- Modell- und Sitzungszustand eindeutig verwalten;
- eine Textgenerierung mit Streaming und kontrolliertem Stopp ausführen;
- Sitzung, Kontext, Sampler und Modell in definierter Reihenfolge freigeben;
- Native-Fehler in verständliche App-Fehler übersetzen;
- den Betrieb ohne Cloud-KI, API-Keys oder externe KI-Dienste sicherstellen.

Nicht angenommen oder versprochen werden:

- Kompatibilität oder Leistung aller drei Katalogmodelle vor realen Tests;
- Vision-/Bildeingabe für das VL-Modell;
- GPU-, NPU-, Vulkan-, OpenCL- oder Hexagon-Inferenz;
- Hintergrund-Inferenz oder dauerhafter Wake-Lock-Betrieb;
- ein bestimmter Wert für Ladezeit, RAM-Spitzenverbrauch oder Token pro Sekunde.

Die drei Einträge aus `04_Modelliste.md` bleiben unverändert. Die veraltete Vier-Modell-Formulierung im älteren Entwicklungsplan wird nicht übernommen.

## 2. Ausgangsbasis und Integrationspunkte

Das genannte Paket `OnyxMind_05_03_Import_und_RAM_Pruefung.zip` wurde als Referenz geprüft. Der aktuelle Arbeitsbaum enthält zusätzlich ausschließlich die bereits freigegebene Import-Nachkorrektur aus Paket `05_04`. Diese Importdateien bleiben in Schritt 6 unverändert.

Vorhandene, weiterhin maßgebliche Bausteine:

- `ModelRepository` liefert die aktive Modell-ID und verfügbare Modelle.
- `ModelFileStorage` ist die vorhandene Dateizugriffsschicht; ihre Download- und Importfunktionen werden nicht verändert.
- `RamPreflight` und `DeviceResourceReader` liefern die vorhandene konservative Ressourcenprüfung und reale Messwerte.
- `ServiceRegistry` ist der zentrale Ort für die spätere Bereitstellung genau einer Runtime-Instanz.
- `ChatViewModel` ist der spätere Consumer von Laufzeit- und Generierungszuständen, ohne dass Native-APIs in Compose sichtbar werden.

Für den ersten Ladeversuch wird ausschließlich eine bereits aktivierte, reguläre Datei unter `filesDir/models` akzeptiert. `.part`-Dateien, SAF-URIs, nicht verfügbare Katalogeinträge und Pfade außerhalb dieses Verzeichnisses sind keine Ladeeingaben. Die Inferenz erhält einen zuvor aufgelösten kanonischen Pfad und ändert die Modelldatei nicht.

## 3. Verbindliche Native-Architektur

### 3.1 Quelle und Reproduzierbarkeit

- Ausschließlich das offizielle Repository `ggml-org/llama.cpp` wird verwendet.
- Ein konkreter, vollständiger Commit-Hash wird vor dem ersten Native-Codepaket aus dem offiziellen Repository ermittelt und dokumentiert.
- Der gepinnte Quellstand wird zusammen mit Commit-Nachweis und Upstream-Lizenz abgelegt. Ein beweglicher `master`-/`main`-Verweis ist für den Build nicht ausreichend.
- Kein inoffizieller Fork, kein ungeprüftes AAR und keine erfundene Maven-Abhängigkeit.
- NDK- und CMake-Versionen werden aus der tatsächlich verfügbaren Build-Umgebung verifiziert und anschließend ausdrücklich festgelegt. Es wird keine nicht geprüfte Version behauptet.

Die konkreten `llama.cpp`-Funktionen und Parameter werden erst aus den Headern des gepinnten Commits abgeleitet. Der vorliegende Plan definiert daher bewusst keine angeblichen Upstream-Signaturen.

### 3.2 Build-Profil

Der Native-Build wird über Android `externalNativeBuild` und CMake angebunden.

Verbindliches Startprofil:

- ABI: ausschließlich `arm64-v8a`;
- `minSdk 33` bleibt unverändert;
- CPU-Inferenz als Basispfad;
- portable Baseline ohne globale gerätespezifische `-march`- oder `-mcpu`-Flags;
- optionale CPU-Erweiterungen nur über Mechanismen des geprüften Upstream-Builds und erst nach Kompatibilitätsprüfung;
- keine Netzwerk-, Server-, CURL-, Cloud- oder Backend-Dienstfunktionen im App-Build;
- keine Änderung an den vorhandenen App-Berechtigungen.

`x86_64` ist kein initiales Release-Ziel und wird nur bei einem ausdrücklich freigegebenen Emulator-Testbedarf ergänzt.

### 3.3 Schichten

Geplant sind folgende eigene Schichten; ihre Namen sind projektinterne Entwürfe und keine Behauptung über vorhandene Upstream-APIs:

1. **Domain:** `LocalInferenceEngine`, `ModelRuntimeManager`, `ModelRuntimeState` und typisierte Fehler-/Generierungsereignisse.
2. **Kotlin-Adapter:** `LlamaJniBridge` lädt die Native-Bibliothek, übergibt primitive Parameter und UTF-8-Daten und besitzt keine Compose-Abhängigkeit.
3. **JNI-Brücke:** Eine schmale C++-Datei validiert Handles und Argumente, konvertiert Daten und fängt C++-Exceptions an der ABI-Grenze ab.
4. **C++-Sitzung:** `OnyxSession` kapselt Modell, Kontext, Sampler, Generierungs-ID und Abbruchflag. Native-Ressourcen werden mit RAII verwaltet.
5. **App-Orchestrierung:** Ein zentraler Manager serialisiert Laden, Generieren, Stoppen, Modellwechsel und Entladen.

Die Domain-Schicht darf in Unit-Tests durch eine Fake-Implementierung ersetzt werden. Dadurch werden Zustandsübergänge und Stoppverhalten ohne Modell und ohne Android SDK prüfbar.

## 4. Modell-Lebenszyklus und Statusmodell

Der öffentliche Laufzeitzustand folgt dem freigegebenen Plan:

- `NotLoaded`
- `CheckingResources`
- `Loading`
- `Ready`
- `Generating`
- `Unloading`
- `Error`

Jeder Zustand enthält, soweit sinnvoll, die Modell-ID. Fehler erhalten einen stabilen technischen Code; keine Chatinhalte oder vollständigen Pfade werden in Release-Logs geschrieben.

Zulässige Kernabläufe:

### Laden

1. Aktive Modell-ID und Dateiverfügbarkeit prüfen.
2. Kanonischen Pfad und Zugehörigkeit zu `filesDir/models` erneut prüfen.
3. Bestehende Runtime prüfen: Dasselbe bereite Modell kann wiederverwendet werden; ein anderes Modell muss zuerst vollständig entladen werden.
4. Vorhandene RAM-Vorprüfung und aktuelle Low-Memory-Werte auswerten. `Unverified` wird nicht als Lauffähigkeitsgarantie interpretiert.
5. Zustand auf `Loading` setzen und den Native-Ladevorgang auf dem dedizierten Executor ausführen.
6. Erst nach erfolgreicher Erstellung aller erforderlichen Native-Ressourcen auf `Ready` wechseln.
7. Bei jedem Fehlschlag alle bereits erzeugten Ressourcen freigeben und keinen bereiten Zustand melden.

Ein Ladeabbruch wird nur als tatsächlich unterstützt angeboten, wenn der gepinnte Native-Pfad ihn sicher zulässt. Andernfalls bleibt das Laden exklusiv und wird anschließend gegebenenfalls direkt wieder entladen.

### Entladen und Modellwechsel

- Eine laufende Generierung erhält zuerst das Native-Stopp-Signal.
- Entladen wartet auf die Rückkehr des Generierungsaufrufs aus C++.
- Sampler, Kontext und Modell werden in der vom gepinnten `llama.cpp` vorgeschriebenen Reihenfolge freigegeben.
- Erst danach wird ein anderes Modell geladen.
- Doppeltes Entladen ist idempotent; ein ungültiges oder bereits freigegebenes Handle führt nicht zu einem erneuten `free`.
- Nach Prozessende wird kein persistenter Native-Zustand vorgetäuscht. Ein späterer Ladevorgang beginnt mit einer neuen Sitzung.

## 5. Threading, JNI und Speichersicherheit

### 5.1 Serialisierung und Abbruch

- Kein Native-Aufruf läuft auf dem Main Thread.
- Ein dedizierter Single-Thread-Executor serialisiert alle Zugriffe auf Modell und Kontext.
- Paralleles Laden, Generieren oder Entladen wird nicht durch UI-Sperren allein verhindert, sondern durch den Runtime-Manager abgelehnt oder geordnet eingeordnet.
- Jede Generierung erhält eine monoton neue `generationId`.
- Das Native-Stoppflag ist generationsspezifisch und thread-sicher. Kotlin-Cancellation allein gilt nicht als Native-Stopp.
- Prefill und Decode prüfen den Abbruch an den vom gepinnten Upstream tatsächlich unterstützten Stellen.
- Nach Stopp werden Ereignisse mit älterer `generationId` verworfen. Ein erneuter Chat erhält niemals Tokens der vorherigen Generierung.

### 5.2 JNI-Regeln

- Keine C++-Exception darf durch JNI nach Kotlin propagieren. `std::bad_alloc`, Standard-Exceptions und unbekannte Exceptions werden an der Grenze abgefangen und auf Fehlercodes abgebildet.
- Ein schwerer Native-Fehler wie ein Speicherzugriffsfehler ist nicht als normale Java-Exception behandelbar; deshalb sind beschädigte Modelle, wiederholte Entladezyklen und Sanitizer-/Gerätetests ausdrücklich erforderlich.
- JNI-Local-References werden pro Callback freigegeben. Native-Rohzeiger werden nicht an Compose oder an Nachrichtenobjekte weitergereicht.
- Handles werden vor jeder Verwendung validiert und zusammen mit Sitzungs-/Generierungsidentität geprüft.
- Nutzer- und Systemtexte werden als explizite UTF-8-Bytefolgen mit Länge übergeben; Modified-UTF-8 der JNI-String-Konvenienzfunktionen wird nicht stillschweigend als Modell-UTF-8 verwendet.
- Token-Stücke werden nicht einzeln als garantiert vollständige UTF-8-Strings behandelt. Unvollständige Bytefolgen an Zeichengrenzen werden bis zur Vervollständigung gepuffert.

### 5.3 Streaming ohne ungebremste UI-Last

Native-Callbacks bleiben kurz und schreiben in einen generationsspezifischen Akkumulator. Die UI erhält gebündelte Text-Snapshots beziehungsweise verlustfrei zusammengefasste Abschnitte in kurzen Render-Intervallen. Tokens dürfen weder durch ein überlaufendes UI-Event still verloren gehen noch eine unbegrenzte Warteschlange erzeugen. Das Endergebnis wird unabhängig von der UI-Bündelung vollständig bestätigt.

Die UI bestätigt einen Stopp sofort als „wird gestoppt“ beziehungsweise abgebrochenen UI-Zustand; sie behauptet jedoch nicht, dass C++ bereits beendet ist, bevor der Native-Aufruf zurückgekehrt ist.

## 6. Prompt, Kontext und Modellprofile

- Die Chat-Template-Metadaten des GGUF-Modells werden über die tatsächlich vorhandene `llama.cpp`-API ausgewertet.
- System-Prompt und Rollenverlauf werden nicht durch ein erfundenes universelles Template formatiert.
- Fehlt ein unterstütztes Template oder ist die Modellarchitektur nicht unterstützt, endet der Lade-/Generierungsversuch mit einem Kompatibilitätsfehler.
- Ein Fallback-Template ist nur nach ausdrücklicher Prüfung für ein bestimmtes Katalogmodell zulässig.
- Kontextbegrenzung erfolgt durch Tokenzählung. Bei Überlauf wird älterer Verlauf unter Beibehaltung des System-Prompts gekürzt und die Kürzung angezeigt.
- Eine gewählte Kontextlänge wird nicht stillschweigend reduziert.
- 4.096 Kontext-Token bleiben der im Projektplan genannte Startkandidat, keine Kompatibilitätszusage. Sichere Standard- und Maximalwerte entstehen erst aus realen Modellprofilen.
- Für das VL-Katalogmodell wird zunächst ausschließlich ein möglicher Textpfad geprüft. Es werden keine `mmproj`-Datei, Bildfunktion oder Vision-Unterstützung angenommen. Fehlt eine erforderliche Komponente, wird dies als Einschränkung gemeldet.

## 7. Ressourcen- und Fehlerbehandlung

Die vorhandene RAM-Preflight-Logik bleibt unverändert. Die Native-Integration ergänzt lediglich den überwachten Ladeversuch:

- Messung vor dem Laden, nach dem Laden, während längerer Generierung und nach dem Entladen;
- Berücksichtigung von Modellgewichten, KV-Cache, Compute-Buffer und Laufzeit-Overhead, soweit die gepinnte Version verlässliche Werte liefert;
- `mmap` wird als Speicherabbildung, nicht als „kein RAM-Verbrauch“ behandelt;
- bei Low-Memory oder Allocation-Fehler Sitzung schließen und keinen automatischen Reload starten;
- bei Native-Fehler während der Generierung Teilantwort erhalten, Generierung beenden und konsistenten Fehlerzustand melden;
- keine Hintergrund-Inferenz als Ausweichlösung bei Ressourcenmangel.

Bis zu realen Messungen bleibt die RAM-Aussage ausdrücklich eine Vorprüfung. Es gibt keine OOM-Garantie.

## 8. Geplante Code-Teilschritte

Jeder Teilschritt wird separat geliefert, geprüft und erst nach ausdrücklicher Freigabe fortgesetzt.

### 6.2 – Gepinnter Native-Build und JNI-Smoke-Test

- Offiziellen Commit und Build-Voraussetzungen verifizieren.
- Quellstand/Lizenz, CMake-Anbindung und minimale eigene JNI-Bibliothek ergänzen.
- `arm64-v8a`-CPU-Profil konfigurieren.
- Nur Bibliotheksladen und einen modelllosen Selbsttest verdrahten; noch kein Modell laden und keine Chatfunktion ändern.
- Verfügbare Build-, Struktur-, ABI- und Design-/Bestandsschutzprüfungen ausführen.

### 6.3 – Modell laden, Status verwalten und entladen

- Domain-Zustände und `ModelRuntimeManager` ergänzen.
- JNI-Handle und C++-RAII-Sitzung aus den tatsächlich gepinnten Headern implementieren.
- Datei- und Pfadvalidierung, RAM-Vorprüfung, exklusives Laden und vollständiges Entladen verdrahten.
- Unit-Tests mit Fake-Bridge sowie verfügbare Native-/Build-Checks ausführen.
- Noch kein produktives Chat-Streaming aktivieren.

### 6.4 – Lokale Textgenerierung, Streaming und Stopp

- Prompt-/Template-Verarbeitung, Sampling und UTF-8-sichere Ausgabe implementieren.
- Generierungs-IDs, Native-Stopp, Fehlercodes und Teilantwortverhalten ergänzen.
- Zustands- und Abbruchtests einschließlich verspäteter Ereignisse durchführen.

### 6.5 – Chat-Verdrahtung ohne Designänderung

- Vorhandenen Chat an den Runtime-Manager anschließen.
- Keine visuellen Strukturen, Farben, Abstände oder freigegebenen Komponenten ändern.
- Modellwechsel und Lebenszyklus kontrolliert behandeln.
- Verfügbare Integrationsprüfungen ausführen; reale Gerätefreigabe bleibt dem späteren Test-/Release-Schritt vorbehalten.

## 9. Vorgesehener Änderungsumfang

Voraussichtlich neu:

- `app/src/main/cpp/` mit eigener CMake-, JNI- und Sitzungsimplementierung;
- dokumentierter, gepinnter `llama.cpp`-Quellbereich einschließlich Lizenznachweis;
- `domain/inference/` und `data/inference/` für App-API, Zustände und JNI-Adapter;
- entsprechende Unit- und Native-/Instrumented-Tests.

Voraussichtlich minimal zu verändern:

- `app/build.gradle.kts` für NDK/CMake und ABI;
- `OnyxMindApplication.kt` ausschließlich für die zentrale Runtime-Bereitstellung;
- erst in Teilschritt 6.5 die Chat-Verdrahtung und vorhandene Zustandstexte, ohne Designänderung.

Ausdrücklich unverändert:

- `04_Modelliste.md` und `model_manifest.json`;
- Modellkatalog und Modell-Auswahl;
- `data/download/`;
- `data/models/` und die Import-Nachkorrektur;
- `domain/resources/DeviceResources.kt` und die bestehende RAM-Preflight-Policy;
- Theme, Logo, Icons, Typografie, Layout und übriges Designsystem.

## 10. Prüf- und Abnahmekriterien

### Statische und Build-Prüfungen nach jedem Code-Teilschritt

- Nur der jeweils freigegebene Dateiumfang wurde verändert.
- Design- und Bestandsdateien bleiben hash-identisch.
- Keine neue Netzwerkquelle, kein API-Key, kein Analytics-/Tracking-Code und keine zusätzliche Berechtigung.
- Keine bewegliche Upstream-Version und keine erfundene Native-Signatur.
- Keine globalen gerätespezifischen CPU-Flags und kein ungeprüftes GPU-/NPU-Backend.
- Verfügbare Kotlin-, CMake-/C++- und Gradle-Prüfungen werden tatsächlich ausgeführt; nicht ausführbare Prüfungen werden ausdrücklich benannt.

### Spätere Native- und Geräteprüfungen

- Standardmodell lokal laden, generieren, stoppen, erneut generieren und entladen.
- Flugmodus ohne externe KI-Verbindung.
- Abbruch während Prefill und Decode; keine verspäteten Tokens derselben Generation.
- Wiederholte Lade-/Entlade- und Modellwechselzyklen ohne wachsende Native-Ressourcen.
- Abgeschnittene, beschädigte und nicht unterstützte GGUF-Dateien ohne falschen `Ready`-Status.
- RAM-/Low-Memory- und Allocation-Fehler mit vollständiger Bereinigung.
- Reale Messung aller drei Katalogmodelle, getrennt nach tatsächlich unterstütztem Textpfad und gegebenenfalls nicht unterstützten Funktionen.
- Keine numerische Leistungs- oder Kompatibilitätsfreigabe ohne reale Messwerte auf dem Redmi Note 13 Pro.

## 11. Ergebnis dieses Teilschritts

Teilschritt 6.1 liefert ausschließlich diese technische Planung. Es wurden keine Kotlin-, Gradle-, JNI-, C++-, CMake-, Modell-, Download-, Import- oder Designdateien verändert.

Nach ausdrücklicher Prüfung und Freigabe ist ausschließlich **Teilschritt 6.2 – gepinnter Native-Build und JNI-Smoke-Test** der nächste Arbeitsauftrag.

## Offizielle Referenzen

- `llama.cpp`: https://github.com/ggml-org/llama.cpp
- Offizielle Android-Dokumentation: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md
- Offizielles Android-Beispiel: https://github.com/ggml-org/llama.cpp/tree/master/examples/llama.android

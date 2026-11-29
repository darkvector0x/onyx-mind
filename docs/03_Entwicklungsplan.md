# Onyx Mind – Technischer Projektplan

**Datei:** 03_Entwicklungsplan.md  
**Projekt:** Onyx Mind  
**Zielplattform:** Android, Xiaomi Redmi Note 13 Pro  
**Status:** Entwurf zur Prüfung – keine Implementierung vor ausdrücklicher Freigabe  
**Erstellt:** 2026-11-28

## 0. Verbindlicher Rahmen

Dieser Plan basiert auf:

- `00_Projektbrief.md` / bereitgestellter Projektbrief
- `01_Branding.md` / bereitgestellte Branding-Vorgaben
- `02_Master_Mockup_Prompt.md` / bereitgestellter Master-Mockup-Prompt
- `04_Modelliste.md` / bereitgestellte Modelliste
- dem finalisierten Onyx-Mind-Logo
- dem freigegebenen UI/UX-Konzept mit den fünf Bildschirmen Start, Modelle, Download, Chat und Einstellungen

Verbindliche Arbeitsregeln:

1. Vor der Implementierung muss dieser Plan ausdrücklich freigegeben werden.
2. Es wird immer nur ein Entwicklungsschritt pro Antwort umgesetzt.
3. Es werden keine ungeprüften Bibliotheken, Modell-URLs, Prüfsummen, Benchmarks oder technischen Zusagen verwendet.
4. Offene technische Punkte werden als solche gekennzeichnet und nicht durch Annahmen verdeckt.
5. Erklärungen und Dokumentation erfolgen auf Deutsch; Code und technische Bezeichner später auf Englisch.

## 1. Projektziel und Abgrenzung

### 1.1 Ziel des MVP

Onyx Mind wird eine Android-App, mit der Nutzer kompatible GGUF-Modelle aus einem kuratierten Katalog herunterladen oder eine vorhandene GGUF-Datei importieren und anschließend lokal damit chatten können.

Der MVP umfasst:

- Übersicht über vier definierte Modelle
- Download eines öffentlich und rechtlich freigegebenen GGUF-Modells
- Import einer lokalen GGUF-Datei über den Android Storage Access Framework-Dialog
- Validierung und persistente Verwaltung der lokalen Modelldateien
- Prüfung von Speicherplatz vor Download und Import
- Prüfung von RAM und erwartetem Laufzeitbedarf vor jedem Modellstart
- Laden und Entladen genau eines aktiven Modells
- Text-Chat mit System-Prompt und Modellparametern
- Token-Streaming in die Oberfläche
- kontrollierbaren Abbruch der Generierung
- lokal gespeicherte Chats und Nachrichten
- Einstellungen für Temperatur, Top-P, Antwortlänge, Kontextlänge und Auto-Load
- Betrieb des Chats ohne Internetverbindung, sobald das Modell lokal verfügbar ist

### 1.2 Nicht Bestandteil des MVP

- Spracheingabe und Audioaufnahme
- Bild- oder Videoeingaben, auch für ein als VL bezeichnetes Modell
- Konten, Cloud-Synchronisation oder serverseitige Chats
- Nutzerdefinierte Download-URLs
- Modellkonvertierung oder Quantisierung auf dem Gerät
- gleichzeitige Inferenz mehrerer Modelle
- mehrere gleichzeitige Downloads
- Hintergrund-Inferenz bei nicht sichtbarer App
- GPU-/NPU-Offload als Release-Voraussetzung
- verschlüsselte Chat-Datenbank als zusätzliche Sicherheitszusage
- öffentlicher App-Store-Release ohne gesonderte Release-Freigabe

Das Mikrofon-Symbol aus dem UI-Prototyp wird in der Android-Umsetzung ausgeblendet, bis Spracheingabe separat freigegeben wird. Es erhält keine scheinbar funktionierende, aber nicht implementierte Aktion.

## 2. Ausgangsdaten und technische Leitplanken

### 2.1 Zielgerät

- Gerät: Xiaomi Redmi Note 13 Pro
- Display: 6,67 Zoll, 1080 × 2400 Pixel
- Arbeitsspeicher laut Projektbrief: ungefähr 8 GB
- tatsächliche Android-Version, MIUI-/HyperOS-Version, CPU, freier RAM und freier Speicher sind vor Implementierung auf dem realen Gerät zu erfassen

Die Angabe „8 GB RAM“ ist nicht mit frei verfügbarem Speicher für eine App gleichzusetzen. Die tatsächliche Belastbarkeit wird ausschließlich durch Messungen auf dem Zielgerät bestätigt.

### 2.2 Kuratierter Modellkatalog

| Interne ID | Anzeigename | Quantisierung | Projektangabe Größe | Projektangabe RAM | Produktregel |
|---|---|---:|---:|---:|---|
| `qwen25_15b_q4km` | Qwen2.5-1.5B Instruct Abliterated | Q4_K_M | ca. 1 GB | ab 6 GB | Standardauswahl; schnell und einsteigerfreundlich |
| `huihui_qwen3_4b_q4km` | Huihui-Qwen3-4B Instruct Abliterated | Q4_K_M | ca. 2–3 GB | ab 8 GB | Empfehlung bei mindestens 8 GB RAM |
| `qwen_sealion_4b_vl_q4km` | Qwen-SEA-LION-v4-4B VL Magic Decensored | Q4_K_M | ca. 2–4 GB | ab 8 GB | Für 8-GB-Geräte; MVP nur Text |
| `dolphin_mistral_7b_q4km` | Dolphin-Mistral-7B | Q4_K_M | ca. 4–5 GB | 8 GB, mit Vorsicht | Nur für erfahrene Nutzer; möglicherweise langsam |

Wichtig:

- Die Tabellenwerte sind Produkt- und Planungsvorgaben, keine verifizierten Dateigrößen oder Speicherbenchmarks.
- Vor dem Download werden exakte Dateigröße, Quelle, Dateiname und – falls von der Quelle verfügbar – eine Prüfsumme in einem geprüften Modellmanifest hinterlegt.
- Die Empfehlung ersetzt niemals die Laufzeitprüfung. Ein empfohlenes Modell wird bei unzureichenden Ressourcen nicht geladen.
- Ein Modell, das auf dem Zielgerät nicht sicher funktioniert, bleibt im Katalog sichtbar, wird aber mit einer verständlichen Einschränkung versehen. Eine Änderung der Produktregel erfordert eine Abstimmung.

### 2.3 Standard- und Empfehlungslogik

- Der Katalog markiert Qwen2.5-1.5B initial als bevorzugtes Standardmodell.
- Diese Katalogmarkierung bedeutet nicht, dass die Datei bereits heruntergeladen oder geladen ist.
- Beim ersten Start ist kein Modell aktiv. „Chat starten“ führt daher zunächst zur Modell-Auswahl.
- Auf Geräten mit mindestens 8 GB Gesamt-RAM erhält Huihui-Qwen3-4B die Empfehlungsmarkierung.
- Ein importiertes Modell wird niemals automatisch als empfohlen oder aktiv eingestuft.
- Ein Wechsel des aktiven Modells erfordert: laufende Generierung stoppen, Sitzung schließen, Ressourcen prüfen, neues Modell laden.

## 3. Zentrale technische Entscheidungen

| Bereich | Entscheidung | Begründung |
|---|---|---|
| Sprache | Kotlin | Native Android-Entwicklung und guter Coroutine-/Flow-Support |
| UI | Jetpack Compose mit Material 3 | Passt zum vorhandenen zustandsbasierten Mobile-First-Design |
| Navigation | Navigation Compose, fünf Hauptziele plus Dialoge | Deckt die freigegebenen Bildschirme ohne WebView ab |
| UI-Zustand | ViewModel, StateFlow und eindeutige UI-States | Streaming, Downloads und Ladezustände bleiben nachvollziehbar |
| Asynchronität | Kotlin Coroutines und Flow | Strukturierte Nebenläufigkeit und Abbruchbehandlung |
| Chat-Persistenz | Room | Lokale, transaktionale Speicherung von Chats und Nachrichten |
| Einstellungen | Preferences DataStore | Geeignet für kleine lokale Einstellungswerte |
| Modellmanifest | Kotlinx Serialization für ein gebündeltes JSON-Manifest | Versionierbare, prüfbare Katalogdaten |
| Inferenz | `llama.cpp`, offizielles Android-/NDK-Integrationsschema | Lokale GGUF-Inferenz; offizielle Android-Dokumentation und Kotlin-Binding als Ausgangspunkt |
| Native Build | Android NDK und CMake, zunächst `arm64-v8a` | Passendes Ziel für das reale ARM64-Gerät; reduzierte Release-Komplexität |
| HTTP | OkHttp innerhalb der Download-Infrastruktur | Kontrollierte HTTPS-Streams, Weiterleitungen und Wiederaufnahme |
| Download API 34+ | User-Initiated Data Transfer Job über JobScheduler | Für nutzerinitiierte längere Downloads vorgesehen |
| Download API 33 | WorkManager mit dokumentiertem Foreground-Service-Fallback | Offiziell beschriebener Rückfallpfad für ältere Android-Versionen |
| Dependency Injection | Manuelle zentrale Service-Registry | Keine zusätzliche DI-Bibliothek für den kleinen MVP |
| Externe Dienste | Keine Analytics-, Crash-Cloud- oder Tracking-SDKs | Datenschutz und klarer Offline-Betrieb |

Versionen werden erst bei der Implementierung in einem Version Catalog festgelegt. Dabei werden kompatible, tatsächlich verfügbare Versionen geprüft und dokumentiert. Für `llama.cpp` werden Commit, Quelle, Lizenz und Build-Optionen festgehalten. Es wird kein ungeprüfter Drittanbieter-Fork verwendet.

## 4. Zielarchitektur

### 4.1 Projektstruktur

Der MVP verwendet zunächst ein Android-App-Modul mit klar getrennten Paketen. Eine vorzeitige Aufteilung in viele Gradle-Module ist nicht vorgesehen.

- `app`: Android-Einstieg, Application-Klasse, MainActivity, Service-Registry
- `ui/theme`: Farben, Typografie, Abstände, Shapes und Motion gemäß Branding
- `ui/navigation`: Routen, Navigationsaktionen und Wiederherstellung des Navigationszustands
- `ui/welcome`: Startbildschirm und ViewModel
- `ui/models`: Katalog, Filter, Import-Einstieg, Modellkarten und ViewModel
- `ui/download`: Fortschritt, Hintergrundaktion, Abbruchdialog und ViewModel
- `ui/chat`: Chat, Verlauf, Composer, Streaming- und Stopp-Zustände
- `ui/settings`: Einstellungen, Ressourcenanzeige und Datenschutzinformationen
- `data/catalog`: gebündeltes Modellmanifest und dessen Validierung
- `data/local`: Room-Datenbank, DAOs, Entities und Migrationen
- `data/settings`: DataStore-Repository
- `data/models`: Dateiablage, Modell-Repository und Importverwaltung
- `data/download`: Download-Repository, JobScheduler-/WorkManager-Adapter und HTTP-Client
- `domain/model`: reine Geschäftsmodelle und Statusdefinitionen
- `domain/inference`: plattformunabhängige Inferenz-Schnittstelle
- `domain/resources`: Speicher- und RAM-Prüfregeln
- `native`: JNI-/Binding-Adapter, native Sitzungsverwaltung und gguf-/llama.cpp-Integration
- `native/src` beziehungsweise die beim Build festgelegte Native-Struktur: erst nach dem technischen Proof of Concept endgültig festlegen

### 4.2 Schichten und Abhängigkeiten

1. **UI-Schicht:** rendert States und sendet ausschließlich Nutzeraktionen.
2. **ViewModel-Schicht:** koordiniert Anwendungsfälle, hält keinen dauerhaften Native-Pointer in Compose-Objekten.
3. **Domain-Schicht:** enthält Regeln für Modellauswahl, Ressourcenprüfung, Generierung und Statusübergänge.
4. **Data-Schicht:** verwaltet Room, DataStore, Dateien, Downloads und Katalogdaten.
5. **Native-Schicht:** kapselt Modell- und Kontext-Lebenszyklen, Tokenisierung, Sampling, Streaming und Abbruch.

Abhängigkeiten zeigen von UI zu Domain und von Data/Native zu Domain. Die Domain-Schicht kennt weder Compose noch Android-Views.

### 4.3 Zentrale Laufzeit-Invarianten

- Es existiert höchstens eine geladene Inferenzsitzung.
- Es läuft höchstens eine Generierung.
- Es läuft höchstens ein aktiver Modell-Download; weitere Downloads werden nicht parallel gestartet.
- Jede Generierung besitzt eine eindeutige Generation-ID. Verspätete Tokens einer beendeten Generation-ID werden verworfen.
- Jede Native-Ressource hat einen eindeutigen Besitzer und einen kontrollierten Freigabepfad.
- UI, Datenbank und Native-Schicht werden nach Abbruch oder Fehler in einen konsistenten Endzustand geführt.
- Ein Native-Crash wird nicht als normale Fehlermeldung behandelt; Wiederherstellung und Schutz vor erneutem Absturz werden separat getestet.

## 5. Modellmanifest und Quellenverwaltung

### 5.1 Inhalt des gebündelten Manifests

Je Katalogeintrag werden vorgesehen:

- stabile interne ID und Manifest-Schema-Version
- vollständiger Anzeigename und Kurzbeschreibung
- Quantisierung und bekannte Modellfähigkeiten
- exakte HTTPS-Download-URL
- Repository- und Revisionsangabe der Quelle
- exakter Dateiname und erwartete Bytegröße
- SHA-256, sofern aus einer vertrauenswürdigen Quelle verifiziert
- ungefähre Produktangabe zur Größe und RAM-Empfehlung
- empfohlene Startparameter und erlaubte Kontextoptionen
- Status der Kompatibilitätsprüfung auf dem Zielgerät
- Lizenz-/Nutzungshinweis und Link zur Modellquelle

Es werden keine Platzhalter-URLs ausgeliefert. Fehlt eine geprüfte URL, ist der Download dieses Katalogeintrags blockiert und der Eintrag entsprechend als nicht verfügbar gekennzeichnet.

### 5.2 Versions- und Updatepolitik

- Das Manifest wird mit der App versioniert und bleibt offline lesbar.
- Ein Modellupdate erzeugt eine neue Dateiversion; eine vorhandene funktionierende Datei wird nicht stillschweigend überschrieben.
- Änderungen an Quelle oder Prüfsumme erfordern eine erneute Prüfung.
- Metadaten aus der GGUF-Datei werden mit dem Manifest abgeglichen, soweit eindeutige Felder vorhanden sind.
- Importierte Dateien erhalten keinen künstlichen Katalogeintrag mit erfundenen technischen Eigenschaften.

## 6. Download- und Importkonzept

### 6.1 Download-Ablauf

1. Nutzer wählt „Laden“ bei einem Katalogmodell.
2. App prüft Manifest, Netzwerk, Zielspeicher und erwartete Dateigröße einschließlich Sicherheitsreserve.
3. Bei zu wenig Speicher erscheint eine blockierende, verständliche Warnung. Es wird kein Download gestartet.
4. Nutzer startet den Download sichtbar in der App.
5. Die App erstellt einen persistenten Download-Datensatz und eine temporäre Datei im selben Zielvolume.
6. Ab Android 14 wird ein User-Initiated Data Transfer Job gestartet; auf API 33 wird der dokumentierte WorkManager-Foreground-Service-Pfad verwendet.
7. Der HTTP-Client lädt ausschließlich über HTTPS und folgt nur sicheren Weiterleitungen.
8. Fortschritt, übertragene Bytes, Gesamtgröße, Geschwindigkeit und grobe Restzeit werden gedrosselt in Room aktualisiert und per Flow angezeigt.
9. „Im Hintergrund“ wechselt nur die sichtbare Ansicht; derselbe System-Job läuft weiter und zeigt die erforderliche Benachrichtigung.
10. Nach Abschluss werden Bytegröße, verfügbare Prüfsumme, GGUF-Header und lesbare Metadaten geprüft.
11. Erst nach erfolgreicher Prüfung wird die temporäre Datei atomar in den endgültigen Modellpfad überführt und als verfügbar markiert.
12. Fehler und Abbruch hinterlassen keinen Eintrag mit dem Status „verfügbar“.

### 6.2 Wiederaufnahme und Unterbrechung

- Wiederaufnahme erfolgt nur mit Range-Unterstützung und passendem Validator wie ETag oder Last-Modified.
- Ist die Fortsetzung nicht eindeutig sicher, wird die temporäre Datei verworfen und der Download nach erneuter Bestätigung von vorn gestartet.
- Bei Netzwerkverlust bleibt der Job entsprechend seiner Systembedingungen bestehen oder wird kontrolliert neu eingeplant.
- Beim App-Start gleicht ein Reconciliation-Prozess Room-Status, System-Jobs und vorhandene temporäre Dateien ab.
- Abbruch stoppt den Job, schließt Streams, entfernt die temporäre Datei und speichert den Endstatus.
- Geschätzte Restzeiten werden aus einem gleitenden Durchschnitt berechnet und immer als Schätzung dargestellt. Ohne belastbare Werte wird keine Zahl erfunden.

### 6.3 GGUF-Import über SAF

1. Nutzer wählt eine Datei über den System-Dateidialog.
2. Die App prüft Dateiendung, lesbare Größe und freien Zielspeicher.
3. Die Datei wird als Stream gelesen; sie wird nicht vollständig in den RAM geladen.
4. Während des Kopierens werden GGUF-Magic, Dateigröße und SHA-256 der kopierten Datei ermittelt.
5. Die App kopiert die Datei in den App-internen Modellbereich, damit der Chat dauerhaft ohne ursprüngliche URI funktioniert.
6. Anschließend prüft das offizielle GGUF-/llama.cpp-Metadatenlesen, ob die Datei grundsätzlich lesbar und die Architektur unterstützt ist.
7. Ungültige oder unvollständige Kopien werden gelöscht.
8. Der Nutzer erhält Dateiname, erkannte Metadaten und Prüfstatus angezeigt.
9. Ein Import wird erst nach separater RAM-Prüfung geladen; ein erfolgreicher Import ist kein Nachweis für Lauffähigkeit.

Der Originalstandort wird nicht verändert oder gelöscht. Für SAF-Zugriff und App-interne Dateien ist keine pauschale Speicherberechtigung erforderlich.

## 7. Lokale GGUF-Inferenz

### 7.1 Basis und Integrationsrichtung

Die offizielle `llama.cpp`-Android-Dokumentation beschreibt den Build über Android NDK/CMake sowie das Beispiel `examples/llama.android`. Dort werden unter anderem GGUF-Metadaten, Laden aus App-privatem Speicher und Token-Erzeugung über Kotlin Flow dokumentiert. Onyx Mind verwendet diese offizielle Integrationsrichtung als Ausgangspunkt und kapselt sie hinter einer eigenen Domain-Schnittstelle.

Für den MVP gilt:

- portabler `arm64-v8a`-Build ohne gerätespezifische globale CPU-Flags
- CPU-Inferenz als verbindlicher Basispfad
- `mmap` wird geprüft, aber nicht als „kein RAM-Verbrauch“ interpretiert
- kein OpenCL-, Vulkan-, Hexagon- oder sonstiger GPU-/NPU-Pfad als MVP-Abhängigkeit
- keine Leistungs- oder Kompatibilitätszusage vor Messung auf dem Redmi Note 13 Pro
- `x86_64` nur bei Bedarf für Emulator-Tests, nicht als initiales Release-Ziel

### 7.2 Domain-Schnittstelle

Die Inferenz-Schnittstelle umfasst fachlich:

- Prüfen einer Modelldatei und Lesen unterstützter Metadaten
- Laden eines Modells mit validierten Parametern
- Erzeugen einer neuen Chatsitzung
- Senden einer Nachricht mit System-Prompt, Verlauf und Sampling-Parametern
- Empfangen von Streaming-Ereignissen: gestartet, Token, abgeschlossen, abgebrochen, Fehler
- Stoppen der aktuellen Generierung
- Schließen der Chatsitzung und Entladen des Modells
- Erfassen technischer Messwerte in Debug-/Benchmark-Builds

Die konkreten Native-Signaturen werden erst im Proof of Concept aus der tatsächlich eingebundenen `llama.cpp`-Version abgeleitet. Dieser Plan definiert keine erfundenen C-/C++-Methoden.

### 7.3 Threading und Lebenszyklus

- Native-Aufrufe laufen nicht auf dem Main Thread.
- Ein dedizierter, seriell arbeitender Inferenz-Executor verhindert parallele Zugriffe auf Modell und Kontext.
- Kotlin-Cancellation allein gilt nicht als Native-Abbruch. Ein Native-Cancellation-Flag wird sowohl während Prefill als auch während der Token-Erzeugung berücksichtigt, soweit die eingebundene Version dies unterstützt.
- UI-Wechsel beendet nicht unkontrolliert die Native-Sitzung; der Lebenszyklus wird zentral verwaltet.
- Bei App-Hintergrund oder Display-Sperre wird eine laufende Generierung im MVP kontrolliert gestoppt und eine bereits sichtbare Teilantwort als abgebrochen gespeichert.
- Beim Modellwechsel wird die alte Sitzung vollständig geschlossen, bevor die neue geladen wird.
- Beim Prozessende wird keine Wiederherstellung eines laufenden Native-Kontexts vorgetäuscht. Nach Neustart wird das Modell bei Bedarf neu geladen.

### 7.4 Prompt- und Verlaufsbildung

- Die Chat-Template-Informationen der GGUF-Datei werden bevorzugt, sofern das offizielle Binding sie zuverlässig ausliest.
- System-Prompt, bisherige Nachrichten und neue Nutzereingabe werden in der vom Modell erwarteten Rollenstruktur übergeben.
- Falls kein verwertbares Template vorhanden ist, wird das Modell nicht stillschweigend mit einem erfundenen Template behandelt. Es erscheint ein Kompatibilitätsfehler oder ein zuvor geprüfter Fallback nur für ausdrücklich getestete Modelle.
- Der gesendete Kontext wird durch Tokenzählung begrenzt, nicht durch geschätzte Zeichenzahlen.
- Bei Kontextüberlauf wird zunächst älterer Verlauf unter Beibehaltung des System-Prompts gekürzt. Die UI informiert, wenn ältere Inhalte nicht mehr berücksichtigt werden.
- Eine vom Nutzer gewählte, ressourcenunverträgliche Kontextlänge wird nicht stillschweigend geändert. Die App bietet eine sichere Reduktion an oder bricht den Ladevorgang mit Begründung ab.

### 7.5 Streaming und Abbruch

- Tokens werden über Flow an das Chat-ViewModel übergeben.
- Die UI bündelt sehr häufige Native-Updates in kurze Render-Intervalle, damit das Streaming die Oberfläche nicht blockiert.
- Während der Generierung zeigt die UI „Onyx Mind denkt …“, Streaming-Text und eine sofort bedienbare Stopp-Aktion.
- Nach Stopp werden keine weiteren Tokens dieser Generation-ID akzeptiert.
- Eine nicht leere Teilantwort bleibt mit Status „abgebrochen“ sichtbar und wird gespeichert.
- Ein Native- oder Allocation-Fehler erzeugt eine verständliche Fehlermeldung; die App versucht keinen unkontrollierten sofortigen Reload.

## 8. RAM-, Speicher- und Ressourcenmanagement

### 8.1 RAM-Prüfung

Vor jedem Laden werden mindestens erfasst:

- verfügbarer Systemspeicher über `ActivityManager.MemoryInfo`
- Low-Memory-Status des Systems
- aktuelle App-/Native-Heap-Werte als Diagnoseinformationen
- Modellgewichte und erwartete Resident-Memory-Belastung
- KV-Cache-Bedarf in Abhängigkeit von Architektur und Kontextlänge
- Compute-Buffer und gemessener App-/System-Overhead

Der fachliche Bedarf ist: Modellgewichte plus KV-Cache plus Compute-Buffer plus gemessener Laufzeit-Overhead. Die Dateigröße allein ist keine ausreichende RAM-Prognose.

Die Prüfung besteht aus zwei Stufen:

1. **Konservative Vorprüfung:** verhindert offensichtlich ungeeignete Modell-/Kontext-Kombinationen.
2. **Überwachter Ladeversuch:** Native-Fehler und Ressourcenveränderungen werden behandelt; bei Fehlschlag wird vollständig entladen.

Eine Vorprüfung kann einen Out-of-Memory-Absturz nicht garantiert verhindern. Deshalb sind reale Tests und ein sicherer Fehlerpfad Pflicht.

### 8.2 Modell- und Kontextprofile

Für jedes offiziell unterstützte Modell entsteht nach Messung ein Profil mit:

- getesteter `llama.cpp`-Version und Modellrevision
- getesteten Kontextlängen
- beobachtetem Ladespeicher und Spitzenverbrauch
- sicherer Standard-Kontextlänge
- erlaubten oder gesperrten Optionen auf dem Zielgerät
- gemessenen Ladezeit-, Time-to-First-Token- und Token-pro-Sekunde-Werten
- thermischem Verhalten bei längerer Generierung

Die UI-Startwerte aus dem Prototyp sind Temperatur 0,70, Top-P 0,90, 1.024 maximale Antwort-Token und 4.096 Kontext-Token. Diese Startwerte gelten nur, wenn die Ressourcenprüfung sie zulässt. 8.192 Kontext-Token werden nicht pauschal für alle Modelle freigeschaltet.

### 8.3 Speicherprüfung

- Die Prüfung verwendet `StatFs` auf dem tatsächlichen Zielvolume.
- Downloads benötigen erwartete Dateigröße plus eine dokumentierte Sicherheitsreserve.
- Beim Import muss die interne Kopie zusätzlich zur Originaldatei verfügbar sein.
- Während längerer Übertragungen wird der freie Speicher erneut geprüft.
- Modelllöschen entfernt erst nach Bestätigung die lokale Datei, aktualisiert Room und entlädt das Modell gegebenenfalls vorab.
- Cache und temporäre Dateien werden getrennt von dauerhaft verfügbaren Modellen behandelt.

### 8.4 Verhalten bei Ressourcenmangel

- **Zu wenig Speicher:** Download/Import blockieren; benötigten und freien Speicher nennen.
- **Zu wenig RAM:** Laden blockieren oder sichere Kontextreduktion anbieten; Modell nicht als aktiv darstellen.
- **7B-Warnung:** zusätzliche ausdrückliche Bestätigung; Warnung ersetzt die Prüfung nicht.
- **Während Generierung knapper RAM:** Generierung stoppen, Teilantwort sichern, Modell gegebenenfalls entladen und verständlich informieren.
- **Thermische Belastung:** Debug-Messungen und Warnhinweis; keine Hintergrund-Inferenz als Ausweichlösung.

## 9. Datenmodell und Persistenz

### 9.1 Room: Chat

`Chat` enthält fachlich:

- eindeutige ID
- Titel und Zeitpunkt der Erstellung/Aktualisierung
- verwendete Modell-ID und Modellrevision
- System-Prompt-Snapshot
- verwendete Generierungsparameter als Snapshot
- Status und letzte Fehlerinformation, falls relevant

Dadurch bleibt nachvollziehbar, mit welchen Einstellungen ein historisches Gespräch entstanden ist, auch wenn die globalen Einstellungen später geändert werden.

### 9.2 Room: Message

`Message` enthält fachlich:

- eindeutige ID und Chat-ID
- Rolle: Nutzer oder Assistent
- Inhalt
- Erstellungszeit und Reihenfolge
- Status: streaming, abgeschlossen, abgebrochen, unterbrochen oder fehlgeschlagen
- optionale Fehlerart
- optionale gemessene Tokenzahl, sofern verlässlich verfügbar

Nach einem Prozessabbruch wird ein Datensatz mit Status „streaming“ beim nächsten Start als „unterbrochen“ markiert. Es wird keine vollständige Antwort vorgetäuscht.

### 9.3 Room: ModelFile und Download

`ModelFile` verwaltet:

- Katalog-ID oder Import-ID
- lokaler, App-interner Pfad
- Dateigröße und Prüfsumme der lokalen Datei
- Quelle, Revision und Importzeitpunkt
- Verifizierungs- und Verfügbarkeitsstatus
- Informationen zur letzten erfolgreichen Kompatibilitätsprüfung

`Download` verwaltet:

- Download-ID und Modell-ID
- System-Job-ID
- Quelle und Ziel-/Temporärpfad
- übertragene und erwartete Bytes
- Validator für Wiederaufnahme
- Status, Fehlercode und Zeitstempel

### 9.4 DataStore: Einstellungen

Gespeichert werden:

- System-Prompt für neue Chats
- Temperatur
- Top-P
- maximale Antwortlänge
- gewünschte Kontextlänge
- Auto-Load des zuletzt aktiven Modells
- zuletzt ausgewählte Modell-ID

Auto-Load bedeutet ausschließlich Laden beim sichtbaren App-Start, nicht beim Geräte-Boot und nicht im Hintergrund. Vor Auto-Load erfolgt dieselbe Ressourcenprüfung wie bei manuellem Laden.

### 9.5 Konsistenz und Migrationen

- Room-Schemas erhalten Versionsnummern und geprüfte Migrationen.
- Datei- und Datenbankänderungen werden so angeordnet, dass kein verfügbarer Modelleintrag auf eine fehlende Datei verweist.
- Beim Start werden verwaiste temporäre Dateien, fehlende Modelldateien und unterbrochene Nachrichten erkannt.
- Datenbanklöschung und Modelllöschen sind getrennte, bestätigungspflichtige Aktionen.

## 10. UI-/UX-Umsetzung des freigegebenen Mockups

### 10.1 Designsystem

- Hintergrund: `#0A0A0A` bis `#111111`
- Primär: `#22C55E`
- Text: warme Weiß-/Hellgrauwerte entsprechend dem Prototyp
- Schrift: lokal gebündelte Figtree-Dateien inklusive Lizenz
- Logo: finalisiertes Onyx-Mind-Logo; keine erneute generative Veränderung
- Touch-Ziele: mindestens 48 dp für Android-Interaktionen
- Layout: Mobile-First, einhändig bedienbar, Edge-to-Edge mit Safe-Area-/Inset-Behandlung
- Dynamic Font Scaling und lange deutsche Texte werden berücksichtigt
- Motion respektiert reduzierte Animationen und unterbricht keine Eingabe

### 10.2 Bildschirme und technische Zustände

| Bildschirm | UI-Verantwortung | Verbundene Services |
|---|---|---|
| Willkommen | Modellzustand, Offline-Hinweis, Einstieg | Modell-Repository, Inferenzstatus |
| Modelle | Katalog, Filter, Empfehlung, Download-/Importstatus | Manifest, Modell-Repository, SAF, Ressourcenprüfung |
| Download | Bytes, Prozent, Restzeit, Hintergrund, Abbruch, Warnung | Download-Repository, System-Job, Speicherprüfung |
| Chat | aktives Modell, Verlauf, Streaming, Stopp, Composer | Inferenz-Repository, Chat-Repository |
| Einstellungen | System-Prompt, Parameter, Auto-Load, Datenschutz | DataStore, Modellprofil, Ressourcenanzeige |

Zusätzliche UI-Zustände sind Bottom Sheets beziehungsweise Dialoge für Ressourcenprüfung, Abbruchbestätigung, Chatverlauf, Importfehler und Modelllöschung. Sie sind keine separaten Hauptbildschirme.

### 10.3 Navigationsregeln

- „Modell auswählen“ öffnet immer den Katalog.
- „Chat starten“ ohne lokales Modell öffnet den Katalog mit Erklärung.
- „Chat starten“ mit verfügbarer, aber nicht geladener Datei öffnet die Ressourcenprüfung und danach den Ladezustand.
- Chat ist erst nach erfolgreichem Laden als „Bereit“ markiert.
- Der Download-Bildschirm bleibt über den Katalog erreichbar; bei Hintergrund-Download zeigt der Katalog den laufenden Status.
- Navigation während Streaming verwirft keine Nachricht. Hintergrund-Inferenz ist dennoch nicht vorgesehen.
- System-Zurück während Dialogen schließt zuerst den Dialog; während Downloads wird nicht implizit abgebrochen.

## 11. Berechtigungen, Datenschutz und Sicherheit

### 11.1 Berechtigungen

Vorgesehen sind nur technisch notwendige Berechtigungen:

- `INTERNET` für den Modell-Download
- `RUN_USER_INITIATED_JOBS` auf unterstützten Android-Versionen
- Berechtigungen für den dokumentierten WorkManager-/Foreground-Service-Fallback, sofern erforderlich
- `POST_NOTIFICATIONS` auf Android 13+ nur für den sichtbaren Download-Fortschritt; Verweigerung darf den Chat nicht blockieren

Nicht vorgesehen:

- Mikrofonberechtigung
- Kamera- oder Standortberechtigung
- pauschale Dateizugriffsberechtigung auf externen Speicher
- Kontakte, Telefonie oder andere nicht aufgabenbezogene Berechtigungen

### 11.2 Datenschutz

- Chats, Einstellungen und Modelle liegen im App-Sandbox-/App-internen Speicher.
- Nach abgeschlossenem Modell-Download benötigt der Chat keine Netzwerkverbindung.
- Es gibt keine Cloud-API, kein Konto und keine Telemetrie-SDKs.
- Ein Offline-Test im Flugmodus ist ein Release-Kriterium.
- Backups werden deaktiviert oder durch explizite Backup-Regeln so beschränkt, dass Chats, Modelle und sensible Einstellungen nicht unkontrolliert übertragen werden.
- Die App behauptet keine zusätzliche Verschlüsselung der Room-Datenbank. Der Schutz basiert im MVP auf Android-Sandbox und Geräteschutz. Falls Verschlüsselung at Rest verlangt wird, ist dies ein separater Scope mit Auswirkungen auf Passphrase, Recovery und Performance.
- Logcat enthält in Release-Builds keine Chat-Inhalte, System-Prompts oder vollständigen sensiblen Pfade.

### 11.3 Download- und Dateisicherheit

- Nur geprüfte HTTPS-Quellen aus dem Manifest; keine beliebigen Nutzer-URLs.
- Standard-Zertifikatsprüfung bleibt aktiv; kein permissiver Trust Manager.
- Redirects werden auf HTTPS und eine begrenzte Anzahl Sprünge geprüft.
- HTTP-Timeouts, Größenlimits und Abbruch werden behandelt.
- Erwartete Bytegröße und verfügbare Prüfsumme werden validiert.
- GGUF-Dateien gelten als nicht vertrauenswürdige Eingaben. Native Parser-Abstürze werden im Proof of Concept mit beschädigten und abgeschnittenen Dateien getestet.
- Die verwendete `llama.cpp`-Version wird vor Release auf bekannte Sicherheits- und Parser-Probleme geprüft.

## 12. Statusmodell und Fehlerbehandlung

### 12.1 Download-Status

- Nicht vorhanden
- Wartend
- Wird heruntergeladen
- Wird verifiziert
- Verfügbar
- Abgebrochen
- Fehlgeschlagen

Nur „Verfügbar“ erlaubt einen Ladeversuch. „Wird heruntergeladen“ und „Wird verifiziert“ zeigen unterschiedliche Texte; eine Verifikation wird nicht als Netzwerkfortschritt dargestellt.

### 12.2 Modell-Laufzeitstatus

- Nicht geladen
- Ressourcenprüfung
- Wird geladen
- Bereit
- Generiert
- Wird entladen
- Fehler

Die UI erhält für jeden Status einen eindeutigen Text und nur zulässige Aktionen. Während „Wird geladen“ sind Chat-Eingabe und Modellwechsel gesperrt; Abbruch des Ladevorgangs wird nur angeboten, wenn die Native-Integration ihn sicher unterstützt.

### 12.3 Fehlergruppen und Nutzerführung

| Fehler | Erwartetes Verhalten |
|---|---|
| Offline beim Download | Bestehenden Jobstatus erklären; Chat mit lokalem Modell weiterhin möglich |
| Zu wenig Speicher | Download/Import blockieren; freien und benötigten Speicher nennen |
| Zu wenig RAM | Laden verhindern oder sichere Kontextreduktion anbieten |
| Ungültige GGUF-Datei | Import ablehnen und temporäre Kopie löschen |
| Nicht unterstützte Architektur | Modell nicht laden; Hinweis auf unterstützte Katalogmodelle |
| Prüfsummenabweichung | Datei nicht freigeben; Download als beschädigt behandeln |
| Native-Allocation-Fehler | Sitzung schließen, Ressourcen freigeben, kein automatischer Reload |
| Native-Crash | Chatinhalt persistent sichern; beim Neustart Sitzung als unterbrochen markieren |
| Job durch System beendet | Grund erfassen, Dateien abgleichen und kontrollierte Wiederaufnahme anbieten |
| Notification verweigert | In-App-Status weiter anzeigen; keine falsche Behauptung einer sichtbaren Systembenachrichtigung |
| Kontext zu groß | Vor dem Laden warnen; keine stille Parameteränderung |
| Prozess während Streaming beendet | Nach Neustart Nachricht als unterbrochen kennzeichnen |

Fehler werden lokal mit technischem Code, Zeitpunkt und Modell-/Job-ID erfasst. Release-Logs enthalten keine Chat-Inhalte.

## 13. Performance, Energie und Speicherbudgets

### 13.1 Verbindliche UX-Ziele

- Die UI bleibt während Laden, Download und Generierung bedienbar.
- Keine Native-Arbeit auf dem Main Thread.
- Kein ungezügelter Flow an UI-Updates pro Token.
- Keine wachsenden Native-Ressourcen nach wiederholtem Laden und Entladen.
- Stopp wird visuell sofort bestätigt; die Native-Generierung wird an der nächsten unterstützten Abbruchstelle beendet.
- Download-Fortschritt und Speicherangaben basieren auf Bytes, nicht auf simulierten Werten.
- Keine Hintergrund-Inferenz und kein Wake-Lock-Dauerbetrieb im MVP.

### 13.2 Benchmark-Matrix

Vor der Modellfreigabe wird jede unterstützte Kombination auf dem realen Zielgerät gemessen:

- Kaltstart und erneutes Laden
- Standard-Kontext und maximal freigegebener Kontext
- kurze und lange Prompts
- kurze und lange Generierung
- mindestens ein längerer Dauertest zur thermischen Beobachtung
- wiederholte Zyklen aus Laden, Generieren, Stoppen und Entladen

Zu erfassen sind:

- Ladezeit
- Time to First Token
- Prompt-Processing- und Generierungsgeschwindigkeit
- Speicher vor Laden, nach Laden und Spitzenwert
- freigegebener Speicher nach Entladen
- thermischer Status und sichtbare Verlangsamung
- Abbruchlatenz
- Abstürze, Native-Fehler und ANRs

Numerische Leistungsziele werden erst nach dem ersten Basismesslauf festgelegt. Der Plan enthält bewusst keine erfundenen Token-pro-Sekunde-Werte.

### 13.3 APK-/Build-Budget

- Initiale Auslieferung nur mit `arm64-v8a`, sofern keine weitere ABI freigegeben wird.
- Modelle werden nicht in die APK gepackt.
- Logo, Schrift und Icons werden lokal und optimiert gebündelt.
- Native-Build-Flags werden auf Größe, Kompatibilität und Stabilität geprüft, nicht ausschließlich auf Maximalleistung.
- Release verwendet die zum Implementierungszeitpunkt geprüften Android-Optimierungen; Native-Symbole werden für Crash-Analyse separat archiviert.

## 14. Teststrategie

### 14.1 Unit-Tests

- Katalog- und Manifestvalidierung
- Standard- und Empfehlungslogik
- Filterlogik einschließlich leerer Ergebnislisten
- RAM- und Speicher-Entscheidungen mit Grenzfällen
- Kontext- und Parameterlimits
- Download-Statusübergänge
- ETA-Berechnung mit fehlenden oder schwankenden Messwerten
- Chat- und Nachrichtenstatus
- Verwerfen verspäteter Tokens nach Stopp
- Auto-Load-Regeln
- DataStore- und Room-Mapping

### 14.2 Integrations- und Native-Tests

- valide, abgeschnittene, umbenannte und beschädigte GGUF-Dateien
- SAF-Import mit nicht lesbarer URI und unzureichendem Speicher
- Download mit Redirect, Netzwerkverlust, Größenabweichung und erneutem Start
- Range-Wiederaufnahme mit passendem und verändertem Validator
- Abbruch während Download, Verifikation, Laden, Prefill und Token-Streaming
- wiederholtes Laden/Entladen ohne Ressourcenleck
- nicht unterstützte Modellarchitektur
- Datenbankmigration und Reconciliation nach Prozessabbruch
- Release-Build ohne Netzwerkzugriff während des Chats

Native-Sanitizer werden in geeigneten Debug-/Test-Builds eingesetzt, sofern die ausgewählte NDK-/Gerätekombination dies unterstützt.

### 14.3 UI-Tests

- alle fünf Bildschirme und System-Zurück
- erster Start ohne Modell
- Download mit und ohne Notification-Berechtigung
- lange Modellnamen und vergrößerte Systemschrift
- Chat mit leerem Verlauf, langem Verlauf, Streaming, Stopp und Fehler
- Einstellungen, Slider, Auswahlwerte, Auto-Load und Standardwerte
- Dialoge über Touch, Zurück und Tastatur
- Rotation beziehungsweise Konfigurationswechsel; falls Portrait-only freigegeben wird, wird dies explizit getestet und begründet
- Dark Mode, Kontrast, Focus-/Accessibility-Reihenfolge und Touch-Ziele

### 14.4 Tests auf dem realen Zielgerät

- Android- und HyperOS-/MIUI-Version dokumentieren
- Download im WLAN, Verlust des Netzwerks und Wechsel in den Hintergrund
- Chat im Flugmodus
- Verhalten bei anderen speicherintensiven Apps
- niedriger Akku und thermische Drosselung
- Display-Sperre während Generierung
- erzwungener Prozessstopp und Neustart
- Modellwechsel während und nach Generierung
- Import derselben Datei mehrfach und Umgang mit Duplikaten

Emulator-Tests ersetzen keine RAM-, Thermik- oder Performance-Freigabe auf dem Redmi Note 13 Pro.

## 15. Entwicklungsphasen und Akzeptanzkriterien

Jede Phase wird separat umgesetzt und abgenommen. Ohne ausdrückliche Freigabe beginnt die nächste Phase nicht.

### Phase 0 – Technischer Proof of Concept und Quellenprüfung

**Umfang:**

- reale Gerätedaten und Android-Version erfassen
- offizielle `llama.cpp`-Android-Integration für `arm64-v8a` bauen
- Standardmodell aus App-privatem Speicher laden
- Text-Prompt, Token-Streaming und Abbruch nachweisen
- Speicher- und Zeitmessungen durchführen
- Architektur aller vier Katalogmodelle grundsätzlich prüfen
- exakte Modell-URLs, Dateigrößen, Lizenzen und verfügbare Prüfsummen dokumentieren
- Download-Entscheid API 33/API 34+ auf dem Zielgerät validieren

**Akzeptanz:**

- Standardmodell erzeugt lokal Tokens und reagiert auf Stopp.
- Keine UI-Blockade während eines Test-Chats.
- Ein Entladezyklus gibt Ressourcen nachweislich frei.
- Es liegt ein Messbericht mit echten Werten vor.
- Alle Download-Quellen sind manuell abrufbar und dokumentiert; keine Platzhalter.
- Nicht funktionierende Modelle oder Parameter sind als solche markiert und erfordern eine Produktentscheidung.

### Phase 1 – Android-Fundament und Designsystem

**Umfang:**

- Android-Projekt, Version Catalog und reproduzierbarer Build
- Compose-Theme, Typografie, Logo und Icons
- Navigation und ViewModel-Grundgerüst
- fünf Bildschirme mit realen Navigationszuständen
- Fehler-/Leer-/Ladekomponenten
- CI für Build, Lint und Unit-Tests

**Akzeptanz:**

- Alle Bildschirme entsprechen dem freigegebenen Mockup.
- Erster Start ohne Modell führt korrekt zur Modell-Auswahl.
- Keine toten Buttons; das Mikrofon-Symbol ist entfernt.
- Kein Native- oder Download-Code ist für diese UI-Abnahme erforderlich.
- Build und Basis-Tests laufen reproduzierbar.

### Phase 2 – Modellkatalog, Dateiverwaltung und Import

**Umfang:**

- geprüftes Modellmanifest
- Filter und Empfehlung
- Room-Modellverwaltung
- SAF-Import, Streaming-Kopie, Hash und Metadatenprüfung
- Duplikat-, Lösch- und Fehlerbehandlung
- Speicherprüfung für Import

**Akzeptanz:**

- Alle vier Modelle zeigen die vorgegebenen Produktinformationen.
- Eine valide lokale GGUF-Datei lässt sich dauerhaft importieren.
- Ungültige Dateien werden ohne Absturz abgelehnt.
- Nach Neustart bleibt der Importstatus korrekt.
- Kein Modell gilt allein wegen Dateiexistenz als geladen oder RAM-kompatibel.

### Phase 3 – Modell-Download und Hintergrundbetrieb

**Umfang:**

- UIDT-Job ab API 34 und Fallback für API 33
- HTTPS-Download, Progress, ETA und Notification
- Abbruch, Hintergrundaktion, Wiederaufnahme und Reconciliation
- Speicherprüfung vor und während des Downloads
- Verifikation und atomare Dateiaktivierung

**Akzeptanz:**

- Ein geprüftes Katalogmodell wird vollständig heruntergeladen und lokal verfügbar.
- Hintergrundwechsel bricht den Download nicht allein durch UI-Navigation ab.
- Abbruch entfernt temporäre Daten korrekt.
- Netzwerkverlust und Prozessneustart erzeugen keine falsche Verfügbarkeit.
- Beschädigte oder unvollständige Dateien werden nicht freigegeben.
- Nach erfolgreichem Download funktioniert der spätere Chat ohne Netzwerk.

### Phase 4 – Inferenz, Chat-Streaming und Stopp

**Umfang:**

- produktive Native-Kapselung und Sitzungsverwaltung
- RAM-Preflight und Modellprofile
- Prompt-Template, System-Prompt und Kontextverwaltung
- Streaming, Generation-ID und Stopp
- Teilantworten, Fehler und Entladen
- Modellwechsel

**Akzeptanz:**

- Standardmodell chattet im Flugmodus.
- Tokens erscheinen fortlaufend ohne Main-Thread-Blockade.
- Stopp verhindert weitere Tokens derselben Generation.
- Ein erneuter Chat nach Stopp funktioniert ohne App-Neustart.
- RAM-Fehler führen zu verständlicher Meldung und konsistentem Zustand.
- Wiederholte Modellwechsel zeigen kein messbares Ressourcenleck.

### Phase 5 – Chatverlauf und Einstellungen

**Umfang:**

- Room-Chats und Nachrichten
- Verlauf öffnen, neuer Chat und Titelbildung
- DataStore-Einstellungen und Snapshots pro Chat
- Auto-Load nach Ressourcenprüfung
- Prozessabbruch- und Migrationsbehandlung

**Akzeptanz:**

- Chats und Nachrichten bleiben nach Neustart erhalten.
- Historische Chats zeigen ihre ursprünglichen Modell-/Parameterinformationen.
- Einstellungen wirken auf neue Generierungen entsprechend der festgelegten Snapshot-Regel.
- Unterbrochene Nachrichten werden korrekt gekennzeichnet.
- Auto-Load umgeht weder RAM-Prüfung noch Fehlerzustände.

### Phase 6 – Härtung, Accessibility und Release-Kandidat

**Umfang:**

- vollständige Testmatrix auf dem Zielgerät
- Accessibility, große Schrift und lange Texte
- Backup-/Log-Prüfung
- Native-Sicherheits- und Datei-Fehlertests
- Performance- und Thermikbericht
- signierbarer Release-Build, Versions- und Lizenzdokumentation

**Akzeptanz:**

- Keine bekannten Blocker oder unbehandelten Native-/Dateiabstürze im freigegebenen Umfang.
- Datenschutzprüfung bestätigt fehlende Cloud-/Tracking-Verbindungen im Chat.
- Alle Kernfunktionen sind mit dokumentierten Tests belegt.
- Tatsächliche Gerätegrenzen und nicht freigegebene Modelle sind sichtbar dokumentiert.
- Release wird erst nach gesonderter Freigabe veröffentlicht.

## 16. Risiken und Gegenmaßnahmen

| Risiko | Auswirkung | Gegenmaßnahme |
|---|---|---|
| 8 GB Geräte-RAM reichen für bestimmte Modelle/Kontexte nicht | Absturz oder starkes System-Beenden | Proof of Concept, Modellprofile, konservative Preflight-Prüfung, Kontextreduktion nur mit Zustimmung |
| 7B-Modell ist zu langsam oder thermisch problematisch | Schlechte UX | Warnung bleibt sichtbar; Benchmark; gegebenenfalls auf dem Gerät sperren und Produktregel abstimmen |
| GGUF-Architektur oder Chat-Template wird nicht unterstützt | Modell lädt nicht oder Antwortqualität ist fehlerhaft | Metadatenprüfung und modellbezogener Kompatibilitätstest; kein generischer ungetesteter Fallback |
| VL-Modell benötigt zusätzliche Komponenten | Text-/Vision-Kompatibilität unterscheidet sich | MVP ausschließlich Text; keine Bildfunktion versprechen; Textbetrieb separat validieren |
| Hugging-Face-Datei oder URL ändert sich | Download oder Prüfsumme schlägt fehl | Revision und exakte Datei im Manifest; Änderung nur nach erneuter Prüfung |
| System beendet Download-Job | Unvollständige Datei oder falscher Status | UIDT/Fallback, Reconciliation, Validator-basierte Wiederaufnahme, kein Verfügbar-Status vor Prüfung |
| Native-Crash beschädigt UX oder Daten | App-Neustart, Verlust laufender Antwort | Native-Kapselung, Dateitests, persistente Teilzustände, unterbrochene Nachrichten markieren |
| Speicher läuft während Download voll | Schreibfehler | Vorab- und Verlaufsprüfung, Reserve, temporäre Datei und kontrollierter Abbruch |
| Import verweist nur auf nicht dauerhaft lesbare SAF-URI | Modell später nicht verfügbar | Bewusste interne Kopie statt dauerhafter Abhängigkeit von Original-URI |
| Häufige Token-Updates blockieren Compose | Ruckeln und verzögerte Stopp-Anzeige | gedrosselte UI-Aggregation und Hintergrund-Inferenz |
| Hintergrund-/Thermikregeln variieren nach HyperOS | Prozessabbruch oder Leistungsabfall | reale Gerätetests, keine Hintergrund-Inferenz, dokumentierte Systemgrenzen |
| Modell- oder Bibliothekslizenz unklar | Keine zulässige Distribution | Lizenzprüfung vor Download-/Release-Freigabe; keine Annahme anhand des Dateiformats |
| Nutzer erwartet trotz Mikrofon-Icon Spracheingabe | Scope-Missverständnis | Icon im Android-MVP entfernen, Spracheingabe separat planen |

## 17. Gesamtakzeptanz des MVP

Der MVP ist technisch abnahmefähig, wenn mindestens folgende End-to-End-Abläufe nachweisbar funktionieren:

1. **Erster Start:** Nutzer ohne Modell wird verständlich zur Auswahl geführt.
2. **Download:** Ein geprüftes Modell wird heruntergeladen, verifiziert und nach Neustart weiterhin erkannt.
3. **Import:** Eine valide GGUF-Datei wird importiert; eine beschädigte Datei wird sicher abgelehnt.
4. **Offline-Chat:** Das Standardmodell lädt nach RAM-Prüfung und chattet im Flugmodus.
5. **Streaming:** Antworttokens erscheinen fortlaufend, ohne die UI zu blockieren.
6. **Stopp:** Die Generierung stoppt ohne nachfolgende Tokens; eine Teilantwort bleibt korrekt gekennzeichnet.
7. **Verlauf:** Chats überstehen App-Neustart und Prozessabbruch mit korrektem Status.
8. **Einstellungen:** Alle freigegebenen Parameter werden angewendet und Ressourcenregeln nicht umgangen.
9. **Ressourcen:** Zu wenig Speicher und RAM erzeugen klare, blockierende Hinweise statt eines Absturzes.
10. **Datenschutz:** Kein Chat-Inhalt verlässt das Gerät über eine App-eigene Netzwerk- oder Analytics-Verbindung.
11. **Qualität:** Build, Unit-Tests und die definierten realen Gerätetests sind dokumentiert.
12. **Transparenz:** Nicht unterstützte Modelle, Parameter und Systemgrenzen werden offen angezeigt.

## 18. Offene Punkte und empfohlene Entscheidungen zur Freigabe

Diese Punkte blockieren nicht die Planfreigabe, sofern die empfohlene Vorgehensweise akzeptiert wird. Die jeweilige Implementierung beginnt erst nach Klärung der dafür notwendigen Daten.

| Offener Punkt | Empfehlung | Benötigt spätestens |
|---|---|---|
| Android-Version des Zielgeräts | `minSdk 33`, sofern das Gerät Android 13 oder neuer verwendet; `targetSdk` und `compileSdk` auf die dann geprüfte stabile Version | Phase 0 |
| Exakte Download-URLs und Dateirevisionen | Vier manuell geprüfte HTTPS-Quellen; keine URL-Erfindung | Phase 0, verbindlich vor Phase 3 |
| Prüfsummen | SHA-256 übernehmen, wenn vertrauenswürdig verfügbar; ansonsten fehlende Integritätsquelle ausdrücklich dokumentieren | Phase 0 |
| Modelllizenzen und Nutzungsrechte | Pro Quelle prüfen und verlinken | Phase 0 |
| CPU-/ABI-Umfang | MVP nur CPU und `arm64-v8a`; weitere Backends separat | Phase 0 |
| `llama.cpp`-Version | Offiziellen, geprüften Commit pinnen statt einen Fork zu verwenden | Phase 0 |
| Sicherheitsreserve für Downloads | Nach erster Speicher- und Fehleranalyse als dokumentierter Wert festlegen | Phase 3 |
| Modellspezifische Kontextlimits | Durch reale Messungen bestimmen; 4.096 nicht für alle garantieren | Phase 0 und Phase 4 |
| Leistungsziele | Nach Basismessung festlegen; keine Token-Werte im Voraus versprechen | Phase 0 |
| Spracheingabe | Aus dem MVP entfernen; Mikrofon-Symbol ausblenden | Phase 1 |
| Verschlüsselung at Rest | Nicht Bestandteil des MVP; Sandbox und Geräteschutz klar kommunizieren | Vor Phase 6 |
| Portrait-only oder Rotation | Entscheidung vor UI-Tests; empfohlen ist zunächst funktionierende Rotation statt künstlicher Sperre | Phase 1 |
| Veröffentlichung | Separater Release-Schritt nach technischem und rechtlichem Review | Nach Phase 6 |

## 19. Empfohlener nächster Schritt nach Freigabe

Nach ausdrücklicher Freigabe dieses Plans wird ausschließlich **Phase 0 – Technischer Proof of Concept und Quellenprüfung** begonnen. Dafür müssen insbesondere das reale Zielgerät beziehungsweise dessen Android-Version und die geprüften Modellquellen verfügbar sein. Vor Abschluss und Abnahme von Phase 0 wird keine produktive App-Architektur implementiert.

**Implementierungsstatus:** Noch kein Android-/Kotlin-/Gradle-/Native-Code erstellt.  
**Nächste Aktion:** Auf Freigabe warten.

## 20. Offizielle technische Referenzen

Die folgenden Quellen belegen die gewählten Integrationsrichtungen. Sie enthalten keine projektspezifischen Modell-URLs und ersetzen keine Kompatibilitätsmessung.

- [llama.cpp – offizielles Repository](https://github.com/ggml-org/llama.cpp)
- [llama.cpp – offizielle Android-Dokumentation](https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md)
- [Android – User-Initiated Data Transfer](https://developer.android.com/develop/background-work/background-tasks/uidt)
- [Android – Auswahl von Hintergrund-Datenübertragungen](https://developer.android.com/develop/background-work/background-tasks/data-transfer-options)
- [Android – Änderungen und Grenzen von Foreground Services](https://developer.android.com/develop/background-work/services/fgs/changes)
- [Android – Hintergrundaufgaben und empfohlene Alternativen](https://developer.android.com/develop/background-work/background-tasks)

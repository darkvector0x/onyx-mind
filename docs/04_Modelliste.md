# Modelliste: Onyx Mind

## Verbindliche Start-Modellliste

Die Standard-Modellliste und die Modell-Auswahl enthalten ausschließlich die folgenden drei eindeutig definierten Modelle:

| Modell | Quantisierung | Ungefähre Größe | RAM-Bedarf | Empfehlung |
|---|---:|---:|---:|---|
| Qwen2.5-1.5B Instruct Abliterated | Q4_K_M | ca. 1 GB | ab 6 GB RAM | Standardmodell; schnell und für Einsteiger geeignet |
| Huihui-Qwen3-4B Instruct Abliterated | Q4_K_M | ca. 2–3 GB | ab 8 GB RAM | Guter Kompromiss aus Qualität und Geschwindigkeit |
| Qwen-SEA-LION-v4-4B VL Magic Decensored | Q4_K_M | ca. 2–4 GB | ab 8 GB RAM | Mehrsprachiges Modell mit Vision-Fähigkeit |

## Eindeutige Download-Quellen

| Modell | Hugging-Face-Repository | Exakter GGUF-Dateiname |
|---|---|---|
| Qwen2.5-1.5B Instruct Abliterated | `mradermacher/Qwen2.5-1.5B-Instruct-abliterated-GGUF` | `Qwen2.5-1.5B-Instruct-abliterated.Q4_K_M.gguf` |
| Huihui-Qwen3-4B Instruct Abliterated | `mradermacher/Huihui-Qwen3-4B-Instruct-2507-abliterated-GGUF` | `Huihui-Qwen3-4B-Instruct-2507-abliterated.Q4_K_M.gguf` |
| Qwen-SEA-LION-v4-4B VL Magic Decensored | `mradermacher/Qwen-SEA-LION-v4-4B-VL-Magic_decensored-GGUF` | `Qwen-SEA-LION-v4-4B-VL-Magic_decensored.Q4_K_M.gguf` |

Die im App-Manifest zusätzlich hinterlegten Revisionen, Bytegrößen und SHA-256-Prüfsummen bleiben unverändert.

## Entfernter Katalogeintrag

„Dolphin-Mistral-7B“ ist nicht eindeutig definiert und wurde vollständig aus der Standard-Modellliste, der Modell-Auswahl und dem gebündelten Download-Manifest entfernt. Es wird keine Variante ausgewählt und keine Download-Quelle angenommen.

## Regeln

- Standardmäßig ist Qwen2.5-1.5B Instruct Abliterated Q4_K_M als bevorzugtes Modell vorgesehen.
- Bei mindestens 8 GB RAM wird Huihui-Qwen3-4B Instruct Abliterated Q4_K_M als Empfehlung angezeigt.
- Nur Modelle mit eindeutig identifizierbarem Hugging-Face-Repository und exaktem GGUF-Dateinamen dürfen downloadbar sein.
- Es werden keine Modell-URLs, Revisionen, Dateinamen, Dateigrößen oder Prüfsummen erfunden.
- Ein nicht eindeutig definiertes Modell bleibt gesperrt und zeigt den Hinweis „Modell nicht eindeutig definiert“.
- Vor einem späteren Ladevorgang muss geprüft werden, ob ausreichend freier RAM vorhanden ist.
- Bei unzureichendem RAM erscheint eine klare Warnung.

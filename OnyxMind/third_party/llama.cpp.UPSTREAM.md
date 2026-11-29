# llama.cpp – gepinnter Upstream-Nachweis

- Offizielles Repository: https://github.com/ggml-org/llama.cpp
- Commit: `115deee8ecfbbacb1ab8a6137b62aac1f2f0724d`
- Commit-Datum: 2026-11-28T15:42:15Z
- Commit-Nachweis: https://github.com/ggml-org/llama.cpp/commit/115deee8ecfbbacb1ab8a6137b62aac1f2f0724d
- Vollständiges Quellarchiv: https://codeload.github.com/ggml-org/llama.cpp/tar.gz/115deee8ecfbbacb1ab8a6137b62aac1f2f0724d
- SHA-256 des abgerufenen Vollarchivs: `3c7251a24a787a3d1e0417237f3ba7068ba6a64d5a25557ff4f8a1388b4efcbd`
- Eingebundenes Core-Archiv: `llama.cpp-115deee8ecfbbacb1ab8a6137b62aac1f2f0724d-core.tar.gz`
- SHA-256 des Core-Archivs: `04fb290ab53a93fc02e62120cde558f1e60d96bef869732cf4cc3cf4877c25f3`
- Lizenz: MIT, siehe `../licenses/llama.cpp-LICENSE.txt` und die im Core-Archiv enthaltene `LICENSE`.

## Enthaltene Quellbereiche

Das Core-Archiv enthält unveränderte Dateien aus den folgenden Bereichen des oben genannten Commits:

- `CMakeLists.txt`, `LICENSE`, `cmake/`
- `ggml/`
- `include/`
- `src/`
- `vendor/CMakeLists.txt` sowie die vom Root-Build auch ohne `LLAMA_BUILD_COMMON` referenzierten Bereiche `hash`, `miniaudio`, `nlohmann`, `sheredom` und `stb`

Nicht enthalten sind Beispiel-Apps, Server, Tools, Tests, Modelle und die übrigen optionalen Upstream-Bereiche. Das Archiv wird beim CMake-Configure nach erfolgreicher SHA-256-Prüfung lokal entpackt. Es findet kein Build-Zeit-Download statt.

## Verifizierte Build-Referenz

Das Android-Beispiel desselben gepinnten Commits (`examples/llama.android/lib/build.gradle.kts`) nennt:

- NDK `29.0.13113456`
- CMake `3.31.6`

Onyx Mind verwendet diese dokumentierten Versionen, jedoch ein eigenes minimales CPU-Buildprofil ohne Beispiel-App, `llama-common`, Server, OpenSSL, KleidiAI, OpenMP, dynamische Backends oder GPU-/NPU-Backends.

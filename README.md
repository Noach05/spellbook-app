# Spellbook

A D&D (2024 rules) character manager that aims to be simpler than D&D Beyond's: character creation, level-up, spells,
battle, resting and inventory. Classes so far: wizard and cleric, levels 1 to 20.

| Folder | What |
| --- | --- |
| `android/` | Native app (Kotlin, Jetpack Compose). The main version. Works offline; only the import from D&D Beyond needs internet. See [android/README.md](android/README.md) |
| `pwa/` | The original web app (React, Vite, Material UI). Behind on features |
| `backend/` | Spring Boot REST API that serves the rules and stores characters, for the PWA |
| `rules/` | The rules as JSON, used by the app and the backend. See [rules/SCHEMA.md](rules/SCHEMA.md) |
| `tools/` | Importers and the source book tagger |
| `docs/` | API, character schema and version-by-version notes ([docs/HANDOVER.md](docs/HANDOVER.md)) |

## Run it
- **Android:** `cd android`, then `.\gradlew :core:test` for the tests (JDK 17+) and `.\gradlew :app:assembleDebug` for the APK (Android SDK).
- **Backend:** `cd backend`, then `mvn spring-boot:run` (JDK 21, port 8080). Start it from this folder: paths are relative.
- **PWA:** `cd pwa`, then `npm install` and `npm run dev`. Needs the backend. `npm test` runs the logic tests. `npm run build:pages` makes the version without a backend, which the pipeline puts on GitHub Pages.
- **Web version in Docker:** `docker compose up --build`, then http://localhost:8080.

Every push is tested, scanned and packaged by the pipeline: see [docs/CICD.md](docs/CICD.md).

## Rules content
Only SRD 5.2 content (`rules/srd/`) is in this repository. Content from books you own can go in `rules/expanded/`, which git
ignores: never commit it, and never share an APK that was built with it. Build with `.\gradlew :app:assembleDebug -PrulesPacks=srd`
for an APK you can share.

## Licence
The code is under the [MIT licence](LICENSE). That licence does not cover `rules/srd/`:

> This work includes material from the System Reference Document 5.2 (SRD 5.2) by Wizards of the Coast LLC, available at https://www.dndbeyond.com/srd. The SRD 5.2 is licensed under the Creative Commons Attribution 4.0 International License, available at https://creativecommons.org/licenses/by/4.0/legalcode.

The SRD text was converted to JSON and shortened or reworded in places.

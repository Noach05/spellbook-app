# Spellbook

A D&D (2024 rules) character manager that aims to be simpler than D&D Beyond's: character creation, level-up, spells,
battle, resting and inventory. Classes: barbarian, bard, cleric, druid, fighter, monk, paladin, rogue, sorcerer, warlock and wizard, levels 1 to 20.

| Folder | What |
| --- | --- |
| `android/` | Native app (Kotlin, Jetpack Compose). The main version. Works offline; only the import from D&D Beyond needs internet. See [android/README.md](android/README.md) |
| `pwa/` | Web version (React, Vite, Material UI) with the same rules logic and features, laid out for a computer screen and for phones. No import from D&D Beyond |
| `backend/` | Spring Boot REST API that serves the rules and stores characters, for the web version |
| `android/core`, `android/web-core` | The rules logic in Kotlin, and the same logic as JavaScript for `pwa/` |
| `rules/` | The rules as JSON, used by the app and the backend. See [rules/SCHEMA.md](rules/SCHEMA.md) |
| `tools/` | Importers and the source book tagger |
| `docs/` | API, character schema and version-by-version notes ([docs/HANDOVER.md](docs/HANDOVER.md)) |

## Run it
- **Android:** `cd android`, then `.\gradlew :core:test` for the tests (JDK 17+) and `.\gradlew :app:assembleDebug` for the APK (Android SDK).
- **Backend:** `cd backend`, then `mvn spring-boot:run` (JDK 21, port 8080). Start it from this folder: paths are relative.
- **Web version:** `cd pwa`, `npm install`, then `npm run core` (builds the rules logic; JDK 17+, again after a change in `android/core`) and `npm run dev` (needs the backend). `npm test` runs the tests. `npm run build:pages` makes the version without a backend, which the pipeline puts on GitHub Pages.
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

# CLAUDE.md: D&D Wizard Companion ("Spellbook")

Claude Code reads this file automatically at the start of every session.

## What this is
A character manager meant as a simpler replacement for D&D Beyond's, built by Noah (student, Windows 11, JetBrains user, Java background). The main version is the **native Android app** (Kotlin + Jetpack Compose). It started as a **PWA** (React/Vite/Material UI) with a Spring Boot backend; those still work but are behind on features. Scope so far: **wizard and cleric, levels 1 to 20**, 2024 rules.

## Layout
```
android/                  native app: core/ (pure Kotlin game logic + tests), app/ (Compose UI). See android/README.md
pwa/                      React 18 + Vite + MUI 6
  src/App.jsx             all screens: List, Create, LevelUp, Sheet, Inventory
  src/logic.js            pure game logic (currency, weights, normalizeChar). Tested.
backend/                  Spring Boot 3, run from this folder (paths are relative)
  src/main/java/app/      App.java (REST), RulesLoader.java (merges packs), CharacterStore.java, JdbcCharacterStore.java (H2)
  data/                   runtime character files / H2 db (git-ignored)
rules/                    shared by android/ and backend/
  SCHEMA.md               READ THIS: schema and templates for all rule files
  srd/                    SRD 5.2 content (distributable, CC-BY-4.0)
  expanded/               PRIVATE non-SRD content. Git-ignored. Never distribute or commit.
tools/                    import.mjs (compendium importer), tag_sources.mjs (source books), import_spells.py (old)
docs/                     HANDOVER.md (version-by-version notes), API.md, CHARACTER_SCHEMA.md, RESEARCH_HANDOVER.md, ANDROID_PREREQUISITES.md
```

## Commands
- Android: `cd android`, then `./gradlew :core:test` (JDK 17+) and `./gradlew :app:assembleDebug` (Android SDK). The default APK contains the private pack; use `-PrulesPacks=srd` for one to share.
- Backend: `cd backend && mvn spring-boot:run` (serves :8080). Maven uses `JAVA_HOME`, not the `java` on PATH; `java.version` in `pom.xml` is 21.
- PWA: `cd pwa && npm install && npm run dev` (Vite proxies `/api` to :8080). `npm test` runs the logic tests. `npm run build:pages` builds the version without a backend for GitHub Pages (SRD only, characters in localStorage).
- Import rules: `node tools/import.mjs "<CLI folder>"`, then `node tools/tag_sources.mjs "<CLI folder>"`.

## Architecture in brief
- **Data-driven rules.** The backend does no rules logic; the Android app bundles the same JSON at build time. `GET /api/rules` returns all packs merged (keys: `classes/<name>`, `spells/level-N`, `races`, `feats`, `backgrounds`, `skills`, `_packs`). Later pack replaces a record with the same `name`. Subclass files attach to their class by `class` field; subclass `id` is stored on characters, so never rename ids.
- **Features are described in JSON**, and the clients interpret these fields: `action` (Arcane Recovery button), `choice` (expertise, skills), `grant` (savant-style free spellbook spells: `initial` then `perNewSlotLevel`), `skillGrant`, `featGrant`, `hpPerLevel`. See SCHEMA.md.
- **Level-up** is a stepper computed from the rules: hp, racefeat (L1), skills (L1), feat, expertise, subclass, grant, spells, summary. Character creation makes a level 0 character and runs level-up 1..N.
- **Persistence** is behind `CharacterStore`; characters are JSON (`docs/CHARACTER_SCHEMA.md`, schema version 2). No derived values are stored. `normalizeChar` fills fields missing from older characters.
- **UI**: Material UI, DnD Beyond-like dark theme (primary `#d9482b`, Roboto Condensed headings, Poppins body). Abilities tab shows rules text only, no lore.

## Rules for working in this repo
1. Game rules logic belongs in pure functions with tests (`android/core`, or `pwa/src/logic.js`), not in UI code.
2. Add content through JSON files per SCHEMA.md, not hard-coded code, unless it needs a new mechanic.
3. **Licensing:** only SRD content may go in `rules/srd/`. Anything else goes in `rules/expanded/`. The SRD pack's `pack.json` carries the attribution shown in the UI. Do not commit expanded content.
4. Keep rules text short and in-the-moment for the player; no lore.
5. Update `docs/HANDOVER.md` (and the other docs) when behaviour or schema changes.
6. Keep the Windows-friendly workflow: no shell-specific scripts without a note.

## Known gaps
See the last sections of `docs/HANDOVER.md`. Records with `"unverified": true` still have paraphrased text.

## Working with Noah
- He decides scope; ask before large restructures. He likes concise explanations, plain wording, and a clear list of what changed.
- He tests locally and reports back, so say how to verify each change.
- He tracks work as cards tagged logic or design. Design-only cards wait for the Android UI.

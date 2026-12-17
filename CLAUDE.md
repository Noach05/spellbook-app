# CLAUDE.md: D&D Wizard Companion ("Spellbook")

Claude Code reads this file automatically at the start of every session.

## What this is
A character manager meant as a simpler replacement for D&D Beyond's, built by Noah (student, Windows 11, JetBrains user, Java background). The main version is the **native Android app** (Kotlin + Jetpack Compose). The **web version** (`pwa/`, React/Vite/Material UI) has the same features except the D&D Beyond import, and runs on the same Kotlin rules logic compiled to JavaScript. It works without a backend (GitHub Pages) or with the Spring Boot one. Scope so far: **every 2024 class except the ranger, levels 1 to 20**.

## Layout
```
android/                  native app: core/ (pure Kotlin game logic + tests), web-core/ (core as JavaScript + the facade for pwa/), app/ (Compose UI). See android/README.md
pwa/                      React 18 + Vite + MUI 6
  core/                   built by `npm run core` from android/core (git-ignored)
  src/App.jsx             state, routes (#/character/<id>/<tab>), top bar; api.js (backend or browser storage), theme.js, ui.jsx, Dice.jsx
  src/sheet/, homebrew/   the character sheet and the homebrew builder; Characters, Create, LevelUp .jsx
backend/                  Spring Boot 3, run from this folder (paths are relative)
  src/main/java/app/      App.java (REST), RulesLoader.java (merges packs), CharacterStore.java, JdbcCharacterStore.java (H2)
  data/                   runtime character files / H2 db (git-ignored)
rules/                    shared by android/ and backend/
  SCHEMA.md               READ THIS: schema and templates for all rule files
  srd/                    SRD 5.2 content (distributable, CC-BY-4.0)
  expanded/               PRIVATE non-SRD content. Git-ignored. Never distribute or commit.
tools/                    import.mjs (compendium importer), fix_spell_lists.mjs, import_classes.mjs with mechanics/ (class texts and mechanics), tag_sources.mjs (source books), render_icon.mjs, import_spells.py (old)
docs/                     HANDOVER.md (version-by-version notes), API.md, CHARACTER_SCHEMA.md, RESEARCH_HANDOVER.md, ANDROID_PREREQUISITES.md
```

## Commands
- Android: `cd android`, then `./gradlew :core:test` (JDK 17+) and `./gradlew :app:assembleDebug` (Android SDK). `./gradlew :app:assembleRelease` makes the APK for the own group. Both contain the private pack: never publish them; use `-PrulesPacks=srd` for one that anyone can have.
- Backend: `cd backend && mvn spring-boot:run` (serves :8080). Maven uses `JAVA_HOME`, not the `java` on PATH; `java.version` in `pom.xml` is 21.
- PWA: `cd pwa && npm install && npm run core && npm run dev` (Vite proxies `/api` to :8080). `npm run core` needs a JDK; run it again after a change in `android/core` or `android/web-core`. `npm test` runs the tests. `npm run build:pages` builds the version without a backend for GitHub Pages (SRD only, characters in localStorage).
- Import rules, in this order and each with `"<CLI folder>"`: `node tools/import.mjs`, `fix_spell_lists.mjs`, `import_classes.mjs`, `tag_sources.mjs`. Class and subclass files come from `tools/mechanics` (SRD) and `rules/expanded/mechanics` (private): change those, not the JSON.

## Architecture in brief
- **Data-driven rules.** The backend does no rules logic; the Android app bundles the same JSON at build time. `GET /api/rules` returns all packs merged (keys: `classes/<name>`, `spells/level-N`, `races`, `feats`, `backgrounds`, `skills`, `_packs`). Later pack replaces a record with the same `name`. Subclass files attach to their class by `class` field; subclass `id` is stored on characters, so never rename ids.
- **Features are described in JSON**, and the clients interpret these fields: `action` (Arcane Recovery button), `choice` (expertise, skills), `grant` (savant-style free spellbook spells: `initial` then `perNewSlotLevel`), `skillGrant`, `featGrant`, `hpPerLevel`. See SCHEMA.md.
- **Level-up** is a stepper computed from the rules: hp, racefeat (L1), skills (L1), feat, expertise, subclass, options, picks (invocations, Weapon Mastery...), grant, spells, summary. Character creation makes a level 0 character and runs level-up 1..N.
- **Persistence** is behind `CharacterStore`; characters are JSON (`docs/CHARACTER_SCHEMA.md`, schema version 2). No derived values are stored. Defaults in `Character.kt` fill fields missing from older characters. The web version keeps homebrew, portraits and settings in the browser, also with the backend.
- **UI**: same look on Android and web: dark (worn leather) and parchment themes, serif headings, ornate frames. The web version uses columns on a wide screen and tabs on a phone. Abilities tab shows rules text only, no lore.

## Rules for working in this repo
1. Game rules logic belongs in pure functions with tests (`android/core`), not in UI code. The web version reaches it through the facade in `android/web-core` (plain JSON in and out); never copy rules into `pwa/`. A feature in the app means a change in both `android/app` and `pwa/src`.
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

# Checklist before starting the Android app

> Old: this was the checklist before the Android app existed. Since v0.18 the rules logic lives in `android/core` and the web version uses that.

**Principle:** anything that defines *data or rules* should be settled in the PWA first, because it is cheap to change there and the Android app will re-implement it in Kotlin. Anything that is *only UI* should wait for Compose, because it will be rebuilt anyway.

## A. Done
- [x] Rules split into SRD / expanded packs with a documented schema (`rules/SCHEMA.md`)
- [x] Spell import script (`tools/import_spells.py`), tested against your 17 spell files; `tools/import.mjs` (Node) imports spells, feats, backgrounds, species and items
- [x] **Inventory** (items, quantity, weight, equipped, carrying capacity) and **currency** (pp/gp/ep/sp/cp: gain, pay with automatic change, convert, tidy)
- [x] **Race and origin feats work**: Skillful, Keen Senses, Versatile (choose an origin feat), Dwarven Toughness (+1 HP per level), Skilled (choose 3 skills)
- [x] Pure game logic in `pwa/src/logic.js` with unit tests (`npm test`). These tests are the spec for the Kotlin port.
- [x] Character data schema v2 with `normalizeChar` migration, documented in `docs/CHARACTER_SCHEMA.md`
- [x] REST API written down in `docs/API.md`

## B. Needs you
- [ ] **Play through the PWA once**: create a level 1 and a level 3 character, level one up to 4, cast spells, use Arcane Recovery, pay with coins, add items, delete a character. Report anything odd before it gets copied into Kotlin.
- [ ] **Verify the SRD split** (and the attribution wording) against the official SRD 5.2. Move anything that is not in the SRD to `expanded/`.
- [ ] **Send sample markdown files** for classes, races, feats, backgrounds and equipment so the import script can cover them. Spells are done; the other types are blocked on samples. (This is the "content to JSON" card.)
- [ ] **Save 2 or 3 golden characters** (for example a level 1 creation, a level 3 Evoker, a level 4 with a feat) by copying files from `backend/data/characters/` into `docs/golden/`. The Kotlin version must load them and show the same numbers.
- [x] **Put the project in git** (`rules/expanded/` is git-ignored).
- [ ] **Android setup** (project exists in `android/`; SDK via `android/tools/install-sdk.ps1` or Android Studio): install Android Studio, create an emulator, enable USB debugging on your phone, and get a Compose hello world running on it.
- [ ] **Distribution decision**: sideload for yourself, or Play Store (12 testers for 14 days on a new personal account). Check whether the free limited-distribution account is live.

## C. Recommended before or during the port
- [ ] **Magic Initiate does not work yet.** The Sage and Acolyte backgrounds give it, and it needs spell choices (2 cantrips, 1 level 1 spell). Either build it in the PWA first or carry it as a known gap.
- [ ] **Rules for level 5 and up.** The "free spell when you reach a new slot level" logic at levels 5, 7, 9 is written but untested because the data stops at level 4. Add at least level 5 and 6 (slots, cantrips, features) to exercise it.
- [ ] **Move more logic out of the React components** into `logic.js` as you go (level-up HP, skill bonuses, Arcane Recovery budget, savant grant count). Each function moved gets a test, and each test becomes a Kotlin test.
- [ ] **Offline and sync decision**: first Android version stores characters locally and loads rules from the backend (or a bundled copy). Sync comes later.

## D. Deliberately postponed (UI only, redo in Compose)
- Home button: the header title already goes home, and a proper navigation bar will exist in Compose.
- Stylisation: write the design tokens down instead (primary `#d9482b`, background `#181818`, paper `#242424`, Poppins and Roboto Condensed) and apply them in a Compose Material 3 theme.
- Polish of the inventory and currency screens.

## E. First Android steps (from the research document)
1. Hello world on a real phone.
2. Character list screen loading from the existing backend.
3. Port `logic.js` and its tests to a plain Kotlin module.
4. Local storage so characters work offline.
5. Revisit sync and distribution.

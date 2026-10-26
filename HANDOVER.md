# Handover: D&D Wizard Companion (prototype v0.1)

## Goal
Replacement for D&D Beyond's character manager: simpler, PWA (web + phone), Java backend. Scope for now: **Wizard only, Evocation only, levels 1-4**. Designs: Figma "Android Compact" frames (character sheet with AC/HP/initiative hero + 6 ability tiles; level-up banner; spell table modal; spell card with Cast; spell list rows).

## Decisions
- **Frontend: React + Vite.** Clear-cut choice: largest ecosystem, plain PWA support (manifest + service worker), easy later wrap with Capacitor if store apps are wanted. Alternatives (Svelte, Vue) are fine but give no real advantage here, so no question was asked.
- **Backend: Spring Boot 3 / Java 21**, REST under `/api`. Rules and characters are plain JSON, so the backend is thin.
- **Rules ruleset = 2024 PHB assumed** (subclass at level 3, feat at 4, Scholar at 2). Spell/feature text is *paraphrased by the AI from memory*, and spell lists are partial. **Verify against the book before relying on it.**
- **Rules storage:** JSON (not markdown) in `backend/rules/`: `classes/<class>.json` (one per class), `races.json`, `feats.json`, `spells/level-N.json`. `GET /api/rules` returns all of them keyed by path (`classes/wizard`, `spells/level-1`...). Add a class by dropping a file in; the frontend still hardcodes `classes/wizard` (see TODO).
- **Persistence:** `CharacterStore` interface; `FileCharacterStore` writes `backend/data/characters/<uuid>.json`. To move to a DB implement the interface and change one line in `App.java`.
- **Level-up flow** (`LevelUp` in `App.jsx`): HP roll -> feat (if `asiLevels`) -> subclass (if `subclassLevel`) -> spells -> summary (also lists automatic features/slots). Steps are computed from the rules file and skipped when not applicable. Class-feature-choice step is not implemented (Wizard has none at 1-4; add a `classChoices` map to the class JSON and a step).
- **Creator** reuses level-up: creates a level-0 character (name, race, standard array) then runs level-up 1..N (N = 1 or 3). Saves after every level.
- **Abilities tab** merges race traits, class features, subclass features and feats; shows only `name`, optional `uses`, and a short action-relevant `text` (no lore).

## Not done / known gaps
- **Nothing has been compiled or run** (sandbox had no network). Expect small build fixes. Run: `cd backend && mvn spring-boot:run`; `cd frontend && npm i && npm run dev`.
- No PWA icons (manifest `icons` empty, required for installability); service worker is a minimal shell cache.
- Prepared-spell selection (only spellbook + slot tracking exist), "Cast" button/spell card art, spell-table modal, concentration, skills/saves/proficiencies, equipment, backgrounds, multi-class, racial ASI/HP bonuses (e.g. Dwarven Toughness), rulesets beyond Wizard, auth.
- Race choice effects (extra skills/feats from Human) are text only, not applied.
- Visuals only loosely follow Figma (no character portrait, fonts: Poppins, dark theme).

## Next steps
1. Build and fix; add icons. 2. Prepared spells + Cast card. 3. Generalise `classes/wizard` hardcoding to the character's class. 4. Fill rules data from the books (levels 1-20). 5. DB `CharacterStore`.

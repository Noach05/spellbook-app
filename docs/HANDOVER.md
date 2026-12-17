# Handover: D&D Wizard Companion (prototype v0.20)

> The project was moved into this repository after v0.13: `backend/rules/` became `rules/`, `frontend/` became `pwa/`, and this file moved to `docs/`.
> Notes for v0.13 and older use the old paths.

## Goal
Replacement for D&D Beyond's character manager: simpler, PWA (web + phone), Java backend. Scope for now: **Wizard only, Evocation only, levels 1-4**. Designs: Figma "Android Compact" frames (character sheet with AC/HP/initiative hero + 6 ability tiles; level-up banner; spell table modal; spell card with Cast; spell list rows).

## Decisions
- **Frontend: React + Vite + Material UI (v0.2, user request; dark theme in `App.jsx`).** Clear-cut choice: largest ecosystem, plain PWA support (manifest + service worker), easy later wrap with Capacitor if store apps are wanted. Alternatives (Svelte, Vue) are fine but give no real advantage here, so no question was asked.
- **Backend: Spring Boot 3 / Java 21**, REST under `/api`. Rules and characters are plain JSON, so the backend is thin.
- **Rules ruleset = 2024 PHB assumed** (subclass at level 3, feat at 4, Scholar at 2). Spell/feature text is *paraphrased by the AI from memory*, and spell lists are partial. **Verify against the book before relying on it.**
- **Rules storage:** JSON (not markdown) in `backend/rules/`: `classes/<class>.json` (one per class), `races.json`, `feats.json`, `spells/level-N.json`. `GET /api/rules` returns all of them keyed by path (`classes/wizard`, `spells/level-1`...). Add a class by dropping a file in; the frontend still hardcodes `classes/wizard` (see TODO).
- **Persistence:** `CharacterStore` interface; `FileCharacterStore` writes `backend/data/characters/<uuid>.json`. To move to a DB implement the interface and change one line in `App.java`.
- **Level-up flow** (`LevelUp` in `App.jsx`): HP roll -> feat (if `asiLevels`) -> subclass (if `subclassLevel`) -> spells -> summary (also lists automatic features/slots). Steps are computed from the rules file and skipped when not applicable. Class-feature-choice step is not implemented (Wizard has none at 1-4; add a `classChoices` map to the class JSON and a step).
- **Creator** reuses level-up: creates a level-0 character (name, race, standard array) then runs level-up 1..N (N = 1 or 3). Saves after every level.
- **Abilities tab** merges race traits, class features, subclass features and feats; shows only `name`, optional `uses`, and a short action-relevant `text` (no lore).

## v0.2 changes
- **Spells:** 19 user-supplied 2024 PHB markdown files converted by script to `rules/spells/level-0..3.json` (Wizard-list only: Animal Friendship and Command were skipped). Schema: name, level, school, ritual, time, range, components, duration, concentration, text, higher, classes[]. Entries with `"unverified": true` are old hand-written v0.1 fillers (no components/higher text), kept so levels 2-4 have enough spells; replace them when real files arrive. Level-up/spell lists filter by `classes` containing the class name.
- **Prepared spells + Cast card:** `prepared` array on the character; limit from `prepared` map in class JSON. Spells tab has a prepare dialog; tapping a spell opens a card with slot-level picker, ritual option, Cast (spends slot).
- **Generalised class:** characters carry `class`; sheet/level-up read `classes/<class>.json` (`spellAbility`, `prepared`, `slots`...). Creator has a class dropdown (only Wizard exists).
- **DB store:** `JdbcCharacterStore` (H2 file DB). `store=file|db` in `application.properties`. Characters are JSON in one clob column.
- **PWA icons** added (generated placeholders).

## v0.3 changes
- **Look:** DnD Beyond-style charcoal panels, red accent `#d9482b`, Roboto Condensed uppercase headings, section dividers, bordered ability tiles (theme at top of `App.jsx`; font link in `index.html`).
- **Spells tab grouped by level** (header shows slots left); level-up spell pickers also grouped.
- **Arcane Recovery:** feature has `"action":"arcaneRecovery"` in class JSON; Abilities-tab button opens a slot-recovery dialog (budget ceil(level/2), max 5th level); once per long rest via `featureUses`.
- **Savant abstraction (v0.5):** a subclass feature may carry `"grant":{"type":"spellbook","school":"Evocation","initial":2,"perNewSlotLevel":1}`. `initial` free spells are picked in a level-up "grant" step at the level the feature is gained; after that `perNewSlotLevel` more are granted whenever a level reaches a new spell slot level (computed by comparing `slots[lvl]` and `slots[lvl-1]` lengths; 5, 7, 9... for a full caster). Spell level is capped at the highest slot level; the count is capped by available spells in the data. Other wizard subclasses (Abjurer, Diviner, Illusionist) only need their own subclass entry with the same grant using their school. **The 5+ behaviour is untested because the data stops at level 4 (`maxLevel`).** Copy cost halving in the scroll dialog uses the same `school`.
- **HP:** roll for me / average / enter your own roll; CON modifier added every level; a CON increase (feat) is applied retroactively to all levels.
- **Stats:** standard array, 4d6-drop-lowest rolled for you, or your own six rolls; then assign to abilities.

## v0.4 changes
- **Skills/saves/expertise:** `rules/skills.json`; class JSON has `saveProficiencies`, `skillChoices`; a feature with `"choice":{"type":"expertise",...}` (Scholar) adds an expertise step at level-up. Stats tab shows saves and all 18 skills (proficiency marks and bonuses). Races may carry `skillGrant` on a trait (Human Skillful, Elf Keen Senses).
- **Backgrounds:** `rules/backgrounds.json` (5 only, 2024 style: ability options, origin feat, 2 skills; paraphrased from memory, VERIFY). Creator applies +2/+1 or +1/+1/+1, adds skills and origin feat. Feats with `"origin":true` are excluded from level-up feat choices. Origin-feat spell/skill choices (Magic Initiate, Skilled) not modelled.
- **Delete characters:** Delete button + confirm dialog on the character list (`DELETE /api/characters/{id}`).
- **Learn spells from scrolls/books:** Spells tab dialog; cost 2 h and 50 gp per spell level, halved for schools matching a subclass `grant` (Evocation Savant). No gold tracking yet. Gated by `"spellbook": true` in class JSON.
- Characters made before v0.4 lack `skills`/`background`; delete them (the Scholar expertise step cannot complete without skills).

- **v0.6:** ability assignment dropdowns swap values when you pick one already used (`assign` in `Create`; state `as` is always a permutation of pool indexes, so duplicates cannot occur; duplicate rolled values are matched by value).

## v0.7 changes: rule packs (SRD / expanded)
- Rules now live in packs under `backend/rules/`: `srd/` (distributable, CC-BY-4.0, shows attribution on the character list) and `expanded/` (private, git-ignored, never distribute). Folders per pack: `class`, `subclass`, `spells`, `races`, `feats`, `backgrounds`, `skills`, plus `pack.json`. Full schema and templates: `backend/rules/SCHEMA.md`.
- `RulesLoader` (Java) merges the packs listed in `rules.packs` (default `srd,expanded`; set `srd` for an SRD-only build) and serves the same keys as before (`classes/wizard`, `spells/level-N`, `races`...) plus `_packs`, so the frontend barely changed. Every record gets a `pack` field; a later pack replaces a record with the same name.
- Subclasses are now separate files (`subclass/wizard-evocation.json`, `id` stays `evocation`) and attach to their class at load time, so other subclasses are just new files.
- Split done: Expanded has Blade Ward, Cloud of Daggers, Knock, Lucky, Resilient and the Noble background. Everything else is in SRD. **This split is from memory and from the SRD labels on the user's spell files; verify against the official SRD 5.2** (also: SRD record texts marked `unverified`).
- `tools/import_spells.py` converts markdown spell files into a pack (tested: reproduces the 17 existing spells exactly).
- Frontend: Expanded chip on non-SRD spells, subclass picker shows the subclass `name`, SRD attribution footer on the list. Old `backend/rules/{classes,spells,*.json}` must be deleted (the loader ignores them).
- Not compiled by the agent. The loader logic is untested in Java.

## v0.8 changes
- **Inventory + currency** (new "Items" tab): `frontend/src/logic.js` holds the pure logic (pay with change, convert, tidy, weights, `normalizeChar`), tested with `npm test` (node test runner, 10 tests). Characters now have `inventory`, `currency`, `schemaVersion: 2`; old characters are normalised on load.
- **Race/origin feats function:** Versatile (`featGrant`), Dwarven Toughness (`hpPerLevel`), Skilled (feat `choice` of type `skills`), plus existing Skillful/Keen Senses (`skillGrant`). Level 1 has new "racefeat" and extended "skills" steps. **Magic Initiate spell choices are still not implemented.**
- Docs: `docs/ANDROID_PREREQUISITES.md` (checklist), `docs/CHARACTER_SCHEMA.md`, `docs/API.md`.
- Coin facts used: 1 gp = 10 sp = 100 cp, 1 ep = 5 sp, 1 pp = 10 gp, 50 coins = 1 lb (SRD 5.2 coin table, checked via web search). Carry capacity = 15 x STR (from memory, VERIFY). Change is never given in electrum.

## Not done / known gaps
- Never compiled or run (sandbox has no network); MUI and Spring changes are untested. Run: `cd backend && mvn spring-boot:run`; `cd frontend && npm i && npm run dev`. Java 17+ is fine (set `java.version` in pom).
- **Rules data for levels 5-20 not filled in**: needs source material (user can supply markdown like the spells). Prototype max level is 4 (`maxLevel`).
- Not built: spell-table modal from Figma, skills/saves/proficiencies, equipment, backgrounds, multiclass, racial HP bonuses, class-feature-choice step, auth, Evocation Savant free spells, remaining spells in the book.
- Old v0.1 characters lack `class`/`prepared`; code falls back to wizard / empty.

## Next steps
1. Build and fix. 2. Supply/convert remaining spells and levels 5-20 (reuse conversion approach: parse markdown -> JSON). 3. Figma spell table modal and portrait. 4. Skills, saves, equipment. 5. Class-choice step; second class to prove generalisation.

## v0.9 changes: native Android app (`android/`)
- **Kotlin + Jetpack Compose**, two Gradle modules (details and commands in `android/README.md`):
  - `core/`: plain Kotlin, no Android dependencies (Kotlin Multiplatform stays possible). Port of `logic.js` (currency, weights, `normalizeChar`), a Kotlin port of `RulesLoader.java`, the character schema v2 (`Character`, same JSON field names, e.g. `"class"`), and logic that was inside React components before: creator ability assignment and background bonus, the whole level-up step computation (`LevelUpInfo`), sheet values (`SheetInfo`: AC, saves, skills, DC, slots, cast levels, Arcane Recovery budget, copy cost). 47 JVM tests: `CurrencyTest` is a 1:1 port of `logic.test.js`, plus loader, creation, a level 1 to 4 play-through, and a golden-character sheet test.
  - `app/`: Compose screens matching the PWA: List (delete with confirm, SRD attribution, storage setting), Create, LevelUp, Sheet tabs Stats / Abilities / Spells / Items with the cast, prepare, copy-spell, Arcane Recovery, coin and add-item dialogs. Dark theme with the design tokens (primary `#d9482b`).
- **Storage:** default "on this phone" (JSON files in app storage, rules bundled from `backend/rules` at build time by the `copyRules` task, packs set by `rulesPacks` in `android/gradle.properties`). Optional "backend server" mode uses the existing REST API.
- **Licensing:** the default APK bundles `expanded` (private). Build with `rulesPacks=srd` before sharing an APK.
- The repo had v0.7 files; the v0.8 changes zip was applied first (the Android logic and tests need its race/feat data).
- `android/tools/install-sdk.ps1` installs the Android SDK without Android Studio.
- **Wizard levels 1-20** (`srd/class/wizard.json`, `maxLevel` 20): cantrips, prepared counts, slots up to 9th level, spellbook +2 per level, feats at 4/8/12/16/19 (19 = Epic Boon; Boon of Fate and Boon of Spell Recall added to SRD feats, their +1 ability is not applied). New class features: Memorize Spell (5, text only), Spell Mastery (18) and Signature Spells (20) via a new `spellChoice` level-up step. **Table and texts written from memory, marked `unverified`: check against the SRD 5.2.**
- **Evoker 6/10/14** (Sculpt Spells, Empowered Evocation, Overchannel with a Use button) and **Diviner** in `expanded/subclass/wizard-divination.json` (not in the SRD): Divination Savant (same grant mechanic), Portent (roll and spend d20s on the Abilities tab), Expert Divination (refunds a lower slot automatically when you cast a Divination spell with a 2+ slot), The Third Eye (once per short rest), Greater Portent (3 dice).
- New mechanics, Android only: `spellChoice`, `limit` (short/long rest Use button), `dice`/`portent`, `expertDivination`, Short rest button, `repeatable` feats (other feats are offered only once). Character fields `featureSpells` and `portent`. See SCHEMA.md and CHARACTER_SCHEMA.md. The PWA ignores them (it can still level to 20).
- **Dark theme fix:** text outside a Material `Surface` was black (unreadable on the dark background). `SpellbookTheme` now wraps the app in a root `Surface` with white content colour; the app is always dark regardless of the phone setting.
- **Ritual Adept:** new feature field `ritualCasting: "spellbook"` (only on the wizard's Ritual Adept). The Spells tab lists unprepared ritual spells from the spellbook under "Rituals"; their cast card has only "Cast as ritual" (no slot). Classes without this field get no such list, so future classes (cleric, druid) only ritual-cast prepared spells.
- **Feat and trait audit** (all of them checked; Android unless noted):
  - **Limited uses with counters:** `limit` + `count` ("pb" or a number) on features and feats, spent uses in the new `featureCounts` field. Lucky (PB luck points / long rest), Stonecunning (PB / long rest), Boon of Fate (short rest), Boon of Spell Recall (long rest). The Abilities tab shows dots with Use / Undo.
  - **Feat step:** origin feats (Alert, Lucky, Skilled, Magic Initiate, Savage Attacker) are now offered at feat levels too, as in the 2024 rules (PWA too). Skilled is repeatable and asks for its 3 skills whenever it is taken (before: only at level 1). Removed the duplicate generic "Magic Initiate" feat. Alert and Lucky are now origin feats.
  - **ASI:** two +1s (same ability twice = +2), max 20. Before, only +2 to one ability.
  - **Alert:** proficiency bonus added to Initiative. **Resilient:** +1 to a chosen ability and that save's proficiency (new field `saveProficiencies`). **Epic boons:** their +1 (max 30) is now applied.
  - **Magic Initiate (Wizard/Cleric):** new spell step: 2 cantrips and a level 1 spell from that class list (`spellChoice` with `list`), always prepared, castable once per long rest without a slot. There are no Cleric spells in the data yet, so the Cleric version has nothing to pick. Characters made before this keep the feat without spells. The spells use your class DC (the INT/WIS/CHA choice is not modelled).
  - **Heroic Inspiration:** new `heroicInspiration` field with a toggle on the Stats tab; Humans (Resourceful) get it back on a long rest.
  - Text-only (nothing to automate): Savage Attacker, Darkvision, Fey Ancestry, Trance, Dwarven Resilience, Potent Cantrip, Sculpt Spells, Empowered Evocation, Memorize Spell (the prepare dialog can be used any time).
  - **Elven Lineage** (`srd/races/races.json`, `lineage` on the trait, character field `lineage`): Drow / High Elf / Wood Elf picked in a new level-up step at level 1. Cantrip at 1, spells at 3 and 5, always prepared, the levelled ones free once per long rest (cast card button labelled with the lineage). Wood Elf speed 35 (Speed is now on the Stats tab). Elves saved before this get a picker on the Abilities tab and a lineage step at their next level-up. Not modelled: the INT/WIS/CHA choice for these spells, the High Elf cantrip swap. Six spells added to `srd/spells` for this (Dancing Lights, Druidcraft, Faerie Fire, Longstrider, Darkness, Pass without Trace), written from memory and marked `unverified`. Dancing Lights, Longstrider and Darkness are also on the Wizard list.
  - **Not done:** hit dice for short rests are not tracked.

## v0.10 changes: PHB 2024 import, items, settings, look
- **Importer:** `tools/import.mjs` (Node, no Python needed; see SCHEMA.md). Run on Noah's Obsidian vault (`<vault>/3-Mechanics/CLI`, PHB 2024 only): 391 spells (levels 0-9, all classes; 339 SRD, 52 expanded), 56 feats (fighting-style feats skipped: no class has Fighting Style), 11 backgrounds, 7 species (Dragonborn, Gnome, Orc, Tiefling in SRD; Aasimar, Goliath, Halfling expanded), 214 mundane items. The old hand-written spells were replaced by the imported text. The split follows the vault's "Available in the SRD" marker, which is conservative: it calls Criminal, Sage, Soldier, Goliath and Halfling "Free Rules" only (existing records were not moved). **Check against SRD 5.2.**
- Hand edits after the import (kept on re-import): Tiefling Fiendish Legacy and Gnomish Lineage use the `lineage` mechanic (Forest Gnome's Speak with Animals is PB per long rest in the rules, the app gives one free cast), Aasimar Healing Hands 1 per long rest, Tough `hpPerLevel` 2, new Magic Initiate (Druid) for the Guide background. Not modelled: Dragonborn ancestry and Goliath giant choice (text only), traits that start at level 3 or 5 show from level 1, tool proficiencies.
- **Feats:** ability prerequisites (Grappler: STR or DEX 13) are enforced; the long list clamps descriptions to 3 lines.
- **Items:** `items/items.json` and `Rules.items`. The add-item dialog searches the PHB list (fills weight, can pay the price). Equipped armour and shield set AC; the Stats tab says where AC comes from. Mage Armor is not applied.
- **Portent:** "Enter my rolls" next to "Roll for me".
- **Settings** (list screen): theme Dark / Parchment / Like phone; content SRD + expanded / SRD only (LOCAL loads only the srd pack, SERVER filters with `Rules.onlyPacks`); storage.
- **Look:** `ThemeState` palettes (dark tome, light parchment); colours are getters, so the theme switches live. Serif headings (system serif), stat-block section titles with a tapering red rule, gold-trimmed cut-corner ability tiles, red-brown top bar in parchment mode. Spell rows put casting time and range on a second line (a long ritual casting time squeezed the name to two letters a line).

## v0.11 changes: effects, battle, dice, subclasses, proficiency
- **Vault check.** The wizard 1-20 table (cantrips, prepared, slots), hit die, saves, skills and feature texts match the PHB 2024 in the vault: `unverified` removed from the wizard, Evoker and Diviner. Fixed: Third Eye (also See Invisibility), Potent Cantrip text, Boon of Fate (recharges on Initiative too), Boon of Spell Recall (d4 slot refund, `action: spellRecall`), Human size wording. Backgrounds (abilities, feat, skills), species (speed, size, trait names) and feats (origin, repeatable) were compared by script: all match. Magic Initiate is repeatable in the rules (one record per list here).
- **New subclasses** (PHB 2024, expanded): Abjurer (`abjuration`: savant, Arcane Ward with HP tracking, Projected Ward, Spell Breaker always-prepared Counterspell/Dispel Magic, Spell Resistance) and Illusionist (`illusion`: savant, Improved Illusions +60 ft range and Minor Illusion, Phantasmal Creatures free once per long rest, Illusory Self 1/short rest, Illusory Reality).
- **Items:** importer reads `weaponType`/`armorType` from tags; `--magic` imports magic items (DMG 2024 from the vault: 692 records, rarity, attunement, `acBonus`/`saveBonus` for Ring/Cloak of Protection, +N shields, etc.).
- **Proficiency:** class `weapons`/`armor`, feat `proficiencies` (Lightly Armored...). Equipping something untrained asks first; untrained armour gives Disadvantage on STR/DEX tests and the cast dialog warns you can't cast. Weapon attacks add PB only when trained.
- **Attunement:** items needing it have an Attune button (max 3). Bonuses count when equipped and attuned.
- **Effects tab:** all 2024 conditions (Exhaustion with levels), spell effects (Mage Armor, Shield, Shield of Faith, Bless, Bane, Haste, Slow, Longstrider, Barkskin, Blur, Invisibility, Greater Invisibility, Mirror Image, Heroism) and Dodge, from `conditions/conditions.json`. AC, saves, checks, initiative, speed and the Battle tab use them. Concentration is tracked; casting a concentration spell replaces the old one and ends its effect; Haste ending applies Lethargy (Incapacitated, Speed 0 until the end of your next turn). Mage Armor ends when you equip body armour. "End all spell effects" button.
- **Battle tab:** movement used, Action(s)/Bonus Action/Reaction chips, Next turn reset (counts down timed effects). Haste: 2 actions and double speed. Slow (2024 rule): an action *or* a Bonus Action, no Reactions. Incapacitated (Stunned, Paralyzed...): everything disabled, save buttons only. Lists of Actions (weapons with attack/damage rolls, standard actions incl. Dash and Dodge, action spells, features), Bonus actions and Reactions (Opportunity Attack, readied action, reaction spells, features). Feature action types are guessed from their text.
- **Dice:** `Dice.kt` (parse "2d6 + 3", roll, d20 with advantage/disadvantage and Bless dice). Roll dialog with a tumbling animation. Tap saves, skills, ability tiles and Initiative to roll; the cast dialog rolls spell attacks and damage/healing (upcasting and cantrip scaling parsed from the spell text).
- **Spells:** prepared list sorted by level then name; level chips + search in level-up, prepare and learn lists (starts on the highest level); learning asks whether to pay the gold; Spell Sniper / Improved Illusions ranges shown as "120 feet + 60 feet (Spell Sniper)"; Boon of Spell Recall rolls the d4 when casting.
- **Long rest prompt:** after a long rest a dialog offers Portent (roll or enter), changing prepared spells, and reminds about cantrip and Spell Mastery swaps. Long rest also lowers Exhaustion by 1, ends spell effects and the Arcane Ward.
- **Stats tab:** portrait (photo picker, stored in app storage, not synced) and the Level up button at the top; active effects shown as tags.
- Not modelled: cantrip/Spell Mastery swap UI, Projected Ward, temporary HP (Heroism), Mirror Image duplicates, Extra Attack, magic weapon +N to hit, Light weapon nuances.

## v0.12 changes: damage, cleric, new look
- **Damage** (core `Damage.kt`, UI `HpDialogs.kt`): amount + type, several types per hit, optional halving first. Order: Resistance, Vulnerability, Arcane Ward, temporary HP, HP. Immunity wins; sources don't stack. Defences come from species, lineage, features, feats, active effects and equipped/attuned items, plus manual ones (`defences`). Dragonborn ancestry is now a lineage choice. Dropping to 0 HP turns on Unconscious; healing turns it into Prone.
- **Concentration**: damage taken while concentrating asks for the CON save (DC 10 or half, max 30), rolled in the app or at the table. War Caster gives Advantage. 0 HP ends it.
- **Dash adds base movement** (Noah's table rule): `SheetInfo.dashSpeed`. Feet added or removed (Longstrider, Exhaustion, heavy armour without the STR) count; Haste's doubling does not; Slow still halves and Speed 0 is 0. The 2024 rulebook text instead adds your Speed after all modifiers.
- **Spellcasting is class-independent**: `preparable`, `alwaysPrepared` (subclass spells), `spellDamage`. See "Spellcasting class" in SCHEMA.md. A new full caster is a class JSON plus subclass files.
- **Cleric 1-20** with Life (srd), Light, Trickery, War and Grave (expanded). Channel Divinity is one pool shared through `pool`.
- **Grave Domain is the official 2025 Unearthed Arcana playtest text**, not the printed Ravenloft: The Horrors Within version. That book is not in the vault. When Noah supplies it: replace `expanded/subclass/cleric-grave.json` (keep id `grave`), and add its backgrounds, feats and spells.
- Changeling (MPMM), and 12 older cleric spells (XGE, TCE, FRHoF) that were not reprinted in the 2024 PHB, in expanded. Importer options `--class` and `--new`.
- **Look** (`Ornate.kt`): own frame design (scooped corners, double line, diamond studs), drawn in code. `Button`/`OutlinedButton` in the ui package replace Material's: do not import those from material3. `MagicFx.kt`: casting and level-up animations.
- PWA (built, not tried in a browser): no longer assumes a spellbook, prepares from the class list and shows domain spells. Feature options, pools and typed damage are Android only.
- Not done: swapping a cantrip at level-up, Greater Divine Intervention's 2d4 long rests.

## v0.13 changes: death saves, rests, source books
- **Death saves** (core `Rest.kt`, UI `RestDialogs.kt`): shown under Hit points at 0 HP; Next turn asks for one. Rolled in the app or typed. Bless, Exhaustion, Beacon of Hope, Durable and Periapt of Wound Closure count. Damage at 0 HP is a failure, a crit two.
- **Death Ward** also stops "Killed without damage" (button in the damage dialog). Relentless Endurance and Boon of Recovery are offered when you drop to 0.
- **Short rest dialog**: Hit Dice (rolled or typed), Arcane Recovery, Memorize Spell, Chef, Inspiring Leader, Musician. The long rest dialog uses the same data-driven `restPrompt`. Rests need at least 1 HP. A long rest returns all Hit Dice (2024 rule).
- **Source books** replace the "SRD only" switch: every record has `source`, and Settings has a switch per book. Only the SRD is on at first; the first non-free book asks about ownership, once. Characters that use a book that is off show a warning.
- Besides the books Noah listed there are switches for FR:HoF, XGE14, TCE14 (imported cleric spells) and UA25 (the playtest Grave Domain). MM5.5 and R:HW are listed but empty.
- Books are an Android feature; the PWA still shows every loaded pack.

## v0.14 changes: Ravenloft: The Horrors Within, part 1
Entered by hand from Noah's own copy, in the private pack, tagged `R:HW`. Only the pages received so far: Grave Domain, 4 backgrounds, 4 species, 2 origin feats, 3 Dark Gifts.
- **Grave Domain** is now the printed version (same id `grave`); the playtest one is gone, so `UA25` is empty. Characters with it need the `R:HW` switch on.
- **Dark Gifts** are feats with `category: "Dark Gift"`. Offered as a background's feat (`featFrom`), wherever an origin feat is, and with "My DM gives me a Dark Gift" on the Abilities tab (`gainFeat`).
- **Drawbacks** (core `Drawback.kt`, UI `GiftControls.kt`): a natural 1 rolled in the app asks for the save in the dice dialog; for dice rolled at the table the drawback has an "I rolled a natural 1" button. Failing puts a timed effect on the sheet.
- New data fields: see "Added in v0.14" in `rules/SCHEMA.md`.
- Known gaps: the spellcasting ability chosen for a species or feat isn't stored (the class's is used); size, languages and tools are text only; Mist Wanderer recommends Mist Walker, which isn't in the data yet (the creator asks for another Dark Gift). The PWA shows the new content but not the new mechanics.
- Still to come: the other Dark Gifts, and any other subclasses, spells and items in the book.

## v0.15 changes: import from D&D Beyond, The Horrors Within part 2
- **Import from D&D Beyond** (button on the character list): paste the link of a character whose privacy is Public. `core/DdbImport.kt` has `ddbId` (link to number), `fetchDdb` (download) and `importDdb` (pure: JSON to `Character` plus notes for the player). The dialog (`ui/ImportDialog.kt`) shows what came in and what to check before saving. `Character.ddbId` lets a second import replace the first.
  - Source: `https://character-service.dndbeyond.com/character/v5/character/<number>`. D&D Beyond does not document it, so it can change or stop. Field names were learned from the open-source DDB Importer for Foundry; no code was copied.
  - Comes over: scores, HP, species and lineage, background, subclass, feats, skills, Expertise, extra saves, spells, spent slots and uses, Hit Dice, conditions, death saves, coins, items. Names are matched to the app's records; what doesn't match is in the notes.
  - Not possible: classes the app lacks, multiclass characters. Tool and language proficiencies, and notes are not taken over (the portrait is, since v0.16).
  - Magic items the app doesn't know keep their bonus to AC, saves, spell attacks and spell DC (`Item.bonus`). Their other effects and charges are not counted.
  - Checked against one real character (level 4 Grave Domain cleric). Wizards, spent uses and conditions are only tested with made-up JSON.
- Picks an imported character lacks (Divine Order, Magic Initiate spells) are asked for at the top of the Stats tab (`openChoices`, `openSpellPicks`).
- **Six more Dark Gifts** (private pack), with: a drawback that follows from a catalyst instead of a natural 1, saves repeated at the end of your turn or when you take damage, a 1d8 table that decides your turn, a Short Rest that may not count, uses that cost a Hit Die, Disadvantage on death saves.
- **Six subclasses of classes the app doesn't have** (Artificer, Bard, Ranger, Rogue, Sorcerer, Warlock) are in the private pack as data. The loader skips them until a file `class/<class>.json` exists, so nothing shows them yet. Numbers that depend on those classes (Bardic Inspiration die, Sorcery Points) are only text.
- A feat's skill `choice.from` list is now respected (it offered every skill).
- New data fields: see "Added in v0.15" in `rules/SCHEMA.md`. The PWA has none of this.

## v0.16 changes: starting equipment, Channel Divinity list, dice shapes, imported portrait (Android only)
- **Starting equipment** in the creator: option A, B or nothing, for the class and for the background. The `equipment` text is read by `startOptions` (`core/StartingEquipment.kt`); `withStartingEquipment` fills the inventory and purse. "Gaming Set", "Artisan's Tools", "Musical Instrument" and "Holy Symbol" ask which one. Armour and shields the class is trained with start equipped. Packs stay one item; tool proficiencies are still not modelled. A character started above level 1 gets the same equipment as at level 1.
- **Channel Divinity**: tapping it (Abilities tab, and a new row on the Battle tab) opens `PoolDialog` with every feature whose `pool` is that feature (`SheetInfo.poolOptions`), with text, uses and dice. From the Battle tab it also marks the action or Bonus Action; a Reaction is left to the player.
- **Dice** are drawn in their own shape (`core/DieShape.kt`: outline, edges, number position). A d100 looks like a d10.
- **War Caster** was already giving Advantage on concentration saves and only on those. It now has its own test, the Effects tab shows the concentration save bonus, and the save dialog says to roll two d20s.
- **D&D Beyond import** takes the character's picture (`decorations.avatarUrl`; only https addresses of dndbeyond.com are downloaded). A portrait set in the app is kept when you replace an earlier import. If the download fails, the import goes on without it.

## v0.17 changes: material components, item charges, homebrew (Android only)
Built and covered by core tests; the screens have not been seen running yet.
- **Material components** (`core/Materials.kt`): casting needs a pouch or focus, or the priced material in the inventory; it is only used up when the spell says so. Prices are read from the spell's `components`; a test fails when a price isn't read. Setting "Material components", on by default; the first cast tells the player. Divine Intervention skips the check.
- **Item charges** (`core/Charges.kt`): read from the item's text or its `charges`, or set by hand by tapping an item. Dawn counts as a long rest; dice are rolled or typed in the rest dialog. D&D Beyond uses are imported. The Amulet of the Devout is in the private pack (TCE14).
- **Bonuses** (`core/Bonuses.kt`): items and features can change AC, saves, skills, scores, Speed, Initiative, spell and weapon numbers, Advantage. A higher Constitution from an item does not change maximum HP.
- **Homebrew** (`core/Homebrew*.kt`, `ui/Homebrew*.kt`): spells, items, feats, backgrounds, species, classes (full, half or no casting) and subclasses, made step by step, one JSON file each in the app's `homebrew` folder, merged by `Rules.withHomebrew` whatever books are on. Classes and subclasses are stored on characters as `hb-<id>`, the rest by name; a rename is followed.
- **Sharing** (`core/HomebrewShare.kt`): `SPELLBOOK1:...` code as text, `.spellbook` file or QR code (up to 2300 characters; ZXing, camera permission only for scanning). Shared records are cleaned and checked before they are added.
- **Small:** on the Spells tab, tapping a spell level in the slots panel scrolls to its spells; "Edit name" next to the portrait renames the character. Importing again from D&D Beyond brings back the name used there.
- **CI/CD:** GitHub Actions, SonarQube Cloud and a Docker image of the web version, see `docs/CICD.md`. The backend got its first tests and a `data.dir` setting.
- **Website:** the PWA also runs without the backend (`pwa/src/api.js`, `pwa/rules.mjs`) and is put on GitHub Pages by the pipeline. `rules.mjs` merges packs like `RulesLoader.java`: change both together.
- Gaps: no pact magic or multiclass, no lineages in homebrew species; homebrew stays on the device, also with the backend.

## v0.18 changes: the web version rebuilt
The old web screens are gone. The web version now has every feature of the Android app, except the import from D&D Beyond (left out on purpose).
- **One set of rules:** `android/web-core` compiles the files of `android/core` to JavaScript. `npm run core` puts the result in `pwa/core` (git-ignored). Java-only parts moved to `Platform.kt`, `HomebrewStore.kt` and the stores; `PlatformJs.kt` is the browser's version. `pwa/src/logic.js` is gone.
- **Facade:** `WebBook.kt` (rules, creator, level-up, homebrew, sharing), `WebSheet.kt` (the sheet and everything you can do on it) and `WebTools.kt` (dice, coins, lists of names). Everything goes in and out as plain JSON; a function that changes a character returns the changed one. `pwa/src/core.js` is the way in, `core.test.js` tests it.
- **Layout:** from 1320 px three columns (abilities, saves and skills; the tabs; hit points and rests), from 900 px two, below that tabs like the app. Lists are cards that fill the width. The homebrew builder shows its pages on the left and what you have so far on the right. Dice roll in the corner, so the sheet stays in view.
- **Address bar:** every screen has an address after `#`, so Back, refresh and bookmarks work.
- **Storage:** characters in the browser or the backend, as before. Homebrew, portraits and settings are always in the browser (`spellbook.*` in localStorage). Characters from the old web version still open.
- **Sharing** uses the same codes, files and QR codes as Android; a QR code can be scanned with the camera or read from a picture.
- Texts that both versions show moved from the Android screens to `core/Texts.kt`.
- Gaps: characters can't be moved between the website and the app yet; the camera needs https (or localhost).

## v0.19 changes: nine more classes, home button, new icon (Android and web)
The web version was clicked through for every class. The Android app builds and its logic is tested, but its new screens have not been seen running.
- **Classes:** barbarian, bard, druid, fighter, monk, paladin, rogue, sorcerer and warlock, levels 1 to 20, next to wizard and cleric. The SRD has one subclass for each; the other subclasses (also for the cleric) are in the private pack.
- **How they are made:** `tools/import_classes.mjs` reads names, levels, tables and options from the vault, and takes the short texts and mechanics from `tools/mechanics/<class>.mjs` (SRD) and `rules/expanded/mechanics/<class>.mjs` (private). **Change the mechanics files and run it again; don't edit the generated JSON.** Order: `import.mjs`, `fix_spell_lists.mjs`, `import_classes.mjs`, `tag_sources.mjs`, each with the vault's CLI folder.
- **Spell lists:** the vault's spell pages count every spell a Bard can get with Magical Secrets as a Bard spell. `fix_spell_lists.mjs` corrects the lists, also for spells that were already in the app.
- **Picks** (`core/Picks.kt`): invocations, metamagic, maneuvers, fighting styles, runes, arcane shots and Weapon Mastery come from `options/options.json` and the weapons. They are a step when levelling up and can be changed on the Abilities tab, or in the long rest dialog for Weapon Mastery.
- **Using a feature** can now put an effect on you (Rage), cost points of another feature (Focus Points, Sorcery Points), give uses, slots or temporary HP back, and cost a varying number (Lay on Hands). Font of Magic, Magical Cunning and Action Surge have their own handling.
- **Battle tab:** masteries with their text, the number of attacks, and one panel with extra damage on a hit (Sneak Attack, Rage) that is added to the damage buttons of all weapons.
- **Spells:** Pact Magic slots, Mystic Arcanum as a free cast, spell slots from a subclass (Eldritch Knight), and prepared spells that change on a long rest (all or one) or only with a level (`prepareWhen`). `Rules.classOf` gives the class as it is for a character.
- **Book of everything:** spells, classes, species, feats and items show the short name of their source book at the right of their box. Species are chosen by book first.
- **Home button** with a house and the word Home; the icon is a spell tome with a red dragon (`docs/icon`, `tools/render_icon.mjs`).
- Simplified on purpose: no stat blocks for Wild Shape and companions; Wild Magic only rolls, without its table; an ability that replaces STR or DEX for attacks counts for all weapons; Agonizing Blast can be taken once; tools and languages are text only. Extra damage does not spend the use it costs, that is a tap on the feature.
- Not there yet: ranger and artificer, multiclassing.

## v0.20 changes: more species, an APK to share, tested on an emulator
- **Species:** 29 from Monsters of the Multiverse, in the private pack (Genasi are four species). New in the core: natural armour, claws and bites as Unarmed Strikes, choices inside a species (`options` on a trait, asked at level 1), spells by level, and a trait whose effect only comes at a level.
- **APK to share:** `./gradlew :app:assembleRelease` is signed with the debug key of the computer (`~/.android/debug.keystore`), so it installs over earlier builds and keeps the characters. **Keep a copy of that file:** an APK signed with another key can't update the app. It contains the private pack, so it is only for the own group; `*.apk` is git-ignored.
- **Emulator:** the virtual phone "Spellbook" (Android 15). Start it with `emulator -avd Spellbook` from the SDK's `emulator` folder, then `adb install -r <apk>`. Seen running there: settings, creating a Tabaxi rogue and a Kobold warlock to level 3, battle, extra damage, abilities, spells, effects and a long rest.
- Species are listed alphabetically per book; some small layout fixes.

## v0.20.1 changes: a homebrew bug and the quality gate
- **Fixed:** with any homebrew in the app, invocations, metamagic, fighting styles and weapon masteries disappeared (`withHomebrew` did not pass them on).
- **Tests:** `TextsTest` and `RulesDetailsTest` cover the short texts and the corners of the sheet without the private pack. JaCoCo 0.8.14 leaves out code made by the Kotlin compiler.
- Simpler regular expressions and explicit sorting in the tools and the web version, for SonarQube's reliability rating.

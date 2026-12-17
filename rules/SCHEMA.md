# Rules data schema

Rules live in **packs**. Each pack is a folder under `rules/` and the backend merges the packs listed in `rules.packs` (`application.properties`, default `srd,expanded`).

```
rules/
  srd/                 distributable: SRD 5.2 (CC-BY-4.0). Ships with the app.
    pack.json
    class/             one file per class            -> key "classes/<name>"
    subclass/          one file per subclass         -> attached to its class
    spells/            one file per spell level      -> key "spells/level-N"
    races/             races.json                    -> key "races"
    feats/             feats.json                    -> key "feats"
    backgrounds/       backgrounds.json              -> key "backgrounds"
    skills/            skills.json                   -> key "skills"
    options/           options.json                  -> key "options" (invocations, metamagic...)
    masteries/         masteries.json                -> key "masteries"
  expanded/            PRIVATE: content that is not in the SRD. Never distribute, git-ignored.
    (same folders, all optional)
```

**Merge rules**
- Every record gets a `pack` field from the folder it came from. The app shows an "Expanded" chip for non-SRD spells.
- List files are concatenated across packs. A later pack **replaces** a record with the same `name` (use this to override an unverified SRD record with a verified one).
- A class file is taken from the first pack that has it. Subclass files from any pack attach to the class named in their `class` field.
- Files starting with `_` and missing folders are ignored. Use `rules.packs=srd` for an SRD-only build.
- **SRD membership was assigned from memory and from labels on the user's spell files. Verify against the official SRD 5.2 before publishing.** Records with `"unverified": true` have paraphrased text.

## Source books (v0.13)
`srd/books/books.json` lists the books: `{"name": "PHB5.5", "title": "Player's Handbook (2024)", "free": false}`. Every class, subclass, spell, species, feat, background, item and effect has `"source": ["SRD5.5", "PHB5.5"]`: all books it is in. The app shows it when **any** of them is on. Skills, conditions and standard actions always show.
- After an import run `node tools/tag_sources.mjs "<vault CLI folder>"`. It tags by vault page and writes the private index `expanded/INDEX.md`. Subclasses, and records without a vault page, need `source` by hand.
- A new book: add it to `books.json`, and its vault code to `GROUPS` in the script.
- An expanded record without `source` is hidden; a test fails on it.
- Packs still decide what is **in the APK** (licensing); books decide what the player **sees**.

## pack.json
```json
{ "id": "srd", "name": "SRD 5.2", "license": "CC-BY-4.0", "distributable": true, "attribution": "text shown on the character list" }
```

## class/<name>.json
```json
{
  "id": "wizard", "name": "Wizard", "hitDie": 6, "maxLevel": 4,
  "spellAbility": "int", "spellbook": true,
  "saveProficiencies": ["int", "wis"],
  "skillChoices": { "count": 2, "from": ["Arcana", "History"] },
  "asiLevels": [4], "subclassLevel": 3,
  "cantrips": { "1": 3 },            "spellbookGain": { "1": 6, "2": 2 },
  "prepared": { "1": 4 },            "slots": { "1": [2], "3": [4, 2] },
  "features": { "1": [ FEATURE ] },
  "weapons": ["simple"], "armor": []   // proficiencies: weapon groups (simple, martial) and armour types (light, medium, heavy, shield) (Android)
}
```
## FEATURE (used in class and subclass `features`, and race `traits`)
```json
{ "name": "Arcane Recovery", "uses": "1 / long rest", "text": "short, in-the-moment rules text, no lore",
  "action": "arcaneRecovery",                                       // optional: adds a use button (hard-coded handler)
  "choice": { "type": "expertise", "count": 1, "from": ["Arcana"] },  // optional: adds a level-up step
  "grant":  { "type": "spellbook", "school": "Evocation", "initial": 2, "perNewSlotLevel": 1 },   // savant-style free spells
  "skillGrant": { "count": 1, "from": "any" },                     // races only; "from" is "any" or a list
  "featGrant":  { "origin": true, "count": 1 },                    // races only: pick an origin feat (Versatile)
  "hpPerLevel": 1,                                                // races only: extra HP every level (Dwarven Toughness)
  "spellChoice": { "key": "spellMastery", // optional "list": "Wizard" picks from that class list instead of the spellbook; "free": "longRest" also allowed
                  "picks": [{ "level": 1, "count": 1 }], "actionOnly": true, "free": "atWill" },
                                    // pick spellbook spells at level-up; always prepared; "free": "atWill" or "shortRest" (Android only)
  "limit": "short", "count": "pb",  // "short" or "long": limited uses, reset by that rest; "count" = "pb" or a number (default 1) (Android only)
  "action": "portent", "dice": 2,   // Portent dice; a later feature with a higher "dice" (Greater Portent) raises it (Android only)
  "ritualCasting": "spellbook",     // cast unprepared ritual spells from the spellbook as rituals (Wizard Ritual Adept; Android only)
  "action": "heroicInspiration",    // race trait: Heroic Inspiration after every long rest (Human Resourceful; Android only)
  "lineage": [{ "id": "high", "name": "High Elf", "text": "...", "speed": 35,      // race trait: pick one at level 1 (Elven Lineage); id stored as `lineage`
                "spells": [{ "level": 1, "spell": "Prestidigitation" }, { "level": 3, "spell": "Detect Magic" }] }],  // always prepared, levelled ones free once per long rest (Android only)
  "action": "expertDivination", "school": "Divination",   // casting that school with a 2+ slot refunds a lower slot (Android only)
  "action": "arcaneWard",           // Abjurer ward: HP 2 x level + INT, made/recharged by casting Abjuration spells with a slot (Android only)
  "spells": ["Counterspell"], "spellsFree": "longRest",    // always prepared; with spellsFree, once per that rest without a slot (Android only)
  "rangeBonus": { "feet": 60, "attackRoll": true, "school": "Illusion" },   // spell range shown as "120 feet + 60 feet (Spell Sniper)" (Android only)
  "speedBonus": 10,                 // also on feats (Speedy) (Android only)
  "proficiencies": { "weapons": ["martial"], "armor": ["light", "shield"] } }   // also on feats (Lightly Armored) (Android only)
// spellChoice also takes "list": "any" (every class list) and "schools": ["Divination", "Enchantment"] (Fey-Touched)
```
Added in v0.12 (all optional):
- `options`: list of FEATUREs, pick one when gained (Divine Order). The pick is stored as `featureOptions[feature name]`.
- `count` may also be an ability key ("wis": its modifier, at least 1). `countByLevel`: `{"2": 2, "6": 3}`, only the levels where it changes.
- `shortRestRegain`: with `limit: "short"`, how many uses a short rest gives back (Channel Divinity: 1). `shortRestFor`: name of a long-rest feature that now also resets on a short rest.
- `pool`: name of the limited feature whose uses this one spends (`"Channel Divinity"`).
- `rolls`: `[{"label", "dice": {"2": "1d8", "7": "2d8"}, "timesAbility": "wis", "add": "wis" | "level", "type", "heal": true, "save": "con"}]`. Shown as dice buttons on the Abilities and Battle tabs.
- `cantripBonus`, `cantripDamageMod` (spell modifier on class cantrip damage), `healBonus` (`{"flat": 2, "perSlotLevel": 1}`), `maxHealing` ("always" or "atZero"), `skillBonus` (`{"skills", "ability", "min"}`).
- `resist`, `immune`, `vulnerable`: lists of damage types, or `["all"]`. Also on lineages, feats, items (count while equipped, and attuned if needed) and conditions.
- `action: "divineIntervention"`: opens a list of class spells up to level 5 to cast without a slot.

Added in v0.13 (features, feats; `restPrompt` also on lineages):
- `restPrompt`: `[{"rest": "short" | "long" | "any", "text", "action", "heal", "tempHp"}]`. Shown in the dialog after that rest. `action`: `arcaneRecovery`, `prepareOne`, `cantrip`. `heal`: dice (`"1d8"`). `tempHp`: ability keys, gives level + the best modifier. **Anything done at the end of a rest needs one; a test checks the texts for it.**
- `dropTo1`: "one" or "half", with a `limit`: offered when you drop to 0 HP (Relentless Endurance, Last Stand).
- `deathSaveAdv` (feats), `deathSaveMin` and `hitDieTimes` (items), and the roll token `save:death` in an effect's `adv`/`dis`.

Added in v0.14 (Android only, all optional):
- FEATURE: `deathSaveAdv`; `save`: `{"ability": "wis", "dc": "con"}` (others save, DC 8 + PB + that modifier); `restoreSlot`: 6 (a slot of that level or higher gives a use back); `bonusActionSpells`: `["Spare the Dying"]`; `initiativeReroll`: 9 (reroll a d20 of 9 or lower); `drawback`: `{"save": "con", "effect": "<condition id>"}` (after a natural 1, DC 13 + PB).
- `rolls`: `dice` may be left out for a flat number, `add` may be "pb", `addTimes` multiplies `add`.
- Race traits: `spells`/`spellsFree`, `rolls`, `limit` work like on class features. `lineage` is for any one-time choice (a Resistance type).
- Feats: `category` ("Dark Gift"), `benefits` (list of FEATUREs, shown separately with their own uses), `skills` and `expertise` (fixed), `swapExpertise` (one Expertise, changeable after a long rest; give it a `restPrompt` with `action: "expertise"`).
- Backgrounds: `featFrom`: a feat category to choose from instead of `feat` (then the book's own pick or advice).
- Conditions: `kind: "drawback"`, only listed for characters who have it. Set `turns`.

Added in v0.15 (Android only, all optional):
- `drawback`: `trigger` (button text, when it isn't a natural 1), `castFree` (spell cast with its free cast on a failed save; `effect` only when that is used up), `duration` ("1d12 hours", rolled on a failed save).
- FEATURE: `deathSaveDis`; `restSave`: `{"rest": "short", "save": "con"}` (save before the rest, or it gives nothing); `hitDie` (each use costs a Hit Die); `optionRoll` (the pick from `options` can be rolled). `options` also work in a feat's `benefits`; the sheet asks for them.
- `rolls`: `hitDie: true` rolls the class's Hit Die instead of `dice`.
- Feats: `freeNoConcentration` (the free cast of `spells` needs no concentration).
- Conditions: `repeatSave`: `{"save": "wis", "on": "turnEnd" | "damage"}` (save again to end it); `table`: `{"dice": "1d8", "rows": [{"max": 6, "text": "...", "effect": "prone"}]}`. `endsInto` also follows when `turns` run out.
- Items: `spellAttackBonus`, `spellDcBonus` (while equipped, and attuned if needed).
- A subclass file for a class that isn't in any pack is skipped without an error.

Added in v0.16 (Android only, optional):
- Classes and backgrounds: `equipment`, starting equipment in exactly this form: `"Choose A or B: (A) 2 Daggers, 20 Arrows, Oil (3 flasks), Gaming Set (same as above), 14 GP; or (B) 50 GP"`. Item names must be in `items/items.json` (plurals are found). `Gaming Set`, `Artisan's Tools`, `Musical Instrument` and `Holy Symbol` let the player choose one. Other text in brackets is shown as a note.

**Spellcasting class.** Two kinds share all code: `spellbook: true` with `spellbookGain` (learns into a book and prepares from it), or `spellbook: false` with only `prepared` (prepares from the class list). `abilityPriority` sets how the creator assigns the standard array.

## subclass/<class>-<id>.json
`spells`: `{"3": ["Aid", ...]}` are always prepared from that class level and need not be on the class list. `note` is shown when choosing the subclass.

```json
{ "class": "wizard", "id": "evocation", "name": "Evoker", "features": { "3": [ FEATURE ] } }
```
`id` is stored on characters, so never rename it. Other subclasses (e.g. Abjurer) go in `expanded/subclass/` unless they are in the SRD.

## spells/level-N.json (array; the level comes from the file name)
```json
{ "name": "Fireball", "school": "Evocation", "ritual": false, "time": "1 Action", "range": "150 feet",
  "components": "V, S, M (...)", "duration": "Instantaneous", "concentration": false,
  "text": "...", "higher": "damage increase text, or empty", "classes": ["Wizard"] }
```
## races.json / feats.json / backgrounds.json / skills.json / items.json (arrays)
Records are keyed by **file name**, so new records go into the existing file (`feats/feats.json`), not a new file.
```json
{ "name": "Elf", "size": "Medium", "speed": 30, "traits": [ FEATURE ] }
{ "name": "Alert", "origin": true, "initiativeBonus": "pb", "text": "..." }   // origin feats: race/background feat steps, and also offered at feat levels
{ "name": "Resilient", "minLevel": 4, "abilityIncrease": { "amount": 1, "from": "any", "max": 20 }, "saveProficiency": true, "text": "..." }
{ "name": "Lucky", "origin": true, "limit": "long", "count": "pb", "text": "..." }   // feats take "limit"/"count", "spellChoice" (Magic Initiate) and "choice" (Skilled) like features (Android)
{ "name": "Ability Score Improvement", "minLevel": 4, "asi": true, "repeatable": true, "text": "..." }   // ASI: two +1s (same ability twice = +2), max 20; other feats are offered only once (Android); "uses" is shown on the Abilities tab
{ "name": "Skilled", "origin": true, "choice": { "type": "skills", "count": 3, "from": "any" }, "text": "..." }   // feat that grants skill picks
{ "name": "Tough", "origin": true, "hpPerLevel": 2, "text": "..." }   // feat HP per level, earlier levels included when taken (Android)
{ "name": "Grappler", "minLevel": 4, "prerequisite": "Strength 13 or higher or Dexterity 13 or higher", "text": "..." }   // ability minimums in the text are enforced (Android)
{ "name": "Sage", "abilities": ["con", "int", "wis"], "feat": "Magic Initiate (Wizard)", "skills": ["Arcana", "History"], "tool": "...", "equipment": "..." }   // tool: text only; equipment: see "Added in v0.16"
{ "name": "Chain Mail", "category": "Heavy armor", "costGp": 75, "cost": "75 gp", "weight": 55, "armorBase": 16, "dexMax": 0, "strength": 13, "stealthDisadvantage": true }
{ "name": "Shield", "category": "Armor (shield)", "costGp": 10, "weight": 6, "shieldBonus": 2 }
{ "name": "Dagger", "category": "Weapon", "costGp": 2, "weight": 1, "damage": "1d4 piercing", "properties": "Finesse, Light, Thrown" }
// items: equipped armour/shield set AC (dexMax 0 = no DEX, 99 = full DEX)
// item proficiency groups: "weaponType": "simple" | "martial", "armorType": "light" | "medium" | "heavy" | "shield" (importer reads them from the tags)
{ "name": "Ring of Protection", "category": "Ring, rare (requires attunement)", "rarity": "rare", "attunement": true, "acBonus": 1, "saveBonus": 1 }
// magic items: bonuses count while equipped, and attuned if "attunement" (max 3 attuned)
{ "name": "Boon of Spell Recall", "minLevel": 19, "action": "spellRecall", "text": "..." }   // feat: d4 after casting with a level 1-4 slot
{ "name": "Arcana", "ability": "int" }
```
## conditions/conditions.json (array)
Conditions and spell effects for the Effects tab (Android). Active ones change the sheet: AC, saves, checks, speed, actions.
```json
{ "id": "haste", "name": "Haste", "kind": "spell", "spell": "Haste",   // kind: condition | spell (ended by "End all spell effects") | action (Dodge)
  "ac": 2, "speedMult": 2.0, "adv": ["save:dex"], "extraAction": true, "endsInto": "lethargy", "text": "..." }
```
Fields: `levels` (Exhaustion: 6), `turns` (0 = ends at the start of your next turn, 1 = at the end of it), `implies` (other effect ids),
`ac`, `acBase` (Mage Armor: base + DEX without armour), `acMin` (Barkskin), `speed`, `speedMult`, `speedZero`, `attackDice`/`saveDice`
("1d4", "-1d4"), `saveFlat` ({"dex": -2}), `adv`/`dis`/`autoFail` (tokens `attack`, `check`, `initiative`, `save`, `save:dex`,
`attackedBy`), `incapacitated`, `noReactions`, `actionOrBonus` (Slow), `extraAction` (Haste), `endsInto`, `endOnArmour` (Mage Armor).
`id`s are stored on characters: never rename them. Exhaustion's -2 per level and -5 ft per level are built in.

Added in v0.12: `resist`/`immune`/`vulnerable`, `dropTo1` (Death Ward), `self: false` (the cast dialog doesn't offer it on you by default), `maxHpPerSlot` (Aid).

## Importing your own books
`node tools/import.mjs "<CLI folder>"` imports ttrpg-convert-cli markdown (an Obsidian vault's `3-Mechanics/CLI` folder): spells, feats, backgrounds, species and mundane items from one source (`--source xphb` = PHB 2024, the default). Options: `--only spells,items`, `--dry-run`, `--magic` (also magic items, e.g. `--source xdmg --magic --only items` for the DMG 2024: rarity, attunement, AC/save bonuses). Records marked "Available in the SRD" go to `srd/`, the rest to `expanded/`. Spells and items are replaced by name; feats, backgrounds and species are only added when the name is new, so hand-tuned mechanics stay. Limited uses ("PB times per Long Rest", "once per Long Rest") and feat ability increases are detected from the text: check the output. The older `tools/import_spells.py` (Python, spells only) still works.

## Added in v0.17 (Android)
- Items: `charges` `{max, reset: "long"|"short"|"none", regain: "1d6 + 1"}` (read from `text` when absent), `focus`, `weaponBonus`, `bonuses`.
- `bonuses` (items and features): `ac`, `saves`, `skills`, `abilities`, `abilityMin`, `initiative`, `speed`, `spellAttack`, `spellDc`, `weaponAttack`, `weaponDamage`, `adv`, `dis`. Key `all` in `saves` and `skills` counts for every one.
- Features: `skills`, `expertise`, `saves` (fixed proficiencies).
- Spells: write prices in `components` as "worth 300+ GP", and "which the spell consumes". `dice`, `materials` and `effect` are for homebrew.
- Classes: `casting`, `spellList` and `extraSpells` are for homebrew.

## Added in v0.19 (classes)
The class, subclass and option files of the new classes are made by `tools/import_classes.mjs` from `tools/mechanics` and `expanded/mechanics`: change those, not the JSON.

Amounts (`count`, `add`, `tempHp`, `refill.amount`) can be sums and products of numbers, `level`, `pb` and ability keys: `"5*level"`, `"level/2"`, `"pb+cha"`.

**Classes:** `spellList`/`extraSpells`, `pact` (slots back on a short rest), `prepareWhen`: `longRest` (all, default), `one` (one per long rest), `level` (one with a level). Weapon groups can also be `martialFinesse`, `martialLight`, `martialMelee` or a weapon's name. Subclasses: `casting` gives slots and spells to a class without them.

**FEATURE:**
- `picks`: `[{"type": "invocation", "count": {"1": 1, "2": 3}, "only": []}]`; counts of the same type add up. Type `weapon`: Weapon Mastery.
- `cost` (uses of `pool`), `spends` (`{"Monk's Focus": 5}`), `gainSlot`, `effect` (condition id, `kind: "feature"`), `tempHp`, `refill` (`{"pool", "amount", "upTo"}`), `restorePool`/`restoreCost` (get a use back for another feature's), `restoreFor`.
- `optionOf`: follows the option picked for that feature. `pickCantrip`: asks for one of your damaging cantrips.
- `spellsAt` (spells by level), `spellLists` (more lists to prepare from; `noCantrips`), `spellDamageMod`, `spellDamageTypes`.
- `attacks`, `martialArts`, `martialUnarmed`, `unarmedDie`, `weapons`, `attackAbility`, `unarmored` (`{"ability": "con", "shield": true}`), `attunement`.
- `jackOfAllTrades`, `reliable`, `abilityGain`, `speedByLevel`, `needs`: `noArmor`, `noHeavy` or `heavy`.
- `rolls`: `temp` (temporary HP, with `heal`), `onHit` (extra damage on a weapon hit), `effect` (only while it is on), `always`.
- `action`: `healPool`, `fontOfMagic`, `magicalCunning`, `actionSurge`, `originFeat`.
- `restPrompt.action`: `option` (pick the feature's option again), `use` (use it now), `picks:weapon`.
- `choice.expertise`: the chosen skills also get Expertise. `spellChoice`: `list` can be `"Cleric/Druid"`; a pick can have `upTo` and `ritual`.

**`bonuses`:** `rangedAttack`, `armouredAc`, `fromAbility` (`{"saves": "cha"}`; for `saves`, `weaponAttack`, `initiative`, `ac`, `speed`). **Conditions:** `bonuses`, `d20Min`; tokens `spellAttack` and `weaponAttack`. **Items:** `mastery`, `ability`.

**`options/options.json`:** FEATUREs with `type`, `minLevel`, `requires` (another option) and `classes`. **`masteries/masteries.json`:** `name` and `text`.

## Added in v0.20 (species)
- `unarmored`: `base` (natural armour, 13) and `dex: false` (a fixed AC). With a `base` above 10 it also counts when the worn armour gives less.
- `unarmedDie` can have a damage type: `"1d6 slashing"`.
- `effectFrom`: character level from which a species trait has its `effect`.
- Species traits can have `options` (asked at level 1, on the sheet for an imported character), `skills`, `spellsAt` with `spellsFree`, and `bonuses`.

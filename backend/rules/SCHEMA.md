# Rules data schema

Rules live in **packs**. Each pack is a folder under `backend/rules/` and the backend merges the packs listed in `rules.packs` (`application.properties`, default `srd,expanded`).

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
  expanded/            PRIVATE: content that is not in the SRD. Never distribute, git-ignored.
    (same folders, all optional)
```

**Merge rules**
- Every record gets a `pack` field from the folder it came from. The app shows an "Expanded" chip for non-SRD spells.
- List files are concatenated across packs. A later pack **replaces** a record with the same `name` (use this to override an unverified SRD record with a verified one).
- A class file is taken from the first pack that has it. Subclass files from any pack attach to the class named in their `class` field.
- Files starting with `_` and missing folders are ignored. Use `rules.packs=srd` for an SRD-only build.
- **SRD membership was assigned from memory and from labels on the user's spell files. Verify against the official SRD 5.2 before publishing.** Records with `"unverified": true` have paraphrased text.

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
  "features": { "1": [ FEATURE ] }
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
  "action": "expertDivination", "school": "Divination" }   // casting that school with a 2+ slot refunds a lower slot (Android only)
```
## subclass/<class>-<id>.json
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
## races.json / feats.json / backgrounds.json / skills.json (arrays)
```json
{ "name": "Elf", "size": "Medium", "speed": 30, "traits": [ FEATURE ] }
{ "name": "Alert", "origin": true, "initiativeBonus": "pb", "text": "..." }   // origin feats: race/background feat steps, and also offered at feat levels
{ "name": "Resilient", "minLevel": 4, "abilityIncrease": { "amount": 1, "from": "any", "max": 20 }, "saveProficiency": true, "text": "..." }
{ "name": "Lucky", "origin": true, "limit": "long", "count": "pb", "text": "..." }   // feats take "limit"/"count", "spellChoice" (Magic Initiate) and "choice" (Skilled) like features (Android)
{ "name": "Ability Score Improvement", "minLevel": 4, "asi": true, "repeatable": true, "text": "..." }   // ASI: two +1s (same ability twice = +2), max 20; other feats are offered only once (Android); "uses" is shown on the Abilities tab
{ "name": "Skilled", "origin": true, "choice": { "type": "skills", "count": 3, "from": "any" }, "text": "..." }   // feat that grants skill picks
{ "name": "Sage", "abilities": ["con", "int", "wis"], "feat": "Magic Initiate (Wizard)", "skills": ["Arcana", "History"] }
{ "name": "Arcana", "ability": "int" }
```
## Importing your own books
`python tools/import_spells.py <folder of markdown spell files> --pack expanded --class wizard` converts compendium-style markdown into `rules/<pack>/spells/level-N.json`.

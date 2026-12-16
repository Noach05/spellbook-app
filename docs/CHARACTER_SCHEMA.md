# Character data (schema version 2)

Stored as one JSON object per character (`backend/data/characters/<id>.json` or the `characters` table). Derived values (AC, bonuses, save DC, slot totals) are **not** stored; they are computed from these fields and the rules.

| Field | Type | Notes |
| --- | --- | --- |
| `id` | string (uuid) | file name / primary key |
| `schemaVersion` | number | currently 2; `normalizeChar` fills missing fields for older characters |
| `name`, `race`, `background` | string | `race` and `background` match a record `name` in the rules |
| `class` | string | class id, e.g. `wizard` |
| `subclass` | string or null | subclass `id`, e.g. `evocation` (never rename ids) |
| `level` | number | 1 and up; `0` only while the creator is running |
| `abilities` | `{ str, dex, con, int, wis, cha }` | final scores including background bonuses |
| `hp` | `{ max, current }` | |
| `feats`, `skills`, `expertise` | string[] | names; origin feats from background and race are in `feats` |
| `cantrips`, `spellbook`, `prepared` | string[] | spell names; `prepared` is a subset of `spellbook` |
| `slotsUsed` | number[] | spent slots per slot level (index 0 = level 1) |
| `featureUses` | `{ [key]: boolean }` | `arcaneRecovery`, `free:<spell>` (Signature Spells, cleared by short rest), `freeLong:<spell>` (Magic Initiate free cast); long rest clears all |
| `currency` | `{ pp, gp, ep, sp, cp }` | whole coin counts; 1 gp = 10 sp = 100 cp, 1 ep = 5 sp, 1 pp = 10 gp |
| `inventory` | `{ id, name, qty, weight, equipped, attuned }[]` | `weight` in lb per item; coins weigh 50 per lb; `attuned` (at most 3, Android only) |
| `featureSpells` | `{ [key]: string[] }` | spells picked by a `spellChoice` feature or feat (`spellMastery`, `signatureSpells`, `magicInitiateWizard`); always prepared. Android only so far |
| `portent` | number[] | unused Portent d20 rolls (Diviner); cleared on long rest. Android only so far |
| `featureCounts` | `{ [name]: number }` | spent uses of `limit` features and feats (Lucky, Stonecunning, Overchannel); reset by the matching rest. Android only so far (older `use:<name>` keys are migrated) |
| `saveProficiencies` | string[] | extra saving throw proficiencies from feats (Resilient). Android only so far |
| `heroicInspiration` | boolean | has Heroic Inspiration; Humans regain it on a long rest. Android only so far |
| `lineage` | string \| null | lineage id for a race trait with `lineage` (Elven Lineage: `drow`, `high`, `wood`). Android only so far |
| `conditions` | `{ [effectId]: number }` | active conditions and spell effects (ids from `rules/*/conditions/conditions.json`): Exhaustion level, turns left for timed effects (Shield, Lethargy), else 1. Android only |
| `concentration` | string \| null | spell you are concentrating on. Android only |
| `turn` | `{ moved, actions, bonus, reaction, dashes, extra }` | Battle tab: what has been used this turn; reset by Next turn and long rests. Android only |
| `portrait` | string \| null | portrait image file name in the app's private storage (not synced). Android only |

Not modelled yet: tool proficiencies, hit dice, multiclassing. `featureCounts["Arcane Ward HP"]` holds the Abjurer ward's hit points (cleared on a long rest).

Added in v0.12 (older characters get the defaults):
- `hp.temp` (temporary HP, default 0) and `hp.bonus` (extra maximum HP until a long rest, default 0).
- `featureOptions`: `{"Divine Order": "Protector"}`. Since v0.14 also the changeable Expertise of a feat: `{"Echoing Soul": "Arcana"}` (not in `expertise`).
- `defences`: damage types set by hand, `{"Fire": "resist" | "immune" | "vulnerable"}`.
- `featureCounts["Channel Divinity"]`: spent uses of the shared pool; features with a `pool` have no counter of their own.

Added in v0.13 (older characters get the defaults):
- `deathSaves`: `{"successes": 0, "failures": 0, "stable": false}`. Three failures = dead. Cleared when HP are regained.
- `hitDiceUsed`: spent Hit Dice (you have one per level). 0 after a long rest.

Added in v0.15:
- `ddbId`: number of the D&D Beyond character it was imported from, or null. Only used to recognise it when importing again.
- `inventory[].bonus`: `{ac, save, spellAttack, spellDc, attunement}` or null: what an imported item does that the rules don't have.

## Inventory fields added in v0.17 (all optional)
`value` (gp, when not the price in the rules), `focus`, `charges` (set by the player), `chargesUsed`. `class` and `subclass` can be `hb-<id>` for homebrew.

## Added in v0.19
- `picks`: `{"invocation": ["Devil's Sight"], "weapon": ["Longsword"]}`. Names picked from a list, by `type` of `options/options.json`; `weapon` is Weapon Mastery. Not in `featureOptions`.
- `turn.extra`: extra actions this turn (Action Surge).
- `slotsUsed` can be below 0: slots made with Sorcery Points on top of the normal ones.
- `featureOptions` also holds the cantrip of Agonizing Blast, and the land of a Circle of the Land druid.

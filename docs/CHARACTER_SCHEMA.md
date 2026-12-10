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
| `inventory` | `{ id, name, qty, weight, equipped }[]` | `weight` in lb per item; coins weigh 50 per lb |
| `featureSpells` | `{ [key]: string[] }` | spells picked by a `spellChoice` feature or feat (`spellMastery`, `signatureSpells`, `magicInitiateWizard`); always prepared. Android only so far |
| `portent` | number[] | unused Portent d20 rolls (Diviner); cleared on long rest. Android only so far |
| `featureCounts` | `{ [name]: number }` | spent uses of `limit` features and feats (Lucky, Stonecunning, Overchannel); reset by the matching rest. Android only so far (older `use:<name>` keys are migrated) |
| `saveProficiencies` | string[] | extra saving throw proficiencies from feats (Resilient). Android only so far |
| `heroicInspiration` | boolean | has Heroic Inspiration; Humans regain it on a long rest. Android only so far |
| `lineage` | string \| null | lineage id for a race trait with `lineage` (Elven Lineage: `drow`, `high`, `wood`). Android only so far |

Not modelled yet: tool proficiencies, Magic Initiate spells, equipment catalogue, gold tracking for spell copying, multiclassing.

# Research Handover: D&D Character Manager (working title "Spellbook")

Audience: a future agent whose job is to **write research documentation** (design rationale, technology evaluation, risks) for this project.
Companion file: `HANDOVER.md` (build state, file layout, TODOs). This file covers the *why* and the *what still needs evidence*.

## 0. How to use this document
- Every decision below has: what was chosen, alternatives, rationale, trade-offs, and **what to verify**.
- **No external research was performed** in the conversations so far. All rationale comes from the authoring agent's general knowledge and from the user's stated preferences. Treat all factual claims about platform support, licensing, versions and pricing as **unverified** until checked with current sources (marked `VERIFY`).
- Facts that came from the user are marked `USER`. Facts from the agent's memory are marked `AGENT`.
- The prototype has **never been compiled or run by the agent** (no network in its sandbox). The user was testing locally at the time of writing; ask them for results before documenting behaviour.

## 1. Project brief (USER)
- Replacement for D&D Beyond's character manager, **more intuitive** than DDB, which the user finds convoluted.
- Delivered as web app and phone app via **Progressive Web App**. Backend in **Java**. Frontend probably React; agent was asked to recommend and ask if React was not clear-cut.
- Visual direction: Figma concept frames ("Android Compact"): dark theme, character name + class header, curved hero with Armour Class / Hit Points / Initiative, portrait, six ability tiles, a level-up banner, a spell table modal, a spell card with Cancel/Cast, a list of spell rows.
- Scope for now: **Wizard only, Evocation subclass only**, character creation at level 1 or 3 only.
- Required features: dedicated **level-up screen** (not DDB's route back through the creator) with fixed order HP roll -> feat (if applicable) -> class feature choices -> subclass choices -> spell choices -> summary including predetermined items; a character creator; an **Abilities tab** holding racial/class features stripped of lore; persistence behind an easily swappable layer (text file now, database later); rules stored in files (one per class, one for races, one for feats, one per spell level; markdown or JSON).
- Later requirement from user: use **Material UI**; only send changed files.

## 2. Decision log

### 2.1 PWA as the delivery mechanism (USER, validated by AGENT)
- Chosen: PWA (web manifest + service worker), one codebase for web and phone.
- Alternatives to document: Capacitor/Ionic wrapper (adds store distribution and native APIs), React Native, Flutter, native Android/iOS, plain responsive site.
- Rationale: single codebase, no app-store dependency, instant updates, installable to home screen.
- Current implementation: `manifest.webmanifest` with placeholder generated icons; `sw.js` is a minimal network-first app-shell cache (API calls bypass it). **There is no real offline support for character data.**
- VERIFY / research: iOS Safari PWA limitations (install flow, storage eviction, push notifications support level), Android install criteria, whether a service worker + cached rules would give acceptable offline play at a table with no signal, IndexedDB vs API-only storage, sync/conflict strategy, whether Capacitor is needed later for store presence. Document the trade between "offline-first" and the current "server is source of truth".

### 2.2 React + Vite (AGENT; user said "probably React")
- Considered: React, Vue, Svelte, Angular. Agent judged React the clear-cut choice (ecosystem size, mature PWA tooling, MUI availability, hiring pool, optional Capacitor/React Native path) and did not ask the user.
- Vite chosen over Create React App (CRA is deprecated) and Next.js (SSR not needed for a client-heavy PWA with a separate Java API).
- VERIFY: current versions (project pins React 18, Vite 5, MUI 6), Vite PWA plugin as a replacement for the hand-written service worker.

### 2.3 Material UI (USER request, v0.2)
- All UI components are MUI (dark theme, orange primary `#e8743b`, Poppins font). Only `body{margin:0}` remains as custom CSS.
- Tension to document: the Figma concept has a custom look (curved hero, outlined tiles); MUI is Material Design. The hero uses a styled `Paper`. Research whether theming alone can reach the Figma look or whether custom components are needed.
- Things not yet done: character portrait, Figma spell-table modal, ability tile design with proficiency/score badges.

### 2.4 Java backend: Spring Boot 3 (USER required Java; framework AGENT)
- Considered: Spring Boot, Quarkus, Micronaut, Javalin/plain `HttpServer`. Spring Boot chosen for familiarity, JDBC/H2 support, easy path to Postgres.
- Runs on JDK 17+ (pom `java.version` was 21; the user's Maven used JDK 17 and had to lower it or fix `JAVA_HOME`). Document this as a developer-experience pitfall (Maven uses `JAVA_HOME`, not the `java` on PATH).
- API surface: `GET /api/rules` (all rule files keyed by path), CRUD on `/api/characters`. The backend does **no rules logic**; all rules computation lives in the frontend. Research question: should rule validation (legal level-up choices, HP bounds) move server-side to prevent cheating/corruption, and does that matter for a single-user tool?

### 2.5 Rules as data (USER structure, AGENT format)
- Layout: `rules/classes/<class>.json`, `rules/races.json`, `rules/feats.json`, `rules/spells/level-N.json`. JSON chosen over markdown (no parsing layer, typed fields).
- The class file carries: hit die, `asiLevels`, `subclassLevel`, cantrips known by level, spellbook gain by level, slots by level, prepared count by level, `spellAbility`, features by level, subclasses with features by level, `maxLevel` (currently 4).
- Spell schema: name, level, school, ritual, time, range, components, duration, concentration, text, higher, classes[]; `unverified:true` flags AGENT-written filler spells.
- Research / document: schema formalisation (JSON Schema), how to express choices (class-feature-choice step is **not implemented**), how to represent scaling (cantrip dice by level), how to model subclasses/feats granting spells (Evocation Savant is described as text only), data-driven vs code-driven rules engine for future classes, versioning rules data so old characters survive rule changes.

### 2.6 Ruleset edition and licensing (important)
- The data targets the **2024 Player's Handbook** (subclass at 3, feat at 4, Scholar at 2, prepared spells table). `AGENT` assumed this; user's spell files are labelled "Player's Handbook (2024)", which supports it. The class/race/feat text in the JSON was **paraphrased from memory by the agent and not verified**.
- The user's 19 spell files came from an Obsidian/5e-compendium style export (frontmatter tags `ttrpg-cli/...`) and say "Available in the SRD (5.2) and the Free Rules (2024)" for most spells; some (e.g. Blade Ward, Cloud of Daggers) carry no such note.
- VERIFY, high priority: SRD 5.2 licence terms (believed to be Creative Commons CC-BY-4.0, `VERIFY`), which spells/features are in the SRD and which are not, attribution requirements, what the project may redistribute if it becomes public/commercial, licence of the compendium export the user used, and WotC's policy on digital character tools. Recommend splitting data into "SRD-safe" and "user-supplied/private" packs.

### 2.7 Persistence abstraction (USER requirement)
- `CharacterStore` interface; `FileCharacterStore` (one JSON file per character) is default; `JdbcCharacterStore` (H2 file DB, single `characters(id, data clob)` table) selectable with `store=db`.
- Trade-off to document: JSON blob per character is flexible for a changing schema but cannot be queried; relational modelling can come later. Consider schema versioning field on characters, migrations, multi-user auth (none exists), Postgres swap via JDBC URL, backups.

### 2.8 Level-up flow (USER spec, AGENT implementation)
- Steps are computed from the rules file and skipped when not applicable: HP -> feat -> subclass -> spells -> summary. A "class feature choices" step is specified but not built (a Wizard has none at levels 1-4).
- Character creation **reuses level-up**: creates a level-0 character then runs levels 1..N, saving after each level. Benefit: one code path; cost: a created level-3 character requires walking three level-ups.
- HP: level 1 takes max die + CON; later levels roll or take average (4 for d6), minimum +1 per level.
- Research/UX questions: usability testing vs DDB, whether stepper vs single scrolling page is better on phones, how to show "predetermined" choices, undo/back across steps, mid-flow save/resume, multiclassing impact on the flow.

### 2.9 Abilities tab (USER spec)
- Merges race traits, class features, subclass features and feats. Shows name, optional `uses`, short rules text; no lore. Research: what information players actually need in the moment (action type, uses, recharge), tracking of limited-use resources (Arcane Recovery uses are not yet tracked).

### 2.10 Spellcasting UX
- Spell slots: initial chip display was confusing to the user and was replaced by one row per slot level (dots + "n / total" + Use/Undo). Casting a spell opens a card (details, slot level picker, Cast, ritual option) that spends a slot automatically. Long rest restores slots and HP.
- Prepared spells (limit from class table) via dialog. Wizard 2024 rules: spellbook gains 6 at level 1 then 2 per level.
- Not modelled: concentration tracking, upcasting effects, spell attack/save display per spell, Arcane Recovery, spell copy costs.

## 3. Development environment notes
- Needs JDK 17+, Maven, Node. Backend must be started from `backend/` (relative paths to `rules/` and `data/`). Frontend dev server proxies `/api` to `:8080`.
- Known incident: Maven reported "release version 21 not supported" because it ran on JDK 17.
- No automated tests exist.

## 4. Source-of-truth map
| Topic | Where |
|---|---|
| Build/run, file layout, TODO | `HANDOVER.md` |
| Rules data | `backend/rules/**` |
| Spell conversion script (markdown -> JSON) | was run ad hoc by the agent, not committed; reconstruct: parse YAML tags for wizard class, italic line for level/school/ritual, bullet list for time/range/components/duration, strip links and backticks, split "Cantrip Upgrade"/"Using a Higher-Level Spell Slot" into `higher` |
| Figma designs | two screenshots shared by the user (not stored in repo) |

## 5. Prioritised research questions for the documentation agent
1. Licensing and redistribution of rules text (2.6).
2. PWA offline strategy and iOS constraints (2.1).
3. Rules data schema and choice modelling for adding more classes (2.5).
4. Whether rules validation belongs on the server (2.4).
5. UX evidence for the level-up flow and Abilities tab versus D&D Beyond (2.8, 2.9). Needs user testing or a competitor teardown; none done.
6. Authentication and multi-user storage (not started).
7. Accuracy audit of all paraphrased rules content against the 2024 books.
8. Testing strategy (unit tests for level-up/HP/slot logic, which currently live inside React components).

## 6. Suggested structure for the research documentation
Executive summary; problem and user pain points (DDB); requirements (section 1); architecture overview; one section per decision in section 2 with alternatives and evidence; risks (licensing, offline, data accuracy); validation plan; roadmap; appendices (schemas, spell conversion method).

## 7. Caveats the documentation must state
- Prototype is untested by the authoring agent; behaviour claims need confirming with the user.
- Rules text may be wrong or incomplete; only the user-supplied spells were taken from source material.
- Level cap is 4, Wizard/Evocation only, races Human/Elf/Dwarf with unautomated bonuses.

#!/usr/bin/env node
// Import classes, subclasses and their options (invocations, metamagic, maneuvers, fighting styles...) from a compendium
// vault (ttrpg-convert-cli markdown) into the rules packs:
//   node tools/import_classes.mjs "<path to CLI folder>" [--only bard,druid] [--sources xphb,frhof,xge,tce] [--dry-run]
// The text comes from the vault. What the app has to do with it (uses, dice, effects), and a shorter text where the book's is
// long, comes from mechanics files: tools/mechanics/<class>.mjs for SRD content and rules/expanded/mechanics/<class>.mjs
// for the rest. See tools/mechanics/_h.mjs for the short ways to write them.
// What is marked "Available in the SRD" goes to rules/srd, the rest to rules/expanded (private, never commit).
// Class files it wrote before are written again, so change the mechanics files and not the result. Options and effects are
// put into options/options.json and conditions/conditions.json by name, next to what is there.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const args = process.argv.slice(2)
const opt = (k, d) => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : d }
const vault = args[0]
if (!vault || !fs.existsSync(vault)) { console.error('Usage: node tools/import_classes.mjs <CLI folder> [--only bard,druid] [--dry-run]'); process.exit(1) }
const HERE = path.dirname(fileURLToPath(import.meta.url))
const RULES = opt('--out', path.join(HERE, '..', 'rules'))
const dry = args.includes('--dry-run')
const BOOK = { xphb: 'PHB5.5', frhof: 'FR:HoF', xge: 'XGE14', tce: 'TCE14' }
const sources = opt('--sources', 'xphb,frhof,xge,tce').split(',')
const ALL = ['barbarian', 'bard', 'cleric', 'druid', 'fighter', 'monk', 'paladin', 'rogue', 'sorcerer', 'warlock']
const only = opt('--only', ALL.join(',')).split(',')
const ABIL = { Strength: 'str', Dexterity: 'dex', Constitution: 'con', Intelligence: 'int', Wisdom: 'wis', Charisma: 'cha' }

const read = f => fs.readFileSync(f, 'utf8').replace(/\r\n/g, '\n')
const isSrd = s => /Available in the [^*\n]*SRD/.test(s)
const clean = t => t
  .replace(/!\[[^\][]*\]\([^()]*\)/g, '').replace(/\^\[[^\n"^]*\]"/g, '"').replace(/\[([^\][]+)\]\([^()]*\)/g, '$1').replace(/<[^<>]+>/g, '').replace(/`/g, '')
  .replace(/^> ?/gm, '').replace(/^\[![^\]]*\][-+]? ?/gm, '').replace(/^#{2,6} (.+)$/gm, '**$1.**').replace(/^\^[\w-]+$/gm, '')
  .split('\n').filter(l => !/^\|[-| :]+\|$/.test(l.trim()))
  .map(l => l.trim().startsWith('|') ? l.trim().replace(/^\||\|$/g, '').split('|').map(c => c.trim()).filter(Boolean).reduce((a, c, i) => (i === 0 ? c + ':' : a + (i === 1 ? ' ' : ' / ') + c), '') : l.trimEnd())
  .join('\n').replace(/\n{3,}/g, '\n\n').trim()
/** Older books: "Starting at 6th level, you..." says what the level heading already says. */
const modern = t => t
  .replace(/(?:^|(?<=\n))(?:Starting at|Beginning at|At|When you reach|Also starting at|Beginning when you choose this [\w ]+? at|When you (?:choose|adopt|join|take|enter|swear|gain) (?:this|the|your|an?) [\w' ]+? at|Starting when you (?:choose|enter) this [\w ]+? at) \d+(?:st|nd|rd|th) level,? (?:in this class,? )?([a-z])/g, (_, c) => c.toUpperCase())
  .replace(/\b(short|long) rest\b/g, (_, w) => w[0].toUpperCase() + w.slice(1) + ' Rest').replace(/\bbonus action\b/g, 'Bonus Action').replace(/\breaction\b/g, 'Reaction')
  .replace(/\b(advantage|disadvantage) on\b/g, (_, w) => w[0].toUpperCase() + w.slice(1) + ' on').replace(/\bhit points\b/g, 'Hit Points')

/** "### Name (Level 3)" sections of a class or subclass page. Uses that only say "you get this again" are left out. */
function features(md) {
  const part = (md.split(/\n## (?:Class|Subclass) Features\n/)[1] || '').split(/\n## /)[0]
  return part.split(/\n### /).slice(1).map(s => {
    const [head, ...rest] = s.split('\n'), m = head.match(/^(.*) \(Level (\d+)\)$/)
    return m && { name: m[1].trim(), level: +m[2], text: clean(rest.join('\n')) }
  }).filter(Boolean)
}
/** Columns of the class table: name -> { level: value }, only where it changes. */
function table(md) {
  const heads = [...md.matchAll(/<th class="(?:value|spellSlot)">(.*?)<\/th>/g)].map(m => m[1].replace(/<[^<>]+>/g, ""))
  const out = Object.fromEntries(heads.map(h => [h, {}]))
  let level = 0
  for (const row of md.matchAll(/<tr class="class-progression"><td class"level">.*/g)) {
    level++
    ;[...row[0].matchAll(/<td class="(?:value|spellSlot)">([^<]*)<\/td>/g)].forEach((m, i) => { out[heads[i]][level] = m[1] })
  }
  return out
}
const numbers = t => Object.fromEntries(Object.entries(t).map(([l, v]) => [l, Number.parseInt(v.replace('—', '0').replace('+', '')) || 0]))

const SKIP = /^(Ability Score Improvement|Epic Boon|Subclass Feature|[A-Z]\w+ Subclass|Spellcasting|.* Spells|(Maneuver|Metamagic|Eldritch Invocation|Rune|Arcane Shot) Options)$/
const TITLE_SMALL = new Set(['of', 'the', 'from', 'and', 'to', 'in', 'with', 'or', 'a', 'an', 'into', 'on'])
/** Names of every spell in both packs, to write the older books' lower case names properly. */
const spellNames = {}
for (const p of ['srd', 'expanded']) for (let l = 0; l < 10; l++) {
  const f = path.join(HERE, '..', 'rules', p, 'spells', `level-${l}.json`)
  if (fs.existsSync(f)) for (const s of JSON.parse(read(f))) spellNames[s.name.toLowerCase()] = s.name
}
const unknownSpells = new Set()
const spellName = n => spellNames[n.toLowerCase()] ?? (unknownSpells.add(n), n.split(' ').map((w, i) => i && TITLE_SMALL.has(w) ? w : w[0].toUpperCase() + w.slice(1)).join(' '))
/** The always-prepared spells of a subclass: rows with one level and a list of spells. */
function spellTable(f, min) {
  const out = {}
  for (const row of f.matchAll(/^(\d+)(?:st|nd|rd|th)?: (.+)$/gm)) {
    const names = row[2].split(/,\s*/).map(x => x.trim().replace(/\*$/, '')).filter(Boolean)
    if (!names.some(n => n.toLowerCase() in spellNames)) continue // another table, such as how your magic looks
    ;(out[Math.max(min, +row[1])] ??= []).push(...names.map(spellName))
  }
  return out
}

const LONG = 700, long = []
/** Effects that features bring, by pack: written to conditions.json. */
const effects = { srd: [], expanded: [] }
const REST = /\b(?:Whenever|When|As|After) you finish a (?:Short|Long)(?: or (?:Short|Long))? Rest\b/

/**
 * Makes the short notations in the mechanics complete: dice without a level count from the level of the feature, and an
 * effect written out in a feature moves to the conditions file.
 */
function finish(f, level, at) {
  const o = { ...f }
  if (o.rolls) o.rolls = o.rolls.map(({ dice, ...r }) => {
    const table = typeof dice === 'string' ? { [level]: dice } : dice
    return { ...r, ...(table && Object.values(table).some(d => d !== '0') ? { dice: table } : {}) }
  })
  for (const r of o.rolls ?? []) for (const k of Object.keys(r)) if (r[k] == null) delete r[k]
  if (o.effect && typeof o.effect === 'object') {
    const { id, name, ...e } = o.effect
    effects[at.srd ? 'srd' : 'expanded'].push({ id, name: name ?? f.name, source: at.source, kind: 'feature', ...e })
    o.effect = id
  }
  if (o.options) o.options = o.options.map(x => finish(x, level, at))
  for (const k of Object.keys(o)) if (o[k] === undefined) delete o[k]
  if ((o.text ?? '').length > LONG) long.push(`${at.name} / ${f.name} (${o.text.length})`)
  if (REST.test(o.text ?? '') && !o.restPrompt) console.warn(`  ${at.name} / ${f.name}: "finish a rest" without a restPrompt`)
  return o
}

/** Adds the mechanics of a feature to its text. `null` leaves the feature out, `level` moves it, `text` replaces the text. */
function build(list, mech, used, add = {}, at) {
  const out = {}
  const put = (level, f) => { (out[level] ??= []).push(finish(f, level, at)) }
  const seen = new Set()
  for (const f of list) {
    if (seen.has(f.name) || (SKIP.test(f.name) && !(f.name in mech))) continue // the same name again: the app follows the level
    seen.add(f.name)
    used.add(f.name)
    const m = mech[f.name]
    if (m === null) continue
    const { level, text, ...rest } = m ?? {}
    put(level ?? f.level, { name: f.name, text: text ?? f.text, ...rest })
  }
  for (const [level, fs_] of Object.entries(add)) for (const f of fs_) put(+level, f)
  return Object.fromEntries(Object.entries(out).sort((a, b) => Number(a[0]) - Number(b[0])))
}

/** The mechanics of both folders together; `options` by type and then by name. */
async function mechanics(cls) {
  const found = []
  for (const dir of [path.join(HERE, 'mechanics'), path.join(HERE, '..', 'rules', 'expanded', 'mechanics')]) {
    const f = path.join(dir, cls + '.mjs')
    if (fs.existsSync(f)) found.push((await import(pathToFileURL(f))).default)
  }
  const options = {}
  for (const m of found) for (const [type, o] of Object.entries(m.options ?? {})) options[type] = { ...options[type], ...o }
  return { class: found.find(m => m.class)?.class, subclasses: Object.assign({}, ...found.map(m => m.subclasses)), options }
}
const file = (pack, rel) => path.join(RULES, pack, rel)
const write = (pack, rel, json) => {
  if (dry) return
  fs.mkdirSync(path.dirname(file(pack, rel)), { recursive: true })
  fs.writeFileSync(file(pack, rel), JSON.stringify(json, null, 1) + '\n')
}
/** Puts records into a list file, in the place of those with the same key. */
const upsert = (pack, rel, records, key) => {
  if (!records.length) return
  const have = fs.existsSync(file(pack, rel)) ? JSON.parse(read(file(pack, rel))) : []
  for (const r of records) { const i = have.findIndex(x => x[key] === r[key]); if (i < 0) have.push(r); else have[i] = r }
  write(pack, rel, have)
}

/** The page of an option: the 2024 book first. Fighting Styles are feats. */
function option(type, name, mech) {
  const slug = name.toLowerCase().replace(/['’]/g, '').replace(/[^a-z0-9]+/g, '-')
  const f = ['xphb', 'xge', 'tce'].map(b => path.join(vault, type === 'fightingStyle' ? 'feats' : 'optional-features', `${slug}-${b}.md`)).find(f => fs.existsSync(f))
  if (!f) { console.warn(`No page for the option ${name}`); return null }
  const page = read(f), code = f.match(/-(\w+)\.md$/)[1]
  const pre = (page.match(/\*\*Prerequisite\*\*: (.+)/) || [, ''])[1]
  const body = clean(page.split(/\n\*Source: .*\n/)[1].replace(/\*\*Prerequisite\*\*: .+/, ''))
  const srd = isSrd(page) || name === 'Blessed Warrior' // in the SRD as part of the Paladin
  const minLevel = +(pre.match(/Level (\d+)/i) || [, 1])[1], need = pre.match(/pact of the \w+|thirsting blade/i)
  const source = [...(srd ? ['SRD5.5'] : []), BOOK[code]]
  const { text, classes, ...rest } = mech
  return { srd, record: { type, name, source, ...(minLevel > 1 ? { minLevel } : {}),
    ...(need ? { requires: need[0].toLowerCase().replace(/(^|\s)(?!of|the)\w/g, c => c.toUpperCase()) } : {}), ...(classes ? { classes } : {}),
    ...finish({ name, text: text ?? (code === 'xphb' ? body : modern(body)), ...rest }, Math.max(minLevel, 1), { srd, source, name: type }) } }
}
const list = s => s.split(/,\s*(?:and |or )?| and | or /).map(x => x.trim().replace(/\.$/, '')).filter(Boolean)

for (const cls of only) {
  const mech = await mechanics(cls), page = read(path.join(vault, 'classes', cls + '-xphb.md'))
  const name = page.match(/^# (.+)$/m)[1]
  if (mech.class) {
    const field = k => clean((page.match(new RegExp(`\\*\\*${k}\\*\\*: (.+)`)) || [, ''])[1]).replace(/\*/g, '')
    const t = table(page), col = n => t[n] && numbers(t[n])
    const pact = !!t['Slot Level']
    const slots = pact
      ? Object.fromEntries(Object.entries(col('Spell Slots')).map(([l, n]) => [l, [...Array(Number.parseInt(t['Slot Level'][l].match(/\d/)[0]) - 1).fill(0), n]]))
      : t['1st'] ? Object.fromEntries(Array.from({ length: 20 }, (_, i) => i + 1).map(l => [l, ['1st', '2nd', '3rd', '4th', '5th', '6th', '7th', '8th', '9th'].map(h => t[h] ? numbers(t[h])[l] : 0).filter(Boolean)]).filter(([, s]) => s.length)) : {}
    const skills = field('Skill Proficiencies'), armor = field('Armor Training').toLowerCase()
    const start = clean(page.match(/\*\*Starting Equipment:\*\* (.+)/)[1]).replace(/\*/g, '')
    const feats = features(page), used = new Set()
    const at = re => feats.filter(f => re.test(f.name)).map(f => f.level)
    const { features: fm = {}, add, ...rest } = mech.class
    const record = {
      id: cls, name, source: ['SRD5.5', 'PHB5.5'], edition: '2024 rules (SRD 5.2)', hitDie: +page.match(/\*\*Hit Dice\*\*: 1d(\d+)/)[1], maxLevel: 20,
      equipment: start.replace(/^Choose A(?:, B, or C| or B):/, m => m),
      saveProficiencies: list(field('Saving Throw Proficiencies')).map(x => ABIL[x]),
      skillChoices: { count: +(skills.match(/\d+/) || [2])[0], from: !skills.includes(':') ? 'any' : list(skills.replace(/^Choose \d+: /, '')) },
      weapons: rest.weapons ?? [/simple/i, /martial/i].flatMap((re, i) => re.test(field('Weapon Proficiencies')) && !(i === 1 && /Martial weapons that/.test(field('Weapon Proficiencies'))) ? [['simple', 'martial'][i]] : []),
      armor: ['light', 'medium', 'heavy', 'shield'].filter(a => armor.includes(a)),
      asiLevels: at(/^(Ability Score Improvement|Epic Boon)$/), subclassLevel: 3,
      ...(t.Cantrips ? { cantrips: col('Cantrips') } : {}), ...(t['Prepared Spells'] ? { prepared: col('Prepared Spells') } : {}), slots,
      ...rest, features: build(feats, fm, used, add, { srd: true, source: ['SRD5.5', 'PHB5.5'], name }),
    }
    for (const k of Object.keys(fm)) if (!used.has(k)) console.warn(`${cls}: no feature called "${k}"`)
    write('srd', `class/${cls}.json`, record)
    console.log(`${name}: ${Object.values(record.features).flat().length} features. Columns: ${Object.keys(t).join(', ')}`)
  }
  for (const f of fs.readdirSync(path.join(vault, 'classes')).filter(f => f.startsWith(`${cls}-xphb-`))) {
    const s = read(path.join(vault, 'classes', f)), code = s.match(/compendium\/src\/5e\/([\w-]+)/)[1]
    if (!sources.includes(code)) continue
    const id = s.match(/subclass\/[\w-]+\/([\w-]+)/)[1], title = s.match(/^# (.+)$/m)[1]
    if (!(id in mech.subclasses)) { if (cls !== 'cleric') console.log(`  no mechanics for ${cls} ${id} (${code}): skipped`); continue }
    const { features: fm = {}, add, ...rest } = mech.subclasses[id]
    const old = code === 'xge' || code === 'tce'
    let feats = features(s).map(x => ({ ...x, level: Math.max(3, x.level), text: old ? modern(x.text) : x.text, name: x.name.replace(/^Channel Divinity: /, '') }))
    const table = feats.filter(x => /Spells$/.test(x.name) && /^\d+(?:st|nd|rd|th)?: /m.test(x.text) && !(x.name in fm))
    const used = new Set(), spells = {}
    for (const x of table) for (const [l, n] of Object.entries(spellTable(x.text, 3))) (spells[l] ??= []).push(...n)
    feats = feats.filter(x => !table.includes(x))
    const srd = isSrd(s)
    const record = { class: cls, id, name: title, source: [...(srd ? ['SRD5.5'] : []), BOOK[code]], ...(old ? { note: 'Written for the 2014 rules.' } : {}),
      ...(Object.keys(spells).length ? { spells } : {}), ...rest, features: build(feats, fm, used, add, { srd, source: [...(srd ? ['SRD5.5'] : []), BOOK[code]], name: title }) }
    for (const k of Object.keys(fm)) if (!used.has(k)) console.warn(`${cls}/${id}: no feature called "${k}"`)
    write(srd ? 'srd' : 'expanded', `subclass/${cls}-${id}.json`, record)
  }
}
for (const cls of only) {
  const { options } = await mechanics(cls)
  const made = Object.entries(options).flatMap(([type, o]) => Object.entries(o).map(([name, m]) => option(type, name, m))).filter(Boolean)
  for (const pack of ['srd', 'expanded']) upsert(pack, 'options/options.json', made.filter(o => o.srd === (pack === 'srd')).map(o => o.record), 'name')
  if (made.length) console.log(`${cls}: ${made.length} options`)
}
for (const pack of ['srd', 'expanded']) upsert(pack, 'conditions/conditions.json', effects[pack], 'id')

// What each mastery property does, and which weapon has which
const MASTERY = {
  Slow: ['Club', 'Javelin', 'Light Crossbow', 'Sling', 'Whip', 'Longbow', 'Musket'], Nick: ['Dagger', 'Light Hammer', 'Sickle', 'Scimitar'],
  Push: ['Greatclub', 'Pike', 'Warhammer', 'Heavy Crossbow'], Vex: ['Handaxe', 'Dart', 'Shortbow', 'Rapier', 'Shortsword', 'Blowgun', 'Hand Crossbow', 'Pistol'],
  Sap: ['Mace', 'Spear', 'Flail', 'Longsword', 'Morningstar', 'War Pick'], Topple: ['Quarterstaff', 'Staff', 'Wooden Staff', 'Battleaxe', 'Lance', 'Maul', 'Trident'],
  Graze: ['Glaive', 'Greatsword'], Cleave: ['Greataxe', 'Halberd'],
}
if (fs.existsSync(path.join(vault, 'item-mastery.md'))) {
  const texts = read(path.join(vault, 'item-mastery.md')).split(/\n## /).slice(1).map(s => ({ name: s.split('\n')[0].trim(), text: clean(s.split('\n').slice(1).filter(l => !l.startsWith('_Source')).join('\n')) }))
  write('srd', 'masteries/masteries.json', texts.filter(m => m.name in MASTERY))
  const of = Object.fromEntries(Object.entries(MASTERY).flatMap(([m, l]) => l.map(w => [w, m]))), items = JSON.parse(read(file('srd', 'items/items.json')))
  for (const i of items) if (i.weaponType) { if (of[i.name]) i.mastery = of[i.name]; else if (!i.rarity) console.warn(`No mastery for ${i.name}`) }
  write('srd', 'items/items.json', items)
}
if (long.length) console.log('Long texts: ' + long.join('; '))
if (unknownSpells.size) console.log('Spells not in the rules: ' + [...unknownSpells].join(', '))

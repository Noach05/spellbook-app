#!/usr/bin/env node
// Import 5e compendium markdown (ttrpg-convert-cli output, e.g. an Obsidian vault's "CLI" folder) into the rules packs.
// Runs with Node (no Python needed), works the same in PowerShell and bash:
//   node tools/import.mjs "<path to CLI folder>" [--source xphb] [--only spells,feats,backgrounds,races,items] [--dry-run]
// --class Cleric limits spells to one class list. --new never replaces a spell that is already there (older books whose
// spells were reprinted in the 2024 PHB), e.g. --source xge --only spells --class Cleric --new.
// --magic also imports magic items (rarity, attunement), e.g. --source xdmg --magic --only items.
// Records marked "Available in the SRD" go to rules/srd, everything else to rules/expanded (private, never commit).
// Spells and items are replaced by name (the imported text is the source of truth). Feats, backgrounds and species
// are only added when no pack has that name yet, so hand-tuned records (mechanics like "limit", "lineage") are kept.
// Run tools/tag_sources.mjs afterwards: it adds the source books. Without them the app hides expanded records.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const args = process.argv.slice(2)
const opt = (k, d) => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : d }
const folder = args.find((a, i) => !a.startsWith('--') && !['--source', '--only', '--class'].includes(args[i - 1]))
if (!folder) { console.error('Usage: node tools/import.mjs <CLI folder> [--source xphb] [--only spells,feats,backgrounds,races,items] [--dry-run]'); process.exit(1) }
const source = opt('--source', 'xphb')
const only = (opt('--only', 'spells,feats,backgrounds,races,items')).split(',')
const onlyClass = opt('--class', null), onlyNew = args.includes('--new')
const dry = args.includes('--dry-run')
const RULES = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'rules')
const PACKS = ['srd', 'expanded']

// ---------- markdown helpers ----------
const read = f => fs.readFileSync(f, 'utf8').replace(/\r\n/g, '\n')
const files = sub => { const d = path.join(folder, sub); return fs.existsSync(d) ? fs.readdirSync(d).filter(f => f.endsWith('.md')).map(f => path.join(d, f)) : [] }
const fromSource = s => s.includes(`ttrpg-cli/compendium/src/5e/${source}\n`)
const isSrd = s => /Available in the [^*\n]*SRD/.test(s)
const body = s => s.startsWith('---') ? s.split('\n---\n').slice(1).join('\n---\n') : s
const title = b => (b.match(/^# (.+)$/m) || [])[1]?.trim()
/** Links to plain text, no images, backticks, html or block anchors; markdown tables to "a: b / c" lines. */
function clean(t) {
  return t
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/<[^>]+>/g, '')
    .replace(/`/g, '')
    .replace(/^#{2,6} (.+)$/gm, '**$1.**')
    .replace(/^\^[\w-]+$/gm, '')
    .split('\n').filter(l => !/^\|[-| :]+\|$/.test(l.trim()))
    .map(l => l.trim().startsWith('|') ? l.trim().replace(/^\||\|$/g, '').split('|').map(c => c.trim()).filter(Boolean)
      .reduce((a, c, i) => i === 0 ? c + ':' : a + (i === 1 ? ' ' : ' / ') + c, '') : l)
    .join('\n').replace(/[ \t]+\n/g, '\n').replace(/\n{3,}/g, '\n\n').trim()
}
const sourceLine = /^\*Source:.*$/m
/** Limited uses written in the text: PB times per long rest, once per long rest, once per short or long rest. */
function limitOf(t) {
  if (/(equal to your Proficiency Bonus|Proficiency Bonus times)[\s\S]{0,200}?Long Rest/i.test(t))
    return { limit: /Short or Long Rest/i.test(t) ? 'short' : 'long', count: 'pb', uses: 'PB / ' + (/Short or Long Rest/i.test(t) ? 'short rest' : 'long rest') }
  if (/can't (use|do) (it|this|so) again until you finish a Short or Long Rest/i.test(t)) return { limit: 'short', uses: '1 / short rest' }
  if (/can't (use|do) (it|this|so) again until you finish a Long Rest/i.test(t)) return { limit: 'long', uses: '1 / long rest' }
  return {}
}
const TYPES = 'Bludgeoning|Piercing|Slashing|Acid|Cold|Fire|Force|Lightning|Necrotic|Poison|Psychic|Radiant|Thunder'
/** Damage types the wearer is resistant or immune to ("you have Resistance to Cold damage"). Potions and "attacks from..." are skipped. */
function defencesOf(text, category = '') {
  if (/potion/i.test(category)) return {}
  const find = word => {
    const m = text.replace(/\*\*/g, '').match(new RegExp(`you (?:also )?have (?:a \\+\\d bonus [^.]*?)?${word} to ((?:(?:${TYPES}|and|the Poisoned condition)[, ]*)+) ?damage`, 'i'))
    return m ? [...new Set((m[1].match(new RegExp(TYPES, 'gi')) || []).map(x => x[0].toUpperCase() + x.slice(1).toLowerCase()))] : []
  }
  const resist = find('Resistance'), immune = find('Immunity')
  return { ...(resist.length ? { resist } : {}), ...(immune.length ? { immune } : {}) }
}
const ABIL = { Strength: 'str', Dexterity: 'dex', Constitution: 'con', Intelligence: 'int', Wisdom: 'wis', Charisma: 'cha' }

// ---------- pack files ----------
const cache = {}
function load(pack, rel) {
  const p = path.join(RULES, pack, rel)
  if (!(p in cache)) cache[p] = fs.existsSync(p) ? JSON.parse(read(p)) : []
  return cache[p]
}
const has = (rel, name) => PACKS.some(p => load(p, rel).some(r => r.name === name))
function put(pack, rel, rec, replace) {
  if (!replace && has(rel, rec.name)) return false
  for (const p of PACKS) { const a = load(p, rel); const i = a.findIndex(r => r.name === rec.name); if (i >= 0) a.splice(i, 1) }
  load(pack, rel).push(rec)
  return true
}
const count = {}
const note = (k, pack) => { count[k] ??= { srd: 0, expanded: 0 }; count[k][pack]++ }

// ---------- spells ----------
if (only.includes('spells')) for (const f of files('spells')) {
  const s = read(f); if (!fromSource(s)) continue
  const b = body(s)
  const m = b.match(/^\*(cantrip|(\d)\w+-level), (\w+)( \(ritual\))?\*/m); if (!m) continue
  const g = k => clean((b.match(new RegExp('\\*\\*' + k + ':\\*\\* (.+)')) || [, ''])[1]).trim()
  const tail = (b.split('- **Duration:**')[1] || '').split('\n').slice(1).join('\n').split('**Classes**')[0].replace(sourceLine, '')
  const paras = tail.trim().split('\n\n').map(clean).filter(Boolean)
  const hi = paras.filter(p => /^\*\*?(Cantrip Upgrade|Using a Higher)/.test(p))
  const classes = [...new Set((s.match(/^classes:\n((?:- .+\n)+)/m)?.[1] || '').split('\n').map(l => l.replace(/^- /, '').trim()).filter(l => l && !l.includes('(')))]
  if (onlyClass && !classes.includes(onlyClass)) continue
  const dur = g('Duration'), level = m[1] === 'cantrip' ? 0 : +m[2], pack = isSrd(s) ? 'srd' : 'expanded'
  put(pack, `spells/level-${level}.json`, {
    name: title(b), level, school: m[3], ritual: !!m[4], time: g('Casting time'), range: g('Range'), components: g('Components'),
    duration: dur, concentration: dur.startsWith('Concentration'), text: paras.filter(p => !hi.includes(p)).join('\n\n'),
    higher: hi.length ? hi[0].replace(/^\*\*[^*]+\*\*\s*/, '').trim() : '', classes,
  }, !onlyNew) && note('spells', pack)
}

// ---------- feats ----------
const SKIP_FEATS = new Set(['Magic Initiate']) // modelled per spell list: "Magic Initiate (Wizard)" etc.
if (only.includes('feats')) for (const f of files('feats')) {
  const s = read(f); if (!fromSource(s)) continue
  const b = body(s), name = title(b)
  if (SKIP_FEATS.has(name)) continue
  const pre = (b.match(/^\*\*Prerequisite\*\*: (.+)$/m) || [])[1] || ''
  if (/Fighting Style/i.test(pre)) continue // no class here has Fighting Style yet
  const lvl = +(pre.match(/(\d+)(st|nd|rd|th)/) || [])[1] || 0
  let text = b.split('\n').filter(l => !/^# |^\*Source:|^\*\*Prerequisite/.test(l)).join('\n')
  text = clean(text).replace(/^You gain the following benefits\.\s*/m, '')
  const rec = { name, ...(pre ? { minLevel: lvl || 4 } : { origin: true }) }
  if (pre && !/^\d+(st|nd|rd|th)$/.test(pre.trim())) rec.prerequisite = clean(pre)
  const ai = text.match(/\*\*Ability Score Increase\.\*\* Increase (?:your ([A-Za-z, ]+?)(?: score)?|one ability score of your choice) by 1, to a maximum of (\d+)\.\s*/)
  if (ai) {
    const from = ai[1] ? ai[1].split(/,\s*|\s+or\s+/).map(w => ABIL[w.replace(/^or /, '').trim()]).filter(Boolean) : 'any'
    rec.abilityIncrease = { amount: 1, from, max: +ai[2] }
    text = text.replace(ai[0], '').trim()
  }
  if (/\*\*Repeatable\.\*\*/.test(text)) rec.repeatable = true
  Object.assign(rec, limitOf(text))
  rec.text = text + (rec.abilityIncrease ? '\n\n+1 ability (applied by the app).' : '')
  const pack = isSrd(s) ? 'srd' : 'expanded'
  put(pack, 'feats/feats.json', rec, false) && note('feats', pack)
}

// ---------- backgrounds ----------
if (only.includes('backgrounds')) for (const f of files('backgrounds')) {
  const s = read(f); if (!fromSource(s)) continue
  const b = body(s), field = k => clean((b.match(new RegExp('\\*\\*' + k + '\\.\\*\\* (.+)')) || [, ''])[1]).trim()
  const rec = {
    name: title(b),
    abilities: field('Ability Scores').split(/,\s*/).map(a => ABIL[a.trim()]).filter(Boolean),
    feat: field('Feat'),
    skills: field('Skill Proficiencies').split(/,\s*| and /).map(x => x.trim()).filter(Boolean),
    tool: field('Tool Proficiency') || undefined,
    equipment: field('Equipment') || undefined,
  }
  if (rec.abilities.length !== 3 || !rec.feat) continue
  const pack = isSrd(s) ? 'srd' : 'expanded'
  put(pack, 'backgrounds/backgrounds.json', rec, false) && note('backgrounds', pack)
}

// ---------- species ----------
if (only.includes('races')) for (const f of files('races')) {
  const s = read(f); if (!fromSource(s)) continue
  const b = body(s), name = title(b)
  const size = clean((b.match(/\*\*Size\*\*: (.+)/) || [, 'Medium'])[1])
  const speed = +((b.match(/\*\*Speed\*\*: (\d+)/) || [, 30])[1])
  const traitsMd = (b.split('## Traits')[1] || '').split(/\n## /)[0]
  const traits = traitsMd.split(/\n### /).slice(1).map(sec => {
    const [n, ...rest] = sec.split('\n'), text = clean(rest.join('\n'))
    return { name: n.trim(), text, ...limitOf(text) }
  })
  if (!traits.length) continue
  const pack = isSrd(s) ? 'srd' : 'expanded'
  put(pack, 'races/races.json', { name, size, speed, traits }, false) && note('races', pack)
}

// ---------- items (mundane equipment) ----------
function gp(c) { const m = (c || '').replace(/,/g, '').match(/([\d.]+)\s*(pp|gp|ep|sp|cp)/); return m ? +m[1] * { pp: 10, gp: 1, ep: 0.5, sp: 0.1, cp: 0.01 }[m[2]] : null }
if (only.includes('items')) for (const f of files('items')) {
  const s = read(f); if (!fromSource(s)) continue
  const rarity = (s.match(/ttrpg-cli\/item\/rarity\/([\w-]+)/) || [])[1]
  const magic = rarity && rarity !== 'none'
  if (magic && !args.includes('--magic')) continue // magic items only with --magic (e.g. --source xdmg --magic)
  const b = body(s), name = title(b)
  const cost = (b.match(/\*\*Cost\*\*: (.+)/) || [])[1]
  if (!cost && !magic) continue // group pages ("Arcane Focus") have no cost
  const category = clean((b.split('\n').find(l => /^\*[^*S][^*]*\*\s*$/.test(l)) || '*Gear*').replace(/\*/g, ''))
  const weight = +((b.match(/\*\*Weight\*\*: ([\d.]+)/) || [, 0])[1])
  const dmgBlock = (b.match(/\*\*Damage\*\*:(.*(?:\n {2,}- .+)*)/) || [, ''])[1]
  const damage = clean(dmgBlock.split('\n').map(l => l.replace(/^\s*-\s*/, '').trim()).filter(Boolean).join('; '))
  const properties = clean((b.match(/\*\*Properties\*\*: (.+)/) || [, ''])[1])
  const acLine = clean((b.match(/\*\*Armor Class\*\*: (.+)/) || [, ''])[1])
  const desc = clean(b.split('\n').filter(l => !/^# |^\*[^*]|^- \*\*|^\s+- |^!\[/.test(l)).join('\n').replace(sourceLine, '')).split('\n\n').filter(p => !p.startsWith('*Source')).join('\n\n')
  const rec = { name, category, costGp: cost ? gp(cost) : null, cost: cost ? clean(cost) : '', weight }
  // Proficiency groups from the tags: weapon/simple|martial, armor/light|medium|heavy|shield
  const wt = (s.match(/ttrpg-cli\/item\/weapon\/(simple|martial)/) || [])[1]
  if (wt) rec.weaponType = wt
  const at = /shield/i.test(category) ? 'shield' : (s.match(/ttrpg-cli\/item\/armor\/(light|medium|heavy)/) || [])[1]
  if (at) rec.armorType = at
  if (magic) {
    rec.rarity = rarity.replace(/-/g, ' ')
    if (/requires attunement/i.test(b)) rec.attunement = true
    // Flat bonuses the sheet applies while the item is equipped (and attuned if needed)
    const ac = clean(b).match(/(?:gain|have) a \+(\d) bonus to (?:your )?Armor Class/i)
    if (ac && !/transfer/i.test(b)) rec.acBonus = +ac[1] // Defender-style "transfer the bonus" items are left out
    if (/bonus to Armor Class(?:,| and) saving throws/i.test(clean(b))) rec.saveBonus = +ac[1]
    if (!/Warlock spells/.test(b)) { // Rod of the Pact Keeper
      const both = clean(b).match(/spell save DC and spell attack bonus each increase by (\d)/i)
      const hit = both || clean(b).match(/(?:gain|have) a \+(\d) bonus to (?:[^.]* and )?spell attack rolls/i)
      if (hit) rec.spellAttackBonus = +hit[1]
      if (both) rec.spellDcBonus = +both[1]
    }
  }
  if (damage) rec.damage = damage
  if (properties) rec.properties = properties
  if (acLine) {
    const shield = /shield/i.test(category) ? acLine.match(/(\d+)/) : acLine.match(/^\+(\d+)/)
    if (shield) rec.shieldBonus = +shield[1]
    else {
      rec.armorBase = +((acLine.match(/^(\d+)/) || [, 10])[1])
      rec.dexMax = /Dex/i.test(acLine) ? +((acLine.match(/max (\d+)/) || [, 99])[1]) : 0
    }
    rec.ac = acLine
  }
  if (/Requires (\d+) STR/.test(b)) rec.strength = +b.match(/Requires (\d+) STR/)[1]
  if (/disadvantage on Stealth/i.test(b)) rec.stealthDisadvantage = true
  if (desc) rec.text = desc
  if (magic) Object.assign(rec, defencesOf(desc, category + name))
  const pack = isSrd(s) ? 'srd' : 'expanded'
  put(pack, 'items/items.json', rec, true) && note('items', pack)
}

// ---------- write ----------
for (const [p, a] of Object.entries(cache)) {
  if (!a.length && !fs.existsSync(p)) continue
  if (p.includes(`${path.sep}spells${path.sep}`) || p.endsWith('items.json')) a.sort((x, y) => x.name.localeCompare(y.name))
  if (dry) continue
  fs.mkdirSync(path.dirname(p), { recursive: true })
  fs.writeFileSync(p, JSON.stringify(a, (k, v) => v === undefined ? undefined : v, 1) + '\n')
}
for (const [k, v] of Object.entries(count)) console.log(`${k}: ${v.srd} to srd, ${v.expanded} to expanded`)
console.log(dry ? '(dry run, nothing written)' : 'done')

#!/usr/bin/env node
// Tags every rules record with the books it is in (`source`, ids from rules/srd/books/books.json) and writes a private
// index of everything per book to rules/expanded/INDEX.md. Safe to run again; run it after an import:
//   node tools/tag_sources.mjs "<path to the vault's CLI folder>"
// The book comes from the vault page with the same name. A record in the srd pack is also tagged SRD5.5.
// Records without a vault page keep the `source` they have; the script stops with an error if one has none.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const vault = process.argv[2]
if (!vault || !fs.existsSync(vault)) { console.error('Usage: node tools/tag_sources.mjs <CLI folder>'); process.exit(1) }
const RULES = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'rules')
/** Vault source code -> book id. Earlier groups win: a 2024 printing beats the older one with the same name. */
const GROUPS = [{ xphb: 'PHB5.5', xdmg: 'DMG5.5', xmm: 'MM5.5', rhw: 'R:HW', frhof: 'FR:HoF' }, { mpmm: 'MP:MotM14', xge: 'XGE14', tce: 'TCE14' }]
const books = JSON.parse(fs.readFileSync(path.join(RULES, 'srd/books/books.json'), 'utf8')).map(b => b.name)

const index = {} // "spells/Fireball" -> [vault codes]
for (const kind of ['spells', 'items', 'feats', 'races', 'backgrounds']) {
  const dir = path.join(vault, kind)
  for (const f of fs.existsSync(dir) ? fs.readdirSync(dir) : []) {
    if (!f.endsWith('.md')) continue
    const s = fs.readFileSync(path.join(dir, f), 'utf8').replace(/\r\n/g, '\n')
    const code = s.match(/ttrpg-cli\/compendium\/src\/5e\/([\w-]+)/)?.[1], name = s.match(/^# (.+)$/m)?.[1].trim()
    if (code && name) (index[`${kind}/${name}`] ??= new Set()).add(code)
  }
}
const fromVault = (kind, name) => {
  const codes = index[`${kind}/${name}`]
  if (codes) for (const g of GROUPS) { const b = Object.keys(g).filter(c => codes.has(c)).map(c => g[c]); if (b.length) return b }
  return null
}

const all = [] // [file, records or record, pack, kind]
for (const pack of ['srd', 'expanded']) for (const kind of fs.existsSync(path.join(RULES, pack)) ? fs.readdirSync(path.join(RULES, pack)) : []) {
  const dir = path.join(RULES, pack, kind)
  if (kind === 'books' || !fs.statSync(dir).isDirectory()) continue
  for (const f of fs.readdirSync(dir)) if (f.endsWith('.json')) all.push([path.join(dir, f), JSON.parse(fs.readFileSync(path.join(dir, f), 'utf8')), pack, kind])
}
const spellSource = {}, missing = [], out = Object.fromEntries(books.map(b => [b, {}]))
// spells first: an effect has the source of the spell that causes it
for (const [file, json, pack, kind] of all.sort((a, b) => Number(b[3] === 'spells') - Number(a[3] === 'spells'))) {
  const tag = r => {
    const own = Array.isArray(r.source) ? r.source.filter(b => b !== 'SRD5.5') : null
    let b = kind === 'conditions' && r.spell ? spellSource[r.spell]?.filter(x => x !== 'SRD5.5') : fromVault(kind, r.name)
    b ??= own?.length ? own : pack === 'srd' ? ['PHB5.5'] : null // classes, skills, conditions: SRD and PHB
    if (!b || b.some(x => !books.includes(x))) { missing.push(`${pack}/${kind}: ${r.name}`); return r }
    const source = pack === 'srd' ? ['SRD5.5', ...b] : b
    if (kind === 'spells') spellSource[r.name] = source
    for (const x of source) (out[x][kind] ??= []).push(r.name)
    const { name, source: _, ...rest } = r
    return r.id !== undefined && Object.keys(r)[0] === 'id' ? { id: r.id, name, source, ...Object.fromEntries(Object.entries(rest).filter(([k]) => k !== 'id')) } : { name, source, ...rest }
  }
  const next = Array.isArray(json) ? json.map(tag) : tag(json)
  if (!missing.length) all.find(x => x[0] === file)[4] = JSON.stringify(next, null, 1) + '\n'
}
if (missing.length) { console.error('No source for:\n' + missing.join('\n') + '\nAdd "source": ["<book id>"] to these records by hand. Nothing was written.'); process.exit(1) }
for (const [file, , , , text] of all) fs.writeFileSync(file, text)
const order = (a, b) => (a < b ? -1 : a > b ? 1 : 0)
let md = '# Rules by source book\n\nMade by `tools/tag_sources.mjs`. Private: it lists content from books you own.\n'
for (const b of books) {
  const n = Object.values(out[b]).reduce((a, x) => a + x.length, 0)
  md += `\n## ${b} (${n})\n` + Object.entries(out[b]).sort(([x], [y]) => order(x, y)).map(([k, v]) => `\n**${k}** (${v.length}): ${v.sort(order).join(', ')}\n`).join('')
  console.log(b.padEnd(10), n, Object.entries(out[b]).map(([k, v]) => `${k} ${v.length}`).join(', '))
}
fs.writeFileSync(path.join(RULES, 'expanded', 'INDEX.md'), md)

#!/usr/bin/env node
// Corrects which classes a spell is for. The tags on the vault's spell pages also count spells a class only gets through a
// feature (every Cleric, Druid and Wizard spell is "Bard", because of Magical Secrets); its class list pages don't.
//   node tools/fix_spell_lists.mjs "<path to CLI folder>" [--dry-run]
// Run it after tools/import.mjs.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [vault] = process.argv.slice(2), dry = process.argv.includes('--dry-run')
if (!vault || !fs.existsSync(vault)) { console.error('Usage: node tools/fix_spell_lists.mjs <CLI folder> [--dry-run]'); process.exit(1) }
const RULES = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'rules')
const lists = {}
for (const cls of ['Artificer', 'Bard', 'Cleric', 'Druid', 'Paladin', 'Ranger', 'Sorcerer', 'Warlock', 'Wizard']) {
  const f = path.join(vault, 'lists', `list-spells-classes-${cls.toLowerCase()}.md`)
  if (fs.existsSync(f)) lists[cls] = new Set([...fs.readFileSync(f, 'utf8').matchAll(/^- \[([^\]]+)\]/gm)].map(m => m[1]))
}
const changes = {}
for (const pack of ['srd', 'expanded']) for (let l = 0; l < 10; l++) {
  const f = path.join(RULES, pack, 'spells', `level-${l}.json`)
  if (!fs.existsSync(f)) continue
  const spells = JSON.parse(fs.readFileSync(f, 'utf8'))
  for (const s of spells) {
    const before = s.classes ?? []
    s.classes = [...new Set([...before.filter(c => !lists[c] || lists[c].has(s.name)), ...Object.keys(lists).filter(c => lists[c].has(s.name))])].sort((a, b) => (a < b ? -1 : 1))
    for (const c of before) if (!s.classes.includes(c)) (changes[`${c} loses`] ??= []).push(s.name)
    for (const c of s.classes) if (!before.includes(c)) (changes[`${c} gains`] ??= []).push(s.name)
  }
  if (!dry) fs.writeFileSync(f, JSON.stringify(spells, null, 1) + '\n')
}
for (const [k, v] of Object.entries(changes)) console.log(`${k} ${v.length}: ${v.slice(0, 12).join(', ')}${v.length > 12 ? '...' : ''}`)

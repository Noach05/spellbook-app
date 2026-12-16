// Merges the rule packs into one object, like RulesLoader.java in the backend. Used when building the version without a backend.
import fs from 'node:fs'
import path from 'node:path'

const files = dir => (fs.existsSync(dir) ? fs.readdirSync(dir).filter(f => f.endsWith('.json') && !f.startsWith('_')).sort() : [])
const read = (...p) => JSON.parse(fs.readFileSync(path.join(...p), 'utf8'))
const base = f => f.replace(/\.json$/, '')

export function mergeRules(root, packs) {
  const out = {}
  const dirs = packs.filter(p => fs.existsSync(path.join(root, p)))
  for (const p of dirs) for (const f of files(path.join(root, p, 'class'))) out['classes/' + base(f)] ??= { ...read(root, p, 'class', f), pack: p }
  for (const p of dirs) for (const f of files(path.join(root, p, 'subclass'))) {
    const { id, class: cls, ...sub } = read(root, p, 'subclass', f)
    const c = out['classes/' + cls]
    if (c) (c.subclasses ??= {})[id] = { ...sub, pack: p }
  }
  for (const p of dirs) {
    const folders = fs.readdirSync(path.join(root, p), { withFileTypes: true }).filter(d => d.isDirectory() && d.name !== 'class' && d.name !== 'subclass')
    for (const { name } of folders) for (const f of files(path.join(root, p, name))) {
      const key = name === 'spells' ? 'spells/' + base(f) : base(f)
      for (const record of read(root, p, name, f)) out[key] = [...(out[key] ?? []).filter(x => x.name !== record.name), { ...record, pack: p }]
    }
  }
  out._packs = dirs.map(p => ({ id: p, ...read(root, p, 'pack.json') }))
  return out
}

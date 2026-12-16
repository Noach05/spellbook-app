import test from 'node:test'
import assert from 'node:assert/strict'
import { backendApi, browserApi } from './api.js'
import { mergeRules } from '../rules.mjs'

const memory = () => { const m = new Map(); return { getItem: k => m.get(k) ?? null, setItem: (k, v) => m.set(k, v) } }
const answer = (body, ok = true) => async () => ({ ok, status: ok ? 200 : 500, json: async () => body })

test('characters are saved, replaced and deleted in the browser', async () => {
  const storage = memory()
  const api = browserApi(storage, 'rules.json', answer({}))
  assert.deepEqual(await api.characters(), [])
  await api.save({ id: 'a', name: 'Mira' })
  await api.save({ id: 'b', name: 'Tom' })
  await api.save({ id: 'a', name: 'Mira the Wise' })
  // A new visit reads the same storage
  assert.deepEqual((await browserApi(storage, '', answer({})).characters()).map(c => c.name), ['Tom', 'Mira the Wise'])
  await api.remove('b')
  assert.deepEqual((await api.characters()).map(c => c.id), ['a'])
})

test('the rules are read from a file, and a missing file is an error', async () => {
  assert.deepEqual(await browserApi(memory(), 'rules.json', answer({ feats: [] })).rules(), { feats: [] })
  await assert.rejects(browserApi(memory(), 'rules.json', answer({}, false)).rules(), /HTTP 500/)
})

test('the backend gets the right requests', async () => {
  const calls = []
  const api = backendApi(async (url, o) => { calls.push((o?.method ?? 'GET') + ' ' + url); return { ok: true, json: async () => ({}) } })
  await api.rules(); await api.characters(); await api.save({ id: 'a' }); await api.remove('a')
  assert.deepEqual(calls, ['GET /api/rules', 'GET /api/characters', 'PUT /api/characters/a', 'DELETE /api/characters/a'])
  await assert.rejects(backendApi(answer({}, false)).remove('a'), /HTTP 500/)
})

test('the packed rules are complete and only the SRD', () => {
  const R = mergeRules(new URL('../../rules', import.meta.url).pathname.replace(/^\/([A-Z]:)/, '$1'), ['srd'])
  assert.deepEqual(R._packs.map(p => p.id), ['srd'])
  assert.ok(R._packs[0].attribution)
  assert.equal(R['classes/wizard'].subclasses.evocation.pack, 'srd')
  assert.ok(R['spells/level-3'].some(s => s.name === 'Fireball'))
  for (const key of ['races', 'feats', 'backgrounds', 'skills']) assert.ok(R[key].length > 0, key)
})

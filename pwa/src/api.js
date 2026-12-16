// Where the rules come from and where characters are saved. Both versions have the same four functions.

const json = r => (r.ok ? r.json() : Promise.reject(new Error('HTTP ' + r.status)))

/** The Spring Boot backend (docs/API.md). */
export const backendApi = (fetch = globalThis.fetch) => ({
  rules: () => fetch('/api/rules').then(json),
  characters: () => fetch('/api/characters').then(json),
  save: c => fetch('/api/characters/' + c.id, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(c) }).then(json),
  remove: id => fetch('/api/characters/' + id, { method: 'DELETE' }).then(r => (r.ok ? undefined : Promise.reject(new Error('HTTP ' + r.status)))),
})

const KEY = 'spellbook.characters'

/** Without a backend: the rules are a file next to the app, characters stay in this browser. */
export const browserApi = (storage, rulesUrl, fetch = globalThis.fetch) => {
  const all = () => JSON.parse(storage.getItem(KEY) ?? '[]')
  const write = list => storage.setItem(KEY, JSON.stringify(list))
  return {
    rules: () => fetch(rulesUrl).then(json),
    characters: async () => all(),
    save: async c => { write([...all().filter(x => x.id !== c.id), c]); return c },
    remove: async id => write(all().filter(x => x.id !== id)),
  }
}

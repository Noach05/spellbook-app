// Where the rules come from and where things are saved.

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

export const DEFAULT_SETTINGS = { theme: 'DARK', books: ['SRD5.5'], ownershipTold: false, components: true, componentsTold: false }

/** Always in this browser, also with a backend: settings, homebrew and portraits. Same as on Android. */
export const localStore = storage => {
  const read = (key, empty) => { try { return JSON.parse(storage.getItem('spellbook.' + key)) ?? empty } catch { return empty } }
  const write = (key, value) => storage.setItem('spellbook.' + key, JSON.stringify(value))
  return {
    settings: () => ({ ...DEFAULT_SETTINGS, ...read('settings', {}) }),
    saveSettings: s => write('settings', s),
    homebrew: () => read('homebrew', []),
    saveHomebrew: list => write('homebrew', list),
    /** Character id to a small picture as a data URL. */
    portraits: () => read('portraits', {}),
    savePortrait: (id, picture) => { const { [id]: _, ...rest } = read('portraits', {}); write('portraits', picture ? { ...rest, [id]: picture } : rest) },
  }
}

/** Random id, also on a page without https, where crypto.randomUUID doesn't exist. */
export const newId = () => globalThis.crypto.randomUUID?.() ??
  [...globalThis.crypto.getRandomValues(new Uint8Array(16))].map((b, i) => ([4, 6, 8, 10].includes(i) ? '-' : '') + b.toString(16).padStart(2, '0')).join('')

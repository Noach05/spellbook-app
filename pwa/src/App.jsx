import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { CircularProgress, ThemeProvider, useMediaQuery } from '@mui/material'
import { Library } from './core.js'
import { backendApi, browserApi, localStore, newId } from './api.js'
import { applyPalette, makeTheme } from './theme.js'
import { Btn } from './ui.jsx'
import { DiceProvider, MagicProvider, useMagic } from './Dice.jsx'
import Characters, { SettingsDialog } from './Characters.jsx'
import Create from './Create.jsx'
import LevelUp from './LevelUp.jsx'
import Sheet from './sheet/Sheet.jsx'
import Homebrew from './homebrew/Homebrew.jsx'
import Editor from './homebrew/Editor.jsx'

const pages = import.meta.env.MODE === 'pages'
const api = pages ? browserApi(localStorage, import.meta.env.BASE_URL + 'rules.json') : backendApi()
const local = localStore(localStorage)

const AppContext = createContext(null)
/** The whole app: book (the rules), chars, homebrew, settings and what changes them. */
export const useApp = () => useContext(AppContext)

/** The address after #, so the browser's Back button works: "/", "/new", "/homebrew", "/homebrew/edit", "/character/<id>/<tab or level-up>". */
function useRoute() {
  const read = () => location.hash.replace(/^#\/?/, '').split('/').filter(Boolean).map(decodeURIComponent)
  const [route, setRoute] = useState(read)
  useEffect(() => {
    const changed = () => setRoute(read())
    addEventListener('hashchange', changed)
    return () => removeEventListener('hashchange', changed)
  }, [])
  const go = useCallback((path, replace) => {
    if (replace) { history.replaceState(null, '', '#' + path); setRoute(read()) } else location.hash = path
    if (!replace) scrollTo(0, 0)
  }, [])
  return [route, go]
}

export default function App() {
  const [settings, setSettings] = useState(local.settings)
  const light = useMediaQuery('(prefers-color-scheme: light)')
  const mode = settings.theme === 'LIGHT' || (settings.theme === 'SYSTEM' && light) ? 'light' : 'dark'
  const theme = useMemo(() => { applyPalette(mode); return makeTheme(mode) }, [mode])
  return <ThemeProvider theme={theme}><MagicProvider><DiceProvider>
    <Shell settings={settings} setSettings={s => { local.saveSettings(s); setSettings(s) }} />
  </DiceProvider></MagicProvider></ThemeProvider>
}

function Shell({ settings, setSettings }) {
  const [route, go] = useRoute()
  const [library, setLibrary] = useState(null)
  const [saved, setSaved] = useState([])
  const [homebrew, setHomebrew] = useState(local.homebrew)
  const [portraits, setPortraits] = useState(local.portraits)
  const [error, setError] = useState(null)
  const [making, setMaking] = useState(null) // a new character before level 1 is done: { character, goal }
  const [draft, setDraft] = useState(null) // homebrew in the builder: { record, isNew }
  const [settingsOpen, setSettingsOpen] = useState(false)
  const magic = useMagic()

  const load = useCallback(() => {
    setError(null)
    Promise.all([api.rules(), api.characters()])
      .then(([rules, list]) => { setLibrary(new Library(JSON.stringify(rules))); setSaved(list) })
      .catch(e => setError(pages ? `Could not load the rules (${e.message}).` : `Could not reach the backend. Is it running? (${e.message})`))
  }, [])
  useEffect(load, [load])
  const book = useMemo(() => library?.open(settings.books, homebrew), [library, settings.books, homebrew])

  // Fills in what characters from an older version don't have. One that can't be read stays saved, but isn't shown.
  const chars = useMemo(() => (book ? saved.flatMap(c => { try { return [book.fix(c)] } catch { return [] } }) : []), [book, saved])
  const unreadable = book ? saved.length - chars.length : 0

  /** Runs a save; a full or blocked storage gives a message instead of a crash. */
  const keep = (what, f) => { Promise.resolve().then(f).catch(e => setError(`${what} failed: ${e.message}`)) }
  const save = c => { setSaved(list => [...list.filter(x => x.id !== c.id), c]); keep('Saving', () => api.save(c)) }
  const app = {
    book, chars, homebrew, settings, setSettings, portraits, go, newId, draft, pages, save,
    remove: id => { setSaved(list => list.filter(x => x.id !== id)); app.setPortrait(id, null); keep('Deleting', () => api.remove(id)) },
    setPortrait: (id, picture) => { const { [id]: _, ...rest } = portraits; setPortraits(picture ? { ...rest, [id]: picture } : rest); keep('Saving the portrait', () => local.savePortrait(id, picture)) },
    /** From the creator: level-up runs from 1 to `goal`. Nothing is saved until level 1 is done. */
    startCreated: (character, goal) => { setMaking({ character, goal }); go(`/character/${character.id}/level-up`, true) },
    setDraft,
    edit: (record, isNew) => { setDraft({ record, isNew }); go('/homebrew/edit') },
    /** Saves homebrew; when something was renamed, the rest of the homebrew and the characters follow. */
    keepHomebrew: records => {
      const r = book.keep(records, chars)
      setHomebrew(r.homebrew)
      keep('Saving', () => local.saveHomebrew(r.homebrew))
      r.characters.forEach(save)
    },
    deleteHomebrew: id => { const list = homebrew.filter(h => h.id !== id); setHomebrew(list); keep('Deleting', () => local.saveHomebrew(list)) },
  }

  const [screen, id, tab] = route
  const known = screen === 'character' ? chars.find(c => c.id === id) : null
  const char = known ?? (screen === 'character' && making?.character.id === id ? making.character : null)
  const levelling = char && (tab === 'level-up' || !known)
  const finishLevel = c => {
    save(c)
    magic.levelUp(c.level)
    if (making && c.level < making.goal) setMaking({ ...making, character: c })
    else { setMaking(null); go('/character/' + c.id, true) }
  }
  const missing = char && book ? book.missing(char) : null

  let page
  if (!book) page = <div className="page center" style={{ paddingTop: 80 }}>{error ? <Btn kind="filled" onClick={load}>Try again</Btn> : <CircularProgress />}</div>
  else if (screen === 'new' && book.canCreate) page = <Create />
  else if (char && !book.canOpen(char)) page = <div className="page">This character has a class from a book that is off, or a homebrew class that isn't on this device.</div>
  else if (levelling) page = <LevelUp key={char.id + char.level} char={char} onDone={finishLevel} />
  else if (char) page = <Sheet key={char.id} char={char} tab={tab} />
  else if (screen === 'homebrew' && id === 'edit' && draft) page = <Editor />
  else if (screen === 'homebrew') page = <Homebrew />
  else page = <Characters onSettings={() => setSettingsOpen(true)} />

  return <AppContext.Provider value={app}><div className="shell">
    <header className="topbar">
      <button type="button" className="brand heading" onClick={() => go('/')}>Spellbook</button>
      <nav>
        <button type="button" className={'home' + (!screen || screen === 'character' ? ' here' : '')} onClick={() => go('/')}>
          <svg viewBox="0 0 24 24" aria-hidden><path d="M12 2 23 12.5h-3.2V22h-5.6v-7H9.8v7H4.2v-9.5H1z" /></svg>Characters</button>
        <button type="button" className={screen === 'homebrew' ? 'here' : ''} onClick={() => go('/homebrew')}>Homebrew</button>
        <button type="button" onClick={() => setSettingsOpen(true)}>Settings</button>
      </nav>
    </header>
    {error && <div className="banner" role="alert"><span>{error}</span><Btn small onClick={() => setError(null)}>OK</Btn></div>}
    {unreadable > 0 && <div className="banner"><span>{unreadable === 1 ? 'One saved character' : `${unreadable} saved characters`} could not be read and {unreadable === 1 ? 'is' : 'are'} not shown.</span></div>}
    {missing && <div className="banner"><span>{missing}</span></div>}
    {page}
    {settingsOpen && book && <SettingsDialog onClose={() => setSettingsOpen(false)} />}
  </div></AppContext.Provider>
}

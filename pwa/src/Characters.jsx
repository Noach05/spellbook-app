import { useRef, useState } from 'react'
import { Menu, MenuItem } from '@mui/material'
import { useApp } from './App.jsx'
import { Ask, Bar, Btn, Dlg, Muted, Panel, Section, Segments, Small, SwitchRow } from './ui.jsx'

/** All characters as cards: as many next to each other as fit. */
export default function Characters({ onSettings }) {
  const { book, chars, go, pages, remove } = useApp()
  const [del, setDel] = useState(null)
  const list = [...chars].sort((a, b) => a.name.localeCompare(b.name))
  const closed = list.some(c => !book.canOpen(c))
  return <main className="page stack" style={{ gap: 18 }}>
    <div className="row"><h1 className="grow" style={{ fontSize: '1.6rem' }}>Characters</h1>
      <Btn kind="filled" disabled={!book.canCreate} onClick={() => go('/new')}>New character</Btn></div>
    {list.length === 0 && <Panel><h3>No characters yet</h3><Muted>Create your first one: choose a class, and the app takes you through every level.</Muted></Panel>}
    <div className="cards">{list.map(c => {
      const open = book.canOpen(c)
      const total = c.hp.max + (c.hp.bonus ?? 0)
      return <Panel key={c.id} strong={open}>
        <div className="row nowrap" style={{ gap: 14, opacity: open ? 1 : 0.5 }}>
          <Picture char={c} size={64} />
          <div className="grow stack tight">
            <h3 style={{ fontSize: '1.15rem', overflowWrap: 'anywhere' }}>{c.name}</h3>
            <Muted>{book.caption(c)}</Muted>
            {open && <div className="row nowrap small"><div className="grow"><Bar value={c.hp.current} max={total} low={c.hp.current * 2 <= total} /></div>{c.hp.current} / {total}</div>}
          </div>
        </div>
        <div className="row" style={{ marginTop: 10 }}><Btn small kind="filled" disabled={!open} className="grow" onClick={() => go('/character/' + c.id)}>Open</Btn>
          <Small kind="danger" onClick={() => setDel(c)}>Delete</Small></div>
      </Panel>
    })}</div>
    {closed && <Muted>A greyed-out character has a class from a book that is off, or a homebrew class that isn't on this device.</Muted>}
    {!book.canCreate && <div className="row"><Muted>Turn on the SRD or the Player's Handbook to make a character.</Muted><Small onClick={onSettings}>Settings</Small></div>}
    {pages && <Muted>Characters and homebrew are saved in this browser only. They are gone when you clear its data, and don't show up on another device.</Muted>}
    {book.attributions.map(a => <Muted key={a}>{a}</Muted>)}
    {del && <Ask title={`Delete ${del.name}?`} confirm="Delete" danger onClose={() => setDel(null)} onConfirm={() => { remove(del.id); setDel(null) }}>
      This permanently removes the character and cannot be undone.</Ask>}
  </main>
}

// ---- Portraits ----

const Face = ({ picture, name, size }) => (picture ? <img src={picture} alt="" /> : <span className="heading" style={{ fontSize: size * 0.45 }}>{name.slice(0, 1).toUpperCase() || '+'}</span>)
export function Picture({ char, size }) {
  const { portraits } = useApp()
  return <div className="portrait" style={{ width: size, height: size }}><Face picture={portraits[char.id]} name={char.name} size={size} /></div>
}

/** The middle of a picture, small enough to keep in the browser. */
async function shrink(file, size = 320) {
  const bmp = await createImageBitmap(file)
  const side = Math.min(bmp.width, bmp.height)
  const canvas = Object.assign(document.createElement('canvas'), { width: Math.min(size, side), height: Math.min(size, side) })
  canvas.getContext('2d').drawImage(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side, 0, 0, canvas.width, canvas.height)
  return canvas.toDataURL('image/jpeg', 0.85)
}

/** Round portrait; click to pick a picture or remove it. */
export function Portrait({ char, size }) {
  const { portraits, setPortrait } = useApp()
  const [menu, setMenu] = useState(null)
  const [failed, setFailed] = useState(false)
  const input = useRef()
  const picture = portraits[char.id]
  const pick = async e => {
    const file = e.target.files[0]
    e.target.value = ''
    if (!file) return
    try { setPortrait(char.id, await shrink(file)) } catch { setFailed(true) }
  }
  return <>
    <button type="button" className="portrait" style={{ width: size, height: size }} aria-label="Portrait" onClick={e => (picture ? setMenu(e.currentTarget) : input.current.click())}>
      <Face picture={picture} name={char.name} size={size} /></button>
    <input ref={input} type="file" accept="image/*" hidden onChange={e => { pick(e).catch(() => setFailed(true)) }} />
    <Menu open={!!menu} anchorEl={menu} onClose={() => setMenu(null)}>
      <MenuItem onClick={() => { setMenu(null); input.current.click() }}>Change portrait</MenuItem>
      <MenuItem onClick={() => { setMenu(null); setPortrait(char.id, null) }}>Remove portrait</MenuItem>
    </Menu>
    {failed && <Dlg title="Portrait" onClose={() => setFailed(false)} actions={<Btn kind="filled" onClick={() => setFailed(false)}>OK</Btn>}>This file could not be opened as a picture.</Dlg>}
  </>
}

// ---- Settings ----

export function SettingsDialog({ onClose }) {
  const { book, settings, setSettings, pages } = useApp()
  const [s, setS] = useState(settings)
  const [ask, setAsk] = useState(null) // first book being switched on: ask about owning it
  const set = patch => setS({ ...s, ...patch })
  const books = book.books.filter(b => b.count > 0 || s.books.includes(b.name))
  const flipBook = b => {
    if (s.books.includes(b.name)) set({ books: s.books.filter(n => n !== b.name) })
    else if (b.free || s.ownershipTold) set({ books: [...s.books, b.name] })
    else setAsk(b)
  }
  return <Dlg title="Settings" onClose={onClose} actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" onClick={() => { setSettings(s); onClose() }}>Save</Btn></>}>
    <Section title="Appearance" />
    <Segments options={[['DARK', 'Dark'], ['LIGHT', 'Parchment'], ['SYSTEM', 'Like this device']]} value={s.theme} onChange={theme => set({ theme })} />
    <Section title="Table rules" />
    <SwitchRow title="Material components" caption="Casting needs a Component Pouch or focus, and materials with a price in your inventory. Consumed ones are used up." on={s.components} onChange={components => set({ components })} />
    <Section title="Source books" />
    <Muted>Choose which books the app uses. Something that is in two books shows when either is on.</Muted>
    {books.map(b => <SwitchRow key={b.name} title={b.name} caption={`${b.title} · ${b.count ? b.count + ' entries' : 'nothing in the app yet'}${b.free ? ' · free' : ''}`} on={s.books.includes(b.name)} onChange={() => flipBook(b)} />)}
    <Section title="Storage" />
    <Muted>{pages ? 'Everything is saved in this browser.' : 'Characters are saved by the backend server. Settings, homebrew and portraits are saved in this browser.'}</Muted>
    {ask && <Ask title="Do you own this book?" confirm="I own it" onClose={() => setAsk(null)} onConfirm={() => { set({ ownershipTold: true, books: [...s.books, ask.name] }); setAsk(null) }}>
      You are turning on {ask.title}. Please don't turn on any book you do not own. This message is only shown once and counts for all the books in this list.</Ask>}
  </Dlg>
}

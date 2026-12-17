import { useEffect, useRef, useState } from 'react'
import { constants } from '../core.js'
import { useApp } from '../App.jsx'
import { Ask, Btn, Dlg, Muted, Panel, Problem, Section, Segments, Small, SwitchRow, Text } from '../ui.jsx'

export const capital = t => t[0].toUpperCase() + t.slice(1)

/** Everything the player made, by kind, with a button to make each. */
export default function Homebrew() {
  const { book, homebrew, edit, newId, chars, deleteHomebrew, pages } = useApp()
  const [share, setShare] = useState(null)
  const [del, setDel] = useState(null)
  const [adding, setAdding] = useState(false)
  const list = book.homebrewList()
  const uses = del && book.usesOf(del.record, chars)
  return <main className="page stack" style={{ gap: 18 }}>
    <h1 style={{ fontSize: '1.6rem' }}>Homebrew</h1>
    <Muted>Make your own content. It works like the content of the books and is saved {pages ? 'in this browser' : 'in this browser, not on the server'}.</Muted>
    <Section title="Make something new" />
    <div className="row">{constants.kinds.map(k => <Btn key={k.id} kind="filled" onClick={() => edit(book.blank(k.id, newId()), true)}>{capital(k.label)}</Btn>)}
      <Btn onClick={() => setAdding(true)}>Add something a friend shared</Btn></div>
    {constants.kinds.map(k => [k, list.filter(h => h.kind === k.id)]).filter(([, l]) => l.length).map(([k, l]) => <div key={k.id} className="stack"><Section title={k.plural} right={l.length} />
      <div className="cards">{l.map(h => <Panel key={h.id}><div className="stack tight"><h3>{h.name}</h3><Muted>{h.caption}</Muted>
        <div className="row" style={{ gap: 6 }}><Small onClick={() => edit(h.record, false)}>Edit</Small><Small kind="plain" onClick={() => setShare(h)}>Share</Small>
          <Small kind="plain" onClick={() => edit(book.copyOf(h.record, newId()), true)}>Make a copy</Small><Small kind="danger" onClick={() => setDel(h)}>Delete</Small></div></div></Panel>)}</div></div>)}
    {homebrew.length === 0 && <Muted>Nothing yet. An item is the easiest to start with.</Muted>}
    {share && <ShareDialog h={share} onClose={() => setShare(null)} />}
    {adding && <AddShared onClose={() => setAdding(false)} />}
    {del && <Ask title={`Delete ${del.name}?`} confirm="Delete" danger onClose={() => setDel(null)} onConfirm={() => { deleteHomebrew(del.id); setDel(null) }}>
      <p>This cannot be undone.</p>
      {uses.characters.length > 0 && <p className="bad">Used by {uses.characters.join(', ')}. {del.kind === 'CLASS' ? "Without this class those characters can't be opened." : 'They lose what it does.'}</p>}
      {uses.homebrew.length > 0 && <p className="warn">Also used in: {uses.homebrew.join(', ')}.</p>}</Ask>}
  </main>
}

/** Sharing as a code to paste, a file, or a QR code. Nothing is sent by the app itself. */
function ShareDialog({ h, onClose }) {
  const { book } = useApp()
  const [family, setFamily] = useState(true)
  const [copied, setCopied] = useState(null)
  const [qr, setQr] = useState(null)
  const s = book.share(h.record, family)
  const change = on => { setFamily(on); setCopied(null); setQr(null) }
  const copy = () => navigator.clipboard.writeText(s.code).then(() => setCopied(true), () => setCopied(false))
  const save = () => {
    const a = Object.assign(document.createElement('a'), {
      href: URL.createObjectURL(new Blob([s.code])), download: (h.name.replace(/[^A-Za-z0-9 _-]/g, '').trim() || 'homebrew') + '.spellbook',
    })
    a.click()
    setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  }
  const showQr = async () => {
    const { default: make } = await import('qrcode-generator')
    const q = make(0, 'L')
    q.addData(s.code)
    q.make()
    setQr(q.createDataURL(4, 16))
  }
  return <Dlg title={`Share ${h.name}`} onClose={onClose} actions={<Btn kind="filled" onClick={onClose}>Close</Btn>}>
    {s.family.length > 0 && <SwitchRow title="With its subclasses and spells" caption={s.family.join(', ')} on={family} onChange={change} />}
    {s.along.length > 0 && <Muted>Goes along: {s.along.join(', ')}</Muted>}
    <Muted>The other person opens Homebrew, chooses "Add something a friend shared" and pastes, opens or scans it. It works in this web version and in the Android app.</Muted>
    {s.code.length > 3000 && <Muted>This code is long ({s.code.length} characters). Some chat apps cut it off: a file is safer.</Muted>}
    <Btn kind="filled" onClick={copy}>{copied ? 'Copied' : 'Copy the code'}</Btn>
    {copied === false && <><Problem>The browser doesn't allow copying here. Select the code below and copy it yourself.</Problem><Text label="Code" value={s.code} onChange={() => {}} lines={3} /></>}
    <Btn onClick={save}>Save as a file</Btn>
    {s.code.length > constants.maxQr ? <Muted>Too big for a QR code.</Muted> : <Btn onClick={() => (qr ? setQr(null) : showQr())}>{qr ? 'Hide the QR code' : 'Show a QR code'}</Btn>}
    {qr && <img src={qr} alt="QR code" style={{ width: '100%', maxWidth: 420, alignSelf: 'center', background: '#fff', imageRendering: 'pixelated' }} />}
    <Muted>Only share what you made yourself. Text copied from a book belongs to its publisher.</Muted>
  </Dlg>
}

// ---- Adding what was shared ----

/** Text of a QR code in a picture or a video frame, or null. */
async function readQr(source, width, height) {
  const { default: jsQR } = await import('jsqr')
  const k = Math.min(1, 1200 / Math.max(width, height))
  const canvas = Object.assign(document.createElement('canvas'), { width: Math.round(width * k), height: Math.round(height * k) })
  const g = canvas.getContext('2d', { willReadFrequently: true })
  g.drawImage(source, 0, 0, canvas.width, canvas.height)
  return jsQR(g.getImageData(0, 0, canvas.width, canvas.height).data, canvas.width, canvas.height)?.data ?? null
}

function Camera({ onText, onError }) {
  const video = useRef()
  useEffect(() => {
    let stream, stopped = false
    const run = async () => {
      stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
      if (stopped) return stream.getTracks().forEach(t => t.stop())
      video.current.srcObject = stream
      await video.current.play()
      while (!stopped) {
        const v = video.current
        const text = v.videoWidth && await readQr(v, v.videoWidth, v.videoHeight)
        if (stopped) return
        if (text) return onText(text)
        await new Promise(r => setTimeout(r, 200))
      }
    }
    run().catch(() => { if (!stopped) onError('The camera could not be opened. Allow it in your browser, or use a picture of the code.') })
    return () => { stopped = true; stream?.getTracks().forEach(t => t.stop()) }
  }, [])
  return <><video ref={video} muted playsInline style={{ width: '100%' }} /><Muted>Point the camera at the QR code.</Muted></>
}

function AddShared({ onClose }) {
  const { book, newId, keepHomebrew } = useApp()
  const [text, setText] = useState('')
  const [error, setError] = useState(null)
  const [found, setFound] = useState(null)
  const [choices, setChoices] = useState({})
  const [camera, setCamera] = useState(false)
  const file = useRef()
  const read = t => { setCamera(false); setError(null); try { setFound(book.readShared(t)) } catch (e) { setError(e.message) } }
  const open = async e => {
    const f = e.target.files[0]
    e.target.value = ''
    if (!f) return
    try {
      if (f.type.startsWith('image/')) {
        const bmp = await createImageBitmap(f)
        const code = await readQr(bmp, bmp.width, bmp.height)
        if (code) read(code); else setError('There is no readable QR code in this picture.')
      } else if (f.size > 2_100_000) setError('This file is too big.') // more than the longest code
      else read(await f.text())
    } catch { setError('This file could not be opened.') }
  }
  const add = () => {
    const all = Object.fromEntries(found.items.filter(i => !i.problem && i.choices.length).map(i => [i.id, choices[i.id] ?? 'KEEP_BOTH']))
    keepHomebrew(found.resolve(all, newId))
    onClose()
  }
  if (found) return <Dlg must title="Add this?" onClose={onClose} actions={<><Btn onClick={() => setFound(null)}>Back</Btn><Btn kind="filled" disabled={!found.canAdd} onClick={add}>Add</Btn></>}>
    {found.items.map(i => <Panel key={i.id}><div className="stack tight"><h3>{i.name}</h3><Muted>{capital(i.kind)}</Muted>
      {i.problem ? <p className="small bad">Can't be added: {i.problem}</p> : i.state === 'SAME' ? <Muted>You already have this.</Muted>
        : i.state === 'CHANGED' ? <Problem>You have another version of this{i.old && ` (${i.old})`}.</Problem>
          : i.state === 'NAME_TAKEN' && <Problem>There is already something with this name. This one gets a number after it.</Problem>}
      {!i.problem && i.choices.length > 0 && <Segments options={i.choices.map(c => [c.id, c.label])} value={choices[i.id] ?? 'KEEP_BOTH'} onChange={c => setChoices({ ...choices, [i.id]: c })} />}</div></Panel>)}
  </Dlg>
  return <Dlg must title="Add something shared" onClose={onClose} actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" disabled={!text.trim()} onClick={() => read(text)}>Read the code</Btn></>}>
    <Text label="Paste the code or the whole message" value={text} onChange={setText} lines={4} autoFocus />
    <div className="row even"><Btn onClick={() => file.current.click()}>Open a file or picture</Btn>
      {navigator.mediaDevices && <Btn onClick={() => { setError(null); setCamera(!camera) }}>{camera ? 'Stop the camera' : 'Scan a QR code'}</Btn>}</div>
    <Muted>A .spellbook file, or a picture of a QR code.</Muted>
    <input ref={file} type="file" hidden onChange={e => { open(e).catch(() => setError('This file could not be opened.')) }} />
    {camera && <Camera onText={read} onError={t => { setCamera(false); setError(t) }} />}
    {error && <p className="bad" role="alert">{error}</p>}
  </Dlg>
}

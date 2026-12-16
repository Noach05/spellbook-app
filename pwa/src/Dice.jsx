// Rolling dice: a tray in the corner of the screen, so the sheet stays in view. And the effects for casting and levelling up.
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import * as core from './core.js'
import { Btn, Panel } from './ui.jsx'

const DiceContext = createContext(null)
/** { d20(label, bonus, mod), dice(label, expression, crit), text(label, "2d6"), show(result) }: each rolls, shows and returns the result. */
export const useDice = () => useContext(DiceContext)

/** The part of the sheet that can add something below a roll sets `after.current`. */
export function DiceProvider({ children }) {
  const [rolls, setRolls] = useState([])
  const [AfterRoll, setAfterRoll] = useState(null)
  const serial = useRef(0)
  const show = useCallback(r => { setRolls(old => [{ ...r, id: ++serial.current }, ...old].slice(0, 6)); return r }, [])
  const api = useMemo(() => ({
    show,
    d20: (label, bonus, mod) => show(core.rollD20(label, bonus, mod ?? null)),
    dice: (label, expr, crit = false) => show(core.rollDice(label, expr, crit)),
    text: (label, text) => show(core.rollText(label, text)),
    /** `render(roll)`: what goes under the last roll; null to stop. */
    setAfter: render => setAfterRoll(() => render),
  }), [show])
  return <DiceContext.Provider value={api}>{children}
    {rolls.length > 0 && createPortal(<Tray rolls={rolls} after={AfterRoll} onClose={() => setRolls([])} />, document.body)}
  </DiceContext.Provider>
}

function Tray({ rolls: [r, ...older], after, onClose }) {
  const [settled, setSettled] = useState(false)
  useEffect(() => {
    setSettled(false)
    const t = setTimeout(() => setSettled(true), matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 700)
    return () => clearTimeout(t)
  }, [r.id])
  useEffect(() => {
    const key = e => { if (e.key === 'Escape') onClose() }
    addEventListener('keydown', key)
    return () => removeEventListener('keydown', key)
  }, [onClose])
  const done = settled || r.dice.length === 0
  return <div className="tray" role="status"><Panel strong>
    <div className="stack center">
      <div className="row nowrap"><span className="grow heading" style={{ textAlign: 'left' }}>{r.label}</span><Btn small aria-label="Close the dice" onClick={onClose}>×</Btn></div>
      <div className="row" style={{ justifyContent: 'center' }} key={r.id}>{r.dice.map((d, i) => <Die key={i} die={d} settled={done} />)}</div>
      <div className="muted">{r.expr}</div>
      {r.expr !== 'auto-fail' && <div className="total">{done ? r.total : '…'}</div>}
      {done && r.crit && <b className="gold">Natural 20!</b>}
      {done && r.fumble && <b className="bad">Natural 1</b>}
      {done && after && <div key={'after ' + r.id} style={{ textAlign: 'left' }}>{after(r)}</div>}
      {older.length > 0 && <div className="muted tiny" style={{ textAlign: 'left' }}>{older.map(o => <div key={o.id} className="row nowrap"><span className="grow">{o.label}</span><b>{o.total}</b></div>)}</div>}
    </div>
  </Panel></div>
}

/** One die in its own shape. Faces show random numbers until it settles. */
function Die({ die: d, settled }) {
  const shape = useMemo(() => core.dieOutline(d.sides), [d.sides])
  const [face, setFace] = useState(d.value)
  useEffect(() => {
    if (settled) return
    const t = setInterval(() => setFace(1 + Math.floor(Math.random() * d.sides)), 60)
    return () => clearInterval(t)
  }, [settled, d.sides])
  const text = (d.negative ? '-' : '') + (settled ? d.value : face)
  const line = d.sides === 20 ? 'var(--gold)' : 'var(--red)'
  return <div className={`die spin ${d.dropped && settled ? 'dropped' : ''}`}>
    <svg viewBox="-0.02 -0.02 1.04 1.04" aria-label={`d${d.sides}: ${d.value}`}>
      <polygon points={shape.outline.map(p => p.join()).join(' ')} fill="var(--paper)" stroke={line} strokeWidth=".03" strokeLinejoin="round" />
      {shape.edges.map(([a, b], i) => <line key={i} x1={a[0]} y1={a[1]} x2={b[0]} y2={b[1]} stroke={line} strokeWidth=".015" opacity=".4" />)}
      <text x=".5" y={shape.textY} fontSize={shape.textSize * (text.length > 2 ? 0.75 : 1)} textAnchor="middle" dominantBaseline="central" fontWeight="700" fill="var(--ink)">{text}</text>
    </svg><span className="tiny muted">d{d.sides}</span></div>
}

// ---- Effects ----

/** Colour and points of the star for each school, as in the Android app. */
const SCHOOLS = {
  Abjuration: ['#5aa9e6', 6], Conjuration: ['#e6b450', 5], Divination: ['#c9d6e8', 8], Enchantment: ['#e77fb3', 7],
  Evocation: ['#f0642e', 3], Illusion: ['#9b7be8', 4], Necromancy: ['#6fcb7f', 5], Transmutation: ['#4fc7b0', 4],
}
const ring = (n, r, step = 1) => Array.from({ length: n }, (_, i) => { const a = (i * step * 2 * Math.PI) / n - Math.PI / 2; return [r * Math.cos(a), r * Math.sin(a)] })

const MagicContext = createContext(null)
/** { cast(spell name, school), levelUp(level) } */
export const useMagic = () => useContext(MagicContext)
export function MagicProvider({ children }) {
  const [now, setNow] = useState(null)
  const api = useMemo(() => {
    const play = fx => { setNow({ ...fx, id: Math.random() }) }
    return { cast: (word, school) => play({ word, look: SCHOOLS[school] ?? ['#e6b450', 6] }), levelUp: l => play({ word: 'Level ' + l, look: ['#e9c46a', 12] }) }
  }, [])
  const [color, n] = now?.look ?? []
  return <MagicContext.Provider value={api}>{children}
    {now && createPortal(<div className="magic" key={now.id} style={{ color }} onAnimationEnd={e => e.target === e.currentTarget && setNow(null)} aria-hidden>
      <svg viewBox="-100 -100 200 200" fill="none" stroke="currentColor" strokeWidth="1.5">
        <circle r="96" /><circle r="88" strokeOpacity=".5" /><circle r="40" strokeOpacity=".6" />
        <polygon points={ring(n, 88).map(p => p.join()).join(' ')} />
        {n > 3 && ring(n, 88).map((p, i) => { const q = ring(n, 88)[(i + Math.floor(n / 2)) % n]; return <line key={i} x1={p[0]} y1={p[1]} x2={q[0]} y2={q[1]} strokeOpacity=".7" /> })}
        {ring(24, 92).map((p, i) => <circle key={i} cx={p[0]} cy={p[1]} r="1.5" fill="currentColor" stroke="none" />)}
      </svg><span className="word">{now.word}</span></div>, document.body)}
  </MagicContext.Provider>
}

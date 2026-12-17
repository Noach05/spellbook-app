// Small parts used by every screen.
import { useState } from 'react'
import { Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Switch, TextField, Checkbox, useMediaQuery } from '@mui/material'

const cx = (...c) => c.filter(Boolean).join(' ')

/** Card with the ornate frame. `strong` is gold, for the main boxes. */
export function Panel({ strong, onClick, className, children, label }) {
  const props = { className: cx('panel', strong && 'strong', onClick && 'click', className) }
  return onClick ? <button type="button" {...props} onClick={onClick} aria-label={label}>{children}</button> : <div {...props}>{children}</div>
}

/** `kind`: filled, plain, red, danger, gold or muted. */
export const Btn = ({ kind = 'plain', small, wide, className, ...rest }) =>
  <button type="button" className={cx('plate', kind, small && 'small', wide && 'wide', className)} {...rest} />
export const Small = ({ kind = 'red', ...rest }) => <Btn small kind={kind} {...rest} />

export const Section = ({ title, right }) => <div className="section"><div><h2>{title}</h2>{right && <span className="muted">{right}</span>}</div></div>
export const Muted = ({ children }) => <p className="muted">{children}</p>

/** Rules text: line breaks, and **bold** from the data. */
export function Rules({ text, className = 'rules' }) {
  if (!text) return null
  return <p className={className}>{text.split('**').map((t, i) => (i % 2 ? <b key={i}>{t}</b> : t))}</p>
}

export const Gem = ({ full, ring }) => <span className={cx('gem', full && 'full', ring && 'ring')} />
export const Gems = ({ left, max }) => <span className="gems" aria-hidden>{Array.from({ length: max }, (_, i) => <Gem key={i} full={i < left} />)}</span>
export const Tag = ({ kind, outlined, children }) => <span className={cx('tag', outlined && 'outlined', kind)}>{children}</span>
export const Bar = ({ value, max, low }) => <div className={cx('bar', low && 'low')}><div style={{ width: (max > 0 ? Math.min(100, (100 * value) / max) : 100) + '%' }} /></div>

/** Short name of the book something is from ("XGE14"), at the right of its box. */
export const Book = ({ children }) => (children ? <span className="book">{children}</span> : null)
/** Name of a box, with its book on the right. */
export const Title = ({ children, book, className }) => <div className="title"><h3 className={className}>{children}</h3><Book>{book}</Book></div>

/** Button that is filled when selected. With a caption the text is cut short until it is picked. */
export const Choice = ({ selected, title, caption, right, book, onClick, disabled }) =>
  <button type="button" aria-pressed={!!selected} disabled={disabled} className={cx('plate', 'choice', selected && 'filled', caption && 'two')} onClick={onClick}>
    {caption ? <><span className="title"><b className="heading">{title}</b><Book>{book}</Book></span><Rules className={cx('rules', 'small', !selected && 'clamp')} text={caption} /></>
      : <><span className="grow">{title}</span>{right && <span className="tiny">{right}</span>}<Book>{book}</Book></>}
  </button>

/** Options are values, [value, label] pairs or [value, label, book]. */
const pairs = options => options.map(o => (Array.isArray(o) ? o : [o, String(o)]))

/** One of a few, next to each other. `options`: values, or [value, label] pairs. */
export const Segments = ({ options, value, onChange }) =>
  <div className="segments">{pairs(options).map(([v, label]) => <Btn key={String(v)} kind={v === value ? 'filled' : 'plain'} aria-pressed={v === value} onClick={() => onChange(v)}>{label}</Btn>)}</div>

/** Any number of them. */
export const Chips = ({ options, selected, onToggle }) =>
  <div className="row" style={{ gap: 6 }}>{pairs(options).map(([v, label]) => <Btn key={v} small kind={selected.includes(v) ? 'filled' : 'plain'} aria-pressed={selected.includes(v)} onClick={() => onToggle(v)}>{label}</Btn>)}</div>
export const flip = (list, x) => (list.includes(x) ? list.filter(y => y !== x) : [...list, x])
/** Adds or removes; full at `limit`. */
export const toggle = (list, x, limit) => (list.includes(x) ? list.filter(y => y !== x) : list.length < limit ? [...list, x] : list)

export const Select = ({ label, value, options, onChange, error, disabled }) => {
  const list = pairs(options)
  const at = list.findIndex(([v]) => v === value)
  return <TextField select label={label} value={at < 0 ? '' : at} onChange={e => onChange(list[e.target.value][0])} error={error} disabled={disabled}>
    {list.map(([, text, book], i) => <MenuItem key={i} value={i} style={{ whiteSpace: 'normal' }}>{book ? <span className="title" style={{ width: '100%' }}><span>{text}</span><Book>{book}</Book></span> : text}</MenuItem>)}
  </TextField>
}

/** Text field for a number; what is typed stays text until it is used. */
export const Num = ({ label, value, onChange, decimal, max = 6, width, error, autoFocus }) =>
  <TextField label={label} value={value} error={error} autoFocus={autoFocus} style={width ? { width } : undefined} slotProps={{ htmlInput: { inputMode: decimal ? 'decimal' : 'numeric' } }}
    onChange={e => { const t = e.target.value.replace(',', '.'); if ((decimal ? /^\d*(\.\d*)?$/ : /^\d*$/).test(t) && t.length <= max) onChange(t) }} />
/** A number that is always valid; empty counts as 0. */
export function NumberInput({ label, value, onChange, decimal, max }) {
  const [text, setText] = useState(value ? String(value) : '')
  return <Num label={label} value={text} decimal={decimal} max={max} onChange={t => { setText(t); onChange(Number(t) || 0) }} />
}
export const Text = ({ label, value, onChange, lines, hint, autoFocus }) =>
  <TextField label={label} value={value} onChange={e => onChange(e.target.value)} multiline={!!lines} minRows={lines} placeholder={hint} autoFocus={autoFocus} />

/** Name, minus and plus. */
export const Stepper = ({ label, value, min, max, onChange, show = v => v }) =>
  <div className="row nowrap"><span className="grow">{label}</span>
    <Small kind="plain" aria-label={`Lower ${label}`} disabled={value <= min} onClick={() => onChange(value - 1)}>−</Small>
    <b style={{ minWidth: 40, textAlign: 'center' }}>{show(value)}</b>
    <Small kind="plain" aria-label={`Raise ${label}`} disabled={value >= max} onClick={() => onChange(value + 1)}>+</Small></div>

export const SwitchRow = ({ title, caption, on, onChange, disabled }) =>
  <label className="row nowrap" style={{ cursor: disabled ? 'default' : 'pointer' }}>
    <span className="grow"><span className="strong">{title}</span>{caption && <Muted>{caption}</Muted>}</span>
    <Switch checked={!!on} disabled={disabled} onChange={e => onChange(e.target.checked)} /></label>
export const Check = ({ on, onChange, children }) =>
  <label className="row nowrap small" style={{ cursor: 'pointer', gap: 4 }}><Checkbox size="small" checked={!!on} onChange={e => onChange(e.target.checked)} />{children}</label>

/** Dialog that fills a phone and stays a window on bigger screens. `must`: only its own buttons close it. */
export function Dlg({ title, sub, onClose, must, wide, actions, children }) {
  const phone = useMediaQuery('(max-width:600px)')
  return <Dialog open onClose={must ? undefined : onClose} fullWidth maxWidth={wide ? 'md' : 'sm'} fullScreen={phone && wide} disableEnforceFocus scroll="paper">
    <DialogTitle>{title}{sub && <div className="muted" style={{ fontFamily: 'Roboto, sans-serif', fontWeight: 400 }}>{sub}</div>}</DialogTitle>
    <DialogContent dividers><div className="stack">{children}</div></DialogContent>
    <DialogActions style={{ flexWrap: 'wrap', gap: 4 }}>{actions}</DialogActions>
  </Dialog>
}
/** How much is left: gems, or only the number when there are many. */
export const Count = ({ left, max, unit }) => <>{max <= 10 && <Gems left={left} max={Math.max(max, left)} />}<span className="small">{left} / {max}{unit && ' ' + unit}</span></>

/** A question with Cancel and one other button. */
export const Ask = ({ title, children, confirm, cancel = 'Cancel', danger, disabled, onClose, onConfirm }) =>
  <Dlg title={title} onClose={onClose} actions={<><Btn onClick={onClose}>{cancel}</Btn><Btn kind={danger ? 'danger' : 'filled'} disabled={disabled} onClick={onConfirm}>{confirm}</Btn></>}>{children}</Dlg>

export const InfoCard = ({ title, text, extra }) => <Panel><h3>{title}{extra && <span className="muted"> {extra}</span>}</h3><Rules className="rules muted" text={text} /></Panel>

export const levelName = l => (l === 0 ? 'Cantrips' : 'Level ' + l)
export const bySpellLevel = (list, level = s => s.level) => [...new Set(list.map(level))].sort((a, b) => a - b)

/**
 * Spell list with level filter, search and the picks on top. Starts on the highest level, where the new spells are,
 * unless `startAll`. `caption` is shown on the right, `details` opens the text of a spell.
 */
export function SpellPicker({ spells, selected, onToggle, caption = s => `${s.school} · ${s.range}`, startAll }) {
  const levels = bySpellLevel(spells)
  const [level, setLevel] = useState(startAll || levels.length <= 1 ? null : levels.at(-1))
  const [query, setQuery] = useState('')
  const [look, setLook] = useState(null)
  const q = query.trim().toLowerCase()
  const shown = spells.filter(s => (level == null || s.level === level) && (!q || s.name.toLowerCase().includes(q) || s.school.toLowerCase().includes(q)))
  const picked = spells.filter(s => selected.includes(s.name))
  return <div className="stack">
    {levels.length > 1 && <div className="row" style={{ gap: 6 }}>
      <Btn small kind={level == null ? 'filled' : 'plain'} onClick={() => setLevel(null)}>All</Btn>
      {levels.map(l => <Btn small key={l} kind={level === l ? 'filled' : 'plain'} onClick={() => setLevel(l)}>{l === 0 ? 'Cantrips' : 'L' + l} ({spells.filter(s => s.level === l).length})</Btn>)}
    </div>}
    {spells.length > 10 && <Text label="Search name or school" value={query} onChange={setQuery} />}
    {picked.length > 0 && <Muted>Picked: {picked.map(s => s.name).join(', ')}</Muted>}
    {shown.length === 0 && <Muted>No spells match.</Muted>}
    {bySpellLevel(shown).map(l => <div key={l} className="stack tight"><Section title={levelName(l)} />
      <div className="cards" style={{ gap: 6, '--min': '300px' }}>{shown.filter(s => s.level === l).map(s => <div className="row nowrap" style={{ gap: 4 }} key={s.name}>
        <Choice selected={selected.includes(s.name)} title={s.name} right={caption(s)} book={s.bookTag} onClick={() => onToggle(s.name)} />
        <Small kind="plain" aria-label={'Read ' + s.name} onClick={() => setLook(s)}>?</Small></div>)}</div></div>)}
    {look && <SpellText spell={look} onClose={() => setLook(null)} />}
  </div>
}

export const spellKind = s => `${s.level > 0 ? 'Level ' + s.level : 'Cantrip'} ${s.school}${s.ritual ? ' (ritual)' : ''}`
export const SpellText = ({ spell: s, onClose }) =>
  <Dlg title={s.name} sub={spellKind(s) + ' · ' + s.bookTag} onClose={onClose} actions={<Btn kind="filled" onClick={onClose}>Close</Btn>}>
    <Muted>{[s.time, s.range, s.duration, s.components].filter(Boolean).join(' · ')}</Muted>
    <Rules text={s.text} />{s.higher && <Rules text={'Higher levels: ' + s.higher} />}
  </Dlg>

/** Error text when something can't be done. */
export const Problem = ({ children }) => (children ? <p className="small warn" role="status">{children}</p> : null)

import { useState } from 'react'
import { signedText } from '../core.js'
import { Ask, Btn, Dlg, Muted, Num, Panel, Select, Small } from '../ui.jsx'
import { PicksDialog, PortentRolls, RecoveryDialog } from './Features.jsx'
import { GiftSave } from './Saves.jsx'
import { useSheet } from './Sheet.jsx'

/** Hit Dice, then everything that is used on or changed after a short rest. Only Done closes it, so no prompt is skipped. */
export const ShortRest = ({ onClose }) => <Dlg must title="Short rest" actions={<Btn kind="filled" onClick={onClose}>Done</Btn>}>
  <Muted>Features that recharge on a short rest are back.</Muted>
  <HitDice /><ChargeRolls rest="short" /><Prompts rest="short" />
</Dlg>

/** What came back, and the things to redo now. */
export function LongRest({ onClose }) {
  const { s, char, prepare } = useSheet()
  const [prompt] = useState(s.preparePrompt) // stays after preparing the last one
  return <Dlg must title="Long rest finished" actions={<Btn kind="filled" onClick={onClose}>Done</Btn>}>
    <Muted>Hit points, Hit Dice, spell slots and feature uses are back. Spell effects and concentration ended.
      {s.exhaustion > 0 && ` Exhaustion is now level ${s.exhaustion}.`}{s.inspirationOnLongRest && ' You have Heroic Inspiration (Resourceful).'}</Muted>
    {s.portentDice > 0 && <Panel><h3>Portent</h3><PortentRolls /></Panel>}
    {prompt && <Panel><div className="stack tight"><h3>Prepared spells ({char.prepared.length}/{s.preparedLimit})</h3><Muted>{prompt}</Muted>
      <div><Small onClick={() => prepare(s.prepareOne)}>Change prepared spells</Small></div></div></Panel>}
    <ChargeRolls rest="long" /><Prompts rest="long" />
  </Dlg>
}

function HitDice() {
  const { s, char, save, dice } = useSheet()
  const [own, setOwn] = useState('')
  const con = signedText(s.abilities.find(a => a.key === 'con').mod)
  const typed = Number(own) >= 1 && Number(own) <= s.hitDie ? Number(own) : null
  const roll = () => {
    const r = dice.text(`Hit Die (${con} CON is added)`, '1d' + s.hitDie)
    save(s.spendHitDie(r.total))
  }
  return <Panel><div className="stack tight">
    <div className="row nowrap"><h3 className="grow">Hit Dice</h3>{s.hitDiceLeft} / {s.level} d{s.hitDie}</div>
    <b>HP {s.hp.current} / {s.hp.total}</b>
    <Muted>Each die gives d{s.hitDie} {con} (CON) HP, at least 1. Spend them one at a time.</Muted>
    {s.hp.current >= s.hp.total ? <Muted>You are at full HP.</Muted> : s.hitDiceLeft === 0 ? <Muted>None left. They come back on a long rest.</Muted>
      : <div className="row"><Small onClick={roll}>Roll a Hit Die</Small><Num label={`My d${s.hitDie} roll`} width={130} max={2} value={own} onChange={setOwn} />
        <Small kind="plain" disabled={!typed} onClick={() => { save(s.spendHitDie(typed)); setOwn('') }}>{typed ? `Add ${s.hitDieHealing(typed)} HP` : 'Add'}</Small></div>}
    {char.hitDiceUsed > 0 && <div><Small kind="muted" onClick={() => save(s.undoHitDie())}>Give one die back</Small></div>}
  </div></Panel>
}

/** Items that regain a rolled number of charges. */
function ChargeRolls({ rest }) {
  const { s, save, dice } = useSheet()
  const [rows] = useState(() => s.chargeRolls(rest)) // as they were when the dialog opened
  const [done, setDone] = useState({})
  const [own, setOwn] = useState({})
  const give = (id, n) => { save(s.spendCharges(id, -n)); setDone({ ...done, [id]: n }) }
  return rows.map(({ id, name, dice: d }) => <Panel key={id}><div className="stack tight"><h3>{name}</h3>
    {done[id] != null ? <Muted>{done[id]} regained: {s.items.find(i => i.id === id)?.uses?.left ?? 0} left now.</Muted> : <><Muted>Regains {d} charges.</Muted>
      <div className="row"><Small onClick={() => give(id, Math.max(0, dice.text(name, d).total))}>Roll {d}</Small>
        <Num label="My roll" width={110} max={3} value={own[id] ?? ''} onChange={t => setOwn({ ...own, [id]: t })} />
        <Small kind="plain" disabled={!own[id]} onClick={() => give(id, Number(own[id]))}>Add</Small></div></>}
  </div></Panel>)
}

/** One panel for each thing the rules say to do or decide after this rest. */
function Prompts({ rest }) {
  const { s, char, save, dice, prepare } = useSheet()
  const [used, setUsed] = useState([])
  const [open, setOpen] = useState(null) // "cantrip", "recovery" or "picks:…"
  const use = name => setUsed([...used, name])
  return <>{s.restPrompts(rest).map(p => <Panel key={p.name}><div className="stack tight"><h3>{p.name}</h3><Muted>{p.text}</Muted>
    <div className="row">
      {p.action === 'arcaneRecovery' && <Small disabled={s.recoveryUsed || !s.anySpent} onClick={() => setOpen('recovery')}>Recover spell slots</Small>}
      {p.action === 'prepareOne' && <Small onClick={() => prepare(true)}>Swap a prepared spell</Small>}
      {p.action === 'cantrip' && <Small onClick={() => setOpen('cantrip')}>Swap a cantrip</Small>}
      {p.use != null && <Small disabled={used.includes(p.name) || !s.features[p.use]?.canUse} onClick={() => { save(s.use(p.use)); use(p.name) }}>{used.includes(p.name) ? 'Used' : 'Use it'}</Small>}
      {p.action?.startsWith('picks:') && <Small onClick={() => setOpen(p.action)}>Change</Small>}
      {p.heal && <Small disabled={used.includes(p.name) || char.hitDiceUsed === 0} onClick={() => { save(s.heal(dice.text(p.name, p.heal).total)); use(p.name) }}>I ate it: {p.heal} HP</Small>}
      {p.tempHp > 0 && <Small disabled={used.includes(p.name)} onClick={() => { save(s.gainTempHp(p.tempHp)); use(p.name) }}>Give me {p.tempHp} temporary HP</Small>}
    </div>
    {p.expertise && <Select label="Expertise in" value={char.featureOptions[p.name]} options={p.expertise} onChange={n => save(s.setExpertise(p.name, n))} />}
    {p.options && <Select label="Now" value={p.options.now} options={[...p.options.list]} onChange={n => save(s.setOption(p.options.key, n))} />}
    {p.options?.roll && <div><Small onClick={() => { const n = dice.text(p.name, '1d' + p.options.list.length).total; save(s.setOption(p.options.key, p.options.list[n - 1])) }}>Roll 1d{p.options.list.length}</Small></div>}
  </div></Panel>)}
  {open?.startsWith('picks:') && <PicksDialog type={open.slice(6)} onClose={() => setOpen(null)} />}
  {open === 'cantrip' && <CantripDialog onClose={() => setOpen(null)} />}
  {open === 'recovery' && <RecoveryDialog onClose={() => setOpen(null)} />}</>
}

export function CantripDialog({ note, onClose }) {
  const { s, char, save } = useSheet()
  const [old, setOld] = useState(null)
  const [next, setNext] = useState(null)
  return <Ask title="Swap a cantrip" confirm="Swap" disabled={!old || !next} onClose={onClose} onConfirm={() => { save(s.swapCantrip(old, next)); onClose() }}>
    {note && <Muted>{note}</Muted>}<Select label="Forget" value={old} options={char.cantrips} onChange={setOld} /><Select label="Learn" value={next} options={[...s.newCantrips()]} onChange={setNext} /></Ask>
}

/** Before a short rest with Poisoned Roots: failing the save means the rest gives nothing. */
export function RestSave({ onClose, onRest }) {
  const { s } = useSheet()
  const [passed, setPassed] = useState(null)
  const f = s.restSaves('short')[0]
  return <Dlg title={f.name} onClose={onClose} actions={passed == null ? <Btn onClick={onClose}>Cancel</Btn> : <Btn kind="filled" onClick={passed ? onRest : onClose}>{passed ? 'Rest' : 'OK'}</Btn>}>
    <GiftSave title="Short rest" ability={f.save} text={f.text} onPass={() => { setPassed(true); return 'saved, the rest counts.' }} onFail={() => { setPassed(false); return 'failed, this rest gives no benefits.' }} />
    {passed == null && <Btn onClick={onRest}>I'm outside that area</Btn>}
  </Dlg>
}

import { useState } from 'react'
import { constants, signedText } from '../core.js'
import { Bar, Btn, Check, Dlg, Gems, Muted, Num, Panel, Segments, Select, Small } from '../ui.jsx'
import { RepeatSave } from './Saves.jsx'
import { useSheet } from './Sheet.jsx'

/** HP bar with damage and healing; death saves at 0. */
export function HpPanel() {
  const { s, openHp } = useSheet()
  const { current, total, temp } = s.hp
  return <Panel strong><div className="stack">
    <div className="row nowrap"><h3 className="grow">Hit points</h3><b style={{ fontSize: '1.15rem' }}>{current} / {total}</b>{temp > 0 && <b className="gold">+{temp} temp</b>}</div>
    <Bar value={current} max={total} low={current * 2 <= total} />
    {current === 0 && total > 0 && <DeathSaves />}
    <div className="row even"><Btn kind="filled" onClick={() => openHp('DAMAGE')}>Take damage</Btn><Btn onClick={() => openHp('HEAL')}>Heal / temp</Btn></div>
    {s.defences.length > 0 && <div>{s.defences.map(d => <Muted key={d.type}>{d.type}: {d.label}</Muted>)}</div>}
  </div></Panel>
}

/** Damage (several types in one hit), healing, temporary HP or a maximum HP bonus. */
export function HpDialog({ start, onClose, onDamage, onKilled }) {
  const { s, save } = useSheet()
  const [mode, setMode] = useState(start)
  const [parts, setParts] = useState([{ amount: '', type: '' }])
  const [halved, setHalved] = useState(false)
  const [crit, setCrit] = useState(false)
  const [amount, setAmount] = useState('')
  const n = Number(amount)
  const real = parts.filter(p => Number(p.amount) > 0).map(p => ({ amount: Number(p.amount), type: p.type }))
  const hit = real.length ? s.damage(real, halved, crit) : null
  const change = (i, patch) => setParts(parts.with(i, { ...parts[i], ...patch }))
  const done = c => { save(c); onClose() }
  const confirm = {
    DAMAGE: [hit ? `Take ${hit.total}` : 'Take damage', !!hit, () => { save(hit.character); onDamage(hit) }],
    HEAL: ['Heal', n > 0, () => done(s.heal(n))],
    TEMP: ['Gain', n > 0, () => done(s.gainTempHp(n))],
    MAX: ['Set', amount !== '', () => done(s.setHpBonus(n))],
  }[mode]
  const submit = e => { e.preventDefault(); if (confirm[1]) confirm[2]() }
  return <Dlg title={`Hit points ${s.hp.current} / ${s.hp.total}`} onClose={onClose} actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" disabled={!confirm[1]} onClick={confirm[2]}>{confirm[0]}</Btn></>}>
    <Segments options={[['DAMAGE', 'Damage'], ['HEAL', 'Heal'], ['TEMP', 'Temp HP'], ['MAX', 'Max HP bonus']]} value={mode} onChange={m => { setMode(m); setAmount('') }} />
    <form className="stack" onSubmit={submit}>
      {mode === 'DAMAGE' && <>
        {parts.map((p, i) => <div key={i}><div className="row nowrap">
          <Num label="Damage" width={110} max={4} autoFocus={i === 0} value={p.amount} onChange={t => change(i, { amount: t })} />
          <div className="grow"><Select label="Type" value={p.type} options={[['', 'Unknown'], ...constants.damageTypes]} onChange={type => change(i, { type })} /></div>
          {parts.length > 1 && <Small kind="danger" aria-label="Remove" onClick={() => setParts(parts.toSpliced(i, 1))}>×</Small>}</div>
          {s.damageTypes.find(d => d.type === p.type)?.label && <p className="small gold">{s.damageTypes.find(d => d.type === p.type).label}</p>}</div>)}
        <div><Small kind="plain" onClick={() => setParts([...parts, { amount: '', type: '' }])}>Same hit, another type</Small></div>
        <Check on={halved} onChange={setHalved}>Halve it first (Sentinel at Death's Door, Uncanny Dodge)</Check>
        {s.hp.current === 0 && <Check on={crit} onChange={setCrit}>Critical Hit: two failed death saves (any hit from within 5 ft while Unconscious)</Check>}
        {hit && <div>{hit.parts.map((p, i) => <Muted key={i}>{p.amount} {p.type || 'damage'} → {p.after}</Muted>)}
          <p className="strong">{[hit.ward > 0 && `Arcane Ward −${hit.ward}`, hit.temp > 0 && `temp HP −${hit.temp}`, `HP ${s.hp.current} → ${hit.character.hp.current}`].filter(Boolean).join(' · ')}</p>
          {hit.savedBy && <p className="small gold">{hit.savedBy} keeps you at 1 HP and ends.</p>}</div>}
        {!s.dead && <div><Small kind="danger" onClick={() => { const r = s.kill(); save(r.character); onKilled(r.by) }}>Killed without damage (Power Word Kill)</Small></div>}
      </>}
      {mode === 'HEAL' && <Num label="Hit points regained" max={4} autoFocus value={amount} onChange={setAmount} />}
      {mode === 'TEMP' && <><Num label="Temporary HP" max={4} autoFocus value={amount} onChange={setAmount} />
        <Muted>They don't add up: you keep the higher of {s.hp.temp} and the new amount. Gone after a long rest.</Muted>
        {s.hp.temp > 0 && <div><Small kind="plain" onClick={() => done(s.clearTempHp())}>Remove temporary HP</Small></div>}</>}
      {mode === 'MAX' && <><Num label={`Extra maximum HP (now ${s.hp.bonus})`} max={4} autoFocus value={amount} onChange={setAmount} />
        <Muted>For Aid and the like, until your next long rest. Current HP go up with it. Enter 0 when it ends.</Muted></>}
      <button type="submit" hidden />
    </form>
  </Dlg>
}

/** After a hit (already saved): the concentration save, and what happens at 0 HP. */
export function Aftermath({ hit: r, onHit, onClose }) {
  const { s, char, save, dice } = useSheet()
  const [total, setTotal] = useState(null)
  const dc = r.concentrationDc, spell = char.concentration
  const asks = dc != null && spell
  const lose = () => { save(s.endConcentration()); onClose() }
  const kept = total >= dc
  const { bonus, mod } = s.concentration
  const title = asks ? 'Concentration save' : r.dead ? 'You died' : r.dropped ? 'Down at 0 HP' : r.savedBy ? `${r.savedBy} saves you` : r.deathSaveFailed ? 'Hit at 0 HP' : 'You took damage'
  return <Dlg title={title} must={asks} onClose={onClose}
    actions={!asks ? <Btn kind="filled" onClick={onClose}>OK</Btn> : total != null && <Btn kind="filled" onClick={kept ? onClose : lose}>OK</Btn>}>
    {r.savedBy && <p>You have {s.hp.current} HP instead of 0. {r.savedBy} is used up.</p>}
    {r.savers.map((name, i) => <div key={name} className="stack tight"><p>You can use {name} now to stay up.</p>
      <Btn kind="filled" onClick={() => { const next = r.useSaver(i); save(next.character); onHit(next) }}>Use {name}</Btn></div>)}
    {r.dead ? <p className="bad">{r.deathSaveFailed ? 'That was your third failed death save, or more damage than your HP maximum: you die.' : 'The damage left over was at least your HP maximum: you die.'}</p>
      : r.dropped && <p>You are Unconscious (switched on in Effects). Next turn on the Battle tab asks for a death save; you can also roll it under Hit points.{r.concentrationLost && ' Your concentration has ended.'}</p>}
    {r.deathSaveFailed && !r.dead && <p className="bad">Damage at 0 HP is a failed death save: you now have {char.deathSaves.failures} of 3.</p>}
    {r.repeatSaves.map(e => <RepeatSave key={e.id} effect={e} />)}
    {asks && <><p>Constitution save, DC {dc}, to keep concentrating on {spell}.</p>
      {total == null ? <>
        <Btn kind="filled" onClick={() => setTotal(dice.d20(`Concentration: ${spell}`, bonus, mod).total)}>Roll {signedText(bonus)} {mod.extra}</Btn>
        {mod.adv && !mod.dis && <Muted>You have Advantage: roll two d20s and take the higher.</Muted>}
        <div className="row"><Muted>Or rolled at the table:</Muted><Small kind="plain" onClick={onClose}>Passed</Small><Small onClick={lose}>Failed</Small></div></>
        : <p className={kept ? 'strong' : 'strong bad'}>{total}: {kept ? 'you keep concentrating.' : `you lose concentration on ${spell}.`}</p>}</>}
  </Dlg>
}

/** Death saves at 0 HP: the marks, rolling here or typing the d20, and being stabilised. */
function DeathSaves({ onOutcome }) {
  const { s, char, save, dice } = useSheet()
  const [own, setOwn] = useState('')
  const [extra, setExtra] = useState('')
  const [last, setLast] = useState(null)
  const { bonus, mod, min } = s.deathSave
  const enter = (d20, plus) => { const r = s.enterDeathSave(d20, plus); setLast(r); setOwn(''); setExtra(''); save(r.character); onOutcome?.(r) }
  const marks = char.deathSaves
  const d = Number(own)
  return <div className="stack tight">
    {s.dead ? <><b className="bad">Dead</b><Muted>Brought back by magic? Use Heal with the HP it gives.</Muted></>
      : s.stable ? <><b>Stable at 0 HP</b><Muted>Unconscious, but no more death saves unless you take damage. Without healing you regain 1 HP after 1d4 hours.</Muted>
        <div><Small onClick={() => save(s.heal(1))}>Regain 1 HP</Small></div></>
        : <><b>Death saving throws</b><Muted>One at the start of each of your turns. 10 or higher succeeds, 1 is two failures, 20 gives you 1 HP.</Muted>
          <div className="row"><span style={{ width: 90 }}>Successes</span><Gems left={marks.successes} max={3} /></div>
          <div className="row"><span style={{ width: 90 }}>Failures</span><Gems left={marks.failures} max={3} /></div>
          <Btn kind="filled" onClick={() => { const r = dice.d20('Death saving throw', bonus, mod); enter(r.d20, r.total - r.d20) }}>Roll {[bonus !== 0 && signedText(bonus), mod.extra].filter(Boolean).join(' ')}</Btn>
          {min > 1 && <Muted>A d20 of {min - 1} or lower counts as {min}.</Muted>}
          <div className="row nowrap"><Num label="My d20" max={2} value={own} onChange={setOwn} />
            {mod.dice.length > 0 && <Num label={mod.dice.join(' ')} max={3} value={extra} onChange={setExtra} />}
            <Small kind="plain" disabled={!(d >= 1 && d <= 20)} onClick={() => enter(d, bonus + (Number(extra) || 0))}>Enter</Small></div></>}
    {last && <p className={'strong ' + (last.good ? 'gold' : 'bad')}>{last.label}</p>}
    <div className="row">{s.dying && <Small kind="plain" onClick={() => { setLast(null); save(s.stabilise()) }}>Someone stabilised me</Small>}
      {marks.successes + marks.failures > 0 && <Small kind="muted" onClick={() => { setLast(null); save(s.clearDeathSaves()) }}>Clear marks</Small>}</div>
  </div>
}

/** Start of your turn at 0 HP. */
export function DeathSaveDialog({ onClose }) {
  const { char } = useSheet()
  const [outcome, setOutcome] = useState(null)
  return <Dlg title="Your turn at 0 HP" onClose={onClose} actions={<Btn kind="filled" onClick={onClose}>{outcome ? 'Done' : 'Later'}</Btn>}>
    {!outcome ? <DeathSaves onOutcome={setOutcome} /> : <><b>{outcome.label}</b>{!outcome.up && <Muted>Successes {char.deathSaves.successes}, failures {char.deathSaves.failures}.</Muted>}</>}
  </Dlg>
}

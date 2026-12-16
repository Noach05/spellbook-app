import { useState } from 'react'
import { Ask, Btn, Choice, Dlg, Gems, Muted, Num, Panel, Rules, Select, Small, SpellPicker, Title, toggle } from '../ui.jsx'
import { DrawbackSave } from './Saves.jsx'
import { useSheet } from './Sheet.jsx'

/** Everything the class, subclass, species and feats give, with their uses and dice. */
export default function Features() {
  const { s, intervene } = useSheet()
  const [open, setOpen] = useState(null) // "recovery", "gift" or the number of a feature with options
  return <div className="stack">
    <div className="cards">{s.features.map(f => <Panel key={f.i}><div className="stack tight">
      <div><Title book={f.book}>{f.name}</Title><span className="muted tiny">{f.source}{f.uses && ' · ' + f.uses}</span></div>
      <Rules className="rules muted" text={f.text} />
      {f.action === 'arcaneRecovery' && <div><Small disabled={s.recoveryUsed || !s.anySpent} onClick={() => setOpen('recovery')}>{s.recoveryUsed ? 'Used (resets on long rest)' : 'Use (after a short rest)'}</Small></div>}
      {f.action === 'arcaneWard' && <Ward />}
      {f.options.length > 0 && <Muted>Use it for: {f.options.map(i => s.features[i].name).join(', ')}.</Muted>}
      {f.hasControls && <FeatureControls f={f} onUse={f.action === 'divineIntervention' ? () => intervene(null) : f.options.length ? () => setOpen(f.i) : undefined} />}
      {f.action === 'portent' && <PortentRolls />}
    </div></Panel>)}</div>
    {s.gifts().length > 0 && <div><Btn onClick={() => setOpen('gift')}>My DM gives me a Dark Gift</Btn></div>}
    {open === 'recovery' && <RecoveryDialog onClose={() => setOpen(null)} />}
    {open === 'gift' && <GiftDialog onClose={() => setOpen(null)} />}
    {typeof open === 'number' && <PoolDialog i={open} onClose={() => setOpen(null)} />}
  </div>
}

/** Uses and dice of a feature. `onUse` replaces the Use button; `hideUses` leaves out the counter and Undo. */
export function FeatureControls({ f, available = true, hideUses, onUse }) {
  const { s, save, dice } = useSheet()
  const [rolledOne, setRolledOne] = useState(false)
  const use = onUse ?? (() => save(s.use(f.i)))
  const label = f.left <= 0 ? 'Used up' : f.hitDie ? `Use a Hit Die (${s.hitDiceLeft} left)` : f.action === 'divineIntervention' ? 'Choose a spell' : 'Use'
  return <div className="stack tight">
    {f.limited && !hideUses && (f.max > 1 || f.pool) && <div className="row"><Gems left={f.left} max={f.max} /><span className="small">{f.left} / {f.max} {f.pool}</span></div>}
    <div className="row" style={{ gap: 6 }}>
      {f.limited ? <><Small disabled={!f.canUse || !available} onClick={use}>{label}</Small>
        {!hideUses && <Small kind="plain" disabled={f.left >= f.max} onClick={() => save(s.undoUse(f.i))}>Undo</Small>}
        {f.restoreSlots.map(l => <Small key={l} kind="plain" onClick={() => save(s.restoreUse(f.i, l))}>Back for a level {l} slot</Small>)}</>
        : onUse && <Small disabled={!available} onClick={onUse}>Use</Small>}
      {f.rolls.map(r => <span key={r.label} className="row" style={{ gap: 6 }}><Small kind="plain" onClick={() => dice.dice(r.title, r.dice)}>{r.label} {r.dice.text}</Small>
        {r.atZero && <Small kind="plain" onClick={() => dice.dice(r.title, r.atZero)}>{r.label} at 0 HP: {r.atZero.text}</Small>}</span>)}
      {f.drawback && <Small kind="plain" onClick={() => setRolledOne(true)}>{f.drawback.trigger ?? 'I rolled a natural 1'}</Small>}
    </div>
    {f.saves.map(t => <Muted key={t}>{t}</Muted>)}
    {f.limit && <Muted>{f.shortRestRegain > 0 ? `A short rest gives ${f.shortRestRegain} back, a long rest all.` : `Resets on a ${f.limit} rest${f.limit === 'short' ? ' or long rest' : ''}.`}</Muted>}
    {rolledOne && <Dlg title={f.drawback.trigger ? f.name : 'Natural 1'} onClose={() => setRolledOne(false)} actions={<Btn kind="filled" onClick={() => setRolledOne(false)}>Close</Btn>}><DrawbackSave i={f.i} /></Dlg>}
  </div>
}

/** What Channel Divinity can be spent on. In battle an option also takes its action or Bonus Action. */
export function PoolDialog({ i, inBattle, onClose }) {
  const { s, save } = useSheet()
  const pool = s.features[i]
  return <Dlg wide title={pool.name} onClose={onClose} actions={<Btn kind="filled" onClick={onClose}>Close</Btn>}>
    <div className="row"><Gems left={pool.left} max={pool.max} /><span className="grow small">{pool.left} / {pool.max} uses left</span>
      <Small kind="plain" disabled={pool.left >= pool.max} onClick={() => save(s.undoUse(i))}>Undo</Small></div>
    <div className="cards">{pool.options.map(n => s.features[n]).map(o => {
      const taken = inBattle && ((o.economy === 'ACTION' && !s.turn.canAction) || (o.economy === 'BONUS' && !s.turn.canBonus))
      return <Panel key={o.i}><div className="stack tight"><Title book={o.book}>{o.name}</Title><span className="tiny muted">{o.source}</span><Rules className="rules muted" text={o.text} />
        {taken && <p className="small warn">Your {o.economy === 'ACTION' ? 'action' : 'Bonus Action'} is already used this turn.</p>}
        <FeatureControls f={o} hideUses onUse={() => save(inBattle ? s.useInBattle(o.i) : s.use(o.i))} /></div></Panel>
    })}</div>
  </Dlg>
}

/** Divine Intervention: any spell of your class up to level 5 that isn't cast as a Reaction. */
export function InterventionDialog({ onClose, onPick }) {
  const { s } = useSheet()
  const [spells] = useState(() => s.interventionSpells())
  return <Dlg wide title="Divine Intervention" onClose={onClose} actions={<Btn onClick={onClose}>Cancel</Btn>}><Muted>Pick a spell to see it and cast it without a slot.</Muted>
    <SpellPicker spells={spells} selected={[]} onToggle={onPick} /></Dlg>
}

/** Arcane Ward: its hit points, and recharging it with a slot. */
function Ward() {
  const { s, save } = useSheet()
  const w = s.ward
  if (!w) return null
  if (!w.created) return <><Muted>No ward yet. Casting an Abjuration spell with a slot creates it (the app does this when you cast).</Muted><div><Small onClick={() => save(s.createWard())}>Create ward now ({w.max} HP)</Small></div></>
  return <><div className="row"><b>Ward {w.hp} / {w.max} HP</b>
    {[-5, -1, 1].map(n => <Small key={n} kind={n > 0 ? 'plain' : 'red'} disabled={n > 0 ? w.hp >= w.max : w.hp === 0} onClick={() => save(s.setWard(w.hp + n))}>{n > 0 ? '+' + n : '−' + -n}</Small>)}</div>
    <Muted>Bonus Action: spend a slot to restore 2 HP per slot level.</Muted>
    <div className="row" style={{ gap: 6 }}>{s.slots.filter(x => x.left > 0).map(x => <Small key={x.level} disabled={w.hp >= w.max} onClick={() => save(s.wardSlot(x.level))}>Level {x.level} slot: +{2 * x.level}</Small>)}</div></>
}

/** The foretold rolls of a Diviner: rolling or typing them, and using them. */
export function PortentRolls() {
  const { s, char, save } = useSheet()
  const [typing, setTyping] = useState(null)
  if (char.portent.length) return <><Muted>Foretold rolls. Click one when you use it:</Muted><div className="row">{char.portent.map((v, i) => <Small key={i} onClick={() => save(s.usePortent(i))}>{v}</Small>)}</div></>
  return <><Muted>After a long rest, roll {s.portentDice} d20s:</Muted>
    <div className="row"><Small onClick={() => save(s.rollPortent())}>Roll for me</Small><Small kind="plain" onClick={() => setTyping(Array(s.portentDice).fill(''))}>Enter my rolls</Small></div>
    {typing && <Ask title="Portent rolls" confirm="Save" disabled={typing.some(t => !(Number(t) >= 1 && Number(t) <= 20))} onClose={() => setTyping(null)} onConfirm={() => { save(s.setPortent(typing.map(Number))); setTyping(null) }}>
      <Muted>Roll {s.portentDice} d20 and type the results (1-20).</Muted><div className="row nowrap">{typing.map((t, i) => <Num key={i} label={`d20 #${i + 1}`} max={2} value={t} onChange={v => setTyping(typing.with(i, v))} />)}</div></Ask>}</>
}

/** Arcane Recovery: which slots come back. */
export function RecoveryDialog({ onClose }) {
  const { s, save } = useSheet()
  const [slots, setSlots] = useState(s.slots.map(() => 0))
  const total = s.recoverySum(slots)
  return <Ask title="Arcane Recovery" confirm="Recover" disabled={total === 0} onClose={onClose} onConfirm={() => { save(s.recover(slots)); onClose() }}>
    <Muted>Recover spent slots with combined level up to {s.recoveryBudget} (none above 5th). Chosen: {total}/{s.recoveryBudget}.</Muted>
    {s.slots.map((x, j) => <div className="row nowrap" key={x.level}><span className="grow">Level {x.level} <span className="muted">({x.spent} spent)</span></span>
      <Small disabled={slots[j] === 0} onClick={() => setSlots(slots.with(j, slots[j] - 1))}>−</Small><b>{slots[j]}</b>
      <Small disabled={!s.canRecoverSlot(slots, j)} onClick={() => setSlots(slots.with(j, slots[j] + 1))}>+</Small></div>)}</Ask>
}

/** A Dark Gift the DM bestows during the adventure, with the choices it asks for. */
function GiftDialog({ onClose }) {
  const { s, char, save } = useSheet()
  const [gifts] = useState(() => s.gifts())
  const [gift, setGift] = useState(null)
  const [skills, setSkills] = useState([])
  const [expertise, setExpertise] = useState(null)
  const pickSkill = n => { const next = toggle(skills, n, gift.skillCount); setSkills(next); if (![...char.skills, ...next].includes(expertise)) setExpertise(null) }
  return <Ask title="Gain a Dark Gift" confirm="Take it" disabled={!gift || skills.length !== gift.skillCount || (gift.expertise && !expertise)} onClose={onClose}
    onConfirm={() => { save(s.gainGift(gift.name, skills, expertise)); onClose() }}>
    <Muted>For a gift your DM gives you during the adventure.</Muted>
    {gifts.map(g => <Choice key={g.name} selected={gift?.name === g.name} title={g.name} book={g.book} caption={g.text} onClick={() => { setGift(g); setSkills([]); setExpertise(null) }} />)}
    {gift?.skillCount > 0 && <><p className="strong">Choose {gift.skillCount} skills: {skills.length}/{gift.skillCount}</p>{gift.skillOptions.map(n => <Choice key={n} selected={skills.includes(n)} title={n} onClick={() => pickSkill(n)} />)}</>}
    {gift?.expertise && <Select label="Expertise in" value={expertise} options={[...s.giftExpertise(skills)]} onChange={setExpertise} />}
  </Ask>
}

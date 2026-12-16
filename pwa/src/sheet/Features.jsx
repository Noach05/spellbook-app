import { useState } from 'react'
import { Ask, Btn, Choice, Count, Dlg, Muted, Num, Panel, Rules, Select, Small, SpellPicker, Title, toggle } from '../ui.jsx'
import { DrawbackSave } from './Saves.jsx'
import { useSheet } from './Sheet.jsx'

/** The feature opens a dialog instead of being used right away. */
export const opensPool = f => f.options.length > 0 || f.action === 'fontOfMagic'

/** Everything the class, subclass, species and feats give, with their uses and dice. */
export default function Features() {
  const { s, intervene } = useSheet()
  const [open, setOpen] = useState(null) // "recovery", "gift" or the number of a feature with options
  const gifts = s.gifts()
  return <div className="stack">
    <PickPanels />
    <div className="cards">{s.features.map(f => <Panel key={f.i}><div className="stack tight">
      <div><Title book={f.book}>{f.name}</Title><span className="muted tiny">{f.source}{f.uses && ' · ' + f.uses}</span></div>
      <Rules className="rules muted" text={f.text} />
      {f.action === 'arcaneRecovery' && <div><Small disabled={s.recoveryUsed || !s.anySpent} onClick={() => setOpen('recovery')}>{s.recoveryUsed ? 'Used (resets on long rest)' : 'Use (after a short rest)'}</Small></div>}
      {f.action === 'arcaneWard' && <Ward />}
      {f.options.length > 0 && <Muted>Use it for: {f.options.map(i => s.features[i].name).join(', ')}.</Muted>}
      {f.hasControls && <FeatureControls f={f} onUse={f.action === 'divineIntervention' ? () => intervene(null) : opensPool(f) ? () => setOpen(f.i) : undefined} />}
      {f.action === 'portent' && <PortentRolls />}
    </div></Panel>)}</div>
    {gifts.length > 0 && <div><Btn onClick={() => setOpen('gift')}>{gifts.some(g => !g.gift) ? 'Add a feat' : 'My DM gives me a Dark Gift'}</Btn></div>}
    {open === 'recovery' && <RecoveryDialog onClose={() => setOpen(null)} />}
    {open === 'gift' && <GiftDialog onClose={() => setOpen(null)} />}
    {typeof open === 'number' && <PoolDialog i={open} onClose={() => setOpen(null)} />}
  </div>
}

/** Uses and dice of a feature. `onUse` replaces the Use button; `hideUses` leaves out the counter and Undo. */
export function FeatureControls({ f, available = true, hideUses, onUse }) {
  const { s, save, dice } = useSheet()
  const [rolledOne, setRolledOne] = useState(false)
  const [healing, setHealing] = useState(false)
  const use = f.action === 'healPool' ? () => setHealing(true) : onUse ?? (() => save(s.use(f.i)))
  const label = f.limited && f.left <= 0 ? 'Used up' : f.hitDie ? `Use a Hit Die (${s.hitDiceLeft} left)` : f.action === 'divineIntervention' ? 'Choose a spell' : 'Use'
  /** A roll that heals or gives temporary HP can go straight to this character. */
  const forMe = r => { const n = dice.dice(r.title, r.dice).total; save(r.temp ? s.gainTempHp(n) : s.heal(n)) }
  return <div className="stack tight">
    {f.limited && !hideUses && (f.max > 1 || f.pool) && <div className="row"><Count left={f.left} max={f.max} unit={f.unit} /></div>}
    {f.cost && <Muted>Costs {f.cost}.</Muted>}
    <div className="row" style={{ gap: 6 }}>
      {f.limited || f.doesSomething ? <><Small disabled={!f.canUse || !available} onClick={use}>{label}</Small>
        {f.limited && !hideUses && f.action !== 'healPool' && <Small kind="plain" disabled={f.left >= f.max} onClick={() => save(s.undoUse(f.i))}>Undo</Small>}
        {f.back && <Small kind="plain" disabled={!f.back.can} onClick={() => save(s.restoreWithPool(f.i))}>Back for {f.back.text}</Small>}
        {f.restoreSlots.map(l => <Small key={l} kind="plain" onClick={() => save(s.restoreUse(f.i, l))}>Back for a level {l} slot</Small>)}</>
        : onUse && <Small disabled={!available} onClick={onUse}>Use</Small>}
      {f.effect?.on && <Small kind="plain" onClick={() => save(s.setEffect(f.effect.id, false))}>End {f.effect.name}</Small>}
      {f.rolls.map(r => <span key={r.label} className="row" style={{ gap: 6 }}><Small kind="plain" onClick={() => dice.dice(r.title, r.dice)}>{r.label} {r.dice.text}</Small>
        {(r.heal || r.temp) && <Small kind="plain" onClick={() => forMe(r)}>{r.temp ? 'Give it to me' : 'Heal me'}</Small>}
        {r.atZero && <Small kind="plain" onClick={() => dice.dice(r.title, r.atZero)}>{r.label} at 0 HP: {r.atZero.text}</Small>}</span>)}
      {f.drawback && <Small kind="plain" onClick={() => setRolledOne(true)}>{f.drawback.trigger ?? 'I rolled a natural 1'}</Small>}
    </div>
    {f.effect?.on && <Muted>{f.effect.name} is active.</Muted>}
    {f.saves.map(t => <Muted key={t}>{t}</Muted>)}
    {f.limit && <Muted>{f.shortRestRegain > 0 ? `A short rest gives ${f.shortRestRegain} back, a long rest all.` : `Resets on a ${f.limit} rest${f.limit === 'short' ? ' or long rest' : ''}.`}</Muted>}
    {rolledOne && <Dlg title={f.drawback.trigger ? f.name : 'Natural 1'} onClose={() => setRolledOne(false)} actions={<Btn kind="filled" onClick={() => setRolledOne(false)}>Close</Btn>}><DrawbackSave i={f.i} /></Dlg>}
    {healing && <HealPoolDialog f={f} onClose={() => setHealing(false)} />}
  </div>
}

/** Lay on Hands: how many points, and for whom. */
function HealPoolDialog({ f, onClose }) {
  const { s, char, save, book } = useSheet()
  const [text, setText] = useState('')
  const n = Number(text)
  const ok = n >= 1 && n <= f.left
  const spend = me => {
    const spent = s.use(f.i, n)
    save(me ? book.sheet(spent).heal(n) : spent)
    onClose()
  }
  return <Dlg title={f.name} onClose={onClose} actions={<><Btn onClick={onClose}>Cancel</Btn><Btn disabled={!ok} onClick={() => spend(false)}>For someone else</Btn><Btn kind="filled" disabled={!ok} onClick={() => spend(true)}>Heal me</Btn></>}>
    <p>{f.left} / {f.max} points left. You have {char.hp.current} / {s.hp.total} HP.</p>
    <Num label="Points to spend" value={text} max={3} onChange={setText} autoFocus error={text !== '' && !ok} />
    {f.left < f.max && <div><Small kind="plain" disabled={!(n >= 1 && n <= f.max - f.left)} onClick={() => { save(s.use(f.i, -n)); onClose() }}>Undo: give these points back</Small></div>}
    <Muted>For ending a condition, spend its points with "For someone else". You can end your own conditions on the Effects tab.</Muted>
  </Dlg>
}

/** What you picked from a list (invocations, maneuvers, Weapon Mastery), with a way to change it. */
export function PickPanels({ openOnly }) {
  const { s } = useSheet()
  const [type, setType] = useState(null)
  const groups = s.picks.filter(g => !openOnly || g.open > 0)
  if (groups.length === 0) return null
  return <><div className="cards">{groups.map(g => <Panel strong key={g.type}><div className="stack tight">
    <div className="row nowrap"><h3 className="grow">{openOnly && 'Choose: '}{g.label}</h3><span className="small">{g.picked.length} / {g.count}</span></div>
    {!openOnly && <Muted>{g.picked.join(', ') || 'Nothing picked yet.'}</Muted>}
    <div><Small kind={g.open > 0 ? 'red' : 'plain'} onClick={() => setType(g.type)}>{g.open > 0 ? `Choose ${g.open} more` : 'Change'}</Small></div></div></Panel>)}</div>
    {type && <PicksDialog type={type} onClose={() => setType(null)} />}</>
}

/** Pick again from the list of one type. */
export function PicksDialog({ type, onClose }) {
  const { s, save } = useSheet()
  const g = s.picks.find(x => x.type === type)
  const [draft, setDraft] = useState([...g.picked])
  return <Dlg wide title={`${g.label} (${draft.length}/${g.count})`} onClose={onClose}
    actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" onClick={() => { save(s.setPicks(type, draft)); onClose() }}>Save</Btn></>}>
    <Muted>{g.note}</Muted>
    <div className="cards">{g.options.map(o => <Choice key={o.name} selected={draft.includes(o.name)} title={o.name} book={o.book} caption={o.text || ' '} onClick={() => setDraft(toggle(draft, o.name, g.count))} />)}</div>
  </Dlg>
}

/** Font of Magic: slots to Sorcery Points and back. */
function FontOfMagic({ f }) {
  const { s, save } = useSheet()
  return <Panel strong><div className="stack tight"><h3>Slots and points</h3>
    <Muted>A slot becomes as many points as its level (no action). Making a slot takes a Bonus Action; it is gone after a long rest.</Muted>
    <div className="row" style={{ gap: 6 }}>{s.slots.filter(x => x.left > 0).map(x => <Small key={x.level} kind="plain" disabled={f.left >= f.max} onClick={() => save(s.slotToPoints(f.i, x.level))}>Level {x.level} slot: +{x.level} {x.level === 1 ? 'point' : 'points'}</Small>)}</div>
    <div className="row" style={{ gap: 6 }}>{s.slotCosts.map(x => <Small key={x.level} disabled={f.left < x.cost} onClick={() => save(s.pointsToSlot(f.i, x.level))}>{x.cost} points: level {x.level} slot</Small>)}</div>
  </div></Panel>
}

/** What a shared pool (Channel Divinity, Focus Points) can be spent on. In battle an option also takes its action or Bonus Action. */
export function PoolDialog({ i, inBattle, onClose }) {
  const { s, save } = useSheet()
  const pool = s.features[i]
  return <Dlg wide title={pool.name} onClose={onClose} actions={<Btn kind="filled" onClick={onClose}>Close</Btn>}>
    <div className="row"><Count left={pool.left} max={pool.max} unit={pool.unit ?? 'uses'} /><span className="grow" />
      <Small kind="plain" disabled={pool.left >= pool.max} onClick={() => save(s.undoUse(i))}>Undo</Small></div>
    {pool.action === 'fontOfMagic' && <FontOfMagic f={pool} />}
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
  return <Ask title={s.recoveryName} confirm="Recover" disabled={total === 0} onClose={onClose} onConfirm={() => { save(s.recover(slots)); onClose() }}>
    <Muted>Recover spent slots with combined level up to {s.recoveryBudget} (none above 5th). Chosen: {total}/{s.recoveryBudget}.</Muted>
    {s.slots.map((x, j) => x.max > 0 && <div className="row nowrap" key={x.level}><span className="grow">Level {x.level} <span className="muted">({x.spent} spent)</span></span>
      <Small disabled={slots[j] === 0} onClick={() => setSlots(slots.with(j, slots[j] - 1))}>−</Small><b>{slots[j]}</b>
      <Small disabled={!s.canRecoverSlot(slots, j)} onClick={() => setSlots(slots.with(j, slots[j] + 1))}>+</Small></div>)}</Ask>
}

/** A Dark Gift the DM bestows during the adventure, with the choices it asks for. */
function GiftDialog({ onClose }) {
  const { s, char, save } = useSheet()
  const [gifts] = useState(() => s.gifts())
  const feats = gifts.some(g => !g.gift)
  const [gift, setGift] = useState(null)
  const [skills, setSkills] = useState([])
  const [expertise, setExpertise] = useState(null)
  const pickSkill = n => { const next = toggle(skills, n, gift.skillCount); setSkills(next); if (![...char.skills, ...next].includes(expertise)) setExpertise(null) }
  return <Ask title={feats ? 'Add a feat' : 'Gain a Dark Gift'} confirm="Take it" disabled={!gift || skills.length !== gift.skillCount || (gift.expertise && !expertise)} onClose={onClose}
    onConfirm={() => { save(s.gainGift(gift.name, skills, expertise)); onClose() }}>
    <Muted>{feats ? 'The Origin feat of Lessons of the First Ones, or a gift your DM gives you during the adventure.' : 'For a gift your DM gives you during the adventure.'}</Muted>
    {gifts.map(g => <Choice key={g.name} selected={gift?.name === g.name} title={g.name} book={g.book} caption={g.text} onClick={() => { setGift(g); setSkills([]); setExpertise(null) }} />)}
    {gift?.skillCount > 0 && <><p className="strong">Choose {gift.skillCount} skills: {skills.length}/{gift.skillCount}</p>{gift.skillOptions.map(n => <Choice key={n} selected={skills.includes(n)} title={n} onClick={() => pickSkill(n)} />)}</>}
    {gift?.expertise && <Select label="Expertise in" value={expertise} options={[...s.giftExpertise(skills)]} onChange={setExpertise} />}
  </Ask>
}

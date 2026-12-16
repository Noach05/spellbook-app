import { useMemo, useState } from 'react'
import { signedText, walletValue } from '../core.js'
import { useApp } from '../App.jsx'
import { useMagic } from '../Dice.jsx'
import { Ask, Btn, Check, Dlg, Gems, Muted, Panel, Rules, Section, Select, Small, SpellPicker, Tag, Title, bySpellLevel, levelName, spellKind } from '../ui.jsx'
import { CantripDialog } from './Rest.jsx'
import { useSheet } from './Sheet.jsx'

export default function Spells() {
  const { s, char, save, cast, prepare } = useSheet()
  const [learning, setLearning] = useState(false)
  const [swapping, setSwapping] = useState(false)
  const levels = bySpellLevel(s.known, r => r.spell.level)
  const full = char.prepared.length === s.preparedLimit
  const jump = l => document.getElementById('spells-' + l)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  const anything = s.casts || s.known.length > 0
  return <div className="stack">
    {!s.casts && <Muted>{s.known.length === 0 ? `A ${s.className} has no spells of its own. Spells from a species, feat or ability show up here.` : 'Your class has no spell slots. These spells come from something else.'}</Muted>}
    <div className="cards wide">
      {s.casts && <Panel strong><div className="stack tight"><h3>Spell slots</h3>
        {s.slots.filter(x => x.max > 0 || x.left > 0).map(x => <div className="row nowrap" key={x.level}>
          <Small kind={levels.includes(x.level) ? 'red' : 'muted'} disabled={!levels.includes(x.level)} title={`Go to the level ${x.level} spells`} onClick={() => jump(x.level)}>Level {x.level}</Small>
          <span className="grow"><Gems left={x.left} max={Math.max(x.left, x.max)} /></span><span className="small">{x.left} / {x.max}</span>
          <Small disabled={x.left === 0} onClick={() => save(s.adjustSlot(x.level, 1))}>Use</Small><Small kind="plain" disabled={x.left >= x.max} onClick={() => save(s.adjustSlot(x.level, -1))}>Undo</Small></div>)}
        <Muted>Click a level to go to its spells. Filled gem: slot available. Casting uses a slot by itself.</Muted></div></Panel>}
      {(anything || char.concentration) && <Panel strong><div className="stack">
        {anything && <div className="row" style={{ gap: 24 }}><span>Save DC <b>{s.saveDc}</b></span><span>Attack <b>{signedText(s.spellAttack)}</b></span></div>}
        {char.concentration && <div className="row"><span className="red strong">Concentrating on {char.concentration}</span><Small onClick={() => save(s.endConcentration())}>End</Small></div>}
        {s.casts && <Btn kind={full ? 'plain' : 'filled'} onClick={() => prepare(false)}>Prepared spells {char.prepared.length}/{s.preparedLimit}</Btn>}
        {s.casts && !s.hasSpellbook && char.cantrips.length > 0 && <Btn onClick={() => setSwapping(true)}>Swap a cantrip</Btn>}
        {s.hasSpellbook && <Btn onClick={() => setLearning(true)}>Learn spell from scroll or book</Btn>}
      </div></Panel>}
    </div>
    {levels.map(l => {
      const slot = s.slots[l - 1]
      return <div key={l} id={'spells-' + l} className="stack" style={{ scrollMarginTop: 120 }}><Section title={levelName(l)} right={slot && (slot.max > 0 || slot.left > 0) && `${slot.left} / ${slot.max} slots`} />
        <div className="cards" style={{ '--min': '260px' }}>{s.known.filter(r => r.spell.level === l).map(r => <SpellCard key={r.spell.name} row={r} onClick={() => cast(r.spell.name)} />)}</div></div>
    })}
    {s.ritualOnly.length > 0 && <><Section title="Rituals" right="from spellbook" /><Muted>Not prepared, but you can cast these as rituals (+10 minutes, no slot).</Muted>
      <div className="cards" style={{ '--min': '260px' }}>{s.ritualOnly.map(r => <SpellCard key={r.spell.name} row={r} onClick={() => cast(r.spell.name)} />)}</div></>}
    {swapping && <CantripDialog note="When you gain a level you can change one cantrip." onClose={() => setSwapping(false)} />}
    {learning && <LearnDialog onClose={() => setLearning(false)} />}
  </div>
}

const SpellCard = ({ row: { spell: x, range, free }, onClick }) => <Panel onClick={onClick}><Title book={x.bookTag}>{x.name}</Title><div className="muted tiny">{x.time} · {range}</div>
  <div className="row" style={{ gap: 4, marginTop: 6 }}><Tag>{x.school}</Tag>{x.concentration && <Tag>Conc.</Tag>}{x.ritual && <Tag>Ritual</Tag>}{free && <Tag outlined kind="red">{free}</Tag>}</div></Panel>

/** Cast a spell: the slot, ritual or free cast, its rolls, its components and whether its effect goes on you. */
export function CastDialog({ spell, economy, intervention, onClose }) {
  const { s, char, save, dice } = useSheet()
  const { settings, setSettings } = useApp()
  const magic = useMagic()
  const [level, setLevel] = useState(null)
  const [atZero, setAtZero] = useState(false)
  const [targets, setTargets] = useState(1)
  const [picked, setPicked] = useState({})
  const options = { level, atZero, targets, picked, intervention: !!intervention, components: settings.components }
  const k = s.casting(spell, options)
  const [self, setSelf] = useState(k.effect?.self ?? false) // helpful effects go on you unless you say otherwise
  const [told, setTold] = useState(false)
  const x = k.spell
  const have = !k.components || k.components.ok
  const word = k.healing ? 'Heal' : 'Damage'
  const cast = how => {
    let recall = null
    if (!how.free && !how.ritual && x.level > 0 && s.spellRecall && k.level <= 4) recall = dice.text(`Boon of Spell Recall: a ${k.level} keeps the slot`, '1d4').total
    save(s.cast(spell, { ...options, level: k.level, self, economy, recall, ...how }))
    magic.cast(x.name, x.school)
    if (settings.componentsTold) onClose()
    else setTold(true)
  }
  if (told) return <Dlg must title={`Material components are ${settings.components ? 'on' : 'off'}`} actions={<Btn kind="filled" onClick={() => { setSettings({ ...settings, componentsTold: true }); onClose() }}>Got it</Btn>}>
    {settings.components ? 'The app checks that you have what a spell needs: a Component Pouch or focus, and materials with a price in your inventory. A material the spell consumes is taken out when you cast.'
      : "The app doesn't check whether you have the materials a spell needs, and doesn't use them up."} Not every DM plays with this rule: you can change it in Settings.</Dlg>
  const none = x.level > 0 && k.levels.length === 0
  return <Dlg title={x.name} sub={spellKind(x) + ' · ' + x.bookTag} onClose={onClose} actions={<>
    <Btn onClick={onClose}>Cancel</Btn>
    {x.ritual && !k.ritualOnly && !intervention && <Btn disabled={!have} onClick={() => cast({ ritual: true })}>Ritual</Btn>}
    {k.free && !k.ritualOnly && <Btn kind="red" disabled={!k.free.left || !(have || k.free.noComponents)} onClick={() => cast({ free: true })}>{k.free.left ? `Free (${k.free.label})` : 'Free used'}</Btn>}
    {intervention ? <Btn kind="filled" onClick={() => cast({ free: true })}>Cast</Btn>
      : k.ritualOnly ? <Btn kind="filled" disabled={!have} onClick={() => cast({ ritual: true })}>Cast as ritual</Btn>
        : <Btn kind="filled" disabled={none || !have} onClick={() => cast({})}>Cast</Btn>}</>}>
    <Muted>{[x.time, k.range, x.duration, x.components].filter(Boolean).join(' · ')}</Muted>
    {k.components && <Components k={k.components} {...{ spell, targets, setTargets, picked, setPicked }} />}
    {k.untrained && <p className="small bad">You can't cast spells while wearing armour you aren't trained with ({k.untrained}).</p>}
    <Rules text={x.text} />{x.higher && <Rules text={'Higher levels: ' + x.higher} />}
    {intervention ? <Muted>Divine Intervention: no slot and no Material components.</Muted> : k.ritualOnly ? <Muted>Not prepared: you can only cast it as a ritual.</Muted>
      : x.level > 0 && (none ? <p className="small bad">No slots left of level {x.level} or higher.</p>
        : <Select label="Slot level" value={k.level} options={k.levels.map(l => [l.level, `Level ${l.level} (${l.left} left)`])} onChange={setLevel} />)}
    {k.maxHealAtZero && <Check on={atZero} onChange={setAtZero}>Target is at 0 HP (maximum healing)</Check>}
    {(k.attack || k.damage) && <div className="row">
      {k.attack && <Small onClick={() => dice.d20(x.name + ': spell attack', s.spellAttack, s.attackMod)}>Attack {signedText(s.spellAttack)}</Small>}
      {k.damage && <Small onClick={() => dice.dice(`${x.name}: ${word.toLowerCase()}${k.damageType && ` (${k.damageType})`}`, k.damage)}>{word} {k.damage.text}</Small>}
      {k.damage && k.attack && <Small onClick={() => dice.dice(x.name + ': damage', k.damage, true)}>Crit</Small>}</div>}
    {k.save && <Muted>Targets make a {k.save} save against DC {s.saveDc}.</Muted>}
    {k.endsConcentration && <p className="small warn">Casting this ends your concentration on {char.concentration}.</p>}
    {k.effect && <Check on={self} onChange={setSelf}>Apply {k.effect.name} to me (Effects tab)</Check>}
    {s.spellRecall && x.level > 0 && <Muted>Boon of Spell Recall: a d4 is rolled for slots of level 1-4.</Muted>}
  </Dlg>
}

/** What the spell uses, and ways to get what is missing. */
function Components({ k, spell, targets, setTargets, picked, setPicked }) {
  const { s, save } = useSheet()
  const { newId } = useApp()
  const without = i => { const { [i]: _, ...rest } = picked; return rest }
  return <Panel><div className="stack tight"><h3>Material components</h3>
    {k.priced.length === 0 && (!k.noFocus ? <Muted>Uses your {k.focus}.</Muted> : <>
      <p className="small bad">You need a Component Pouch or a spellcasting focus in your inventory.</p>
      <div className="row"><Small disabled={!k.canBuyPouch} onClick={() => save(s.addPouch(newId(), true))}>Buy a pouch for {k.pouchGp} gp</Small><Small kind="plain" onClick={() => save(s.addPouch(newId(), false))}>I already have one</Small></div>
      <Muted>Something else that is a focus? Open it on the Items tab and switch on "Works as a spellcasting focus".</Muted></>)}
    {k.perTarget && <Select label="Number of targets" value={targets} options={Array.from({ length: 12 }, (_, i) => i + 1)} onChange={setTargets} />}
    {k.priced.map((m, i) => (m.uses ? <div key={i}><p>{m.uses}</p>{m.consumed ? <p className="small warn">Used up by casting this spell.</p> : <Muted>You keep it.</Muted>}
      {picked[i] && <Small kind="plain" onClick={() => setPicked(without(i))}>Choose again</Small>}</div>
      : <div key={i} className="stack tight"><p className="small bad">Missing: {m.label}{m.perTarget && targets > 1 && ' for each target'}</p>
        <div className="row"><Small disabled={!m.canBuy} onClick={() => save(s.addMaterial(spell, i, targets, newId(), true))}>Buy for {m.gp} gp</Small>
          <Small kind="plain" onClick={() => save(s.addMaterial(spell, i, targets, newId(), false))}>I already have it</Small></div>
        {m.others.length > 0 && <Select label="Or use something else" options={m.others.map(o => [o.id, o.name])} onChange={id => setPicked({ ...picked, [i]: id })} />}</div>))}
    {!k.ok && <Muted>Your DM doesn't use this rule? Turn off "Material components" in Settings.</Muted>}
  </div></Panel>
}

/** Prepare spells from the spellbook, or from the class list. `one`: Memorize Spell, a single swap. */
export function PrepareDialog({ one, onClose }) {
  const { s, char, save } = useSheet()
  const [draft, setDraft] = useState(char.prepared)
  const spells = useMemo(() => s.preparable(), [s])
  const gone = char.prepared.filter(n => !draft.includes(n)).length
  const flip = n => setDraft(draft.includes(n) ? draft.filter(x => x !== n) : draft.length < s.preparedLimit ? [...draft, n] : draft)
  return <Dlg wide title={`Prepare spells (${draft.length}/${s.preparedLimit})`} onClose={onClose}
    actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" disabled={one && gone > 1} onClick={() => { save(s.setPrepared(draft)); onClose() }}>Save</Btn></>}>
    {one && <Muted>Take at most one spell out and put another one in.</Muted>}
    {!one && s.prepareNote && <Muted>{s.prepareNote}</Muted>}
    {s.alwaysPrepared.length > 0 && <Muted>Always prepared, not counted: {s.alwaysPrepared.join(', ')}</Muted>}
    <SpellPicker startAll spells={spells} selected={draft} onToggle={flip} caption={x => x.school + (x.ritual ? ' · ritual' : '')} />
  </Dlg>
}

/** Copy a spell into the spellbook, then ask whether to pay the gold for it. */
function LearnDialog({ onClose }) {
  const { s, char, save } = useSheet()
  const [rows] = useState(() => s.learnable())
  const [pick, setPick] = useState(null)
  const [paying, setPaying] = useState(false)
  const row = rows.find(r => r.spell.name === pick)
  const cost = Object.fromEntries(rows.map(r => [r.spell.name, r]))
  const learn = gp => { save(s.learn(pick, gp)); onClose() }
  if (paying) {
    const can = walletValue(char.currency) >= Math.round(row.gp * 100)
    return <Dlg title={`Pay for ${pick}?`} onClose={() => setPaying(false)} actions={<><Btn onClick={() => learn(null)}>{can ? 'No, just add it' : 'Add without paying'}</Btn><Btn kind="filled" disabled={!can} onClick={() => learn(row.gp)}>Yes, pay {row.gp} gp</Btn></>}>
      <p>Copying takes {row.hours} hours and costs {row.gp} gp in inks. {can ? 'Take it from your purse?' : "You don't have enough coins; add it without paying?"}</p></Dlg>
  }
  return <Dlg wide title="Copy a spell into your spellbook" sub="Per spell level: 2 hours and 50 gp. Halved for schools covered by your subclass savant feature." onClose={onClose}
    actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" disabled={!pick} onClick={() => setPaying(true)}>Add to spellbook</Btn></>}>
    {rows.length === 0 ? <p>No more spells at your slot levels in the current data.</p>
      : <SpellPicker spells={rows.map(r => r.spell)} selected={pick ? [pick] : []} onToggle={n => setPick(pick === n ? null : n)} caption={x => `${cost[x.name].hours} h · ${cost[x.name].gp} gp`} />}
  </Dlg>
}

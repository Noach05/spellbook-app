import { useState } from 'react'
import { Switch } from '@mui/material'
import { signedText } from '../core.js'
import { Btn, Choice, Muted, Panel, Rules, Section, Small, Title } from '../ui.jsx'
import { useSheet } from './Sheet.jsx'

/** Every condition and spell effect, to switch on or off. The whole sheet takes the active ones into account. */
export default function Effects() {
  const { s, char, book, save } = useSheet()
  const spells = book.effects.filter(e => e.kind === 'spell')
  const active = spells.filter(e => e.id in char.conditions).length
  const other = s.otherEffects()
  const { bonus, mod } = s.concentration
  return <div className="stack">
    <div className="cols">
      <div className="stack"><Section title="Concentration" />
        {!char.concentration ? <Muted>Not concentrating. Casting a Concentration spell sets it; casting another one replaces it.</Muted>
          : <Panel strong><div className="stack tight"><div className="row nowrap"><h3 className="grow">{char.concentration}</h3><Small onClick={() => save(s.endConcentration())}>End concentration</Small></div>
            <p>Your concentration save: {signedText(bonus)} {mod.extra}</p>
            <Muted>When you take damage: CON save, DC 10 or half the damage (max 30). Use Take damage and the app asks for it. Incapacitated ends it.</Muted>
            {s.incapacitated && <p className="small bad">You are Incapacitated: concentration ends.</p>}</div></Panel>}</div>
      <div className="stack"><Section title="Damage defences" />
        <Muted>Species, features, items and effects count by themselves. Click a type to add one by hand: resist → immune → vulnerable → off.</Muted>
        <div className="row" style={{ gap: 6 }}>{s.damageTypes.map(d => <Small key={d.type} kind={!d.word ? 'muted' : d.word === 'vulnerable' ? 'danger' : 'gold'} title={d.label || undefined}
          onClick={() => save(s.nextDefence(d.type))}>{d.type}{d.word && ': ' + d.word}</Small>)}</div>
        {s.defences.map(d => <Muted key={d.type}>{d.type}: {d.label}</Muted>)}</div>
    </div>
    <Section title="Conditions" />
    <div className="cards">{book.effects.filter(e => e.kind === 'condition').map(e => <Row key={e.id} e={e} />)}</div>
    {other.length > 0 && <><Section title="Other" /><div className="cards">{other.map(e => <Row key={e.id} e={e} />)}</div></>}
    <Section title="Spell effects" right={`${active} active`} />
    <div><Btn disabled={active === 0} onClick={() => save(s.endSpellEffects())}>End all spell effects</Btn></div>
    <div className="cards">{spells.map(e => <Row key={e.id} e={e} />)}</div>
  </div>
}

function Row({ e }) {
  const { s, char, save } = useSheet()
  const level = char.conditions[e.id] ?? 0
  const on = e.id in char.conditions
  const from = s.implied[e.id]
  return <Panel strong={on}><div className="stack tight">
    <div className="row nowrap"><div className="grow"><Title book={e.bookTag} className={on || from ? 'red' : ''}>{e.name}</Title>
      {from && <Muted>Comes with {from}</Muted>}{e.spell && char.concentration === e.spell && <Muted>Your concentration</Muted>}</div>
      {e.levels > 0 ? <><Small disabled={level === 0} aria-label={`Lower ${e.name}`} onClick={() => save(s.setEffectLevel(e.id, level - 1))}>−</Small><b>{level}</b>
        <Small disabled={level >= e.levels} aria-label={`Raise ${e.name}`} onClick={() => save(s.setEffectLevel(e.id, level + 1))}>+</Small></>
        : <Switch checked={on} slotProps={{ input: { 'aria-label': e.name } }} onChange={x => save(s.setEffect(e.id, x.target.checked))} />}</div>
    <Rules className="rules muted" text={e.text} />
    {on && e.table && <EffectTable effect={e} />}
    {on && e.endsIntoName && <Muted>Ending it applies {e.endsIntoName}.</Muted>}
    {on && e.turns != null && <Muted>Ends by itself: press Next turn on the Battle tab.</Muted>}
  </div></Panel>
}

/** The table of an active effect (Shadow's Will): roll here, or click what you rolled. */
export function EffectTable({ effect: e }) {
  const { s, save, dice } = useSheet()
  const [at, setAt] = useState(null)
  const rows = e.table.rows
  const pick = i => { setAt(i); if (rows[i]?.effect) save(s.setEffect(rows[i].effect, true)) }
  return <Panel><div className="stack tight"><p className="strong bad">{e.name} ({e.table.dice})</p><Muted>Roll, or click the result you rolled.</Muted>
    {rows.map((r, i) => { const from = i ? rows[i - 1].max + 1 : 1; return <Choice key={i} selected={at === i} title={from === r.max ? `${from}` : `${from}–${r.max}`} caption={r.text} onClick={() => pick(i)} /> })}
    <div><Small onClick={() => { const n = dice.text(e.name, e.table.dice).total; pick(rows.findIndex(r => n <= r.max)) }}>Roll {e.table.dice}</Small></div></div></Panel>
}

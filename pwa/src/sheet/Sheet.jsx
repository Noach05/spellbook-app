// The character sheet. On a wide screen the numbers stay on the left and hit points and resting on the right, with the
// tabs in the middle. On a phone everything is in tabs, like the Android app.
import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import { Tab, Tabs, useMediaQuery } from '@mui/material'
import { constants, signedText } from '../core.js'
import { useApp } from '../App.jsx'
import { useDice } from '../Dice.jsx'
import { Ask, Btn, Choice, Gem, Muted, Panel, Rules, Section, Select, Small, Tag, Text } from '../ui.jsx'
import { Portrait } from '../Characters.jsx'
import { Aftermath, DeathSaveDialog, HpDialog, HpPanel } from './Hp.jsx'
import { LongRest, RestSave, ShortRest } from './Rest.jsx'
import { AfterRoll } from './Saves.jsx'
import Battle from './Battle.jsx'
import Effects from './Effects.jsx'
import Features, { InterventionDialog, PickPanels } from './Features.jsx'
import Spells, { CastDialog, PrepareDialog } from './Spells.jsx'
import Items, { Attuned } from './Items.jsx'

const SheetContext = createContext(null)
/** s: the sheet worked out by the rules, save(character), and what opens the dialogs. */
export const useSheet = () => useContext(SheetContext)

export default function Sheet({ char, tab }) {
  const { book, save, go } = useApp()
  const dice = useDice()
  const s = useMemo(() => book.sheet(char), [book, char])
  const medium = useMediaQuery('(min-width:900px)')
  const wide = useMediaQuery('(min-width:1320px)')
  const [dialog, setDialog] = useState(null) // { type, ... }: one at a time
  const [casting, setCasting] = useState(null) // { spell, economy, intervention }
  const [preparing, setPreparing] = useState(null) // { one }: over a rest dialog
  const close = () => setDialog(null)

  // What can follow a roll on this sheet: rerolling Initiative, the save against a drawback
  useEffect(() => {
    dice.setAfter(r => <SheetContext.Provider value={ctx}><AfterRoll roll={r} /></SheetContext.Provider>)
  })
  useEffect(() => () => dice.setAfter(null), [dice])

  const ctx = {
    s, char, book, save, dice, go, onItems: tab === 'items',
    openHp: mode => setDialog({ type: 'hp', mode }),
    cast: (spell, economy) => setCasting({ spell, economy }),
    intervene: economy => setDialog({ type: 'intervene', economy }),
    askDeathSave: () => setDialog({ type: 'deathSave' }),
    prepare: one => setPreparing({ one }),
    shortRest: () => { if (s.restSaves('short').length) setDialog({ type: 'restSave' }); else { save(s.shortRest()); setDialog({ type: 'short' }) } },
    longRest: () => { save(s.longRest()); setDialog({ type: 'long' }) },
  }

  const tabs = [
    ...(medium ? [] : [['stats', 'Stats', () => <div className="stack"><Vitals /><Numbers /></div>]]),
    ['battle', 'Battle', () => <Battle showHp={!wide && !medium} />],
    ['spells', 'Spells', () => <Spells />],
    ['abilities', 'Abilities', () => <Features />],
    ['items', 'Items', () => <Items />],
    ['effects', 'Effects', () => <Effects />],
  ]
  const at = Math.max(0, tabs.findIndex(t => t[0] === tab))
  return <SheetContext.Provider value={ctx}><main className="page">
    <Hero />
    <div className="sheet">
      {medium && <div className="side stack">{!wide && <Vitals />}<Numbers /></div>}
      <div style={{ minWidth: 0 }}>
        <div className="tabs"><Tabs value={at} variant={medium ? 'scrollable' : 'fullWidth'} onChange={(_, i) => go(`/character/${char.id}/${tabs[i][0]}`, true)}>
          {tabs.map(t => <Tab key={t[0]} label={t[1]} />)}</Tabs></div>
        <OpenChoices />
        {tabs[at][2]()}
      </div>
      {wide && <div className="side"><Vitals /></div>}
    </div>

    {dialog?.type === 'hp' && <HpDialog start={dialog.mode} onClose={close} onDamage={hit => setDialog(hit.needsAttention ? { type: 'aftermath', hit } : null)} onKilled={by => setDialog({ type: 'killed', by })} />}
    {dialog?.type === 'aftermath' && <Aftermath hit={dialog.hit} onHit={hit => setDialog({ type: 'aftermath', hit })} onClose={close} />}
    {dialog?.type === 'killed' && <Ask title={dialog.by ? `${dialog.by} saves you` : 'You died'} cancel="Close" confirm="OK" onClose={close} onConfirm={close}>
      {dialog.by ? `The effect that would kill you does nothing, and ${dialog.by} ends.` : 'Heal brings you back when someone revives you.'}</Ask>}
    {dialog?.type === 'deathSave' && <DeathSaveDialog onClose={close} />}
    {dialog?.type === 'restSave' && <RestSave onClose={close} onRest={() => { save(s.shortRest()); setDialog({ type: 'short' }) }} />}
    {dialog?.type === 'short' && <ShortRest onClose={close} />}
    {dialog?.type === 'long' && <LongRest onClose={close} />}
    {dialog?.type === 'intervene' && <InterventionDialog onClose={close} onPick={spell => { setCasting({ spell, economy: dialog.economy, intervention: true }); close() }} />}
    {casting && <CastDialog key={casting.spell} {...casting} onClose={() => setCasting(null)} />}
    {preparing && <PrepareDialog one={preparing.one} onClose={() => setPreparing(null)} />}
  </main></SheetContext.Provider>
}

/** Portrait, name and the numbers you need all the time. */
function Hero() {
  const { s, char, book, dice, save, go } = useSheet()
  const [name, setName] = useState(null)
  const number = (label, value, onClick, hint) => {
    const inside = <><span>{label}</span><b>{value}</b></>
    return onClick ? <button type="button" className="number" title={hint} onClick={onClick}>{inside}</button> : <div className="number" title={hint}>{inside}</div>
  }
  return <header className="hero">
    <Portrait char={char} size={76} />
    <div className="grow" style={{ minWidth: 200 }}>
      <h1>{char.name}</h1>
      <div className="sub">{book.caption(char)}</div>
      <div className="row" style={{ marginTop: 6 }}>
        <Small kind="gold" onClick={() => setName(char.name)}>Edit name</Small>
        {s.canLevelUp && <Btn small kind="filled" onClick={() => go(`/character/${char.id}/level-up`)}>Level up</Btn>}
        {char.concentration && <span className="gold small">Concentrating on {char.concentration}</span>}
      </div>
    </div>
    <div className="numbers">
      {number('AC', s.armourClass, null, s.armourSource)}
      {number('HP', `${s.hp.current}/${s.hp.total}`)}
      {number('Initiative', signedText(s.initiative.bonus) + (s.initiative.mod.extra ? '*' : ''), () => dice.d20(constants.initiative, s.initiative.bonus, s.initiative.mod), 'Roll Initiative')}
      {number('Speed', `${s.speed} ft`)}
      {number('Prof. bonus', signedText(s.pb))}
    </div>
    {name != null && <Ask title="Change the name" confirm="Save" disabled={!name.trim()} onClose={() => setName(null)} onConfirm={() => { save(s.rename(name)); setName(null) }}>
      <Text label="Character name" value={name} onChange={setName} autoFocus /></Ask>}
  </header>
}

/** Hit points, resting, inspiration and what is active. */
function Vitals() {
  const { onItems, s, char, save, go, shortRest, longRest } = useSheet()
  return <div className="stack">
    <HpPanel />
    <div className="row even"><Btn disabled={!s.canRest} onClick={shortRest}>Short rest</Btn><Btn disabled={!s.canRest} onClick={longRest}>Long rest</Btn></div>
    <Muted>{s.canRest ? `Hit Dice: ${s.hitDiceLeft} / ${s.level} d${s.hitDie}` : 'You need at least 1 HP to start a rest.'} · AC: {s.armourSource}</Muted>
    <div className="row nowrap"><span className="grow strong">Heroic Inspiration</span>
      {char.heroicInspiration ? <Small onClick={() => save(s.setInspiration(false))}>Have it · use</Small>
        : <Small kind="muted" title={s.inspirationOnLongRest ? 'You get it back on a long rest' : undefined} onClick={() => save(s.setInspiration(true))}>None · gain</Small>}</div>
    {s.effects.length > 0 && <div className="row" style={{ gap: 6 }}>
      {s.effects.map(e => <Tag key={e.id} outlined kind={e.kind === 'condition' ? 'bad' : 'red'}>{e.id === 'exhaustion' ? `${e.name} ${s.exhaustion}` : e.name}</Tag>)}
      <Small kind="plain" onClick={() => go(`/character/${char.id}/effects`, true)}>Change</Small></div>}
    {s.attunedCount > 0 && !onItems && <Attuned />}
  </div>
}

/** Ability scores, saves and skills; everything can be clicked to roll. */
function Numbers() {
  const { s, dice } = useSheet()
  return <div className="stack">
    <div className="abilities">{s.abilities.map(a => <button type="button" className="ability" key={a.key} aria-label={`${a.name} check`} onClick={() => dice.d20(a.name + ' check', a.check, a.checkMod)}>
      <Panel strong><small>{a.name}</small><b>{signedText(a.mod)}</b></Panel><i><span>{a.score}</span></i></button>)}</div>
    <Section title="Saving throws" right={`Proficiency ${signedText(s.pb)}`} />
    <Panel strong>{s.saves.map(x => <Stat key={x.key} rank={x.proficient ? 1 : 0} name={x.name} bonus={x.bonus} extra={x.mod.extra} onClick={() => dice.d20(x.name + ' save', x.bonus, x.mod)} />)}</Panel>
    <Section title="Skills" />
    <Panel strong>{s.skills.map(x => <Stat key={x.name} rank={x.rank} name={x.name} tag={x.ability.toUpperCase()} bonus={x.bonus} extra={x.mod.extra} onClick={() => dice.d20(x.name, x.bonus, x.mod)} />)}</Panel>
    <Muted>Click a row to roll; conditions and spell effects are included. Filled gem: proficient. With a glow: expertise.{!s.canLevelUp && ` Maximum level (${s.maxLevel}).`}</Muted>
  </div>
}
const Stat = ({ rank, name, tag, bonus, extra, onClick }) => <button type="button" className="stat" onClick={onClick}>
  <Gem full={rank > 0} ring={rank === 2} /><span>{name}</span>{tag && <span className="tiny muted">{tag}</span>}<b>{extra && <span className="tiny red">{extra} </span>}{signedText(bonus)}</b></button>

/** Picks that still have to be made, above every tab. */
function OpenChoices() {
  const { s, save } = useSheet()
  if (!s.openChoices.length && !s.openSpellPicks.length && !s.lineageChoice && !s.picks.some(g => g.open > 0)) return null
  return <div className="stack" style={{ marginBottom: 16 }}>
    {s.lineageChoice && <Panel strong><div className="stack tight"><h3>Choose your {s.lineageChoice.name}</h3><Muted>Not chosen yet. Pick one to get its spells and traits.</Muted>
      <div className="row">{s.lineageChoice.options.map(l => <Small key={l.id} onClick={() => save(s.setLineage(l.id))}>{l.name}</Small>)}</div></div></Panel>}
    <PickPanels openOnly />
    {s.openChoices.map(f => <Panel strong key={f.name}><div className="stack tight"><h3>Choose: {f.name}</h3><Rules className="rules muted" text={f.text} />
      {f.options.map(o => <Choice key={o.name} title={o.name} caption={o.text || ' '} onClick={() => save(s.setOption(f.name, o.name))} />)}
      {f.roll && <div><Small onClick={() => save(s.setOption(f.name, f.options[Math.floor(Math.random() * f.options.length)].name))}>Roll 1d{f.options.length}</Small></div>}</div></Panel>)}
    {s.openSpellPicks.map((p, i) => <Panel strong key={p.source + p.level}><div className="stack"><h3>Choose: {p.source}</h3>
      <Select label={p.level === 0 ? `${p.count} cantrip${p.count > 1 ? 's' : ''}` : `${p.count} level ${p.level} spell${p.count > 1 ? 's' : ''}`} options={p.options} onChange={n => save(s.pickSpell(i, n))} /></div></Panel>)}
  </div>
}

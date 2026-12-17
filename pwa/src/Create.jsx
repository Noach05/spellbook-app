import { useMemo, useState } from 'react'
import { constants } from './core.js'
import { useApp } from './App.jsx'
import { Btn, Choice, Muted, Num, Panel, Problem, Rules, Section, Segments, Select, Text } from './ui.jsx'

const NAME = Object.fromEntries(constants.abilities.map(a => [a.key, a.name]))
const KEYS = constants.abilities.map(a => a.key)

/** Name, class, species, ability scores, background and equipment. Makes a level 0 character; level-up runs next. */
export default function Create() {
  const { book, startCreated, newId } = useApp()
  const [name, setName] = useState('')
  const [cls, setCls] = useState(book.classes[0].id)
  const [from, setFrom] = useState(book.speciesBooks[0].name) // the book first, so the list of species stays short
  const { species } = book.speciesBooks.find(b => b.name === from)
  const [race, setRace] = useState(species[0])
  const [goal, setGoal] = useState(1)
  const [method, setMethod] = useState('ARRAY')
  const [pool, setPool] = useState(() => book.pool('ARRAY'))
  const [manual, setManual] = useState(Array(6).fill('10')) // text, so a field can be empty while typing
  const [assignment, setAssignment] = useState(() => book.assignment(book.classes[0].id))
  const [bgName, setBgName] = useState(book.backgrounds[0].name)
  const bg = book.backgrounds.find(b => b.name === bgName)
  const [feat, setFeat] = useState(null) // for a background that offers a choice
  const [threeWay, setThreeWay] = useState(false)
  const [plus2, setPlus2] = useState(bg.abilities[0])
  const [plus1, setPlus1] = useState(bg.abilities[1])
  const [gear, setGear] = useState([0, 0])
  const [gearItems, setGearItems] = useState([{}, {}])
  const start = useMemo(() => book.startOptionsOf(cls, bgName), [book, cls, bgName])

  const pickMethod = m => { setMethod(m); setAssignment(book.assignment(m === 'ARRAY' ? cls : null)); setPool(book.pool(m)); if (m === 'MANUAL') setManual(Array(6).fill('10')) }
  const pickClass = id => { setCls(id); if (method === 'ARRAY') setAssignment(book.assignment(id)); setGear([0, gear[1]]); setGearItems([{}, gearItems[1]]) }
  const pickBg = n => {
    const b = book.backgrounds.find(x => x.name === n)
    setBgName(n); setFeat(null); setPlus2(b.abilities[0]); setPlus1(b.abilities[1]); setGear([gear[0], 0]); setGearItems([gearItems[0], {}])
  }
  const chosenFeat = (bg.featFrom && feat) || bg.feat
  const featInfo = bg.feats.find(f => f.name === chosenFeat)
  const made = book.create({ name, race, cls, background: bgName, feat: chosenFeat, pool, assignment, threeWay, plus2, plus1, gear, gearItems }, newId)
  const values = [...new Set(pool)].sort((a, b) => b - a)
  const raise = bg.abilities.map(k => [k, NAME[k]])

  return <main className="page narrow stack" style={{ gap: 18 }}>
    <h1 style={{ fontSize: '1.6rem' }}>New character</h1>
    <div className="cols">
      <div className="stack">
        <Section title="Who you are" />
        <Text label="Character name" value={name} onChange={setName} autoFocus />
        <Select label="Class" value={cls} options={book.classes.map(c => [c.id, c.name, c.book])} onChange={pickClass} />
        <Select label="Species from" value={from} options={book.speciesBooks.map(b => [b.name, b.title, b.name])}
          onChange={n => { setFrom(n); const list = book.speciesBooks.find(b => b.name === n).species; if (!list.includes(race)) setRace(list[0]) }} />
        <Select label="Species" value={race} options={species} onChange={setRace} />
        <Segments options={[[1, 'Level 1'], [3, 'Level 3']]} value={goal} onChange={setGoal} />
        <Section title="Background" />
        <Select label="Background" value={bgName} options={book.backgrounds.map(b => [b.name, b.name, b.book])} onChange={pickBg} />
        <Muted>Skills: {bg.skills.join(', ')}{!bg.featFrom && ` · Feat: ${bg.feat}`}</Muted>
        {bg.featFrom && <>
          <Select label="Feat" value={featInfo?.name} options={bg.feats.map(f => [f.name, f.name, f.book])} onChange={setFeat} />
          {featInfo ? <>{featInfo.gift && <Muted>A {bg.featFrom} needs your DM's permission.</Muted>}<Rules className="rules muted" text={featInfo.text} /></> : <Muted>Choose a {bg.featFrom}.</Muted>}
        </>}
        <Segments options={[[false, '+2 / +1'], [true, '+1 / +1 / +1']]} value={threeWay} onChange={setThreeWay} />
        {threeWay ? <Muted>+1 to {bg.abilities.map(k => NAME[k]).join(', ')}</Muted>
          : <div className="row nowrap"><Select label="+2 to" value={plus2} options={raise} onChange={setPlus2} /><Select label="+1 to" value={plus1} options={raise} onChange={setPlus1} error={plus1 === plus2} /></div>}
      </div>
      <div className="stack">
        <Section title="Ability scores" />
        <Segments options={[['ARRAY', 'Standard array'], ['ROLL', 'Roll for me'], ['MANUAL', 'My own rolls']]} value={method} onChange={pickMethod} />
        {method === 'ROLL' && <div className="row"><span>4d6 drop lowest: <b>{pool.join(', ')}</b></span><Btn small onClick={() => pickMethod('ROLL')}>Reroll</Btn></div>}
        {method === 'MANUAL' && <><Muted>Enter the six totals you rolled at the table (3–20).</Muted>
          <div className="row nowrap" style={{ gap: 4 }}>{manual.map((v, i) => <Num key={i} max={2} value={v} onChange={t => { setManual(manual.with(i, t)); setPool(pool.with(i, Number(t) || 0)) }} />)}</div></>}
        <Muted>Assign values to abilities. Picking a value that is already used swaps the two.</Muted>
        <div className="cards small">{KEYS.map(k => <Select key={k} label={NAME[k]} value={pool[assignment[k]]} options={values} onChange={v => setAssignment(book.assign(pool, assignment, k, v))} />)}</div>
        {made.abilities && <p className="small">With your background: <b>{KEYS.map(k => `${k.toUpperCase()} ${made.abilities[k]}`).join(' · ')}</b></p>}
      </div>
    </div>
    <Section title="Starting equipment" />
    <div className="cols">
      {[['From your class', start.cls], ['From your background', start.background]].map(([title, options], j) => options.length > 0 &&
        <StartChoice key={title} title={title} options={options} picked={gear[j]} items={gearItems[j]}
          onPick={i => { setGear(gear.with(j, i)); setGearItems(gearItems.with(j, {})) }} onItem={(i, n) => setGearItems(gearItems.with(j, { ...gearItems[j], [i]: n }))} />)}
    </div>
    {!made.gearDone && <Problem>Choose which item you get for each group above.</Problem>}
    <Muted>This goes in your inventory and purse. Armour you are trained with is put on; change that on the Items tab.</Muted>
    <div className="row"><Btn kind="filled" disabled={!made.ok} onClick={() => startCreated(made.make(), goal)}>Continue</Btn>
      {!made.ok && made.gearDone && <Muted>{name.trim() ? 'Check the ability scores and the background.' : 'Give your character a name to go on.'}</Muted>}</div>
  </main>
}

/** Option A, B or nothing, and which item you take where the rules name a group. */
const StartChoice = ({ title, options, picked, onPick, items, onItem }) => <Panel><div className="stack tight">
  <h3>{title}</h3>
  {options.map((o, i) => <Choice key={o.label} selected={picked === i} title={'Option ' + o.label} caption={o.summary} onClick={() => onPick(i)} />)}
  <Choice selected={picked === -1} title="Nothing" caption="Your DM gives you something else." onClick={() => onPick(-1)} />
  {options[picked]?.items.map((item, i) => item.choices.length > 0 && <div key={i} style={{ marginTop: 8 }}><Select label={`Which ${item.name}?`} value={items[i]} options={item.choices} onChange={n => onItem(i, n)} error={!items[i]} /></div>)}
</div></Panel>

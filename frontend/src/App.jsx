import { useEffect, useState } from 'react'

const API = (p, o) => fetch('/api' + p, o).then(r => (r.ok ? r.json() : Promise.reject(r)))
const AB = ['str', 'dex', 'con', 'int', 'wis', 'cha']
const AB_NAME = { str: 'Strength', dex: 'Dexterity', con: 'Constitution', int: 'Intelligence', wis: 'Wisdom', cha: 'Charisma' }
const mod = s => Math.floor((s - 10) / 2)
const sg = n => (n >= 0 ? '+' : '') + n
const prof = lvl => 2 + Math.floor((lvl - 1) / 4)
const spellsOf = R => Object.keys(R).filter(k => k.startsWith('spells/level-'))
  .flatMap(k => R[k].map(s => ({ ...s, level: +k.split('-')[1] })))

export default function App() {
  const [R, setR] = useState(null), [chars, setChars] = useState([])
  const [cur, setCur] = useState(null), [view, setView] = useState('list'), [goal, setGoal] = useState(0)
  useEffect(() => { API('/rules').then(setR); API('/characters').then(setChars) }, [])
  if (!R) return <div className="app pad">Loading rules… (is the backend running on :8080?)</div>

  const save = c => API('/characters/' + c.id, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(c) })
    .then(() => { setCur(c); setChars(cs => [...cs.filter(x => x.id !== c.id), c]) })

  const finishLevel = async c => {
    await save(c)
    if (c.level < goal) setView('levelup'); else setView('sheet')
  }
  return (
    <div className="app">
      <header>
        <h1 onClick={() => setView('list')} style={{ cursor: 'pointer' }}>{cur && view !== 'list' ? cur.name || 'New character' : 'Spellbook'}</h1>
        <small>{cur && view !== 'list' ? `${cur.race} Wizard ${cur.level}${cur.subclass ? ' (' + cur.subclass + ')' : ''}` : 'Characters'}</small>
      </header>
      {view === 'list' && <List chars={chars} onOpen={c => { setCur(c); setView('sheet') }} onNew={() => setView('create')} />}
      {view === 'create' && <Create R={R} onStart={(c, lvl) => { setCur(c); setGoal(lvl); setView('levelup') }} />}
      {view === 'levelup' && <LevelUp key={cur.level} R={R} char={cur} onDone={finishLevel} />}
      {view === 'sheet' && <Sheet R={R} char={cur} onSave={save} onLevelUp={() => { setGoal(cur.level + 1); setView('levelup') }} />}
    </div>
  )
}

function List({ chars, onOpen, onNew }) {
  return <div className="pad col">
    {chars.length === 0 && <p>No characters yet. Create your first wizard.</p>}
    {chars.map(c => <button key={c.id} onClick={() => onOpen(c)}>{c.name} — {c.race} Wizard {c.level}</button>)}
    <button className="primary" onClick={onNew}>New character</button>
  </div>
}

function Create({ R, onStart }) {
  const arr = [15, 14, 13, 12, 10, 8]
  const [name, setName] = useState(''), [race, setRace] = useState(R.races[0].name), [lvl, setLvl] = useState(1)
  const [ab, setAb] = useState({ str: 8, dex: 14, con: 13, int: 15, wis: 12, cha: 10 })
  const ok = name && new Set(Object.values(ab)).size === 6
  return <div className="pad col">
    <h2>New wizard</h2>
    <input placeholder="Character name" value={name} onChange={e => setName(e.target.value)} />
    <select value={race} onChange={e => setRace(e.target.value)}>{R.races.map(r => <option key={r.name}>{r.name}</option>)}</select>
    <div className="row">{[1, 3].map(l => <button key={l} className={lvl === l ? 'sel' : ''} onClick={() => setLvl(l)}>Level {l}</button>)}</div>
    <p style={{ color: 'var(--dim)', margin: 0 }}>Assign the standard array (each value once).</p>
    {AB.map(k => <label key={k} className="row" style={{ justifyContent: 'space-between' }}>{AB_NAME[k]}
      <select value={ab[k]} onChange={e => setAb({ ...ab, [k]: +e.target.value })}>{arr.map(v => <option key={v}>{v}</option>)}</select></label>)}
    <button className="primary" disabled={!ok} onClick={() => onStart({
      id: crypto.randomUUID(), name, race, level: 0, abilities: ab, hp: { max: 0, current: 0 },
      subclass: null, feats: [], cantrips: [], spellbook: [], slotsUsed: []
    }, lvl)}>Continue</button>
  </div>
}

function LevelUp({ R, char, onDone }) {
  const W = R['classes/wizard'], lvl = char.level + 1, all = spellsOf(R)
  const conM = mod(char.abilities.con)
  const [d, setD] = useState({ roll: null, feat: null, asi: null, subclass: null, cantrips: [], spells: [] })
  const gainC = (W.cantrips[lvl] || 0) - (W.cantrips[lvl - 1] || 0), gainS = W.spellbookGain[lvl] || 0
  const maxSpellLvl = W.slots[lvl].length
  const steps = ['hp', W.asiLevels.includes(lvl) && 'feat', lvl === W.subclassLevel && 'subclass',
    (gainC || gainS) && 'spells', 'summary'].filter(Boolean)
  const [i, setI] = useState(0), step = steps[i]
  const hpGain = lvl === 1 ? W.hitDie + conM : Math.max(1, (d.roll ?? 0) + conM)
  const toggle = (k, n, lim) => setD(x => ({ ...x, [k]: x[k].includes(n) ? x[k].filter(y => y !== n) : x[k].length < lim ? [...x[k], n] : x[k] }))
  const feat = R.feats.find(f => f.name === d.feat)
  const sub = d.subclass || char.subclass
  const autoFeatures = [...(W.features[lvl] || []), ...(sub ? W.subclasses[sub]?.features[lvl] || [] : [])]
  const can = { hp: lvl === 1 || d.roll != null, feat: d.feat && (!feat?.asi || d.asi), subclass: d.subclass,
    spells: d.cantrips.length === gainC && d.spells.length === gainS, summary: true }[step]

  const apply = () => {
    const abilities = { ...char.abilities }
    if (feat?.asi) abilities[d.asi] = Math.min(20, abilities[d.asi] + 2)
    const maxHp = char.hp.max + hpGain
    onDone({ ...char, level: lvl, abilities, subclass: sub, feats: d.feat ? [...char.feats, d.feat] : char.feats,
      hp: { max: maxHp, current: char.hp.current + hpGain }, cantrips: [...char.cantrips, ...d.cantrips],
      spellbook: [...char.spellbook, ...d.spells], slotsUsed: [] })
  }
  const Pick = ({ items, k, lim }) => <div className="col">{items.map(s =>
    <button key={s.name} className={d[k].includes(s.name) ? 'sel' : ''} onClick={() => toggle(k, s.name, lim)}>
      {s.name} <small style={{ color: 'var(--dim)' }}>{s.school} · {s.range}</small></button>)}</div>

  return <div>
    <div className="prog"><div style={{ width: `${((i + 1) / steps.length) * 100}%` }} /></div>
    <div className="pad col">
      <h2>Level {lvl - 1} → {lvl}</h2>
      {step === 'hp' && (lvl === 1
        ? <p>At level 1 you take the maximum: {W.hitDie} + CON {sg(conM)} = <b>{hpGain} HP</b>.</p>
        : <>
          <p>Hit die d{W.hitDie}, CON {sg(conM)}</p>
          <div className="row">
            <button onClick={() => setD({ ...d, roll: 1 + Math.floor(Math.random() * W.hitDie) })}>Roll d{W.hitDie}</button>
            <button onClick={() => setD({ ...d, roll: W.hitDie / 2 + 1 })}>Take average ({W.hitDie / 2 + 1})</button></div>
          {d.roll != null && <p>Result {d.roll} {sg(conM)} = <b>+{hpGain} HP</b></p>}</>)}
      {step === 'feat' && <>
        <p>Choose a feat.</p>
        {R.feats.filter(f => f.minLevel <= lvl).map(f => <button key={f.name} className={d.feat === f.name ? 'sel' : ''} onClick={() => setD({ ...d, feat: f.name, asi: null })}>{f.name}<br /><small>{f.text}</small></button>)}
        {feat?.asi && <select value={d.asi || ''} onChange={e => setD({ ...d, asi: e.target.value })}><option value="">+2 to…</option>{AB.map(k => <option key={k} value={k}>{AB_NAME[k]}</option>)}</select>}</>}
      {step === 'subclass' && <><p>Choose your subclass.</p>
        {Object.entries(W.subclasses).map(([k, s]) => <button key={k} className={d.subclass === k ? 'sel' : ''} onClick={() => setD({ ...d, subclass: k })}>{k[0].toUpperCase() + k.slice(1)}</button>)}</>}
      {step === 'spells' && <>
        {gainC > 0 && <><p>Pick {gainC} cantrip(s): {d.cantrips.length}/{gainC}</p>
          <Pick k="cantrips" lim={gainC} items={all.filter(s => s.level === 0 && !char.cantrips.includes(s.name))} /></>}
        {gainS > 0 && <><p>Add {gainS} spell(s) to your spellbook (up to level {maxSpellLvl}): {d.spells.length}/{gainS}</p>
          <Pick k="spells" lim={gainS} items={all.filter(s => s.level > 0 && s.level <= maxSpellLvl && !char.spellbook.includes(s.name))} /></>}</>}
      {step === 'summary' && <div className="col">
        <div className="card"><b>Hit points</b>+{hpGain} (max {char.hp.max + hpGain})</div>
        {autoFeatures.map(f => <div className="card" key={f.name}><b>{f.name} <small>(automatic)</small></b><small>{f.text}</small></div>)}
        <div className="card"><b>Spell slots</b>{W.slots[lvl].map((n, j) => `L${j + 1}: ${n}`).join('  ')}</div>
        {d.subclass && <div className="card"><b>Subclass</b>{d.subclass}</div>}
        {d.feat && <div className="card"><b>Feat</b>{d.feat}{d.asi ? ` (+2 ${AB_NAME[d.asi]})` : ''}</div>}
        {d.cantrips.length > 0 && <div className="card"><b>New cantrips</b>{d.cantrips.join(', ')}</div>}
        {d.spells.length > 0 && <div className="card"><b>New spellbook spells</b>{d.spells.join(', ')}</div>}</div>}
      <div className="row">
        {i > 0 && <button onClick={() => setI(i - 1)}>Back</button>}
        {step === 'summary' ? <button className="primary" onClick={apply}>Confirm level {lvl}</button>
          : <button className="primary" disabled={!can} onClick={() => setI(i + 1)}>Next</button>}</div>
    </div></div>
}

function Sheet({ R, char, onSave, onLevelUp }) {
  const [tab, setTab] = useState('Stats'), [open, setOpen] = useState(null)
  const W = R['classes/wizard'], A = char.abilities, all = spellsOf(R)
  const race = R.races.find(r => r.name === char.race)
  const sub = char.subclass && W.subclasses[char.subclass]
  const feats = (src, by) => Object.entries(src).filter(([l]) => +l <= char.level).flatMap(([, f]) => f.map(x => ({ ...x, src: by })))
  const abilities = [...(race ? race.traits.map(t => ({ ...t, src: char.race })) : []), ...feats(W.features, 'Wizard'),
    ...(sub ? feats(sub.features, 'Evocation') : []), ...char.feats.map(f => ({ name: f, text: R.feats.find(x => x.name === f)?.text, src: 'Feat' }))]
  const slots = W.slots[char.level] || [], used = char.slotsUsed || []
  const toggleSlot = (j, n) => onSave({ ...char, slotsUsed: Array.from({ length: slots.length }, (_, x) => x === j ? n : used[x] || 0) })
  const known = s => s.level === 0 ? char.cantrips.includes(s.name) : char.spellbook.includes(s.name)
  return <div>
    <div className="tabs">{['Stats', 'Abilities', 'Spells'].map(t => <button key={t} className={tab === t ? 'on' : ''} onClick={() => setTab(t)}>{t}</button>)}</div>
    {tab === 'Stats' && <>
      <div className="hero">
        <div><span>ARMOUR CLASS</span><b>{10 + mod(A.dex)}</b></div>
        <div><span>HIT POINTS</span><b>{char.hp.current}/{char.hp.max}</b></div>
        <div><span>INITIATIVE</span><b>{sg(mod(A.dex))}</b></div></div>
      <div className="pad row" style={{ justifyContent: 'center' }}>
        <button onClick={() => onSave({ ...char, hp: { ...char.hp, current: Math.max(0, char.hp.current - 1) } })}>−1 HP</button>
        <button onClick={() => onSave({ ...char, hp: { ...char.hp, current: Math.min(char.hp.max, char.hp.current + 1) } })}>+1 HP</button>
        <button onClick={() => onSave({ ...char, hp: { ...char.hp, current: char.hp.max }, slotsUsed: [] })}>Long rest</button></div>
      <div className="stats" style={{ paddingTop: 0 }}>{AB.map(k => <div className="stat" key={k}><i>{AB_NAME[k].slice(0, 3)}</i><b>{sg(mod(A[k]))}</b><small>{A[k]}</small></div>)}</div>
      <div className="pad">{char.level < W.maxLevel
        ? <button className="primary" onClick={onLevelUp} style={{ width: '100%' }}>Level up</button>
        : <small>Prototype max level is {W.maxLevel}.</small>}</div></>}
    {tab === 'Abilities' && <div className="pad col">{abilities.map((a, j) => <div className="card" key={j}>
      <b>{a.name} <small>{a.src}{a.uses ? ' · ' + a.uses : ''}</small></b><small>{a.text}</small></div>)}</div>}
    {tab === 'Spells' && <div className="pad col">
      <div className="card"><b>Spell slots (tap to spend)</b><div className="row" style={{ flexWrap: 'wrap' }}>{slots.map((n, j) =>
        <span key={j}>L{j + 1} {Array.from({ length: n }, (_, x) => <button key={x} style={{ padding: '2px 8px', margin: 2 }} className={x < (used[j] || 0) ? '' : 'sel'}
          onClick={() => toggleSlot(j, x < (used[j] || 0) ? x : x + 1)}>●</button>)}</span>)}</div></div>
      <small>Save DC {8 + prof(char.level) + mod(A.int)} · Attack {sg(prof(char.level) + mod(A.int))}</small>
      {all.filter(known).map(s => <button key={s.name} onClick={() => setOpen(open === s.name ? null : s.name)} style={{ textAlign: 'left' }}>
        {s.name} <small style={{ color: 'var(--dim)' }}>{s.level === 0 ? 'Cantrip' : 'Level ' + s.level} · {s.school}</small>
        {open === s.name && <div><small>{s.time} · {s.range} · {s.duration}<br />{s.text}</small></div>}</button>)}</div>}
  </div>
}

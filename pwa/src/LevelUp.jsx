import { useMemo, useState } from 'react'
import { signedText } from './core.js'
import { useApp } from './App.jsx'
import { Bar, Btn, Choice, InfoCard, Muted, Num, Problem, Rules, Section, Select, SpellPicker, toggle } from './ui.jsx'

const TITLE = {
  HP: 'Hit points', LINEAGE: 'Lineage', RACE_FEAT: 'Origin feat', FEAT: 'Feat', SKILLS: 'Skills', EXPERTISE: 'Expertise', SUBCLASS: 'Subclass',
  OPTIONS: 'Choose an option', PICKS: 'Choose from a list', GRANT: 'Free spells', SPELLS: 'New spells', SPELL_CHOICE: 'Choose spells', SUMMARY: 'Check it',
}

/** One level up, step by step. The steps come from the rules and are skipped when they don't apply. */
export default function LevelUp({ char, onDone }) {
  const { book, go } = useApp()
  const [d, setD] = useState({})
  const [own, setOwn] = useState('')
  const [at, setAt] = useState(0)
  const u = useMemo(() => book.levelUp(char, d), [book, char, d])
  const i = Math.min(at, u.steps.length - 1) // a choice can remove a later step
  const step = u.steps[i]
  const set = patch => setD({ ...d, ...patch })
  const move = n => { setAt(i + n); scrollTo(0, 0) }
  return <main className="page narrow stack" style={{ gap: 16 }}>
    <div className="row"><h1 className="grow" style={{ fontSize: '1.6rem' }}>{char.name}: level {u.level - 1} → {u.level}</h1><Muted>Step {i + 1} of {u.steps.length}</Muted></div>
    <Bar value={i + 1} max={u.steps.length} />
    <Section title={TITLE[step]} />
    <Step key={step} {...{ step, u, d, set, own, setOwn }} />
    <div className="row" style={{ position: 'sticky', bottom: 0, background: 'var(--bg)', padding: '12px 0', zIndex: 4 }}>
      <Btn onClick={() => (i > 0 ? move(-1) : go(char.level > 0 ? '/character/' + char.id : '/', true))}>{i > 0 ? 'Back' : 'Cancel'}</Btn>
      {step === 'SUMMARY' ? <Btn kind="filled" onClick={() => onDone(u.apply())}>Confirm level {u.level}</Btn>
        : <Btn kind="filled" disabled={!u.canAdvance(step)} onClick={() => move(1)}>Next</Btn>}
    </div>
  </main>
}

const FeatCards = ({ feats, picked, onPick, label = f => f.label }) =>
  <div className="cards">{feats.map(f => <Choice key={f.name} selected={picked(f.name)} title={label(f)} book={f.book} caption={f.text} onClick={() => onPick(f.name)} />)}</div>
const NameGrid = ({ options, picked, onToggle }) =>
  <div className="cards small" style={{ gap: 6 }}>{options.map(n => <Choice key={n} selected={picked.includes(n)} title={n} onClick={() => onToggle(n)} />)}</div>

function Step({ step, u, d, set, own, setOwn }) {
  const con = signedText(u.conMod)
  const extra = u.hpBonus > 0 ? ` + ${u.hpBonus} racial` : ''
  switch (step) {
    case 'HP': return u.level === 1 ? <p>Level 1 takes the maximum: {u.hitDie} + CON {con}{extra} = {u.hpGain} HP.</p> : <>
      <Muted>Hit die d{u.hitDie}. Your CON modifier ({con}) is added to the roll.</Muted>
      <div className="row"><Btn onClick={() => { setOwn(''); set({ roll: 1 + Math.floor(Math.random() * u.hitDie) }) }}>Roll for me</Btn>
        <Btn onClick={() => { setOwn(''); set({ roll: u.averageRoll }) }}>Average ({u.averageRoll})</Btn>
        <Num label={`I rolled it myself (1–${u.hitDie})`} width={230} max={2} value={own} onChange={t => { setOwn(t); set({ roll: Number(t) >= 1 && Number(t) <= u.hitDie ? Number(t) : null }) }} /></div>
      {d.roll && <p className="strong">Roll {d.roll} {con} CON{extra} = +{u.hpGain} HP</p>}</>

    case 'LINEAGE': return <><p>{u.lineage.name}: choose one.</p><Rules className="rules muted" text={u.lineage.text} />
      <div className="cards">{u.lineage.options.map(l => <Choice key={l.id} selected={d.lineage === l.id} title={l.name} caption={l.text || ' '} onClick={() => set({ lineage: l.id, cantrips: [], featureSpells: {} })} />)}</div></>

    case 'RACE_FEAT': {
      const r = u.raceFeats()
      const picked = d.raceFeats ?? []
      return <><p>{r.name}: choose an origin feat ({picked.length}/{r.count}).</p>
        <FeatCards feats={r.options} picked={n => picked.includes(n)} onPick={n => set({ raceFeats: toggle(picked, n, r.count), featSkills: [], featExpertise: null })} /></>
    }

    case 'SKILLS': return u.skills().map(g => {
      const picked = d[g.key] ?? []
      return <div key={g.key} className="stack"><p>{g.title}: choose {g.count} ({picked.length}/{g.count})</p>
        <NameGrid options={g.options} picked={picked} onToggle={n => set({ [g.key]: toggle(picked, n, g.count) })} /></div>
    })

    case 'EXPERTISE': {
      const e = u.expertise()
      const picked = d.expertise ?? []
      return <>{e.feat && <><Select label={`${e.feat}: Expertise in`} value={d.featExpertise} options={e.featOptions} onChange={n => set({ featExpertise: n })} /><Muted>You can change this skill after every long rest.</Muted></>}
        {e.count > 0 && <><p>{e.name}: choose {e.count} skill(s) for Expertise (double proficiency): {picked.length}/{e.count}</p>
          {e.options.length === 0 && <Muted>You are not proficient in any of the listed skills.</Muted>}
          <NameGrid options={e.options} picked={picked} onToggle={n => set({ expertise: toggle(picked, n, e.count) })} /></>}</>
    }

    case 'FEAT': return <FeatStep {...{ u, d, set }} />

    case 'SUBCLASS': return <div className="cards">{u.subclasses().map(s => <Choice key={s.id} selected={d.subclass === s.id} title={s.name} book={s.book} caption={s.text || ' '} onClick={() => set({ subclass: s.id, grant: [], options: {}, picks: {} })} />)}</div>

    case 'OPTIONS': return u.options().map(f => <div key={f.name} className="stack"><p className="strong">{f.name}</p><Rules className="rules muted" text={f.text} />
      <div className="cards">{f.options.map(o => <Choice key={o.name} selected={d.options?.[f.name] === o.name} title={o.name} caption={o.text || ' '} onClick={() => set({ options: { ...d.options, [f.name]: o.name }, cantrips: [] })} />)}</div></div>)

    case 'PICKS': return u.picks().map(g => <div key={g.type} className="stack"><p className="strong">{g.label}: choose {g.count} ({g.picked.length}/{g.count})</p>
      {g.had.length > 0 && <Muted>You have: {g.had.join(', ')}. You can change those later on the Abilities tab.</Muted>}
      <div className="cards">{g.options.map(o => <Choice key={o.name} selected={g.picked.includes(o.name)} title={o.name} book={o.book} caption={o.text || ' '}
        onClick={() => set({ picks: { ...d.picks, [g.type]: toggle([...g.picked], o.name, g.count) }, featureSpells: {} })} />)}</div></div>)

    case 'GRANT': {
      const g = u.grant()
      const picked = d.grant ?? []
      return <><p>{g.name}: add {g.count} {g.school} spell(s) of level {u.maxSlotLevel} or lower to your spellbook for free ({picked.length}/{g.count}).</p>
        <SpellPicker spells={g.spells} selected={picked} onToggle={n => set({ grant: toggle(picked, n, g.count), spells: (d.spells ?? []).filter(x => x !== n) })} /></>
    }

    case 'SPELLS': {
      const s = u.newSpells()
      const cantrips = d.cantrips ?? [], spells = d.spells ?? []
      return <>{s.gainCantrips > 0 && <><p>Cantrips: {cantrips.length}/{s.needCantrips}</p>
        {s.needCantrips < s.gainCantrips && <Muted>Only {s.needCantrips} new cantrip(s) in the current rules data.</Muted>}
        <SpellPicker spells={s.cantrips} selected={cantrips} onToggle={n => set({ cantrips: toggle(cantrips, n, s.needCantrips) })} /></>}
        {s.gainSpells > 0 && <><p>Spellbook (up to level {u.maxSlotLevel}): {spells.length}/{s.needSpells}</p>
          {s.needSpells < s.gainSpells && <Muted>Only {s.needSpells} new spell(s) up to level {u.maxSlotLevel} in the current rules data.</Muted>}
          <SpellPicker spells={s.spells} selected={spells} onToggle={n => set({ spells: toggle(spells, n, s.needSpells) })} /></>}</>
    }

    case 'SPELL_CHOICE': return u.spellChoices().map(f => <div key={f.key} className="stack"><p className="strong">{f.name}</p><Rules className="rules muted" text={f.text} />
      {f.picks.map(p => {
        const others = (d.featureSpells?.[f.key] ?? []).filter(n => !p.picked.includes(n))
        return <div key={p.level} className="stack"><p>{p.level === 0 ? 'Cantrips' : 'Level ' + p.level}: {p.picked.length}/{p.count}</p>
          {p.spells.length === 0 && <Muted>{f.list ? `No ${f.list} spells of this level in the current rules data.` : `No eligible level ${p.level} spell in your spellbook.`}</Muted>}
          <SpellPicker spells={p.spells} selected={p.picked} onToggle={n => set({ featureSpells: { ...d.featureSpells, [f.key]: [...others, ...toggle(p.picked, n, p.count)] } })} /></div>
      })}</div>)

    default: return <div className="cards">{u.summary().map((l, i) => <InfoCard key={i} title={l.title} text={l.text} />)}</div>
  }
}

function FeatStep({ u, d, set }) {
  const feats = useMemo(() => u.feats(), [u])
  const pick = n => set({ feat: n, asi: [], featAbility: null, featSkills: [], featExpertise: null, featureSpells: {} })
  const asi = d.asi ?? []
  const scores = list => list.map(a => [a.key, a.label])
  const details = (u.asi || u.increase) && <div className="stack" style={{ maxWidth: 520 }}>
    <p className="strong">{d.feat}</p>
    {u.asi && <><Muted>Pick the same ability twice for +2, or two abilities for +1 each. Max 20.</Muted>
      <div className="row nowrap"><Select label="First +1" value={asi[0]} options={scores(u.asi.options)} onChange={k => set({ asi: [k, ...asi.slice(1)] })} />
        <Select label="Second +1" value={asi[1]} disabled={!asi[0]} options={scores(u.asi.options)} onChange={k => set({ asi: [asi[0], k] })} /></div>
      {asi.length === 2 && !u.asi.allowed && <Problem>That would raise an ability above 20.</Problem>}</>}
    {u.increase && <><Select label={`+${u.increase.amount} to… (max ${u.increase.max})`} value={d.featAbility} options={scores(u.increase.options)} onChange={k => set({ featAbility: k })} />
      {u.increase.save && <Muted>You also gain proficiency in that ability's saving throws.</Muted>}</>}
  </div>
  return <>{details || <p>Choose a feat.</p>}<FeatCards feats={feats} picked={n => d.feat === n} onPick={pick} label={f => f.label + (f.origin ? ' (origin)' : '')} /></>
}

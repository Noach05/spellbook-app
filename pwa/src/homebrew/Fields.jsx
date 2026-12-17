// Inputs shared by the steps of the homebrew builder.
import { useState } from 'react'
import { constants, signedText } from '../core.js'
import { useApp } from '../App.jsx'
import { Btn, Chips, Dlg, Muted, Panel, Problem, Segments, Select, Small, SpellPicker, Stepper, SwitchRow, Text, flip } from '../ui.jsx'

export const ABILITIES = constants.abilities.map(a => [a.key, a.name])
const capital = t => t[0].toUpperCase() + t.slice(1)
export const WEAPONS = constants.weaponGroups.map(w => [w, capital(w) + ' weapons'])
export const ARMOUR = constants.armourGroups.map(a => [a, a === 'shield' ? 'Shields' : capital(a) + ' armour'])
/** A choice in the rules data: "any" or a list. */
export const optionsOf = (from, all) => (from === 'any' ? all : Array.isArray(from) ? from : [])

/** One line of a list the player made, with edit and remove. */
export const Entry = ({ title, caption, onEdit, onRemove }) => <Panel><div className="row nowrap"><div className="grow"><b>{title}</b>{caption && <p className="muted clamp">{caption}</p>}</div>
  {onEdit && <Small onClick={onEdit}>Edit</Small>}<Small kind="danger" onClick={onRemove}>Remove</Small></div></Panel>

/** Dialog with Cancel and a confirm button; `problem` is shown and blocks it. */
const Form = ({ title, confirm, problem, wide, onClose, onConfirm, children }) => <Dlg must wide={wide} title={title} onClose={onClose}
  actions={<>{problem && <span className="grow"><Problem>{problem}</Problem></span>}<Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" disabled={!!problem} onClick={onConfirm}>{confirm}</Btn></>}>{children}</Dlg>

// ---- Changes to the numbers on the sheet ----

export function BonusEditor({ bonuses, onChange }) {
  const { book } = useApp()
  const [adding, setAdding] = useState(false)
  const lines = book.bonusLines(bonuses)
  return <>{lines.map((l, i) => <Entry key={i} title={l.text} onRemove={() => onChange(book.toBonuses(lines.toSpliced(i, 1)))} />)}
    <div><Btn onClick={() => setAdding(true)}>Add a change to the sheet</Btn></div>
    {adding && <BonusDialog onClose={() => setAdding(false)} onAdd={l => { onChange(book.toBonuses([...lines, l])); setAdding(false) }} />}</>
}

function BonusDialog({ onClose, onAdd }) {
  const { book } = useApp()
  const [id, setId] = useState(null)
  const [which, setWhich] = useState(null)
  const [n, setN] = useState(1)
  const type = constants.bonusTypes.find(t => t.id === id)
  const options = {
    ABILITY: ABILITIES, SAVE: [['all', 'All saving throws'], ...ABILITIES], SKILL: [['all', 'All skills'], ...book.skillNames.map(x => [x, x])], TEST: constants.tests.map(t => [t.key, t.name]),
  }[type?.target] ?? []
  const problem = !type ? 'Choose what it changes.' : options.length && !which ? 'Choose which one.' : type.amount && n === 0 ? 'Fill in how much.' : null
  return <Form title="What does it change?" confirm="Add" problem={problem} onClose={onClose} onConfirm={() => onAdd({ type: id, which: which ?? '', amount: type.amount ? n : 0 })}>
    <Select label="Change" value={id} options={constants.bonusTypes.map(t => [t.id, t.label])} onChange={t => { setId(t); setWhich(null); setN({ ABILITY_MIN: 19, SPEED: 10 }[t] ?? 1) }} />
    {options.length > 0 && <Select label={type.target === 'TEST' ? 'On' : 'Which'} value={which} options={options} onChange={setWhich} />}
    {type?.amount && (id === 'ABILITY_MIN' ? <Stepper label="The score is at least" value={n} min={1} max={30} onChange={setN} />
      : id === 'SPEED' ? <Stepper label="Feet" value={n / 5} min={-12} max={24} onChange={v => setN(v * 5)} show={v => signedText(v * 5)} />
        : <Stepper label="Bonus" value={n} min={-10} max={10} onChange={setN} show={signedText} />)}
    {which === 'con' && type?.target === 'ABILITY' && <Muted>Constitution saves change. Your maximum HP doesn't: change that yourself under Hit points.</Muted>}
  </Form>
}

export const DamageTypes = ({ title, selected, onChange }) => <><Muted>{title}</Muted><Chips options={constants.damageTypes} selected={selected} onToggle={t => onChange(flip(selected, t))} /></>

/** Chosen spells with a button that opens the searchable list. */
export function SpellList({ label, names, onChange }) {
  const { book } = useApp()
  const [picked, setPicked] = useState(null)
  return <>{names.length > 0 && <p>{names.join(', ')}</p>}<div><Btn onClick={() => setPicked(names)}>{names.length ? 'Change these spells' : label}</Btn></div>
    {picked && <Form wide title="Choose spells" confirm={`Done (${picked.length})`} onClose={() => setPicked(null)} onConfirm={() => { onChange(picked); setPicked(null) }}>
      <SpellPicker startAll spells={book.spells()} selected={picked} onToggle={n => setPicked(flip(picked, n))} /></Form>}</>
}

// ---- Abilities (features and traits) ----

/** The abilities of a species, feat, class or subclass. `levels`: each comes at a level (`from` is the first possible one). */
export function FeatureList({ list, levels, from, onChange }) {
  const { book } = useApp()
  const [editing, setEditing] = useState(null) // place in the list, or -1 for a new one
  return <><div className="cards">{list.map((x, i) => <Entry key={i} title={(levels ? `Level ${x.level}: ` : '') + x.feature.name} caption={book.featureText(x.feature)} onEdit={() => setEditing(i)} onRemove={() => onChange(list.toSpliced(i, 1))} />)}</div>
    <div><Btn kind="filled" onClick={() => setEditing(-1)}>Add an ability</Btn></div>
    {editing != null && <FeatureDialog start={list[editing] ?? { level: from, feature: book.blankFeature('') }} levels={levels} onClose={() => setEditing(null)}
      onSave={x => { onChange((editing < 0 ? [...list, x] : list.with(editing, x)).toSorted((a, b) => a.level - b.level)); setEditing(null) }} />}</>
}

const USE = [['Action', 'As a Magic action, '], ['Bonus Action', 'As a Bonus Action, '], ['Reaction', 'As a Reaction, ']]
const NO_TRAINING = { skills: [], expertise: [], saves: [], proficiencies: null, hpPerLevel: 0 }

function FeatureDialog({ start, levels, onClose, onSave }) {
  const { book } = useApp()
  const [level, setLevel] = useState(start.level)
  const [f, setF] = useState(start.feature)
  const set = patch => setF({ ...f, ...patch })
  // Each part is folded away until it is needed
  const [open, setOpen] = useState({
    rolls: f.rolls.length > 0, sheet: !!f.bonuses, spells: f.spells.length > 0, defences: f.resist.length + f.immune.length > 0,
    training: f.skills.length + f.expertise.length + f.saves.length + f.hpPerLevel > 0 || !!f.proficiencies,
  })
  const part = (key, title, caption, off, on) => <SwitchRow title={title} caption={caption} on={open[key]} onChange={x => { setOpen({ ...open, [key]: x }); set(x ? on ?? {} : off) }} />
  const fixed = f.count == null || !Number.isNaN(Number(f.count))
  const p = f.proficiencies ?? { weapons: [], armor: [] }
  const train = n => set({ proficiencies: n.weapons.length + n.armor.length ? n : null })
  const rest = f.restPrompt[0]
  const skills = book.skillNames.map(x => [x, x])
  return <Form wide title={start.feature.name ? 'Edit ability' : 'New ability'} confirm="Save" problem={book.featureProblemOf(f)} onClose={onClose} onConfirm={() => onSave({ level, feature: { ...f, name: f.name.trim() } })}>
    <Text label="Name" value={f.name} onChange={name => set({ name })} autoFocus />
    {levels && <Stepper label="You get it at level" value={level} min={1} max={20} onChange={setLevel} />}
    <Text label="What it does" value={f.text ?? ''} lines={3} onChange={t => set({ text: t || null })} />
    <Muted>To show it on the Battle tab, start with how you use it:</Muted>
    <div className="row" style={{ gap: 6 }}>{USE.map(([label, t]) => <Small key={label} kind="plain" onClick={() => set({ text: t + (f.text ?? '') })}>{label}</Small>)}</div>

    <SwitchRow title="Limited uses" caption="The app counts them and gives them back after a rest." on={f.limit != null} onChange={x => set({ limit: x ? 'long' : null, count: null })} />
    {f.limit != null && <>
      <Select label="How many uses" value={fixed ? 'n' : f.count} options={[['n', 'A fixed number'], ['pb', 'Your Proficiency Bonus'], ...ABILITIES.map(([k, n]) => [k, `Your ${n} modifier`])]} onChange={v => set({ count: v === 'n' ? 1 : v })} />
      {fixed && <Stepper label="Uses" value={Number(f.count ?? 1)} min={1} max={50} onChange={count => set({ count })} />}
      <Muted>They come back after a</Muted><Segments options={[['long', 'Long rest'], ['short', 'Short or long rest']]} value={f.limit} onChange={limit => set({ limit })} /></>}

    {part('rolls', 'Dice to roll', 'Damage, healing or anything else.', { rolls: [] }, { rolls: [roll(f.name.trim() || 'Roll')] })}
    {open.rolls && <RollEditor rolls={f.rolls} level={levels ? level : 1} onChange={rolls => set({ rolls })} />}

    <SwitchRow title="Others make a saving throw" caption="The app shows the DC: 8 + Proficiency Bonus + your modifier." on={f.save != null} onChange={x => set({ save: x ? { ability: 'dex', dc: 'cha' } : null })} />
    {f.save && <div className="row nowrap"><Select label="They roll" value={f.save.ability} options={ABILITIES} onChange={ability => set({ save: { ...f.save, ability } })} />
      <Select label="Your modifier in the DC" value={f.save.dc} options={ABILITIES} onChange={dc => set({ save: { ...f.save, dc } })} /></div>}

    {part('sheet', 'Changes numbers on the sheet', 'Always on, like +1 to Armor Class or Advantage on a save.', { bonuses: null })}
    {open.sheet && <BonusEditor bonuses={f.bonuses} onChange={bonuses => set({ bonuses })} />}

    {part('spells', 'Gives spells', 'Always prepared.', { spells: [], spellsFree: null })}
    {open.spells && <><SpellList label="Choose spells" names={f.spells} onChange={spells => set({ spells })} />
      <Muted>Cast each of them once without a spell slot?</Muted><Segments options={[[null, 'No'], ['shortRest', 'Once per short rest'], ['longRest', 'Once per long rest']]} value={f.spellsFree} onChange={spellsFree => set({ spellsFree })} /></>}

    {part('defences', 'Resistance or Immunity', null, { resist: [], immune: [] })}
    {open.defences && <><DamageTypes title="Half damage from" selected={f.resist} onChange={resist => set({ resist })} /><DamageTypes title="No damage from" selected={f.immune} onChange={immune => set({ immune })} /></>}

    {part('training', 'Training and HP', 'Skills, saves, weapons, armour, extra HP.', NO_TRAINING)}
    {open.training && <>
      <Muted>Proficient in these skills</Muted><Chips options={skills} selected={f.skills} onToggle={x => set({ skills: flip(f.skills, x) })} />
      <Muted>Expertise in these skills</Muted><Chips options={skills} selected={f.expertise} onToggle={x => set({ expertise: flip(f.expertise, x) })} />
      <Muted>Proficient in these saving throws</Muted><Chips options={ABILITIES} selected={f.saves} onToggle={x => set({ saves: flip(f.saves, x) })} />
      <Muted>Trained with</Muted><Chips options={WEAPONS} selected={p.weapons} onToggle={x => train({ ...p, weapons: flip(p.weapons, x) })} /><Chips options={ARMOUR} selected={p.armor} onToggle={x => train({ ...p, armor: flip(p.armor, x) })} />
      <Stepper label="Extra HP per level" value={f.hpPerLevel} min={0} max={10} onChange={hpPerLevel => set({ hpPerLevel })} /></>}

    <SwitchRow title="Remind me after a rest" caption="For something you do or choose when you finish a rest." on={!!rest} onChange={x => set({ restPrompt: x ? [{ rest: 'long', text: '' }] : [] })} />
    {rest && <><Segments options={[['long', 'Long rest'], ['short', 'Short rest']]} value={rest.rest} onChange={r => set({ restPrompt: [{ ...rest, rest: r }] })} />
      <Text label="What to do" lines={2} value={rest.text} onChange={text => set({ restPrompt: [{ ...rest, text }] })} /></>}
  </Form>
}

const roll = label => ({ label, dice: { 1: '1d6' }, add: null, type: '', heal: false })

/** The dice of an ability. `level`: where the first dice start. */
function RollEditor({ rolls, level, onChange }) {
  return <>{rolls.map((r, i) => {
    const set = patch => onChange(rolls.with(i, { ...r, ...patch }))
    const rows = Object.entries(r.dice).map(([l, d]) => [Number(l), d]).sort((a, b) => a[0] - b[0])
    const setRows = n => set({ dice: Object.fromEntries(n) })
    const [last, lastDice] = rows.at(-1) ?? [0, '1d6']
    const next = Math.max(last, level) + 1
    return <Panel key={i}><div className="stack">
      <Text label="Name of the roll" value={r.label} onChange={label => set({ label })} />
      {rows.map(([l, d], k) => <div key={k} className="stack">
        {k > 0 && <Stepper label="From level" value={l} min={rows[k - 1][0] + 1} max={(rows[k + 1]?.[0] ?? 21) - 1} onChange={v => setRows(rows.with(k, [v, d]))} />}
        <Text label={k === 0 ? 'Dice' : `Dice from level ${l}`} hint="2d6" value={d} onChange={v => setRows(rows.with(k, [l, v]))} /></div>)}
      <div className="row" style={{ gap: 6 }}>{next <= 20 && <Small kind="plain" onClick={() => setRows([...rows, [next, lastDice]])}>More dice at a higher level</Small>}
        {rows.length > 1 && <Small kind="muted" onClick={() => setRows(rows.slice(0, -1))}>Remove last</Small>}</div>
      <Select label="Add to it" value={r.add ?? ''} options={[['', 'Nothing'], ['pb', 'Proficiency Bonus'], ['level', 'Your level'], ...ABILITIES.map(([k, n]) => [k, n + ' modifier'])]} onChange={a => set({ add: a || null })} />
      <Segments options={[[false, 'Damage or other'], [true, 'Healing']]} value={!!r.heal} onChange={heal => set({ heal, type: '' })} />
      {!r.heal && <Select label="Damage type" value={r.type ?? ''} options={[['', 'None'], ...constants.damageTypes]} onChange={type => set({ type })} />}
      <Small kind="danger" onClick={() => onChange(rolls.toSpliced(i, 1))}>Remove this roll</Small></div></Panel>
  })}<div><Btn onClick={() => onChange([...rolls, roll('Roll ' + (rolls.length + 1))])}>Add another roll</Btn></div></>
}


// The homebrew builder: one subject per page, what is missing at the bottom, and everything together on the last page.
// On a wide screen the pages are listed on the left and what you have so far is on the right.
import { useState } from 'react'
import { useMediaQuery } from '@mui/material'
import { constants } from '../core.js'
import { useApp } from '../App.jsx'
import { Ask, Btn, Chips, Choice, Dlg, InfoCard, Muted, NumberInput, Panel, Problem, Section, Segments, Select, Small, Stepper, SwitchRow, Text, flip } from '../ui.jsx'
import { ABILITIES, ARMOUR, BonusEditor, DamageTypes, FeatureList, SpellList, WEAPONS, optionsOf } from './Fields.jsx'

const KEYS = ABILITIES.map(a => a[0])
const signed = v => (v > 0 ? '+' : '') + v

export default function Editor() {
  const { book, draft: { record: h, isNew }, setDraft, keepHomebrew, go } = useApp()
  const kind = constants.kinds.find(k => k.id === book.kindOf(h))
  const steps = kind.steps
  const wide = useMediaQuery('(min-width:900px)')
  const [i, setI] = useState(0)
  const [reached, setReached] = useState(isNew ? 0 : steps.length - 1)
  const [leave, setLeave] = useState(false)
  const set = record => setDraft({ record, isNew })
  const check = book.checkDraft(h)
  const step = steps[i].id
  const last = step === 'SUMMARY'
  const to = j => { setI(j); setReached(Math.max(reached, j)); scrollTo(0, 0) }
  const close = () => { go('/homebrew', true); setDraft(null) }
  const left = steps.filter(s => check.problems[s.id])
  const Page = PAGES[step]
  return <main className="page stack" style={{ gap: 16 }}>
    <h1 style={{ fontSize: '1.6rem' }}>{isNew ? `New ${kind.label}` : `Edit ${book.nameOf(h) || kind.label}`}</h1>
    <div className="builder">
      <nav className="steps">{steps.slice(0, wide ? undefined : reached + 1).map((s, j) => <Btn key={s.id} small kind={j === i ? 'filled' : 'plain'} disabled={j > reached} onClick={() => to(j)}>{j + 1}. {s.title}</Btn>)}</nav>
      <div className="stack" style={{ gap: 14, minWidth: 0 }} key={step}>
        <Section title={steps[i].title} />
        {last ? <Summary check={check} kind={kind.id} /> : <Page h={h} set={set} part={fields => set({ ...h, ...fields })} />}
        {check.problems[step] && <Problem>{check.problems[step]}</Problem>}
        {last && left.map(s => <Small key={s.id} kind="plain" onClick={() => to(steps.indexOf(s))}><span className="warn">{s.title}: {check.problems[s.id]}</span></Small>)}
        <div className="row"><Btn onClick={() => (i > 0 ? to(i - 1) : setLeave(true))}>{i > 0 ? 'Back' : 'Cancel'}</Btn>
          {last ? <Btn kind="filled" disabled={left.length > 0} onClick={() => { keepHomebrew([h]); close() }}>{isNew ? `Save ${kind.label}` : 'Save changes'}</Btn>
            : <Btn kind="filled" disabled={!!check.problems[step]} onClick={() => to(i + 1)}>Next</Btn>}
          {i > 0 && <Btn kind="muted" onClick={() => setLeave(true)}>Stop</Btn>}</div>
      </div>
      {!last && <aside className="preview stack"><Section title="So far" /><Facts check={check} /></aside>}
    </div>
    {leave && <Ask title="Stop without saving?" cancel="Keep going" confirm="Stop" onClose={() => setLeave(false)} onConfirm={close}>
      {isNew ? `This ${kind.label} isn't saved yet.` : `Your changes to ${book.nameOf(h)} won't be saved.`}</Ask>}
  </main>
}

const Facts = ({ check }) => <>{check.lines.map((l, i) => <InfoCard key={i} title={l.title} text={l.text} />)}
  {check.features.map((f, i) => <InfoCard key={'f' + i} title={f.name} text={f.text} extra={f.level > 1 && `level ${f.level}`} />)}</>

const WHERE = {
  SPELL: 'With the other spells of its classes: when you level up, prepare spells, or learn one for your spellbook.',
  ITEM: 'On the Items tab of a character: Add item, and search for its name. Equip it there, and attune if it needs that.',
  FEAT: 'When a character chooses a feat: at level up, or an origin feat in a background.',
  SUBCLASS: 'When a character of that class reaches level 3.',
}
const Summary = ({ check, kind }) => <>{check.warnings.map(w => <Problem key={w}>{w}</Problem>)}
  <div className="cards"><Facts check={check} /><InfoCard title="Where do I find it?" text={WHERE[kind] ?? 'When you make a new character.'} /></div></>

// ---- The basics ----

const SCHOOLS = ['Abjuration', 'Conjuration', 'Divination', 'Enchantment', 'Evocation', 'Illusion', 'Necromancy', 'Transmutation']
const RARITIES = [['', 'Not magical'], ['common', 'Common'], ['uncommon', 'Uncommon'], ['rare', 'Rare'], ['very rare', 'Very rare'], ['legendary', 'Legendary'], ['artifact', 'Artifact']]

function Basics({ h, set, part }) {
  const { book } = useApp()
  const { spell: s, item: i, feat: f, background: b, species: r, class: c, subclass: sc } = h
  const label = constants.kinds.find(k => k.id === book.kindOf(h)).label
  return <>
    <Text label={`Name of the ${label}`} autoFocus value={book.nameOf(h)} onChange={n => set(book.renamed(h, n))} />
    {s && <><Stepper label="Spell level" value={s.level} min={0} max={9} show={v => v || 'Cantrip'} onChange={level => part({ spell: { ...s, level } })} />
      <Select label="School" value={s.school} options={SCHOOLS} onChange={school => part({ spell: { ...s, school } })} /></>}
    {i && <><Select label="Kind of item" value={book.itemType(i)} options={constants.itemTypes} onChange={t => part({ item: book.withItemType(i, t) })} />
      <Select label="Rarity" value={i.rarity ?? ''} options={RARITIES} onChange={x => part({ item: { ...i, rarity: x || null, attunement: i.attunement && !!x } })} />
      <div className="row nowrap"><NumberInput decimal max={9} label="Weight (lb)" value={i.weight} onChange={weight => part({ item: { ...i, weight } })} />
        <NumberInput decimal max={9} label="Worth (gp)" value={i.costGp} onChange={v => part({ item: { ...i, costGp: v || null, cost: v ? `${v} gp` : '' } })} /></div></>}
    {f && <><Segments options={[[true, 'Origin feat (level 1)'], [false, 'General feat']]} value={f.origin} onChange={origin => part({ feat: { ...f, origin, minLevel: origin ? 1 : 4 } })} />
      {!f.origin && <Stepper label="From level" value={f.minLevel} min={1} max={20} onChange={minLevel => part({ feat: { ...f, minLevel } })} />}
      <Text label="Prerequisite (optional)" hint="Strength 13 or higher" value={f.prerequisite ?? ''} onChange={t => part({ feat: { ...f, prerequisite: t || null } })} />
      <Muted>The app checks ability scores written like "Strength 13". Anything else is only shown.</Muted>
      <SwitchRow title="Can be taken more than once" on={f.repeatable} onChange={repeatable => part({ feat: { ...f, repeatable } })} /></>}
    {b && <><Muted>Choose three abilities this background can raise: {b.abilities.length}/3</Muted>
      <Chips options={ABILITIES} selected={b.abilities} onToggle={k => (b.abilities.includes(k) || b.abilities.length < 3) && part({ background: { ...b, abilities: KEYS.filter(x => flip(b.abilities, k).includes(x)) } })} /></>}
    {r && <><Select label="Size" value={r.size} options={['Small', 'Medium', 'Small or Medium', 'Large']} onChange={size => part({ species: { ...r, size } })} />
      <Stepper label="Speed (feet)" value={r.speed / 5} min={0} max={24} show={v => v * 5} onChange={v => part({ species: { ...r, speed: v * 5 } })} /></>}
    {c && <ClassBasics c={c} set={cls => part({ class: cls })} />}
    {sc && <><Select label="It belongs to" value={h.of} options={[...book.classes.map(x => [x.id, x.name]), ...(h.of && !book.classes.some(x => x.id === h.of) ? [[h.of, "A class that isn't in the app now"]] : [])]} onChange={of => part({ of })} />
      <Text label="In one line (optional)" hint="Shown when you choose it" value={sc.note ?? ''} onChange={t => part({ subclass: { ...sc, note: t || null } })} /></>}
  </>
}

function ClassBasics({ c, set }) {
  const main = c.abilityPriority[0]
  return <><Muted>Hit Die</Muted><Segments options={[6, 8, 10, 12].map(d => [d, 'd' + d])} value={c.hitDie} onChange={hitDie => set({ ...c, hitDie })} />
    <Select label="Most important ability" value={main} options={ABILITIES} onChange={k => set({ ...c, abilityPriority: [...new Set([k, 'con', 'dex', ...KEYS])], spellAbility: !main || c.spellAbility === main ? k : c.spellAbility })} />
    <Muted>Saving throws it is proficient in: {c.saveProficiencies.length}/2</Muted>
    <Chips options={ABILITIES} selected={c.saveProficiencies} onToggle={k => (c.saveProficiencies.includes(k) || c.saveProficiencies.length < 2) && set({ ...c, saveProficiencies: flip(c.saveProficiencies, k) })} /></>
}

// ---- Spells ----

/** A choice from `options`, or something typed in. */
const OTHER = 'Something else'
function SelectOrType({ label, value, options, onChange }) {
  const [own, setOwn] = useState(!options.includes(value))
  return <><Select label={label} value={own ? OTHER : value} options={[...options, OTHER]} onChange={v => { setOwn(v === OTHER); onChange(v === OTHER ? '' : v) }} />
    {own && <Text label={`${label}, in your own words`} value={value} onChange={onChange} />}</>
}

const CONC = 'Concentration, up to '
function CastingStep({ h: { spell: s }, part }) {
  const set = patch => part({ spell: { ...s, ...patch } })
  const lasts = s.duration.replace(CONC, '')
  const duration = (d, concentration) => set({ duration: concentration ? CONC + d : d, concentration })
  return <><SelectOrType label="Casting time" value={s.time} options={['1 Action', '1 Bonus Action', '1 Reaction', '1 minute', '10 minutes', '1 hour', '8 hours']} onChange={time => set({ time })} />
    {/reaction/i.test(s.time) && <Muted>Write what you react to in the text of the spell.</Muted>}
    <SelectOrType label="Range" value={s.range} options={['Self', 'Touch', '10 feet', '30 feet', '60 feet', '90 feet', '120 feet', '150 feet', '300 feet']} onChange={range => set({ range })} />
    <SelectOrType label="How long it lasts" value={lasts} options={['Instantaneous', '1 round', '1 minute', '10 minutes', '1 hour', '8 hours', '24 hours', 'Until dispelled']} onChange={d => duration(d, s.concentration && d !== 'Instantaneous')} />
    {lasts !== 'Instantaneous' && <SwitchRow title="Concentration" caption="It ends when you lose concentration." on={s.concentration} onChange={x => duration(lasts, x)} />}
    <SwitchRow title="Ritual" caption="Can be cast in 10 minutes more, without a slot." on={s.ritual} onChange={ritual => set({ ritual })} /></>
}

function ComponentsStep({ h: { spell: s }, part }) {
  const { book } = useApp()
  const p = book.spellParts(s)
  const set = patch => part({ spell: book.withSpellParts(s, { ...p, ...patch }) })
  return <><SwitchRow title="Verbal (V)" caption="You say something." on={p.v} onChange={v => set({ v })} />
    <SwitchRow title="Somatic (S)" caption="You need a free hand." on={p.s} onChange={x => set({ s: x })} />
    <SwitchRow title="Material (M)" caption="You need a thing, or a pouch or focus when it has no price." on={p.m} onChange={m => set({ m })} />
    {p.m && <><Text label="What is it?" hint="a silver bell" value={p.material} onChange={t => set({ material: t.replace(/[()]/g, '') })} />
      <NumberInput decimal max={9} label="Worth at least (gp), empty for no price" value={p.gp} onChange={gp => set({ gp, consumed: p.consumed && gp > 0 })} />
      {p.gp > 0 && <SwitchRow title="Used up by the spell" caption="It disappears from the inventory when you cast." on={p.consumed} onChange={consumed => set({ consumed })} />}
      <Muted>Shown as: {s.components}</Muted></>}</>
}

function EffectStep({ h: { spell: s }, part }) {
  const { book } = useApp()
  const set = patch => part({ spell: { ...s, ...patch } })
  const d = s.dice ?? book.blankDice()
  const dice = patch => { const n = { ...d, ...patch }; set({ dice: n.attack || n.save || n.damage.trim() ? n : null }) }
  return <><Text label="What the spell does" lines={5} value={s.text} onChange={text => set({ text })} />
    {s.level > 0 && <Text label="With a higher slot (optional)" lines={2} value={s.higher} onChange={higher => set({ higher })} />}
    <Section title="Dice" /><Muted>So the app can roll it for you.</Muted>
    <Select label="How you hit" value={d.attack ? 'attack' : d.save ?? ''} options={[['', 'It just works'], ['attack', 'Spell attack roll'], ...ABILITIES.map(([k, n]) => [k, n + ' saving throw'])]}
      onChange={v => dice({ attack: v === 'attack', save: KEYS.includes(v) ? v : null })} />
    <Text label="Damage or healing dice (optional)" hint="2d6" value={d.damage} onChange={damage => dice({ damage })} />
    {d.damage.trim() && <><Segments options={[[false, 'Damage'], [true, 'Healing']]} value={d.heal} onChange={heal => dice({ heal, type: '' })} />
      {!d.heal && <Select label="Damage type" value={d.type} options={constants.damageTypes} onChange={type => dice({ type })} />}
      <SwitchRow title="Add your spellcasting modifier" on={d.addMod} onChange={addMod => dice({ addMod })} />
      {s.level > 0 ? <Text label="Extra dice per higher slot level (optional)" hint="1d6" value={d.perLevel} onChange={perLevel => dice({ perLevel })} />
        : <SwitchRow title="Grows with your level" caption="Twice the dice at level 5, three times at 11, four times at 17." on={d.grows} onChange={grows => dice({ grows })} />}</>}</>
}

function TargetStep({ h: { spell: s }, part }) {
  const { book } = useApp()
  const e = s.effect
  const set = effect => part({ spell: { ...s, effect } })
  const eff = patch => set({ ...e, ...patch })
  const tests = [...constants.tests.filter(t => t.key !== 'concentration' && t.key !== 'save:death').map(t => [t.key, t.name]), ['attackedBy', 'attacks against you']]
  return <><Muted>Does the spell change numbers on the sheet while it lasts, like Mage Armor or Haste? It shows on the Effects tab, and is put on you when you cast it.</Muted>
    <SwitchRow title="It changes the sheet" on={!!e} onChange={x => set(x ? book.blankEffect() : null)} />
    {e && <><Stepper label="Armor Class" value={e.ac} min={-5} max={10} show={signed} onChange={ac => eff({ ac })} />
      <Stepper label="Speed (feet)" value={e.speed / 5} min={-12} max={12} show={v => signed(v * 5)} onChange={v => eff({ speed: v * 5 })} />
      <Text label="Dice added to attack rolls" hint="1d4, or -1d4" value={e.attackDice ?? ''} onChange={t => eff({ attackDice: t.trim() ? t : null })} />
      <Text label="Dice added to saving throws" hint="1d4, or -1d4" value={e.saveDice ?? ''} onChange={t => eff({ saveDice: t.trim() ? t : null })} />
      <Muted>Advantage on</Muted><Chips options={tests} selected={e.adv} onToggle={x => eff({ adv: flip(e.adv, x) })} />
      <Muted>Disadvantage on</Muted><Chips options={tests} selected={e.dis} onToggle={x => eff({ dis: flip(e.dis, x) })} />
      <DamageTypes title="Resistance to" selected={e.resist} onChange={resist => eff({ resist })} />
      <SwitchRow title="Usually cast on yourself" caption="The app then proposes to put it on you." on={e.self} onChange={self => eff({ self })} /></>}</>
}

function ListsStep({ h: { spell: s }, part }) {
  const { book } = useApp()
  const names = [...new Set([...book.classes.map(c => c.name), ...book.spellListNames(), ...s.classes])]
  return <><Muted>Which classes have this spell on their list? A subclass can also give it, without it being on a list.</Muted>
    <Chips options={names} selected={s.classes} onToggle={n => part({ spell: { ...s, classes: flip(s.classes, n) } })} /></>
}

// ---- Items ----

function DetailsStep({ h: { item: i }, part }) {
  const { book } = useApp()
  const set = patch => part({ item: { ...i, ...patch } })
  if (i.weaponType) {
    const w = book.weaponParts(i)
    const weapon = (patch, item = i) => part({ item: book.withWeaponParts(item, { ...w, ...patch }) })
    const props = i.properties?.split(', ').filter(Boolean) ?? []
    const prop = p => {
      const n = { ...i, properties: flip(props, p).join(', ') || null }
      if (p === 'Versatile') weapon({ twoHanded: props.includes(p) ? '' : w.dice }, n)
      else part({ item: n })
    }
    return <><Segments options={[['simple', 'Simple weapon'], ['martial', 'Martial weapon']]} value={i.weaponType} onChange={weaponType => set({ weaponType })} />
      <Text label="Damage" hint="1d8" value={w.dice} onChange={dice => weapon({ dice })} /><Select label="Damage type" value={w.type} options={constants.damageTypes} onChange={type => weapon({ type })} />
      <Muted>Properties</Muted><Chips options={constants.weaponProperties} selected={props} onToggle={prop} />
      {props.includes('Versatile') && <Text label="Damage with two hands" hint="1d10" value={w.twoHanded} onChange={twoHanded => weapon({ twoHanded })} />}
      <Muted>Ammunition makes it a ranged weapon (Dexterity). Finesse uses the better of Strength and Dexterity.</Muted>
      <Stepper label="Bonus to attack and damage with it" value={i.weaponBonus} min={0} max={5} show={v => '+' + v} onChange={weaponBonus => set({ weaponBonus })} /></>
  }
  if (i.armorType === 'shield') return <Stepper label="Armor Class it adds" value={i.shieldBonus ?? 2} min={1} max={10} show={v => '+' + v} onChange={v => set({ shieldBonus: v, ac: String(v) })} />
  if (i.armorType) return <><Stepper label="Armor Class" value={i.armorBase ?? 11} min={10} max={30} onChange={armorBase => set({ armorBase })} />
    <Segments options={[[99, '+ Dexterity'], [2, '+ Dexterity (max 2)'], [0, 'No Dexterity']]} value={i.dexMax} onChange={dexMax => set({ dexMax })} />
    <Stepper label="Strength needed" value={i.strength ?? 0} min={0} max={20} show={v => v || 'None'} onChange={v => set({ strength: v || null })} />
    <SwitchRow title="Disadvantage on Stealth" on={i.stealthDisadvantage} onChange={stealthDisadvantage => set({ stealthDisadvantage })} /></>
  return <Muted>Nothing to fill in here: this isn't a weapon or armour. To change that, go back and choose another kind of item.</Muted>
}

function ItemBonusStep({ h: { item: i }, part }) {
  const set = patch => part({ item: { ...i, ...patch } })
  const [defences, setDefences] = useState(i.resist.length + i.immune.length + i.vulnerable.length > 0)
  return <><SwitchRow title="Needs attunement" caption="It only works while attuned. Without this it works while equipped." on={i.attunement} onChange={attunement => set({ attunement })} />
    <BonusEditor bonuses={i.bonuses} onChange={bonuses => set({ bonuses })} />
    <SwitchRow title="Resistance or Immunity" on={defences} onChange={x => { setDefences(x); if (!x) set({ resist: [], immune: [], vulnerable: [] }) }} />
    {defences && <><DamageTypes title="Half damage from" selected={i.resist} onChange={resist => set({ resist })} /><DamageTypes title="No damage from" selected={i.immune} onChange={immune => set({ immune })} />
      <DamageTypes title="Double damage from" selected={i.vulnerable} onChange={vulnerable => set({ vulnerable })} /></>}
    <SwitchRow title="Works as a spellcasting focus" caption="For spells with a Material component without a price." on={i.focus} onChange={focus => set({ focus })} />
    <Text label="What else it does (optional)" lines={4} value={i.text} onChange={text => set({ text })} /></>
}

function ChargesStep({ h: { item: i }, part }) {
  const c = i.charges
  const set = charges => part({ item: { ...i, charges } })
  return <><SwitchRow title="It has charges or limited uses" caption="The app counts them, on the Items tab." on={!!c} onChange={x => set(x ? { max: 3, reset: 'long', regain: null } : null)} />
    {c && <><Stepper label="Charges or uses" value={c.max} min={1} max={100} onChange={max => set({ ...c, max })} />
      <Muted>They come back</Muted><Segments options={[['long', 'Long rest (dawn)'], ['short', 'Short or long rest'], ['none', 'Never']]} value={c.reset} onChange={reset => set({ ...c, reset, regain: reset === 'none' ? null : c.regain })} />
      {c.reset !== 'none' && <Text label="How many come back (empty = all)" hint="1d6 + 1" value={c.regain ?? ''} onChange={t => set({ ...c, regain: t.trim() ? t : null })} />}</>}</>
}

// ---- Feats, backgrounds, species ----

function FeatStep({ h: { feat: f }, part }) {
  const set = patch => part({ feat: { ...f, ...patch } })
  const up = f.abilityIncrease
  const from = up ? optionsOf(up.from, KEYS) : []
  const pick = k => { const n = KEYS.filter(x => flip(from, k).includes(x)); if (n.length) set({ abilityIncrease: { ...up, from: n } }) }
  return <><Text label="What the feat does" lines={4} value={f.text} onChange={text => set({ text })} />
    <SwitchRow title="Raises an ability score" caption="You choose which one when you take the feat." on={!!up} onChange={x => set({ abilityIncrease: x ? { amount: 1, from: 'any', max: 20 } : null })} />
    {up && <><Muted>Choose from</Muted><Chips options={ABILITIES} selected={from} onToggle={pick} /></>}
    <Muted>Fixed bonuses, limited uses, dice and spells come on the next page.</Muted></>
}

function FeatPick({ h: { background: b }, part }) {
  const { book } = useApp()
  return <><Muted>A background gives one origin feat. Your own origin feats are in this list too.</Muted>
    <div className="cards">{book.originFeats().map(f => <Choice key={f.name} selected={b.feat === f.name} title={f.name} book={f.book} caption={f.text} onClick={() => part({ background: { ...b, feat: f.name } })} />)}</div></>
}

function BackgroundSkills({ h: { background: b }, part }) {
  const { book } = useApp()
  const set = patch => part({ background: { ...b, ...patch } })
  return <><Muted>Choose two skills: {b.skills.length}/2</Muted>
    <Chips options={[...book.skillNames]} selected={b.skills} onToggle={n => (b.skills.includes(n) || b.skills.length < 2) && set({ skills: flip(b.skills, n) })} />
    <Text label="Tool proficiency (optional)" hint="Calligrapher's Supplies" value={b.tool ?? ''} onChange={t => set({ tool: t.trim() ? t : null })} /></>
}

/** Kept as traits, the way the species in the books have them. */
function SpeciesExtras({ h: { species: r }, part }) {
  const { book } = useApp()
  const all = [...book.skillNames]
  const traits = list => part({ species: { ...r, traits: list } })
  const skill = r.traits.find(t => t.skillGrant)?.skillGrant
  const count = skill?.count ?? 0
  const from = skill ? optionsOf(skill.from, all) : all
  const skills = (n, list) => {
    const any = list.length === all.length
    const rest = r.traits.filter(t => !t.skillGrant)
    traits(n === 0 ? rest : [{
      ...book.blankFeature('Skill Training'), text: `Proficiency in ${n} ${n === 1 ? 'skill' : 'skills'} of your choice` + (any ? '.' : `: ${list.join(', ')}.`),
      skillGrant: { type: 'skills', count: n, from: any ? 'any' : list },
    }, ...rest])
  }
  const pick = k => { const n = all.filter(x => flip(from, k).includes(x)); if (n.length >= count) skills(count, n) }
  const feat = x => {
    const rest = r.traits.filter(t => !t.featGrant)
    traits(x ? [...rest, { ...book.blankFeature('Origin Feat'), text: 'You have an origin feat of your choice.', featGrant: { origin: true, count: 1 } }] : rest)
  }
  return <><Stepper label="Skills the player chooses" value={count} min={0} max={4} onChange={n => skills(n, from)} />
    {count > 0 && <><Muted>From these skills</Muted><Chips options={all} selected={from} onToggle={pick} /></>}
    <SwitchRow title="An origin feat" caption="The player chooses one at level 1." on={r.traits.some(t => t.featGrant)} onChange={feat} />
    <Muted>Darkvision, resistances, fixed skills and everything else come on the next page.</Muted></>
}

// ---- Classes and subclasses ----

function ClassTraining({ h: { class: c }, part }) {
  const { book } = useApp()
  const set = patch => part({ class: { ...c, ...patch } })
  const all = [...book.skillNames]
  const sc = c.skillChoices ?? { type: 'skills', count: 2, from: null }
  const from = optionsOf(sc.from, all)
  const every = from.length === all.length
  return <><Muted>Weapons it is trained with</Muted><Chips options={WEAPONS} selected={c.weapons} onToggle={x => set({ weapons: flip(c.weapons, x) })} />
    <Muted>Armour it is trained with</Muted><Chips options={ARMOUR} selected={c.armor} onToggle={x => set({ armor: flip(c.armor, x) })} />
    <Stepper label="Skills you choose at level 1" value={sc.count} min={0} max={6} onChange={count => set({ skillChoices: { ...sc, count } })} />
    <div className="row"><Muted>From these skills ({from.length} chosen)</Muted><Small kind="plain" onClick={() => set({ skillChoices: { ...sc, from: every ? null : 'any' } })}>{every ? 'None' : 'All skills'}</Small></div>
    <Chips options={all} selected={from} onToggle={k => set({ skillChoices: { ...sc, from: all.filter(x => flip(from, k).includes(x)) } })} /></>
}
const SkillsStep = props => (props.h.class ? <ClassTraining {...props} /> : <BackgroundSkills {...props} />)

const CASTERS = [['none', 'No spells', 'Like a Fighter or Rogue.'], ['half', 'Half caster', 'Like a Paladin or Ranger: spells up to level 5.'], ['full', 'Full caster', 'Like a Wizard or Cleric: spells up to level 9.']]
function ClassCasting({ h: { class: c }, part }) {
  const { book } = useApp()
  const set = patch => part({ class: { ...c, ...patch } })
  const cast = c.casting ?? { kind: 'none', cantrips: 0 }
  const pick = k => set({ casting: { kind: k, cantrips: k === 'full' ? 3 : 0 }, ...(k === 'none' && { spellbook: false, spellList: [], extraSpells: [] }) })
  return <><div className="cards small">{CASTERS.map(([k, title, text]) => <Choice key={k} selected={cast.kind === k} title={title} caption={text} onClick={() => pick(k)} />)}</div>
    {cast.kind !== 'none' && <><Select label="Spellcasting ability" value={c.spellAbility} options={ABILITIES} onChange={spellAbility => set({ spellAbility })} />
      <Stepper label="Cantrips at level 1" value={cast.cantrips} min={0} max={6} onChange={cantrips => set({ casting: { ...cast, cantrips } })} />
      {cast.cantrips > 0 && <Muted>One more at level 4 and at level 10.</Muted>}
      <Section title="Which spells" /><Muted>Use the spell list of</Muted><Chips options={[...book.spellListNames()]} selected={c.spellList} onToggle={n => set({ spellList: flip(c.spellList, n) })} />
      <Muted>And these spells</Muted><SpellList label="Add single spells" names={c.extraSpells} onChange={extraSpells => set({ extraSpells })} />
      <Muted>Your own spells can also name this class, on their last page.</Muted>
      <Section title="Preparing" /><Segments options={[[false, 'From the whole list'], [true, 'From a spellbook']]} value={c.spellbook} onChange={spellbook => set({ spellbook })} />
      <Muted>{c.spellbook ? 'Like a Wizard: 6 spells in the book at level 1 and 2 more each level.' : 'Like a Cleric: choose from the whole list after a long rest.'}</Muted></>}</>
}

function SubclassSpells({ h: { subclass: s }, part }) {
  const set = spells => part({ subclass: { ...s, spells } })
  const rows = Object.entries(s.spells).map(([l, n]) => [Number(l), n]).sort((a, b) => a[0] - b[0])
  const taken = l => rows.some(r => r[0] === l)
  const put = (k, row) => set(Object.fromEntries(rows.with(k, row)))
  const levels = Array.from({ length: 20 }, (_, i) => i + 1)
  const next = [3, 5, 7, 9, ...levels].find(l => !taken(l))
  return <><Muted>Spells this subclass always has prepared, from the level you get them. They don't count against the number you can prepare. Leave this empty for a subclass without spells.</Muted>
    {rows.map(([l, names], k) => <Panel key={k}><div className="stack">
      {/* Skips levels that have a row already */}
      <Stepper label="From level" value={l} min={1} max={20} onChange={n => { const free = n > l ? levels.find(x => x >= n && !taken(x)) : levels.findLast(x => x <= n && !taken(x)); if (free) put(k, [free, names]) }} />
      <SpellList label="Choose spells" names={names} onChange={n => put(k, [l, n])} /><Small kind="danger" onClick={() => set(Object.fromEntries(rows.toSpliced(k, 1)))}>Remove this level</Small></div></Panel>)}
    {next !== undefined && <div><Btn kind="filled" onClick={() => set({ ...s.spells, [next]: [] })}>Add spells at a level</Btn></div>}</>
}

function FeaturesStep({ h, set }) {
  const { book } = useApp()
  const text = h.species ? 'The traits everyone of this species has.' : h.feat ? 'Parts of the feat the app keeps track of: uses, dice, spells, bonuses. Leave this empty if the text says it all.'
    : h.class ? 'What the class gets at each level. Feats at 4, 8, 12, 16 and 19 and the subclass at level 3 are already there.' : 'What the subclass gets. Usually at levels 3, 6, 10 and 14.'
  const all = book.featuresOf(h)
  const isFixed = x => x.feature.skillGrant || x.feature.featGrant // the two traits of the page before are changed there
  return <><Muted>{text}</Muted><FeatureList list={all.filter(x => !isFixed(x))} levels={!!(h.class || h.subclass)} from={h.subclass ? 3 : 1} onChange={list => set(book.withFeatureList(h, [...all.filter(isFixed), ...list]))} /></>
}

function EquipmentStep({ h, part }) {
  const { book } = useApp()
  const key = h.class ? 'class' : 'background'
  const start = book.equipmentOf(h[key].equipment)
  // Remembered: with gold alone, the text can't say which of the two fields it came from
  const [gp, setGp] = useState(start.gp)
  const [orGp, setOrGp] = useState(start.orGp)
  const [query, setQuery] = useState(null)
  const items = start.items
  const put = (list, gold = gp, only = orGp) => { setGp(gold); setOrGp(only); part({ [key]: { ...h[key], equipment: book.equipmentTextOf(list, gold, only) } }) }
  const found = query == null ? [] : book.startingItems().filter(n => n.toLowerCase().includes(query.trim().toLowerCase()) && !items.some(i => i.name === n)).slice(0, 12)
  return <><Muted>What a new character starts with. You can leave this empty.</Muted>
    {items.map((x, i) => <div className="row nowrap" key={x.name}><div className="grow"><Stepper label={x.name} value={x.qty} min={1} max={50} onChange={qty => put(items.with(i, { ...x, qty }))} /></div><Small kind="danger" onClick={() => put(items.toSpliced(i, 1))}>Remove</Small></div>)}
    <div><Btn onClick={() => setQuery('')}>Add an item</Btn></div>
    <div className="row nowrap"><NumberInput label="Gold with it (gp)" max={5} value={gp} onChange={v => put(items, v)} /><NumberInput label="Or only gold instead (gp)" max={5} value={orGp} onChange={v => put(items, gp, v)} /></div>
    {query != null && <Dlg title="Add an item" onClose={() => setQuery(null)} actions={<Btn onClick={() => setQuery(null)}>Close</Btn>}>
      <Text label="Search" autoFocus value={query} onChange={setQuery} />
      {found.map(n => <Choice key={n} title={n} onClick={() => { put([...items, { name: n, qty: 1 }]); setQuery(null) }} />)}
      {found.length === 0 && <Muted>Nothing found. Make the item in Homebrew first.</Muted>}</Dlg>}</>
}

const PAGES = {
  BASICS: Basics, CASTING: CastingStep, COMPONENTS: ComponentsStep, EFFECT: EffectStep, TARGET: TargetStep, LISTS: ListsStep, DETAILS: DetailsStep, BONUSES: ItemBonusStep,
  CHARGES: ChargesStep, ABILITY: FeatStep, FEAT: FeatPick, SKILLS: SkillsStep, EXTRAS: SpeciesExtras, SPELLCASTING: ClassCasting, SPELLS: SubclassSpells, FEATURES: FeaturesStep, EQUIPMENT: EquipmentStep,
}

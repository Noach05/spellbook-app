import { useState } from 'react'
import { signedText } from '../core.js'
import { Bar, Btn, Gems, Muted, Panel, Rules, Segments, Small, Title } from '../ui.jsx'
import { EffectTable } from './Effects.jsx'
import { FeatureControls, PoolDialog } from './Features.jsx'
import { HpPanel } from './Hp.jsx'
import { TurnEnd } from './Saves.jsx'
import { useSheet } from './Sheet.jsx'

/** What you did this turn and everything you can still do. Conditions change what is allowed. */
export default function Battle({ showHp }) {
  const { s, char, save, dice, askDeathSave } = useSheet()
  const [list, setList] = useState('ACTION')
  const [ending, setEnding] = useState(false)
  const [pool, setPool] = useState(null)
  const t = s.turn
  const next = () => { setEnding(false); save(s.nextTurn()); if (s.dying) askDeathSave() }
  const free = { ACTION: t.canAction, BONUS: t.canBonus, REACTION: t.canReaction }[list]
  const pools = s.features.filter(f => f.options.length > 0)
  return <div className="stack">
    {s.incapacitated && <Panel strong><b className="bad">Incapacitated{s.incapacitatedBy && ` (${s.incapacitatedBy})`}</b><Muted>You can't take actions, Bonus Actions or Reactions. You can still make saving throws.</Muted></Panel>}
    {showHp && <HpPanel />}
    {s.effects.filter(e => e.table).map(e => <EffectTable key={e.id} effect={e} />)}
    <div className="cards">
      <Panel strong><div className="stack">
        <h3>This turn</h3>
        <div className="row">
          {Array.from({ length: Math.max(1, t.actionsMax) }, (_, i) => {
            const used = t.actions > i
            return <Chip key={i} label={i > 0 ? 'Haste action' : 'Action'} used={used} enabled={used || (t.canAction && t.actions === i)} onClick={() => save(s.setAction(!used))} />
          })}
          <Chip label="Bonus Action" used={t.bonus} enabled={t.bonus || t.canBonus} onClick={() => save(s.setBonus(!t.bonus))} />
          <Chip label="Reaction" used={t.reaction} enabled={t.reaction || t.canReaction} onClick={() => save(s.setReaction(!t.reaction))} />
        </div>
        {t.extraAction && <Muted>Haste action: only Attack (one attack), Dash, Disengage, Hide or Utilize.</Muted>}
        {t.actionOrBonus ? <Muted>Slowed: an action or a Bonus Action this turn, not both; no Reactions; only one attack.</Muted> : t.noReactions && !s.incapacitated && <Muted>You can't take Reactions.</Muted>}
        <Btn kind="filled" onClick={() => (s.repeatSaves('turnEnd').length ? setEnding(true) : next())}>Next turn (reset)</Btn>
        <Muted>Resets movement and actions, and counts down effects like Shield, Dodge and Haste's lethargy.</Muted>
      </div></Panel>
      <Panel strong><div className="stack">
        <div className="row nowrap"><h3 className="grow">Movement</h3><span className="small">{t.moved} / {t.max} ft used</span></div>
        <Bar value={t.moved} max={t.max} />
        <div className="row"><Small kind="plain" disabled={t.moved === 0} onClick={() => save(s.move(-5))}>−5</Small>
          {[5, 10, 30].map(n => <Small key={n} disabled={t.left < n} onClick={() => save(s.move(n))}>+{n}</Small>)}</div>
        {s.speed === 0 && t.stoppedBy && <Muted>Speed 0: {t.stoppedBy}</Muted>}
        {t.dashes > 0 && <Muted>Dashed {t.dashes}×: {t.dashSpeed} ft of base movement added each time.</Muted>}
        <h3>Saving throws</h3>
        <div className="row" style={{ gap: 6 }}>{s.saves.map(x => <Small key={x.key} onClick={() => dice.d20(x.name + ' save', x.bonus, x.mod)}>{x.key.toUpperCase()} {x.mod.autoFail ? 'fails' : `${signedText(x.bonus)} ${x.mod.extra}`}</Small>)}</div>
      </div></Panel>
      {pools.map(f => <Panel key={f.i} onClick={() => setPool(f.i)}><div className="row nowrap"><h3 className="grow">{f.name}</h3><Gems left={f.left} max={f.max} /></div>
        <Muted>Use it for: {f.options.map(i => s.features[i].name).join(', ')}.</Muted></Panel>)}
    </div>

    <Segments options={[['ACTION', 'Actions'], ['BONUS', 'Bonus actions'], ['REACTION', 'Reactions']]} value={list} onChange={setList} />
    {!free && <Muted>{s.incapacitated ? 'Incapacitated: nothing to do but saving throws.' : 'Already used this turn (or not allowed).'}</Muted>}
    {list !== 'REACTION' && s.casts && <Muted>You can expend only one spell slot per turn to cast a spell (cantrips and free casts are fine).</Muted>}
    <div className="cards">{s.battleOptions(list).map(o => <Option key={list + o.i} {...{ o, list, free }} />)}</div>
    {ending && <TurnEnd onClose={() => setEnding(false)} onNext={next} />}
    {pool != null && <PoolDialog i={pool} inBattle onClose={() => setPool(null)} />}
  </div>
}

const Chip = ({ label, used, enabled, onClick }) =>
  <Btn kind={!used && enabled ? 'filled' : 'plain'} disabled={!enabled} aria-pressed={used} onClick={onClick}><span style={used ? { textDecoration: 'line-through' } : undefined}>{used && '✓ '}{label}</span></Btn>

function Option({ o, list, free }) {
  const { s, char, save, dice, cast, intervene } = useSheet()
  const f = o.feature, w = o.weapon
  const use = () => save(s.useOption(list, o.i))
  let buttons
  if (f?.hasControls) buttons = <FeatureControls f={f} available={free} onUse={f.action === 'divineIntervention' ? () => intervene(list) : use} />
  else if (w) buttons = <div className="row" style={{ gap: 6 }}>
    <Small disabled={!free && !(s.turn.actions > 0 && !s.incapacitated)} onClick={() => { dice.d20(w.name + ' attack', w.attack, w.mod); if (s.turn.actions === 0 && s.turn.canAction) save(s.setAction(true)) }}>Attack {signedText(w.attack)}</Small>
    {w.damage.map(d => <span key={d.label} className="row" style={{ gap: 6 }}><Small kind="plain" onClick={() => dice.dice(`${w.name}: ${d.label}`, d.dice)}>Damage {d.dice.text}</Small>
      <Small kind="plain" onClick={() => dice.dice(`${w.name}: ${d.label}`, d.dice, true)}>Crit</Small></span>)}</div>
  else if (o.spell) buttons = <Small disabled={!free} onClick={() => cast(o.spell, list)}>Cast</Small>
  else if (o.special === 'dash') buttons = <Small disabled={!free} onClick={() => save(s.dash())}>Dash</Small>
  else if (f?.action === 'speedyRecovery') buttons = <Small disabled={!free || s.hitDiceLeft === 0 || char.hp.current === 0 || char.hp.current >= s.hp.total}
    onClick={() => save(s.speedyRecovery(dice.text('Speedy Recovery', '1d' + s.hitDie).total))}>Spend a Hit Die ({s.hitDiceLeft} left)</Small>
  else buttons = <Small disabled={!free} onClick={use}>Use</Small>
  return <Panel><div className="stack tight"><Title book={o.book}>{o.name}</Title><Rules className="rules muted" text={o.detail} />{buttons}</div></Panel>
}

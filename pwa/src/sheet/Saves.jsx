// Saves the app asks you to make: against a Dark Gift's drawback, or to end an effect. DC 13 + proficiency bonus.
import { useState } from 'react'
import { constants } from '../core.js'
import { Btn, Dlg, Muted, Panel, Rules, Small } from '../ui.jsx'
import { useSheet } from './Sheet.jsx'

/** Rolled here or at the table. `onPass` and `onFail` do what follows and return what to show. */
export function GiftSave({ title, ability, text, onPass = () => 'saved.', onFail }) {
  const { s, dice } = useSheet()
  const [result, setResult] = useState(null)
  const save = s.saves.find(x => x.key === ability)
  const capital = t => t[0].toUpperCase() + t.slice(1)
  const roll = () => {
    if (save.mod.autoFail) return setResult('Automatic: ' + onFail())
    const r = dice.d20(title, save.bonus, save.mod)
    setResult(`${r.expr} = ${r.total}: ${r.total >= s.drawbackDc ? onPass() : onFail()}`)
  }
  return <Panel><div className="stack tight">
    <p className="strong bad">{title}: {save.name} save, DC {s.drawbackDc}</p>
    <Rules className="rules muted" text={text} />
    {result ? <p className="strong">{result}</p> : <div className="row"><Small onClick={roll}>Roll the save</Small>
      <Small kind="plain" onClick={() => setResult(capital(onPass()))}>I saved</Small><Small kind="plain" onClick={() => setResult(capital(onFail()))}>I failed</Small></div>}
  </div></Panel>
}

/** Failing puts the effect on the sheet, or casts its spell. */
export function DrawbackSave({ i }) {
  const { s, save } = useSheet()
  const f = s.features[i]
  return <GiftSave title={f.name} ability={s.drawbackSave(i)} text={f.text} onFail={() => { const r = s.failDrawback(i); save(r.character); return r.text }} />
}

/** Save again against an effect, which ends on a success. */
export function RepeatSave({ effect: e }) {
  const { s, save } = useSheet()
  return <GiftSave title={e.name} ability={e.save} text="Save again to end it." onPass={() => { save(s.setEffect(e.id, false)); return 'saved, it ends.' }} onFail={() => 'failed, it goes on.'} />
}

/** Under the last roll in the dice tray. */
export function AfterRoll({ roll }) {
  const { s, dice } = useSheet()
  const [next] = useState(() => s.after(roll)) // as it was when the dice fell
  return <div className="stack tight">
    {next.reroll && <Small onClick={() => dice.d20(constants.initiative + ', rerolled', s.initiative.bonus, s.initiative.mod)}>{next.reroll}: reroll</Small>}
    {next.drawbacks.map(i => <DrawbackSave key={i} i={i} />)}
  </div>
}

/** End of your turn: saves that can end an effect, then the next turn. */
export function TurnEnd({ onClose, onNext }) {
  const { s } = useSheet()
  const [saves] = useState(() => s.repeatSaves('turnEnd'))
  return <Dlg title="End of your turn" onClose={onClose} actions={<><Btn onClick={onClose}>Cancel</Btn><Btn kind="filled" onClick={onNext}>Next turn</Btn></>}>
    {saves.map(e => <RepeatSave key={e.id} effect={e} />)}<Muted>The next turn starts when you go on.</Muted></Dlg>
}

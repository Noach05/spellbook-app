import { useState } from 'react'
import { Checkbox } from '@mui/material'
import { constants, convertCoins, gainCoins, gpText, payCoins, payIn, tidyCoins, walletText, walletValue } from '../core.js'
import { useApp } from '../App.jsx'
import { Ask, Btn, Check, Choice, Dlg, Gem, Gems, Muted, Num, Panel, Problem, Rules, Section, Segments, Select, Small, SwitchRow, Text, Title } from '../ui.jsx'
import { useSheet } from './Sheet.jsx'

/** Coins, carried items with their weight, equipping, attuning and charges. */
export default function Items() {
  const { s, char, save } = useSheet()
  const [coins, setCoins] = useState(null)
  const [adding, setAdding] = useState(false)
  const [open, setOpen] = useState(null)
  const [warn, setWarn] = useState(null) // equipping something you aren't trained with
  const item = s.items.find(i => i.id === open)
  return <div className="stack">
    <div className="cols">
      <div className="stack"><Section title="Currency" right={gpText(walletValue(char.currency))} />
        <div className="coins">{constants.coins.map(c => <div key={c.key}><div className="tiny muted">{c.key.toUpperCase()}</div><b>{char.currency[c.key]}</b></div>)}</div>
        <div className="row"><Btn small onClick={() => setCoins('GAIN')}>Gain</Btn><Btn small onClick={() => setCoins('PAY')}>Pay</Btn><Btn small onClick={() => setCoins('CONVERT')}>Convert</Btn>
          <Btn small kind="muted" title="Everything into the fewest coins (no electrum)" onClick={() => save(s.setPurse(tidyCoins(char.currency)))}>Tidy</Btn></div>
        <Muted>Pay spends small coins first and gives change.</Muted></div>
      <div className="stack"><Attuned /></div>
    </div>
    <div className="row nowrap" style={{ alignItems: 'flex-end' }}><div className="grow"><Section title="Inventory" right={`${s.carrying} / ${s.capacity} lb`} /></div><Btn kind="filled" onClick={() => setAdding(true)}>Add item</Btn></div>
    {s.items.length === 0 && <Muted>Nothing carried yet.</Muted>}
    <div className="cards wide">{s.items.map(i => <Panel key={i.id}><div className="row nowrap" style={{ alignItems: 'flex-start' }}>
      <Checkbox size="small" checked={i.equipped} slotProps={{ input: { 'aria-label': 'Equip ' + i.name } }} onChange={e => (e.target.checked && !i.proficient ? setWarn(i) : save(s.equip(i.id, e.target.checked)))} />
      <div className="grow stack tight">
        <button type="button" onClick={() => setOpen(i.id)} style={{ background: 'none', border: 0, padding: 0, color: 'inherit', textAlign: 'left', cursor: 'pointer' }}><Title book={i.book}>{i.name}</Title><span className="tiny muted">{i.info || 'Details'}</span></button>
        <div className="row" style={{ gap: 6 }}><Small kind="plain" aria-label={'One less ' + i.name} disabled={i.qty <= 1} onClick={() => save(s.setQuantity(i.id, i.qty - 1))}>−</Small><b style={{ minWidth: 24, textAlign: 'center' }}>{i.qty}</b>
          <Small kind="plain" aria-label={'One more ' + i.name} onClick={() => save(s.setQuantity(i.id, i.qty + 1))}>+</Small></div>
        <Charges item={i} />
        {!i.proficient && <span className="tiny bad">Not proficient</span>}
        {i.attunement && <div className="row"><Small kind={i.attuned ? 'red' : 'plain'} disabled={!i.attuned && s.attunedCount >= constants.maxAttuned} onClick={() => save(s.attune(i.id, !i.attuned))}>
          {i.attuned ? 'Attuned · end' : s.attunedCount >= constants.maxAttuned ? `Attune (${constants.maxAttuned} already)` : 'Attune'}</Small>{!i.attuned && i.gives.length > 0 && <span className="tiny muted">bonus only when attuned</span>}</div>}
      </div>
      <Small kind="danger" aria-label={'Remove ' + i.name} onClick={() => save(s.removeItem(i.id))}>×</Small>
    </div></Panel>)}</div>
    <Muted>Tick the box for equipped items (armour sets your AC; magic item bonuses count when equipped and attuned). Click a name for its details. Weight includes {s.coinWeight} lb of coins. Capacity is 15 × Strength.</Muted>
    {coins && <CoinDialog kind={coins} onClose={() => setCoins(null)} />}
    {adding && <AddItem onClose={() => setAdding(false)} />}
    {item && <ItemDialog key={item.id} item={item} onClose={() => setOpen(null)} />}
    {warn && <Ask title={`Not proficient with ${warn.name}`} confirm="Equip anyway" onClose={() => setWarn(null)} onConfirm={() => { save(s.equip(warn.id, true)); setWarn(null) }}>
      {warn.armorType ? `Without training in ${warn.armorType} armour you have Disadvantage on every D20 Test that uses Strength or Dexterity, and you can't cast spells.`
        : `You don't add your Proficiency Bonus to attack rolls with this weapon (${warn.weaponType} weapon).`}</Ask>}
  </div>
}

function Charges({ item: i }) {
  const { s, save } = useSheet()
  const u = i.uses
  if (!u) return null
  return <div><div className="row" style={{ gap: 6 }}>{u.max <= 10 && <Gems left={u.left} max={u.max} />}<span className="small">{u.left} / {u.max} {u.max === 1 ? 'use' : 'charges'}</span>
    <Small disabled={u.left === 0} onClick={() => save(s.spendCharges(i.id, 1))}>{u.left === 0 ? 'Used up' : 'Use'}</Small><Small kind="plain" disabled={u.left >= u.max} onClick={() => save(s.spendCharges(i.id, -1))}>Undo</Small></div>
    <span className="tiny muted">{u.text}</span></div>
}

/** The attunement slots and what is in them. */
export function Attuned() {
  const { s, save } = useSheet()
  const [picking, setPicking] = useState(false)
  const [open, setOpen] = useState(null)
  const attuned = s.items.filter(i => i.attuned)
  const free = s.items.filter(i => !i.attuned).sort((a, b) => b.attunement - a.attunement)
  const item = attuned.find(i => i.id === open)
  return <div className="stack"><Section title="Attuned items" right={`${attuned.length} / ${constants.maxAttuned}`} />
    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, minmax(0, 1fr))', gap: 8 }}>{Array.from({ length: constants.maxAttuned }, (_, j) => attuned[j]).map((i, j) =>
      <Panel key={j} strong={!!i} className="center" onClick={() => (i ? setOpen(i.id) : setPicking(true))}><Gem full={!!i} /><div className={'small' + (i ? '' : ' muted')} style={{ overflowWrap: 'anywhere' }}>{i?.name ?? 'Empty'}</div>
        {i && <div className={'tiny ' + (i.equipped ? 'muted' : 'warn')}>{i.equipped ? i.rarity : 'not equipped'}</div>}</Panel>)}</div>
    {item && <Dlg title={item.name} onClose={() => setOpen(null)} actions={<><Btn kind="danger" onClick={() => { save(s.attune(item.id, false)); setOpen(null) }}>End attunement</Btn><Btn kind="filled" onClick={() => setOpen(null)}>Close</Btn></>}>
      {!item.equipped && <p className="small warn">Not equipped: its bonuses don't count now.</p>}
      {item.gives.length > 0 && <p className="strong">Counted by the app: {item.gives.join(' · ')}</p>}<Charges item={item} /><Rules className="rules small" text={item.text || 'No description in the rules data.'} /></Dlg>}
    {picking && <Dlg title="Attune to an item" onClose={() => setPicking(false)} actions={<Btn onClick={() => setPicking(false)}>Cancel</Btn>}>
      <Muted>{free.length ? 'Takes a short rest with the item. Items marked * need attunement.' : 'Nothing else in your inventory. Add the item first.'}</Muted>
      {free.map(i => <Choice key={i.id} title={i.name + (i.attunement ? ' *' : '')} onClick={() => { save(s.attune(i.id, true)); setPicking(false) }} />)}</Dlg>}
  </div>
}

function CoinDialog({ kind, onClose }) {
  const { s, char, save } = useSheet()
  const [amount, setAmount] = useState('')
  const [coin, setCoin] = useState('gp')
  const [to, setTo] = useState('sp')
  const n = Number(amount) || 0
  const w = char.currency
  const next = n > 0 ? { GAIN: () => gainCoins(w, n, coin), PAY: () => payIn(w, n, coin), CONVERT: () => convertCoins(w, coin, to, n) }[kind]() : null
  const coins = constants.coins.map(c => [c.key, `${c.name} (${c.key})`])
  return <Ask title={{ GAIN: 'Gain coins', PAY: 'Pay', CONVERT: 'Convert coins' }[kind]} confirm="Confirm" disabled={!next} onClose={onClose} onConfirm={() => { save(s.setPurse(next)); onClose() }}>
    <Num label={kind === 'CONVERT' ? 'How many coins to convert' : 'Amount'} autoFocus value={amount} onChange={setAmount} />
    <Select label={kind === 'CONVERT' ? 'From' : 'Coin'} value={coin} options={coins} onChange={setCoin} />
    {kind === 'CONVERT' && <Select label="To" value={to} options={coins} onChange={setTo} />}
    {n > 0 && (next ? <Muted>You will have: {walletText(next)}</Muted> : <p className="small bad">{kind === 'CONVERT' ? 'Not possible: you need enough coins, and the result must be at least one whole coin.' : 'Not enough money.'}</p>)}
  </Ask>
}

/** Search the premade items (fills in the weight and can pay the price), or type your own. */
function AddItem({ onClose }) {
  const { s, char, book, save } = useSheet()
  const { newId } = useApp()
  const [name, setName] = useState('')
  const [qty, setQty] = useState('1')
  const [weight, setWeight] = useState('')
  const [buy, setBuy] = useState(false)
  const picked = name.trim() ? book.itemCalled(name) : null
  const found = name.trim() && !picked ? book.findItems(name) : []
  const n = Math.max(1, Number(qty) || 1)
  const price = picked?.cp ? picked.cp * n : 0
  const after = price > 0 ? payCoins(char.currency, price) : null
  return <Ask title="Add item" confirm="Add" disabled={!name.trim()} onClose={onClose} onConfirm={() => { save(s.addItem(newId(), name.trim(), n, Number(weight) || 0, buy ? after : null)); onClose() }}>
    <Text label="Name (type to search the item list)" autoFocus value={name} onChange={t => { setName(t); setBuy(false) }} />
    {found.map(e => <Panel key={e.name} onClick={() => { setName(e.name); setWeight(String(e.weight)) }}><Title book={e.book}>{e.name}</Title><span className="tiny muted">{e.info}</span></Panel>)}
    {name.trim() && !picked && found.length === 0 && <Muted>No premade item with that name: it will be added as a custom item.</Muted>}
    {picked && <><Muted>{picked.info}</Muted><Rules className="rules small clamp" text={picked.text} /></>}
    <div className="row nowrap"><Num label="Quantity" value={qty} onChange={setQty} /><Num decimal label="Weight each (lb)" value={weight} onChange={setWeight} /></div>
    {price > 0 && (after ? <Check on={buy} onChange={setBuy}>Pay {gpText(price)} from your purse</Check> : <Muted>Costs {gpText(price)}: not enough money</Muted>)}
  </Ask>
}

/** What an item does, its charges, its worth and whether it is a spellcasting focus. */
function ItemDialog({ item: i, onClose }) {
  const { s, save } = useSheet()
  const [edit, setEdit] = useState(null)
  const set = patch => setEdit({ ...edit, ...patch })
  const max = Number(edit?.max) || 0
  const badDice = edit?.regain.trim() && !/^(\d+|\d*d\d+(\s*[+-]\s*\d+)?)$/.test(edit.regain.trim())
  const keep = () => { save(s.changeItem(i.id, max, edit.reset, edit.regain, edit.worth === '' ? null : Number(edit.worth), edit.focus)); onClose() }
  return <Dlg title={i.name} onClose={onClose} actions={edit ? <><Btn onClick={() => setEdit(null)}>Cancel</Btn><Btn kind="filled" disabled={!!badDice} onClick={keep}>Save</Btn></> : <Btn kind="filled" onClick={onClose}>Close</Btn>}>
    {i.gives.length > 0 && <div><p className="strong">Counted by the app: {i.gives.join(' · ')}</p>
      {!i.equipped ? <p className="small warn">Not equipped: this doesn't count now.</p> : i.attunement && !i.attuned && <p className="small warn">Not attuned: this doesn't count now.</p>}</div>}
    {i.info && <Muted>{i.info}</Muted>}<Rules text={i.text} />
    {!edit ? <><Charges item={i} /><div><Small kind="plain" onClick={() => setEdit({ max: String(i.uses?.max ?? ''), reset: i.uses?.reset ?? 'long', regain: i.uses?.regain ?? '', worth: String(i.worth ?? ''), focus: i.isFocus })}>Change charges, worth or focus</Small></div></> : <>
      <Section title="Charges" /><Muted>Leave the number empty for an item without charges.</Muted>
      <Num label="Charges or uses" max={3} value={edit.max} onChange={v => set({ max: v })} />
      {max > 0 && <><Segments options={[['long', 'Long rest (dawn)'], ['short', 'Short rest'], ['none', 'Never']]} value={edit.reset} onChange={reset => set({ reset })} />
        {edit.reset !== 'none' && <Text label="Comes back (empty = all)" hint="1d6+1" value={edit.regain} onChange={t => set({ regain: t.slice(0, 12) })} />}
        {badDice && <Problem>Write it like 1d6 + 1, or a number.</Problem>}</>}
      <Section title="Worth and use" />
      <Num decimal label="Worth of one (gp)" max={9} value={edit.worth} onChange={worth => set({ worth })} /><Muted>Used to see if it will do as a spell component with a price.</Muted>
      <SwitchRow title="Works as a spellcasting focus" on={edit.focus} onChange={focus => set({ focus })} /></>}
  </Dlg>
}

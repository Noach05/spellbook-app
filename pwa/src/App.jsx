import { useEffect, useState } from 'react'
import { COINS, COIN_CP, COIN_NAME, totalCp, fmtGp, gain, pay, convert, consolidate, coinWeightLb, itemsWeightLb, carryCapacityLb, normalizeChar } from './logic.js'
import { backendApi, browserApi } from './api.js'
import { ThemeProvider, createTheme, CssBaseline, Container, AppBar, Toolbar, Typography, Tabs, Tab, Button, Stack, Paper, Chip, TextField,
  MenuItem, LinearProgress, Dialog, DialogTitle, DialogContent, DialogActions, Box, Checkbox, FormControlLabel, Alert, ToggleButton, ToggleButtonGroup } from '@mui/material'

const COND = { fontFamily: '"Roboto Condensed", sans-serif' }
const head = { ...COND, textTransform: 'uppercase', letterSpacing: 1 }
// Look: D&D Beyond-style charcoal panels, red accent, condensed uppercase headings; Figma layout kept.
const theme = createTheme({
  palette: { mode: 'dark', primary: { main: '#d9482b' }, background: { default: '#181818', paper: '#242424' } },
  typography: { fontFamily: 'Poppins, sans-serif', h4: head, h5: head, h6: head, subtitle2: head, overline: head },
  shape: { borderRadius: 8 },
  components: {
    MuiButton: { styleOverrides: { root: { textTransform: 'none' } } },
    MuiPaper: { styleOverrides: { root: { backgroundImage: 'none', border: '1px solid #3d3d3d' } } },
    MuiTab: { styleOverrides: { root: { ...head, fontWeight: 700 } } },
  },
})
const NO_BACKEND = import.meta.env.MODE === 'pages'
const api = NO_BACKEND ? browserApi(localStorage, import.meta.env.BASE_URL + 'rules.json') : backendApi()
const AB = ['str', 'dex', 'con', 'int', 'wis', 'cha']
const AB_NAME = { str: 'Strength', dex: 'Dexterity', con: 'Constitution', int: 'Intelligence', wis: 'Wisdom', cha: 'Charisma' }
const STD = [15, 14, 13, 12, 10, 8]
const mod = s => Math.floor((s - 10) / 2)
const sg = n => (n >= 0 ? '+' : '') + n
const prof = lvl => 2 + Math.floor((lvl - 1) / 4)
const roll4d6 = () => { const r = [0, 0, 0, 0].map(() => 1 + Math.floor(Math.random() * 6)).sort((a, b) => a - b); return r[1] + r[2] + r[3] }
const classOf = (R, c) => R['classes/' + (c.class || 'wizard')]
const spellsOf = (R, W) => Object.keys(R).filter(k => k.startsWith('spells/level-')).flatMap(k => R[k]).filter(s => s.classes.includes(W.name))
const classIds = R => Object.keys(R).filter(k => k.startsWith('classes/')).map(k => k.slice(8))
const lvlName = l => (l === 0 ? 'Cantrips' : 'Level ' + l)

const Section = ({ children, right }) => <Stack direction="row" alignItems="center" spacing={1} sx={{ mt: 1 }}>
  <Typography variant="subtitle2" sx={{ color: 'primary.main', fontWeight: 700 }}>{children}</Typography>
  <Box sx={{ flex: 1, borderBottom: '1px solid #4a4a4a' }} />{right && <Typography variant="caption" color="text.secondary">{right}</Typography>}</Stack>

export default function App() {
  const [R, setR] = useState(null), [failed, setFailed] = useState(false), [chars, setChars] = useState([])
  const [cur, setCur] = useState(null), [view, setView] = useState('list'), [goal, setGoal] = useState(0)
  useEffect(() => { api.rules().then(setR).catch(() => setFailed(true)); api.characters().then(cs => setChars(cs.map(normalizeChar))).catch(() => setFailed(true)) }, [])
  const save = c => api.save(c)
    .then(() => { setCur(c); setChars(cs => [...cs.filter(x => x.id !== c.id), c]) })
  const finishLevel = async c => { await save(c); setView(c.level < goal ? 'levelup' : 'sheet') }
  const remove = id => api.remove(id).then(() => { setChars(cs => cs.filter(c => c.id !== id)); if (cur?.id === id) setCur(null) })
  const home = R && cur && view !== 'list'
  return <ThemeProvider theme={theme}><CssBaseline />
    <Container maxWidth="xs" disableGutters sx={{ minHeight: '100vh', bgcolor: 'background.default' }}>
      <AppBar position="static" color="default" elevation={0} sx={{ borderBottom: '3px solid', borderColor: 'primary.main', bgcolor: '#111' }}>
        <Toolbar sx={{ flexDirection: 'column', alignItems: 'flex-start', py: 1 }}>
          <Typography variant="h6" sx={{ cursor: 'pointer' }} onClick={() => setView('list')}>{home ? cur.name || 'New character' : 'Spellbook'}</Typography>
          <Typography variant="caption" color="text.secondary">{home ? `${cur.race} ${classOf(R, cur)?.name} ${cur.level}${cur.subclass ? ' (' + cur.subclass + ')' : ''}${cur.background ? ' · ' + cur.background : ''}` : 'Characters'}</Typography>
        </Toolbar></AppBar>
      {!R ? <Alert severity={failed ? 'error' : 'info'} sx={{ m: 2 }}>{!failed ? 'Loading rules…' : NO_BACKEND ? 'The rules could not be loaded. Check your connection and reload the page.' : 'The rules could not be loaded. Is the backend running on :8080?'}</Alert> : <>
        {view === 'list' && <List chars={chars} R={R} onOpen={c => { setCur(c); setView('sheet') }} onNew={() => setView('create')} onDelete={remove} />}
        {view === 'create' && <Create R={R} onStart={(c, lvl) => { setCur(c); setGoal(lvl); setView('levelup') }} />}
        {view === 'levelup' && <LevelUp key={cur.level} R={R} char={cur} onDone={finishLevel} />}
        {view === 'sheet' && <Sheet R={R} char={cur} onSave={save} onLevelUp={() => { setGoal(cur.level + 1); setView('levelup') }} />}</>}
    </Container></ThemeProvider>
}

function List({ chars, R, onOpen, onNew, onDelete }) {
  const [del, setDel] = useState(null)
  return <Stack spacing={1.5} p={2}>
    {chars.length === 0 && <Typography>No characters yet. Create your first one.</Typography>}
    {chars.map(c => <Stack key={c.id} direction="row" spacing={1}>
      <Button fullWidth variant="outlined" color="inherit" onClick={() => onOpen(c)}>{c.name} — {c.race} {classOf(R, c)?.name} {c.level}</Button>
      <Button color="error" variant="outlined" onClick={() => setDel(c)}>Delete</Button></Stack>)}
    <Button variant="contained" onClick={onNew}>New character</Button>
    {NO_BACKEND && <Typography variant="caption" color="text.secondary">Characters are saved in this browser only. Clearing the browser data deletes them.</Typography>}
    {(R._packs || []).filter(pk => pk.attribution).map(pk => <Typography key={pk.id} variant="caption" color="text.secondary">{pk.attribution}</Typography>)}
    <Dialog open={!!del} onClose={() => setDel(null)}><DialogTitle>Delete {del?.name}?</DialogTitle>
      <DialogContent><Typography variant="body2">This permanently removes the character and cannot be undone.</Typography></DialogContent>
      <DialogActions><Button onClick={() => setDel(null)}>Cancel</Button>
        <Button color="error" variant="contained" onClick={() => { onDelete(del.id); setDel(null) }}>Delete</Button></DialogActions></Dialog></Stack>
}

function Create({ R, onStart }) {
  const ids = classIds(R), BG = R.backgrounds
  const [name, setName] = useState(''), [race, setRace] = useState(R.races[0].name), [lvl, setLvl] = useState(1), [cls, setCls] = useState(ids[0])
  const [method, setMethod] = useState('array'), [pool, setPool] = useState(STD)
  const [as, setAs] = useState({ str: 5, dex: 1, con: 2, int: 0, wis: 3, cha: 4 })
  const [bgI, setBgI] = useState(0), bg = BG[bgI], [bm, setBm] = useState('two'), [p2, setP2] = useState(BG[0].abilities[0]), [p1, setP1] = useState(BG[0].abilities[1])
  const setM = m => { if (!m) return; setMethod(m); setAs({ str: 0, dex: 1, con: 2, int: 3, wis: 4, cha: 5 })
    setPool(m === 'array' ? STD : m === 'roll' ? Array.from({ length: 6 }, roll4d6) : [10, 10, 10, 10, 10, 10]) }
  const pickBg = i => { setBgI(i); setP2(BG[i].abilities[0]); setP1(BG[i].abilities[1]) }
  // Picking a value another ability already holds swaps the two abilities' values (duplicate rolls are matched by value)
  const assign = (k, v) => {
    const i = pool.findIndex((x, j) => x === v && j !== as[k]), o = AB.find(x => x !== k && as[x] === i)
    if (i < 0 || !o) return
    setAs({ ...as, [k]: i, [o]: as[k] })
  }
  const bonus = bm === 'two' ? { [p2]: 2, [p1]: 1 } : Object.fromEntries(bg.abilities.map(k => [k, 1]))
  const ok = name && new Set(Object.values(as)).size === 6 && pool.every(v => v >= 3 && v <= 20) && (bm === 'three' || p1 !== p2)
  const ab = Object.fromEntries(AB.map(k => [k, Math.min(20, pool[as[k]] + (bonus[k] || 0))]))
  return <Stack spacing={2} p={2}>
    <Typography variant="h6">New character</Typography>
    <TextField label="Character name" value={name} onChange={e => setName(e.target.value)} />
    <TextField select label="Class" value={cls} onChange={e => setCls(e.target.value)}>{ids.map(i => <MenuItem key={i} value={i}>{R['classes/' + i].name}</MenuItem>)}</TextField>
    <TextField select label="Race" value={race} onChange={e => setRace(e.target.value)}>{R.races.map(r => <MenuItem key={r.name} value={r.name}>{r.name}</MenuItem>)}</TextField>
    <Stack direction="row" spacing={1}>{[1, 3].map(l => <Button key={l} fullWidth variant={lvl === l ? 'contained' : 'outlined'} onClick={() => setLvl(l)}>Level {l}</Button>)}</Stack>
    <Section>Ability scores</Section>
    <ToggleButtonGroup exclusive fullWidth size="small" value={method} onChange={(_, m) => setM(m)}>
      <ToggleButton value="array">Standard array</ToggleButton><ToggleButton value="roll">Roll for me</ToggleButton><ToggleButton value="manual">My own rolls</ToggleButton></ToggleButtonGroup>
    {method === 'roll' && <Stack direction="row" alignItems="center" spacing={1}><Typography variant="body2">4d6 drop lowest: <b>{pool.join(', ')}</b></Typography>
      <Button size="small" onClick={() => setM('roll')}>Reroll</Button></Stack>}
    {method === 'manual' && <><Typography variant="body2" color="text.secondary">Enter the six totals you rolled at the table (3–20).</Typography>
      <Stack direction="row" spacing={1}>{pool.map((v, i) => <TextField key={i} size="small" type="number" value={v} inputProps={{ min: 3, max: 20 }}
        onChange={e => setPool(p => p.map((x, j) => (j === i ? +e.target.value : x)))} />)}</Stack></>}
    <Typography variant="body2" color="text.secondary">Assign values to abilities. Picking a value that is already used swaps the two.</Typography>
    {AB.map(k => <TextField key={k} select size="small" label={AB_NAME[k]} value={pool[as[k]]} onChange={e => assign(k, +e.target.value)}>
      {[...new Set(pool)].sort((a, b) => b - a).map(v => <MenuItem key={v} value={v}>{v}</MenuItem>)}</TextField>)}
    <Section>Background</Section>
    <TextField select label="Background" value={bgI} onChange={e => pickBg(+e.target.value)}>{BG.map((b, i) => <MenuItem key={b.name} value={i}>{b.name}</MenuItem>)}</TextField>
    <Typography variant="body2" color="text.secondary">Skills: {bg.skills.join(', ')} · Feat: {bg.feat}</Typography>
    <ToggleButtonGroup exclusive fullWidth size="small" value={bm} onChange={(_, m) => m && setBm(m)}><ToggleButton value="two">+2 / +1</ToggleButton><ToggleButton value="three">+1 / +1 / +1</ToggleButton></ToggleButtonGroup>
    {bm === 'two' && <Stack direction="row" spacing={1}>
      <TextField select fullWidth size="small" label="+2 to" value={p2} onChange={e => setP2(e.target.value)}>{bg.abilities.map(k => <MenuItem key={k} value={k}>{AB_NAME[k]}</MenuItem>)}</TextField>
      <TextField select fullWidth size="small" label="+1 to" value={p1} error={p1 === p2} onChange={e => setP1(e.target.value)}>{bg.abilities.map(k => <MenuItem key={k} value={k}>{AB_NAME[k]}</MenuItem>)}</TextField></Stack>}
    {bm === 'three' && <Typography variant="body2" color="text.secondary">+1 to {bg.abilities.map(k => AB_NAME[k]).join(', ')}</Typography>}
    <Typography variant="body2">Final: {AB.map(k => `${k.toUpperCase()} ${ab[k]}`).join(' · ')}</Typography>
    <Button variant="contained" disabled={!ok} onClick={() => onStart(normalizeChar({ id: crypto.randomUUID(), name, race, class: cls, background: bg.name, level: 0, abilities: ab, hp: { max: 0, current: 0 },
      subclass: null, feats: [bg.feat], skills: [...bg.skills], expertise: [], cantrips: [], spellbook: [], prepared: [], slotsUsed: [], featureUses: {} }), lvl)}>Continue</Button></Stack>
}

function LevelUp({ R, char, onDone }) {
  const W = classOf(R, char), lvl = char.level + 1, all = spellsOf(R, W), conM = mod(char.abilities.con)
  const [d, setD] = useState({ roll: null, own: '', feat: null, asi: null, subclass: null, grant: [], cls: [], rsk: [], exp: [], rfeat: [], fsk: [], cantrips: [], spells: [] })
  const gainC = (W.cantrips[lvl] || 0) - (W.cantrips[lvl - 1] || 0), gainS = W.spellbookGain?.[lvl] || 0, maxSL = W.slots[lvl].length
  const feat = R.feats.find(f => f.name === d.feat), sub = d.subclass || char.subclass
  const auto = [...(W.features[lvl] || []), ...(sub ? W.subclasses[sub]?.features[lvl] || [] : [])]
  // Savant-style subclass grant: `initial` free spellbook spells when the feature is gained, then `perNewSlotLevel`
  // each time a new spell slot level is reached (levels 5, 7, 9...). Spell level is capped by the highest slot level.
  const gEntry = sub ? Object.entries(W.subclasses[sub].features).filter(([l]) => +l <= lvl).find(([, fs]) => fs.some(f => f.grant)) : null
  const gFeat = gEntry?.[1].find(f => f.grant), gr = gFeat?.grant
  const newSlotLvl = maxSL > (W.slots[lvl - 1]?.length || 0)
  const grantItems = gr ? all.filter(s => s.school === gr.school && s.level > 0 && s.level <= maxSL && !char.spellbook.includes(s.name)) : []
  const grantCount = gr ? Math.min(+gEntry[0] === lvl ? gr.initial : newSlotLvl ? gr.perNewSlotLevel : 0, grantItems.length) : 0
  const cs = char.skills || [], owned = [...cs, ...d.cls, ...d.rsk, ...d.fsk], ch = auto.find(f => f.choice)?.choice
  const traits = R.races.find(r => r.name === char.race)?.traits || [], rf = traits.find(t => t.featGrant), rfc = rf?.featGrant
  const hpBonus = traits.reduce((t, x) => t + (x.hpPerLevel || 0), 0)   // e.g. Dwarven Toughness
  const fsc = lvl === 1 ? [...char.feats, ...d.rfeat].map(n => R.feats.find(f => f.name === n)).filter(f => f?.choice?.type === 'skills').reduce((t, f) => t + f.choice.count, 0) : 0
  const rg = (R.races.find(r => r.name === char.race)?.traits || []).find(t => t.skillGrant), rgc = rg?.skillGrant, skAll = R.skills.map(s => s.name)
  const steps = ['hp', lvl === 1 && rfc && 'racefeat', lvl === 1 && (W.skillChoices || fsc > 0) && 'skills', W.asiLevels.includes(lvl) && 'feat', ch && 'expertise', lvl === W.subclassLevel && 'subclass', grantCount > 0 && 'grant', (gainC || gainS) && 'spells', 'summary'].filter(Boolean)
  const [i, setI] = useState(0), step = steps[i]
  const hpGain = (lvl === 1 ? W.hitDie + conM : Math.max(1, (d.roll ?? 0) + conM)) + hpBonus
  const toggle = (k, n, lim) => setD(x => ({ ...x, [k]: x[k].includes(n) ? x[k].filter(y => y !== n) : x[k].length < lim ? [...x[k], n] : x[k] }))
  const can = { hp: lvl === 1 || d.roll != null, racefeat: d.rfeat.length === rfc?.count, skills: d.cls.length === (W.skillChoices?.count || 0) && d.rsk.length === (rgc?.count || 0) && d.fsk.length === fsc, expertise: d.exp.length === ch?.count, feat: d.feat && (!feat?.asi || d.asi), subclass: d.subclass, grant: d.grant.length === grantCount,
    // Ask only for spells that exist in the data (none above level 3 yet)
    spells: d.cantrips.length === Math.min(gainC, all.filter(s => s.level === 0 && !char.cantrips.includes(s.name)).length) &&
      d.spells.length === Math.min(gainS, all.filter(s => s.level > 0 && s.level <= maxSL && !char.spellbook.includes(s.name) && !d.grant.includes(s.name)).length), summary: true }[step]
  const apply = () => {
    const abilities = { ...char.abilities }
    if (feat?.asi) abilities[d.asi] = Math.min(20, abilities[d.asi] + 2)
    const retro = (mod(abilities.con) - conM) * lvl   // CON modifier rise applies to every level
    const gain = hpGain + retro
    onDone({ ...char, level: lvl, abilities, subclass: sub, skills: owned, expertise: [...(char.expertise || []), ...d.exp], feats: [...char.feats, ...(d.feat ? [d.feat] : []), ...d.rfeat],
      hp: { max: char.hp.max + gain, current: char.hp.current + gain }, cantrips: [...char.cantrips, ...d.cantrips],
      spellbook: [...char.spellbook, ...d.grant, ...d.spells], slotsUsed: [] })
  }
  const on = (k, n) => d[k].includes(n)
  const simple = (names, k, lim) => <Stack spacing={1}>{names.map(n => <Button key={n} variant={on(k, n) ? 'contained' : 'outlined'} color={on(k, n) ? 'primary' : 'inherit'} onClick={() => toggle(k, n, lim)}>{n}</Button>)}</Stack>
  const pick = (items, k, lim) => [...new Set(items.map(s => s.level))].sort().map(l => <Stack key={l} spacing={1}>
    <Section>{lvlName(l)}</Section>{items.filter(s => s.level === l).map(s => <Button key={s.name} variant={on(k, s.name) ? 'contained' : 'outlined'} color={on(k, s.name) ? 'primary' : 'inherit'}
      onClick={() => toggle(k, s.name, lim)} sx={{ justifyContent: 'space-between' }}>{s.name}<Typography variant="caption">{s.school} · {s.range}</Typography></Button>)}</Stack>)
  const card = (t, b) => <Paper key={t + b} sx={{ p: 1.5 }}><Typography fontWeight={600}>{t}</Typography><Typography variant="body2" color="text.secondary">{b}</Typography></Paper>
  return <Box>
    <LinearProgress variant="determinate" value={((i + 1) / steps.length) * 100} />
    <Stack spacing={2} p={2}>
      <Typography variant="h5">Level {lvl - 1} → {lvl}</Typography>
      {step === 'hp' && (lvl === 1 ? <Typography>Level 1 takes the maximum: {W.hitDie} + CON {sg(conM)} = <b>{hpGain} HP</b>.</Typography> : <>
        <Typography variant="body2" color="text.secondary">Hit die d{W.hitDie}. Your CON modifier ({sg(conM)}) is added to the roll.</Typography>
        <Stack direction="row" spacing={1}>
          <Button variant="outlined" onClick={() => setD({ ...d, own: '', roll: 1 + Math.floor(Math.random() * W.hitDie) })}>Roll for me</Button>
          <Button variant="outlined" onClick={() => setD({ ...d, own: '', roll: W.hitDie / 2 + 1 })}>Average ({W.hitDie / 2 + 1})</Button></Stack>
        <TextField size="small" type="number" label={`I rolled it myself (1–${W.hitDie})`} value={d.own} inputProps={{ min: 1, max: W.hitDie }}
          onChange={e => { const v = +e.target.value; setD({ ...d, own: e.target.value, roll: v >= 1 && v <= W.hitDie ? v : null }) }} />
        {d.roll != null && <Typography>Roll {d.roll} {sg(conM)} CON = <b>+{hpGain} HP</b></Typography>}</>)}
      {step === 'racefeat' && <><Typography>{rf.name}: choose an origin feat ({d.rfeat.length}/{rfc.count}).</Typography>
        {R.feats.filter(f => f.origin && !char.feats.includes(f.name)).map(f => <Button key={f.name} variant={on('rfeat', f.name) ? 'contained' : 'outlined'} color={on('rfeat', f.name) ? 'primary' : 'inherit'}
          onClick={() => toggle('rfeat', f.name, rfc.count)} sx={{ flexDirection: 'column', alignItems: 'flex-start' }}>{f.name}<Typography variant="caption">{f.text}</Typography></Button>)}</>}
      {step === 'skills' && <>
        {W.skillChoices && <><Typography>Choose {W.skillChoices.count} class skills: {d.cls.length}/{W.skillChoices.count}</Typography>
          {simple(W.skillChoices.from.filter(n => !cs.includes(n) && !d.rsk.includes(n) && !d.fsk.includes(n)), 'cls', W.skillChoices.count)}</>}
        {rgc && <><Typography>{rg.name}: choose {rgc.count} skill(s): {d.rsk.length}/{rgc.count}</Typography>
          {simple((rgc.from === 'any' ? skAll : rgc.from).filter(n => !cs.includes(n) && !d.cls.includes(n) && !d.fsk.includes(n)), 'rsk', rgc.count)}</>}
        {fsc > 0 && <><Typography>Skilled feat: choose {fsc} skills: {d.fsk.length}/{fsc}</Typography>
          {simple(skAll.filter(n => !cs.includes(n) && !d.cls.includes(n) && !d.rsk.includes(n)), 'fsk', fsc)}</>}</>}
      {step === 'expertise' && <><Typography>{auto.find(f => f.choice).name}: choose {ch.count} skill(s) for Expertise (double proficiency): {d.exp.length}/{ch.count}</Typography>
        {simple(ch.from.filter(n => owned.includes(n) && !(char.expertise || []).includes(n)), 'exp', ch.count)}</>}
      {step === 'feat' && <><Typography>Choose a feat.</Typography>
        {R.feats.filter(f => (f.origin || f.minLevel <= lvl) && (f.repeatable || !char.feats.includes(f.name))).map(f => <Button key={f.name} variant={d.feat === f.name ? 'contained' : 'outlined'} color={d.feat === f.name ? 'primary' : 'inherit'}
          onClick={() => setD({ ...d, feat: f.name, asi: null })} sx={{ flexDirection: 'column', alignItems: 'flex-start' }}>{f.name}<Typography variant="caption">{f.text}</Typography></Button>)}
        {feat?.asi && <TextField select label="+2 to…" value={d.asi || ''} onChange={e => setD({ ...d, asi: e.target.value })}>{AB.map(k => <MenuItem key={k} value={k}>{AB_NAME[k]}</MenuItem>)}</TextField>}</>}
      {step === 'subclass' && <><Typography>Choose your subclass.</Typography>
        {Object.entries(W.subclasses).map(([k, sc]) => <Button key={k} variant={d.subclass === k ? 'contained' : 'outlined'} color={d.subclass === k ? 'primary' : 'inherit'} onClick={() => setD({ ...d, subclass: k })}>{sc.name}</Button>)}</>}
      {step === 'grant' && <><Typography>{gFeat.name}: add {grantCount} {gr.school} spell(s) of level {maxSL} or lower to your spellbook for free ({d.grant.length}/{grantCount}).</Typography>{pick(grantItems, 'grant', grantCount)}</>}
      {step === 'spells' && <>
        {gainC > 0 && <><Typography>Cantrips: {d.cantrips.length}/{gainC}</Typography>{pick(all.filter(s => s.level === 0 && !char.cantrips.includes(s.name)), 'cantrips', gainC)}</>}
        {gainS > 0 && <><Typography>Spellbook (up to level {maxSL}): {d.spells.length}/{gainS}</Typography>{pick(all.filter(s => s.level > 0 && s.level <= maxSL && !char.spellbook.includes(s.name) && !d.grant.includes(s.name)), 'spells', gainS)}</>}</>}
      {step === 'summary' && <Stack spacing={1}>
        {card('Hit points', `+${hpGain} (${lvl === 1 ? 'max die' : 'roll ' + d.roll}, CON ${sg(conM)})${feat?.asi && d.asi === 'con' ? ' plus retroactive CON bonus' : ''}${hpBonus ? ', racial +' + hpBonus : ''}`)}
        {auto.map(f => card(f.name + ' (automatic)', f.text))}
        {card('Spell slots', W.slots[lvl].map((n, j) => `L${j + 1}: ${n}`).join('  '))}
        {W.prepared && card('Prepared spells', `You can prepare ${W.prepared[lvl]}. Do this on the Spells tab.`)}
        {d.rfeat.length > 0 && card('Origin feat', d.rfeat.join(', '))}
        {d.cls.length + d.rsk.length + d.fsk.length > 0 && card('New skill proficiencies', [...d.cls, ...d.rsk, ...d.fsk].join(', '))}{d.exp.length > 0 && card('Expertise', d.exp.join(', '))}
        {d.subclass && card('Subclass', d.subclass)}{d.feat && card('Feat', d.feat + (d.asi ? ` (+2 ${AB_NAME[d.asi]})` : ''))}
        {d.cantrips.length > 0 && card('New cantrips', d.cantrips.join(', '))}
        {d.grant.length > 0 && card('Free spellbook spells', d.grant.join(', '))}{d.spells.length > 0 && card('New spellbook spells', d.spells.join(', '))}</Stack>}
      <Stack direction="row" spacing={1}>
        {i > 0 && <Button onClick={() => setI(i - 1)}>Back</Button>}
        {step === 'summary' ? <Button variant="contained" onClick={apply}>Confirm level {lvl}</Button> : <Button variant="contained" disabled={!can} onClick={() => setI(i + 1)}>Next</Button>}</Stack>
    </Stack></Box>
}

function Sheet({ R, char, onSave, onLevelUp }) {
  const [tab, setTab] = useState(0), [cast, setCast] = useState(null), [lvl, setLvl] = useState(1), [prep, setPrep] = useState(false), [draft, setDraft] = useState([])
  const [arc, setArc] = useState(null), [learn, setLearn] = useState(false), [ls, setLs] = useState(null)
  const W = classOf(R, char), A = char.abilities, all = spellsOf(R, W)
  const race = R.races.find(r => r.name === char.race), sub = char.subclass && W.subclasses[char.subclass]
  const slots = W.slots[char.level] || [], used = char.slotsUsed || [], prepared = char.prepared || [], limit = W.prepared?.[char.level] || 0
  const left = j => slots[j] - (used[j] || 0), spent = slots.map((_, j) => used[j] || 0), sa = mod(A[W.spellAbility])
  const upTo = src => Object.entries(src).filter(([l]) => +l <= char.level).flatMap(([, f]) => f)
  const abilities = [...(race ? race.traits.map(t => ({ ...t, src: char.race })) : []), ...upTo(W.features).map(x => ({ ...x, src: W.name })),
    ...(sub ? upTo(sub.features).map(x => ({ ...x, src: sub.name })) : []), ...char.feats.map(f => ({ name: f, text: R.feats.find(x => x.name === f)?.text, src: 'Feat' }))]
  const hp = n => onSave({ ...char, hp: { ...char.hp, current: Math.max(0, Math.min(char.hp.max, char.hp.current + n)) } })
  const openCast = s => { setCast(s); setLvl(slots.findIndex((_, j) => j + 1 >= s.level && left(j) > 0) + 1 || 1) }
  const levels = cast ? slots.map((_, j) => j + 1).filter(l => l >= cast.level && left(l - 1) > 0) : []
  const doCast = ritual => {
    if (cast.level > 0 && !ritual) { const u = [...spent]; u[lvl - 1]++; onSave({ ...char, slotsUsed: u }) }
    setCast(null)
  }
  const adjust = (j, d) => { const u = [...spent]; u[j] += d; onSave({ ...char, slotsUsed: u }) }
  // Arcane Recovery: combined slot level <= ceil(level/2), no slot above 5th
  const budget = Math.ceil(char.level / 2), recTotal = (arc || []).reduce((t, n, j) => t + n * (j + 1), 0)
  const canRec = j => j + 1 <= 5 && arc[j] < spent[j] && recTotal + j + 1 <= budget
  const byName = n => all.find(s => s.name === n)
  const pb = prof(char.level), skills = char.skills || [], exp = char.expertise || []
  const mark = n => (exp.includes(n) ? '◉' : skills.includes(n) ? '●' : '○')
  const bonusOf = (k, p) => mod(A[k]) + pb * p
  const halved = s => !!sub && upTo(sub.features).some(f => f.grant?.school === s.school)
  const cost = s => ({ hours: (2 * s.level) / (halved(s) ? 2 : 1), gp: (50 * s.level) / (halved(s) ? 2 : 1) })
  const learnable = all.filter(s => s.level > 0 && s.level <= slots.length && !char.spellbook.includes(s.name))
  const spell = s => <Paper key={s.name} sx={{ p: 1.5, cursor: 'pointer' }} onClick={() => openCast(s)}>
    <Stack direction="row" justifyContent="space-between"><Typography fontWeight={600}>{s.name}</Typography>
      <Typography variant="caption" color="text.secondary">{s.time} · {s.range}</Typography></Stack>
    <Stack direction="row" spacing={0.5} mt={0.5}><Chip size="small" label={s.school} />
      {s.concentration && <Chip size="small" label="Conc." />}{s.ritual && <Chip size="small" label="Ritual" />}{s.pack && s.pack !== 'srd' && <Chip size="small" color="warning" variant="outlined" label="Expanded" />}</Stack></Paper>
  // Subclass spells (Domain Spells) are always prepared; classes without a spellbook prepare from their whole list
  const always = sub ? Object.entries(sub.spells || {}).filter(([l]) => +l <= char.level).flatMap(([, n]) => n) : []
  const preparable = (W.spellbook ? char.spellbook.map(byName).filter(Boolean) : all.filter(s => s.level > 0 && s.level <= slots.length)).filter(s => !always.includes(s.name))
  const anySpell = n => byName(n) || Object.entries(R).filter(([k]) => k.startsWith('spells/')).flatMap(([k, a]) => a.map(s => ({ level: +k.split('-')[1], ...s }))).find(s => s.name === n)
  const known = [...new Set([...char.cantrips, ...prepared, ...always])].map(anySpell).filter(Boolean)
  return <Box>
    <Tabs value={tab} onChange={(_, v) => setTab(v)} variant="fullWidth">{['Stats', 'Abilities', 'Spells', 'Items'].map(t => <Tab key={t} label={t} />)}</Tabs>
    {tab === 0 && <Box>
      <Paper square sx={{ bgcolor: '#111', border: 0, borderRadius: '0 0 50% 50% / 0 0 60px 60px', py: 2, pb: 6, display: 'flex', justifyContent: 'space-around', textAlign: 'center' }}>
        {[['Armour class', 10 + mod(A.dex)], ['Hit points', `${char.hp.current}/${char.hp.max}`], ['Initiative', sg(mod(A.dex))]].map(([l, v]) =>
          <Box key={l}><Typography variant="overline" color="text.secondary">{l}</Typography><Typography variant="h5">{v}</Typography></Box>)}</Paper>
      <Stack direction="row" spacing={1} justifyContent="center" p={2}>
        <Button variant="outlined" onClick={() => hp(-1)}>−1 HP</Button><Button variant="outlined" onClick={() => hp(1)}>+1 HP</Button>
        <Button variant="outlined" onClick={() => onSave({ ...char, hp: { ...char.hp, current: char.hp.max }, slotsUsed: [], featureUses: {}, featureCounts: {}, hitDiceUsed: 0, deathSaves: {} })}>Long rest</Button></Stack>
      <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(3,1fr)', gap: 1.5, px: 2 }}>{AB.map(k => <Paper key={k} sx={{ p: 1, textAlign: 'center', border: '2px solid #4a4a4a' }}>
        <Typography variant="overline" sx={{ lineHeight: 1.6, display: 'block' }}>{AB_NAME[k]}</Typography><Typography variant="h4">{sg(mod(A[k]))}</Typography>
        <Chip size="small" label={A[k]} sx={{ mt: 0.5, bgcolor: '#111' }} /></Paper>)}</Box>
      <Stack spacing={0.5} px={2} pt={2}>
        <Section right={`Proficiency +${pb}`}>Saving throws</Section>
        {AB.map(k => { const p = W.saveProficiencies?.includes(k); return <Stack key={k} direction="row" justifyContent="space-between">
          <Typography variant="body2">{p ? '●' : '○'} {AB_NAME[k]}</Typography><Typography variant="body2" fontWeight={600}>{sg(bonusOf(k, p ? 1 : 0))}</Typography></Stack> })}
        <Section>Skills</Section>
        <Typography variant="caption" color="text.secondary">○ none · ● proficient · ◉ expertise</Typography>
        {R.skills.map(sk => <Stack key={sk.name} direction="row" justifyContent="space-between">
          <Typography variant="body2">{mark(sk.name)} {sk.name} <Typography component="span" variant="caption" color="text.secondary">{sk.ability.toUpperCase()}</Typography></Typography>
          <Typography variant="body2" fontWeight={600}>{sg(bonusOf(sk.ability, exp.includes(sk.name) ? 2 : skills.includes(sk.name) ? 1 : 0))}</Typography></Stack>)}</Stack>
      <Box p={2}>{char.level < W.maxLevel ? <Button fullWidth variant="contained" onClick={onLevelUp}>Level up</Button> : <Typography variant="caption">Prototype max level is {W.maxLevel}.</Typography>}</Box></Box>}
    {tab === 1 && <Stack spacing={1} p={2}>{abilities.map((a, j) => <Paper key={j} sx={{ p: 1.5 }}>
      <Typography fontWeight={600}>{a.name} <Typography component="span" variant="caption" color="text.secondary">{a.src}{a.uses ? ' · ' + a.uses : ''}</Typography></Typography>
      <Typography variant="body2" color="text.secondary">{a.text}</Typography>
      {a.action === 'arcaneRecovery' && <Button size="small" variant="outlined" sx={{ mt: 1 }} disabled={!!char.featureUses?.arcaneRecovery || spent.every(x => !x)}
        onClick={() => setArc(slots.map(() => 0))}>{char.featureUses?.arcaneRecovery ? 'Used (resets on long rest)' : 'Use (after a short rest)'}</Button>}</Paper>)}</Stack>}
    {tab === 2 && <Stack spacing={1} p={2}>
      <Paper sx={{ p: 1.5 }}>
        <Typography variant="subtitle2" gutterBottom>Spell slots</Typography>
        <Stack spacing={1}>{slots.map((n, j) => <Stack key={j} direction="row" alignItems="center" spacing={1}>
          <Typography variant="body2" sx={{ width: 58 }}>Level {j + 1}</Typography>
          <Stack direction="row" spacing={0.5} sx={{ flex: 1, minWidth: 0 }}>{Array.from({ length: n }, (_, x) => <Box key={x} sx={{ width: 14, height: 14, borderRadius: '50%',
            border: '2px solid', borderColor: 'primary.main', bgcolor: x < left(j) ? 'primary.main' : 'transparent' }} />)}</Stack>
          <Typography variant="body2" sx={{ width: 44, textAlign: 'right' }}>{left(j)} / {n}</Typography>
          <Button size="small" variant="outlined" disabled={left(j) <= 0} onClick={() => adjust(j, 1)}>Use</Button>
          <Button size="small" variant="outlined" color="inherit" disabled={left(j) >= n} onClick={() => adjust(j, -1)}>Undo</Button></Stack>)}</Stack>
        <Typography variant="caption" color="text.secondary" display="block" mt={1}>Filled dot = slot available. Casting uses a slot automatically. Long rest restores all.</Typography>
        <Typography variant="caption" color="text.secondary">Save DC {8 + prof(char.level) + sa} · Attack {sg(prof(char.level) + sa)}</Typography></Paper>
      <Button variant={prepared.length === limit ? 'outlined' : 'contained'} onClick={() => { setDraft(prepared); setPrep(true) }}>Prepared spells {prepared.length}/{limit}</Button>
      {W.spellbook && <Button variant="outlined" onClick={() => { setLs(null); setLearn(true) }}>Learn spell from scroll or book</Button>}
      {[...new Set(known.map(s => s.level))].sort().map(l => <Stack key={l} spacing={1}>
        <Section right={l > 0 ? `${left(l - 1)} / ${slots[l - 1]} slots` : null}>{lvlName(l)}</Section>{known.filter(s => s.level === l).map(spell)}</Stack>)}</Stack>}

    {tab === 3 && <Inventory char={char} onSave={onSave} />}

    <Dialog open={!!cast} onClose={() => setCast(null)} fullWidth maxWidth="xs">{cast && <>
      <DialogTitle>{cast.name}<Typography variant="body2" color="text.secondary">{cast.level ? `Level ${cast.level}` : 'Cantrip'} {cast.school}{cast.ritual ? ' (ritual)' : ''}</Typography></DialogTitle>
      <DialogContent><Typography variant="body2" color="text.secondary" gutterBottom>{cast.time} · {cast.range} · {cast.duration}{cast.components ? ' · ' + cast.components : ''}</Typography>
        <Typography variant="body2" sx={{ whiteSpace: 'pre-line' }}>{cast.text}</Typography>
        {cast.higher && <Typography variant="body2" mt={1}><b>Higher levels:</b> {cast.higher}</Typography>}
        {cast.level > 0 && <TextField select fullWidth size="small" label="Slot level" sx={{ mt: 2 }} value={levels.includes(lvl) ? lvl : ''} onChange={e => setLvl(+e.target.value)}>
          {levels.map(l => <MenuItem key={l} value={l}>Level {l} ({left(l - 1)} left)</MenuItem>)}</TextField>}</DialogContent>
      <DialogActions><Button onClick={() => setCast(null)}>Cancel</Button>
        {cast.ritual && <Button onClick={() => doCast(true)}>Cast as ritual</Button>}
        <Button variant="contained" disabled={cast.level > 0 && !levels.includes(lvl)} onClick={() => doCast(false)}>Cast</Button></DialogActions></>}</Dialog>

    <Dialog open={prep} onClose={() => setPrep(false)} fullWidth maxWidth="xs"><DialogTitle>Prepare spells ({draft.length}/{limit})</DialogTitle>
      <DialogContent>{preparable.map(s => <FormControlLabel key={s.name} sx={{ display: 'flex' }} label={`${s.name} (L${s.level})`}
        control={<Checkbox checked={draft.includes(s.name)} disabled={!draft.includes(s.name) && draft.length >= limit}
          onChange={() => setDraft(d => d.includes(s.name) ? d.filter(x => x !== s.name) : [...d, s.name])} />} />)}</DialogContent>
      <DialogActions><Button onClick={() => setPrep(false)}>Cancel</Button><Button variant="contained" onClick={() => { onSave({ ...char, prepared: draft }); setPrep(false) }}>Save</Button></DialogActions></Dialog>

    <Dialog open={learn} onClose={() => setLearn(false)} fullWidth maxWidth="xs"><DialogTitle>Copy a spell into your spellbook
      <Typography variant="body2" color="text.secondary">Per spell level: 2 hours and 50 gp. Halved for schools covered by your subclass savant feature.</Typography></DialogTitle>
      <DialogContent><Stack spacing={1}>{learnable.length === 0 && <Typography variant="body2">No more spells at your slot levels in the current data.</Typography>}
        {[...new Set(learnable.map(s => s.level))].sort().map(l => <Stack key={l} spacing={1}><Section>{lvlName(l)}</Section>
          {learnable.filter(s => s.level === l).map(s => <Button key={s.name} variant={ls === s.name ? 'contained' : 'outlined'} color={ls === s.name ? 'primary' : 'inherit'}
            onClick={() => setLs(s.name)} sx={{ justifyContent: 'space-between' }}>{s.name}<Typography variant="caption">{cost(s).hours} h · {cost(s).gp} gp</Typography></Button>)}</Stack>)}</Stack></DialogContent>
      <DialogActions><Button onClick={() => setLearn(false)}>Cancel</Button>
        <Button variant="contained" disabled={!ls} onClick={() => { onSave({ ...char, spellbook: [...char.spellbook, ls] }); setLearn(false) }}>Add to spellbook</Button></DialogActions></Dialog>

    <Dialog open={!!arc} onClose={() => setArc(null)} fullWidth maxWidth="xs">{arc && <>
      <DialogTitle>Arcane Recovery<Typography variant="body2" color="text.secondary">Recover spent slots with combined level up to {budget} (none above 5th). Chosen: {recTotal}/{budget}.</Typography></DialogTitle>
      <DialogContent><Stack spacing={1}>{slots.map((_, j) => <Stack key={j} direction="row" alignItems="center" spacing={1}>
        <Typography sx={{ flex: 1 }}>Level {j + 1} <Typography component="span" variant="caption" color="text.secondary">({spent[j]} spent)</Typography></Typography>
        <Button size="small" variant="outlined" disabled={!arc[j]} onClick={() => setArc(arc.map((n, x) => (x === j ? n - 1 : n)))}>−</Button>
        <Typography sx={{ width: 20, textAlign: 'center' }}>{arc[j]}</Typography>
        <Button size="small" variant="outlined" disabled={!canRec(j)} onClick={() => setArc(arc.map((n, x) => (x === j ? n + 1 : n)))}>+</Button></Stack>)}</Stack></DialogContent>
      <DialogActions><Button onClick={() => setArc(null)}>Cancel</Button>
        <Button variant="contained" disabled={recTotal === 0} onClick={() => { onSave({ ...char, slotsUsed: spent.map((n, j) => n - arc[j]), featureUses: { ...char.featureUses, arcaneRecovery: true } }); setArc(null) }}>Recover</Button></DialogActions></>}</Dialog>
  </Box>
}

function Inventory({ char, onSave }) {
  const wallet = char.currency, items = char.inventory
  const [dlg, setDlg] = useState(null), [amt, setAmt] = useState(''), [coin, setCoin] = useState('gp'), [to, setTo] = useState('sp')
  const [nm, setNm] = useState(''), [q, setQ] = useState(1), [wt, setWt] = useState('')
  const set = patch => onSave({ ...char, ...patch })
  const n = Math.max(0, Math.floor(+amt) || 0)
  const next = dlg === 'gain' ? gain(wallet, n, coin) : dlg === 'pay' ? pay(wallet, n * COIN_CP[coin]) : dlg === 'convert' ? convert(wallet, coin, to, n) : null
  const open = d => { setAmt(''); setDlg(d) }
  const apply = () => { if (next && n > 0) set({ currency: next }); setDlg(null) }
  const coinSelect = (label, v, f) => <TextField select size="small" label={label} value={v} onChange={e => f(e.target.value)}>{COINS.map(k => <MenuItem key={k} value={k}>{COIN_NAME[k]} ({k})</MenuItem>)}</TextField>
  const patchItem = (id, p) => set({ inventory: items.map(i => (i.id === id ? { ...i, ...p } : i)) })
  const weight = itemsWeightLb(items) + coinWeightLb(wallet), cap = carryCapacityLb(char.abilities.str)
  const shown = w => COINS.filter(k => w[k]).map(k => `${w[k]} ${k}`).join(' · ') || 'no coins'
  return <Stack spacing={1} p={2}>
    <Section right={fmtGp(totalCp(wallet))}>Currency</Section>
    <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(5,1fr)', gap: 1 }}>{COINS.map(k => <Paper key={k} sx={{ p: 1, textAlign: 'center' }}>
      <Typography variant="overline">{k}</Typography><Typography variant="h6">{wallet[k]}</Typography></Paper>)}</Box>
    <Stack direction="row" spacing={1}>
      <Button fullWidth variant="outlined" onClick={() => open('gain')}>Gain</Button><Button fullWidth variant="outlined" onClick={() => open('pay')}>Pay</Button>
      <Button fullWidth variant="outlined" onClick={() => open('convert')}>Convert</Button>
      <Button fullWidth variant="outlined" color="inherit" onClick={() => set({ currency: consolidate(wallet) })}>Tidy</Button></Stack>
    <Typography variant="caption" color="text.secondary">Pay spends small coins first and gives change. Tidy converts everything into the fewest coins (no electrum).</Typography>
    <Section right={`${weight.toFixed(1)} / ${cap} lb`}>Inventory</Section>
    {items.length === 0 && <Typography variant="body2" color="text.secondary">Nothing carried yet.</Typography>}
    {items.map(i => <Paper key={i.id} sx={{ p: 1, display: 'flex', alignItems: 'center', gap: 1 }}>
      <Checkbox size="small" checked={!!i.equipped} onChange={e => patchItem(i.id, { equipped: e.target.checked })} />
      <Box sx={{ flex: 1, minWidth: 0 }}><Typography>{i.name}</Typography>{i.weight > 0 && <Typography variant="caption" color="text.secondary">{i.weight} lb each</Typography>}</Box>
      <Button size="small" variant="outlined" onClick={() => patchItem(i.id, { qty: Math.max(1, i.qty - 1) })}>−</Button><Typography sx={{ width: 24, textAlign: 'center' }}>{i.qty}</Typography>
      <Button size="small" variant="outlined" onClick={() => patchItem(i.id, { qty: i.qty + 1 })}>+</Button>
      <Button size="small" color="error" onClick={() => set({ inventory: items.filter(x => x.id !== i.id) })}>×</Button></Paper>)}
    <Button variant="contained" onClick={() => { setNm(''); setQ(1); setWt(''); setDlg('item') }}>Add item</Button>
    <Typography variant="caption" color="text.secondary">Tick the box for equipped items. Weight includes {coinWeightLb(wallet).toFixed(1)} lb of coins. Capacity is 15 × Strength.</Typography>

    <Dialog open={dlg === 'gain' || dlg === 'pay' || dlg === 'convert'} onClose={() => setDlg(null)} fullWidth maxWidth="xs">
      <DialogTitle>{dlg === 'gain' ? 'Gain coins' : dlg === 'pay' ? 'Pay' : 'Convert coins'}</DialogTitle>
      <DialogContent><Stack spacing={2} mt={1}>
        <TextField size="small" type="number" label={dlg === 'convert' ? 'How many coins to convert' : 'Amount'} value={amt} onChange={e => setAmt(e.target.value)} inputProps={{ min: 0 }} />
        {coinSelect(dlg === 'convert' ? 'From' : 'Coin', coin, setCoin)}{dlg === 'convert' && coinSelect('To', to, setTo)}
        {n > 0 && <Typography variant="body2" color={next ? 'text.secondary' : 'error'}>{next ? `You will have: ${shown(next)}` : dlg === 'convert' ? 'Not possible: you need enough coins, and the result must be at least one whole coin.' : 'Not enough money.'}</Typography>}</Stack></DialogContent>
      <DialogActions><Button onClick={() => setDlg(null)}>Cancel</Button><Button variant="contained" disabled={!next || n <= 0} onClick={apply}>Confirm</Button></DialogActions></Dialog>

    <Dialog open={dlg === 'item'} onClose={() => setDlg(null)} fullWidth maxWidth="xs"><DialogTitle>Add item</DialogTitle>
      <DialogContent><Stack spacing={2} mt={1}>
        <TextField size="small" label="Name" value={nm} onChange={e => setNm(e.target.value)} />
        <Stack direction="row" spacing={1}><TextField size="small" type="number" label="Quantity" value={q} onChange={e => setQ(Math.max(1, +e.target.value || 1))} />
          <TextField size="small" type="number" label="Weight each (lb)" value={wt} onChange={e => setWt(e.target.value)} /></Stack></Stack></DialogContent>
      <DialogActions><Button onClick={() => setDlg(null)}>Cancel</Button>
        <Button variant="contained" disabled={!nm.trim()} onClick={() => { set({ inventory: [...items, { id: crypto.randomUUID(), name: nm.trim(), qty: q, weight: +wt || 0, equipped: false }] }); setDlg(null) }}>Add</Button></DialogActions></Dialog>
  </Stack>
}

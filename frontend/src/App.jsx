import { useEffect, useState } from 'react'
import { ThemeProvider, createTheme, CssBaseline, Container, AppBar, Toolbar, Typography, Tabs, Tab, Button, Stack, Paper, Chip, TextField,
  MenuItem, LinearProgress, Dialog, DialogTitle, DialogContent, DialogActions, Box, Checkbox, FormControlLabel, Alert } from '@mui/material'

const theme = createTheme({
  palette: { mode: 'dark', primary: { main: '#e8743b' }, background: { default: '#1e1e1e', paper: '#2b2b2b' } },
  typography: { fontFamily: 'Poppins, sans-serif' }, shape: { borderRadius: 10 },
  components: { MuiButton: { styleOverrides: { root: { textTransform: 'none' } } } },
})
const API = (p, o) => fetch('/api' + p, o).then(r => (r.ok ? r.json() : Promise.reject(r)))
const AB = ['str', 'dex', 'con', 'int', 'wis', 'cha']
const AB_NAME = { str: 'Strength', dex: 'Dexterity', con: 'Constitution', int: 'Intelligence', wis: 'Wisdom', cha: 'Charisma' }
const mod = s => Math.floor((s - 10) / 2)
const sg = n => (n >= 0 ? '+' : '') + n
const prof = lvl => 2 + Math.floor((lvl - 1) / 4)
const classOf = (R, c) => R['classes/' + (c.class || 'wizard')]
const spellsOf = (R, W) => Object.keys(R).filter(k => k.startsWith('spells/level-')).flatMap(k => R[k]).filter(s => s.classes.includes(W.name))
const classIds = R => Object.keys(R).filter(k => k.startsWith('classes/')).map(k => k.slice(8))

export default function App() {
  const [R, setR] = useState(null), [chars, setChars] = useState([])
  const [cur, setCur] = useState(null), [view, setView] = useState('list'), [goal, setGoal] = useState(0)
  useEffect(() => { API('/rules').then(setR); API('/characters').then(setChars) }, [])
  const save = c => API('/characters/' + c.id, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(c) })
    .then(() => { setCur(c); setChars(cs => [...cs.filter(x => x.id !== c.id), c]) })
  const finishLevel = async c => { await save(c); setView(c.level < goal ? 'levelup' : 'sheet') }
  const home = R && cur && view !== 'list'
  return <ThemeProvider theme={theme}><CssBaseline />
    <Container maxWidth="xs" disableGutters sx={{ minHeight: '100vh', bgcolor: 'background.default' }}>
      <AppBar position="static" color="default" elevation={0}><Toolbar sx={{ flexDirection: 'column', alignItems: 'flex-start', py: 1 }}>
        <Typography variant="h6" sx={{ cursor: 'pointer' }} onClick={() => setView('list')}>{home ? cur.name || 'New character' : 'Spellbook'}</Typography>
        <Typography variant="caption" color="text.secondary">{home ? `${cur.race} ${classOf(R, cur)?.name} ${cur.level}${cur.subclass ? ' (' + cur.subclass + ')' : ''}` : 'Characters'}</Typography>
      </Toolbar></AppBar>
      {!R ? <Alert severity="info" sx={{ m: 2 }}>Loading rules… is the backend running on :8080?</Alert> : <>
        {view === 'list' && <List chars={chars} R={R} onOpen={c => { setCur(c); setView('sheet') }} onNew={() => setView('create')} />}
        {view === 'create' && <Create R={R} onStart={(c, lvl) => { setCur(c); setGoal(lvl); setView('levelup') }} />}
        {view === 'levelup' && <LevelUp key={cur.level} R={R} char={cur} onDone={finishLevel} />}
        {view === 'sheet' && <Sheet R={R} char={cur} onSave={save} onLevelUp={() => { setGoal(cur.level + 1); setView('levelup') }} />}</>}
    </Container></ThemeProvider>
}

function List({ chars, R, onOpen, onNew }) {
  return <Stack spacing={1.5} p={2}>
    {chars.length === 0 && <Typography>No characters yet. Create your first one.</Typography>}
    {chars.map(c => <Button key={c.id} variant="outlined" color="inherit" onClick={() => onOpen(c)}>{c.name} — {c.race} {classOf(R, c)?.name} {c.level}</Button>)}
    <Button variant="contained" onClick={onNew}>New character</Button></Stack>
}

function Create({ R, onStart }) {
  const arr = [15, 14, 13, 12, 10, 8], ids = classIds(R)
  const [name, setName] = useState(''), [race, setRace] = useState(R.races[0].name), [lvl, setLvl] = useState(1), [cls, setCls] = useState(ids[0])
  const [ab, setAb] = useState({ str: 8, dex: 14, con: 13, int: 15, wis: 12, cha: 10 })
  const ok = name && new Set(Object.values(ab)).size === 6
  return <Stack spacing={2} p={2}>
    <Typography variant="h6">New character</Typography>
    <TextField label="Character name" value={name} onChange={e => setName(e.target.value)} />
    <TextField select label="Class" value={cls} onChange={e => setCls(e.target.value)}>{ids.map(i => <MenuItem key={i} value={i}>{R['classes/' + i].name}</MenuItem>)}</TextField>
    <TextField select label="Race" value={race} onChange={e => setRace(e.target.value)}>{R.races.map(r => <MenuItem key={r.name} value={r.name}>{r.name}</MenuItem>)}</TextField>
    <Stack direction="row" spacing={1}>{[1, 3].map(l => <Button key={l} fullWidth variant={lvl === l ? 'contained' : 'outlined'} onClick={() => setLvl(l)}>Level {l}</Button>)}</Stack>
    <Typography variant="body2" color="text.secondary">Assign the standard array (each value once).</Typography>
    {AB.map(k => <TextField key={k} select size="small" label={AB_NAME[k]} value={ab[k]} onChange={e => setAb({ ...ab, [k]: +e.target.value })}>{arr.map(v => <MenuItem key={v} value={v}>{v}</MenuItem>)}</TextField>)}
    <Button variant="contained" disabled={!ok} onClick={() => onStart({ id: crypto.randomUUID(), name, race, class: cls, level: 0, abilities: ab, hp: { max: 0, current: 0 },
      subclass: null, feats: [], cantrips: [], spellbook: [], prepared: [], slotsUsed: [] }, lvl)}>Continue</Button></Stack>
}

function LevelUp({ R, char, onDone }) {
  const W = classOf(R, char), lvl = char.level + 1, all = spellsOf(R, W), conM = mod(char.abilities.con)
  const [d, setD] = useState({ roll: null, feat: null, asi: null, subclass: null, cantrips: [], spells: [] })
  const gainC = (W.cantrips[lvl] || 0) - (W.cantrips[lvl - 1] || 0), gainS = W.spellbookGain[lvl] || 0, maxSL = W.slots[lvl].length
  const steps = ['hp', W.asiLevels.includes(lvl) && 'feat', lvl === W.subclassLevel && 'subclass', (gainC || gainS) && 'spells', 'summary'].filter(Boolean)
  const [i, setI] = useState(0), step = steps[i]
  const hpGain = lvl === 1 ? W.hitDie + conM : Math.max(1, (d.roll ?? 0) + conM)
  const toggle = (k, n, lim) => setD(x => ({ ...x, [k]: x[k].includes(n) ? x[k].filter(y => y !== n) : x[k].length < lim ? [...x[k], n] : x[k] }))
  const feat = R.feats.find(f => f.name === d.feat), sub = d.subclass || char.subclass
  const auto = [...(W.features[lvl] || []), ...(sub ? W.subclasses[sub]?.features[lvl] || [] : [])]
  const can = { hp: lvl === 1 || d.roll != null, feat: d.feat && (!feat?.asi || d.asi), subclass: d.subclass, spells: d.cantrips.length === gainC && d.spells.length === gainS, summary: true }[step]
  const apply = () => {
    const abilities = { ...char.abilities }
    if (feat?.asi) abilities[d.asi] = Math.min(20, abilities[d.asi] + 2)
    onDone({ ...char, level: lvl, abilities, subclass: sub, feats: d.feat ? [...char.feats, d.feat] : char.feats,
      hp: { max: char.hp.max + hpGain, current: char.hp.current + hpGain }, cantrips: [...char.cantrips, ...d.cantrips],
      spellbook: [...char.spellbook, ...d.spells], slotsUsed: [] })
  }
  const on = (k, n) => d[k].includes(n)
  const pick = (items, k, lim) => <Stack spacing={1}>{items.map(s => <Button key={s.name} variant={on(k, s.name) ? 'contained' : 'outlined'} color={on(k, s.name) ? 'primary' : 'inherit'}
    onClick={() => toggle(k, s.name, lim)} sx={{ justifyContent: 'space-between' }}>{s.name}<Typography variant="caption">{s.school} · {s.range}</Typography></Button>)}</Stack>
  const card = (t, b) => <Paper key={t + b} sx={{ p: 1.5 }}><Typography fontWeight={600}>{t}</Typography><Typography variant="body2" color="text.secondary">{b}</Typography></Paper>
  return <Box>
    <LinearProgress variant="determinate" value={((i + 1) / steps.length) * 100} />
    <Stack spacing={2} p={2}>
      <Typography variant="h6">Level {lvl - 1} → {lvl}</Typography>
      {step === 'hp' && (lvl === 1 ? <Typography>Level 1 takes the maximum: {W.hitDie} + CON {sg(conM)} = <b>{hpGain} HP</b>.</Typography> : <>
        <Typography>Hit die d{W.hitDie}, CON {sg(conM)}</Typography>
        <Stack direction="row" spacing={1}>
          <Button variant="outlined" onClick={() => setD({ ...d, roll: 1 + Math.floor(Math.random() * W.hitDie) })}>Roll d{W.hitDie}</Button>
          <Button variant="outlined" onClick={() => setD({ ...d, roll: W.hitDie / 2 + 1 })}>Average ({W.hitDie / 2 + 1})</Button></Stack>
        {d.roll != null && <Typography>Result {d.roll} {sg(conM)} = <b>+{hpGain} HP</b></Typography>}</>)}
      {step === 'feat' && <><Typography>Choose a feat.</Typography>
        {R.feats.filter(f => f.minLevel <= lvl).map(f => <Button key={f.name} variant={d.feat === f.name ? 'contained' : 'outlined'} color={d.feat === f.name ? 'primary' : 'inherit'}
          onClick={() => setD({ ...d, feat: f.name, asi: null })} sx={{ flexDirection: 'column', alignItems: 'flex-start' }}>{f.name}<Typography variant="caption">{f.text}</Typography></Button>)}
        {feat?.asi && <TextField select label="+2 to…" value={d.asi || ''} onChange={e => setD({ ...d, asi: e.target.value })}>{AB.map(k => <MenuItem key={k} value={k}>{AB_NAME[k]}</MenuItem>)}</TextField>}</>}
      {step === 'subclass' && <><Typography>Choose your subclass.</Typography>
        {Object.keys(W.subclasses).map(k => <Button key={k} variant={d.subclass === k ? 'contained' : 'outlined'} color={d.subclass === k ? 'primary' : 'inherit'} onClick={() => setD({ ...d, subclass: k })}>{k[0].toUpperCase() + k.slice(1)}</Button>)}</>}
      {step === 'spells' && <>
        {gainC > 0 && <><Typography>Cantrips: {d.cantrips.length}/{gainC}</Typography>{pick(all.filter(s => s.level === 0 && !char.cantrips.includes(s.name)), 'cantrips', gainC)}</>}
        {gainS > 0 && <><Typography>Spellbook (up to level {maxSL}): {d.spells.length}/{gainS}</Typography>{pick(all.filter(s => s.level > 0 && s.level <= maxSL && !char.spellbook.includes(s.name)), 'spells', gainS)}</>}</>}
      {step === 'summary' && <Stack spacing={1}>
        {card('Hit points', `+${hpGain} (max ${char.hp.max + hpGain})`)}
        {auto.map(f => card(f.name + ' (automatic)', f.text))}
        {card('Spell slots', W.slots[lvl].map((n, j) => `L${j + 1}: ${n}`).join('  '))}
        {W.prepared && card('Prepared spells', `You can prepare ${W.prepared[lvl]}. Do this on the Spells tab.`)}
        {d.subclass && card('Subclass', d.subclass)}{d.feat && card('Feat', d.feat + (d.asi ? ` (+2 ${AB_NAME[d.asi]})` : ''))}
        {d.cantrips.length > 0 && card('New cantrips', d.cantrips.join(', '))}{d.spells.length > 0 && card('New spellbook spells', d.spells.join(', '))}</Stack>}
      <Stack direction="row" spacing={1}>
        {i > 0 && <Button onClick={() => setI(i - 1)}>Back</Button>}
        {step === 'summary' ? <Button variant="contained" onClick={apply}>Confirm level {lvl}</Button> : <Button variant="contained" disabled={!can} onClick={() => setI(i + 1)}>Next</Button>}</Stack>
    </Stack></Box>
}

function Sheet({ R, char, onSave, onLevelUp }) {
  const [tab, setTab] = useState(0), [cast, setCast] = useState(null), [lvl, setLvl] = useState(1), [prep, setPrep] = useState(false), [draft, setDraft] = useState([])
  const W = classOf(R, char), A = char.abilities, all = spellsOf(R, W)
  const race = R.races.find(r => r.name === char.race), sub = char.subclass && W.subclasses[char.subclass]
  const slots = W.slots[char.level] || [], used = char.slotsUsed || [], prepared = char.prepared || [], limit = W.prepared?.[char.level] || 0
  const left = j => slots[j] - (used[j] || 0), sa = mod(A[W.spellAbility])
  const upTo = src => Object.entries(src).filter(([l]) => +l <= char.level).flatMap(([, f]) => f)
  const abilities = [...(race ? race.traits.map(t => ({ ...t, src: char.race })) : []), ...upTo(W.features).map(x => ({ ...x, src: W.name })),
    ...(sub ? upTo(sub.features).map(x => ({ ...x, src: sub.name })) : []), ...char.feats.map(f => ({ name: f, text: R.feats.find(x => x.name === f)?.text, src: 'Feat' }))]
  const hp = n => onSave({ ...char, hp: { ...char.hp, current: Math.max(0, Math.min(char.hp.max, char.hp.current + n)) } })
  const openCast = s => { setCast(s); setLvl(slots.findIndex((_, j) => j + 1 >= s.level && left(j) > 0) + 1 || 1) }
  const levels = cast ? slots.map((_, j) => j + 1).filter(l => l >= cast.level && left(l - 1) > 0) : []
  const doCast = ritual => {
    if (cast.level > 0 && !ritual) { const u = slots.map((_, j) => used[j] || 0); u[lvl - 1]++; onSave({ ...char, slotsUsed: u }) }
    setCast(null)
  }
  const adjust = (j, d) => { const u = slots.map((_, x) => used[x] || 0); u[j] += d; onSave({ ...char, slotsUsed: u }) }
  const byName = n => all.find(s => s.name === n)
  const spell = s => <Paper key={s.name} sx={{ p: 1.5, cursor: 'pointer' }} onClick={() => openCast(s)}>
    <Stack direction="row" justifyContent="space-between"><Typography fontWeight={600}>{s.name}</Typography>
      <Typography variant="caption" color="text.secondary">{s.time} · {s.range}</Typography></Stack>
    <Stack direction="row" spacing={0.5} mt={0.5}><Chip size="small" label={s.level ? 'Level ' + s.level : 'Cantrip'} /><Chip size="small" label={s.school} />
      {s.concentration && <Chip size="small" label="Conc." />}{s.ritual && <Chip size="small" label="Ritual" />}</Stack></Paper>
  return <Box>
    <Tabs value={tab} onChange={(_, v) => setTab(v)} variant="fullWidth">{['Stats', 'Abilities', 'Spells'].map(t => <Tab key={t} label={t} />)}</Tabs>
    {tab === 0 && <Box>
      <Paper square sx={{ bgcolor: '#111', borderRadius: '0 0 50% 50% / 0 0 60px 60px', py: 2, pb: 6, display: 'flex', justifyContent: 'space-around', textAlign: 'center' }}>
        {[['ARMOUR CLASS', 10 + mod(A.dex)], ['HIT POINTS', `${char.hp.current}/${char.hp.max}`], ['INITIATIVE', sg(mod(A.dex))]].map(([l, v]) =>
          <Box key={l}><Typography variant="caption" color="text.secondary">{l}</Typography><Typography variant="h5">{v}</Typography></Box>)}</Paper>
      <Stack direction="row" spacing={1} justifyContent="center" p={2}>
        <Button variant="outlined" onClick={() => hp(-1)}>−1 HP</Button><Button variant="outlined" onClick={() => hp(1)}>+1 HP</Button>
        <Button variant="outlined" onClick={() => onSave({ ...char, hp: { ...char.hp, current: char.hp.max }, slotsUsed: [] })}>Long rest</Button></Stack>
      <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(3,1fr)', gap: 1.5, px: 2 }}>{AB.map(k => <Paper key={k} sx={{ p: 1, textAlign: 'center' }}>
        <Typography variant="caption" color="text.secondary">{AB_NAME[k]}</Typography><Typography variant="h5">{sg(mod(A[k]))}</Typography><Typography variant="caption">{A[k]}</Typography></Paper>)}</Box>
      <Box p={2}>{char.level < W.maxLevel ? <Button fullWidth variant="contained" onClick={onLevelUp}>Level up</Button> : <Typography variant="caption">Prototype max level is {W.maxLevel}.</Typography>}</Box></Box>}
    {tab === 1 && <Stack spacing={1} p={2}>{abilities.map((a, j) => <Paper key={j} sx={{ p: 1.5 }}>
      <Typography fontWeight={600}>{a.name} <Typography component="span" variant="caption" color="text.secondary">{a.src}{a.uses ? ' · ' + a.uses : ''}</Typography></Typography>
      <Typography variant="body2" color="text.secondary">{a.text}</Typography></Paper>)}</Stack>}
    {tab === 2 && <Stack spacing={1} p={2}>
      <Paper sx={{ p: 1.5 }}>
        <Typography fontWeight={600} gutterBottom>Spell slots</Typography>
        <Stack spacing={1}>{slots.map((n, j) => <Stack key={j} direction="row" alignItems="center" spacing={1}>
          <Typography variant="body2" sx={{ width: 58 }}>Level {j + 1}</Typography>
          <Stack direction="row" spacing={0.5} sx={{ flex: 1, minWidth: 0 }}>{Array.from({ length: n }, (_, x) => <Box key={x} sx={{ width: 14, height: 14, borderRadius: '50%',
            border: '2px solid', borderColor: 'primary.main', bgcolor: x < left(j) ? 'primary.main' : 'transparent' }} />)}</Stack>
          <Typography variant="body2" sx={{ width: 44, textAlign: 'right' }}>{left(j)} / {n}</Typography>
          <Button size="small" variant="outlined" disabled={left(j) <= 0} onClick={() => adjust(j, 1)}>Use</Button>
          <Button size="small" variant="outlined" color="inherit" disabled={left(j) >= n} onClick={() => adjust(j, -1)}>Undo</Button></Stack>)}</Stack>
        <Typography variant="caption" color="text.secondary" display="block" mt={1}>Filled dot = slot available. Casting a spell uses a slot automatically. Long rest restores all.</Typography>
        <Typography variant="caption" color="text.secondary">Save DC {8 + prof(char.level) + sa} · Attack {sg(prof(char.level) + sa)}</Typography></Paper>
      <Button variant={prepared.length === limit ? 'outlined' : 'contained'} onClick={() => { setDraft(prepared); setPrep(true) }}>Prepared spells {prepared.length}/{limit}</Button>
      <Typography variant="overline">Cantrips</Typography>{char.cantrips.map(byName).filter(Boolean).map(spell)}
      <Typography variant="overline">Prepared</Typography>{prepared.map(byName).filter(Boolean).sort((a, b) => a.level - b.level).map(spell)}</Stack>}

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
      <DialogContent>{char.spellbook.map(byName).filter(Boolean).map(s => <FormControlLabel key={s.name} sx={{ display: 'flex' }} label={`${s.name} (L${s.level})`}
        control={<Checkbox checked={draft.includes(s.name)} disabled={!draft.includes(s.name) && draft.length >= limit}
          onChange={() => setDraft(d => d.includes(s.name) ? d.filter(x => x !== s.name) : [...d, s.name])} />} />)}</DialogContent>
      <DialogActions><Button onClick={() => setPrep(false)}>Cancel</Button><Button variant="contained" onClick={() => { onSave({ ...char, prepared: draft }); setPrep(false) }}>Save</Button></DialogActions></Dialog>
  </Box>
}

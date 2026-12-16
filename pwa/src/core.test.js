// The rules logic has its own tests in android/core. These check the way in from JavaScript.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { mergeRules } from '../rules.mjs'
import * as core from './core.js'

const library = new core.Library(JSON.stringify(mergeRules(fileURLToPath(new URL('../../rules', import.meta.url)), ['srd'])))
const open = (homebrew = []) => library.open(['SRD5.5'], homebrew)
let n = 0
const newId = () => 'id-' + ++n

/** A wizard from the creator, levelled by taking the first options. */
function wizard(book, level, cls = 'wizard') {
  const bg = book.backgrounds[0]
  const o = {
    name: 'Testa', race: 'Human', cls, background: bg.name, feat: bg.feat, pool: book.pool('ARRAY'), assignment: book.assignment(cls),
    threeWay: true, plus2: bg.abilities[0], plus1: bg.abilities[1], gear: [0, 1], gearItems: [{}, {}],
  }
  let made = book.create(o, newId)
  if (!made.gearDone) made = book.create({ ...o, gear: [-1, -1] }, newId)
  assert.ok(made.ok)
  let c = made.make()
  for (let l = 1; l <= level; l++) c = levelUp(book, c)
  return c
}

function levelUp(book, c) {
  let d = { roll: 4 }
  const at = () => book.levelUp(c, d)
  for (const step of at().steps) {
    const u = at()
    if (step === 'RACE_FEAT') d.raceFeats = [u.raceFeats().options.find(f => f.name === 'Alert').name]
    if (step === 'SKILLS') for (const g of u.skills()) d[g.key] = g.options.filter(x => !Object.values(d).flat().includes(x)).slice(0, g.count)
    if (step === 'EXPERTISE') d.expertise = u.expertise().options.slice(0, u.expertise().count)
    if (step === 'FEAT') { d.feat = 'Ability Score Improvement'; d.asi = at().asi.options.slice(-2).map(a => a.key) }
    if (step === 'SUBCLASS') d.subclass = u.subclasses()[0].id
    if (step === 'OPTIONS') d.options = Object.fromEntries(u.options().map(f => [f.name, f.options[0].name]))
    if (step === 'PICKS') for (const g of u.picks()) d.picks = { ...d.picks, [g.type]: g.options.slice(0, g.count).map(o => o.name) }
    if (step === 'GRANT') d.grant = u.grant().spells.slice(0, u.grant().count).map(s => s.name)
    if (step === 'SPELLS') { const s = u.newSpells(); d.cantrips = s.cantrips.slice(0, s.needCantrips).map(x => x.name); d.spells = s.spells.slice(0, s.needSpells).map(x => x.name) }
    if (step === 'SPELL_CHOICE') d.featureSpells = Object.fromEntries(u.spellChoices().map(f => [f.key, f.picks.flatMap(p => p.spells.slice(0, p.count).map(s => s.name))]))
    assert.ok(at().canAdvance(step), `${step} at level ${u.level}: ${JSON.stringify(d)}`)
  }
  assert.ok(at().summary().length > 0)
  return at().apply()
}

test('a character from the creator to level 20', () => {
  for (const { id: cls } of open().classes) {
    const book = open()
    const c = wizard(book, 20, cls)
    const s = book.sheet(c)
    assert.equal(c.level, 20)
    assert.equal(s.canLevelUp, false)
    assert.equal(s.slots.length, { barbarian: 0, fighter: 0, monk: 0, rogue: 0, paladin: 5, warlock: 5 }[cls] ?? 9, cls)
    assert.equal(s.abilities.length, 6)
    assert.ok(s.hp.current > 40)
    assert.ok(s.features.length > 5)
    assert.equal(book.missing(c), null)
    assert.deepEqual(JSON.parse(JSON.stringify(book.fix(c))), JSON.parse(JSON.stringify(c)))
  }
})

test('what the other classes bring', () => {
  const book = open()
  const sheet = (cls, level) => book.sheet(wizard(book, level, cls))
  const find = (s, name) => s.features.find(f => f.baseName === name)

  // Rage: its effect goes on, adds damage to a hit and can be ended
  let s = sheet('barbarian', 3)
  const greataxe = () => s.hitDamage('Greataxe', 0, s.hitRolls.flatMap((r, i) => (r.on ? [i] : []))).flat
  const before = greataxe()
  s = book.sheet(s.use(find(s, 'Rage').i))
  assert.ok(find(s, 'Rage').effect.on)
  assert.equal(find(s, 'Rage').left, 2)
  assert.equal(greataxe(), before + 2)
  assert.ok(s.battleOptions('ACTION').find(o => o.name === 'Greataxe').weapon.mastery === null || s.picks[0].picked.includes('Greataxe'))

  // Weapon Mastery can be changed
  const group = s.picks.find(g => g.type === 'weapon')
  s = book.sheet(s.setPicks('weapon', ['Greataxe', 'Club']))
  assert.equal(group.count, 2)
  assert.equal(s.battleOptions('ACTION').find(o => o.name === 'Greataxe').weapon.mastery.name, 'Cleave')

  // Action Surge gives an action and takes none
  s = sheet('fighter', 2)
  const surge = s.battleOptions('ACTION').find(o => o.name === 'Action Surge')
  assert.ok(surge.anytime)
  s = book.sheet(s.useOption('ACTION', surge.i))
  assert.deepEqual([...s.turn.actionLabels], ['Action', 'Extra action'])
  assert.equal(s.turn.actions, 0)

  // Lay on Hands spends points
  s = sheet('paladin', 4)
  const hands = find(s, 'Lay on Hands')
  assert.equal(find(book.sheet(s.use(hands.i, 7)), 'Lay on Hands').left, 13)
  assert.equal(s.prepareOne, true)

  // Font of Magic both ways
  s = sheet('sorcerer', 5)
  const font = find(s, 'Font of Magic').i
  s = book.sheet(s.pointsToSlot(font, 2))
  assert.equal(s.features[font].left, 2)
  assert.equal(s.slots[1].left, 4)
  s = book.sheet(s.slotToPoints(font, 1))
  assert.equal(s.features[font].left, 3)
  assert.equal(s.preparePrompt, 'You can prepare 9 more.')
  s = book.sheet(s.setPrepared(s.preparable().slice(0, 9).map(x => x.name)))
  assert.equal(s.preparePrompt, null) // a Sorcerer changes spells when it gains a level

  // Focus Points: what an option costs
  s = sheet('monk', 5)
  assert.equal(find(s, 'Stunning Strike').cost, '1 Focus Point')
  assert.equal(find(s, 'Stunning Strike').unit, 'Focus Points')

  // The land of a Land druid is asked for after a long rest
  s = sheet('druid', 3)
  const land = s.restPrompts('long').find(p => p.options)
  assert.equal(book.sheet(s.setOption(land.options.key, land.options.list[2])).restPrompts('long').find(p => p.options).options.now, land.options.list[2])
})
test('everything says which book it is from', () => {
  const book = open()
  assert.equal(book.classes[0].book, 'SRD5.5')
  assert.deepEqual([...book.speciesBooks.map(b => b.label)], ['System Reference Document 5.2 (SRD5.5)'])
  assert.ok(book.speciesBooks[0].species.includes('Human'))
  const s = book.sheet(wizard(book, 3))
  assert.ok(s.features.every(f => f.book === 'SRD5.5'))
  assert.ok(book.spells().every(x => x.bookTag === 'SRD5.5'))
})

test('casting uses a slot, concentration and the action', () => {
  const book = open()
  let c = wizard(book, 5)
  c = { ...c, spellbook: ['Haste', 'Mage Armor', 'Fireball'], prepared: ['Haste', 'Mage Armor', 'Fireball'] }
  let s = book.sheet(c)
  const before = s.armourClass
  const look = s.casting('Fireball', { components: false })
  assert.equal(look.level, 3)
  assert.equal(look.damage.text, '8d6')
  assert.equal(look.save, 'Dexterity')
  c = s.cast('Haste', { level: 3, self: true, economy: 'ACTION' })
  s = book.sheet(c)
  assert.equal(c.concentration, 'Haste')
  assert.equal(s.slots[2].left, 1)
  assert.equal(s.armourClass, before + 2)
  assert.equal(s.turn.actions, 1)
  assert.ok(book.sheet(s.endConcentration()).effects.length > 0) // lethargy
})

test('components are checked and can be bought', () => {
  const book = open()
  const c = { ...wizard(book, 5), prepared: ['Fireball'], spellbook: ['Fireball'], inventory: [], currency: { pp: 0, gp: 30, ep: 0, sp: 0, cp: 0 } }
  const s = book.sheet(c)
  const k = s.casting('Fireball', { components: true }).components
  assert.equal(k.ok, false)
  assert.equal(k.noFocus, true)
  const bought = s.addPouch('x', true)
  assert.equal(bought.currency.gp, 5)
  assert.equal(book.sheet(bought).casting('Fireball', { components: true }).components.ok, true)
})

test('damage, dying and resting', () => {
  const book = open()
  let s = book.sheet(wizard(book, 5))
  const hit = s.damage([{ amount: 5, type: 'Fire' }, { amount: 400, type: '' }], false, false)
  assert.equal(hit.dead, true)
  const down = book.sheet(s.damage([{ amount: s.hp.current, type: '' }], false, false).character)
  assert.equal(down.dying, true)
  assert.equal(down.enterDeathSave(20, 0).up, true)
  s = book.sheet(s.damage([{ amount: 9, type: '' }], false, false).character)
  const rested = s.spendHitDie(4)
  assert.equal(rested.hitDiceUsed, 1)
  assert.equal(book.sheet(rested).longRest().hitDiceUsed, 0)
})

test('rolls', () => {
  const r = core.rollD20('Test', 3, { flat: 0, dice: ['1d4'], adv: true, dis: false, autoFail: false })
  assert.equal(r.dice.length, 3)
  assert.equal(r.total, r.dice.filter(d => !d.dropped).reduce((a, d) => a + d.value, 3))
  assert.equal(core.rollDice('x', { terms: [{ count: 2, sides: 6 }], flat: 1 }, true).dice.length, 4)
  assert.ok(core.dieOutline(20).outline.length >= 6)
})

test('items: equipping, charges and money', () => {
  const book = open()
  const c = wizard(book, 3)
  const purse = core.payCoins({ pp: 0, gp: 10, ep: 0, sp: 0, cp: 0 }, 150)
  assert.equal(core.walletValue(purse), 850)
  assert.equal(core.payCoins(purse, 99999), null)
  const add = book.sheet(c).addItem('i1', 'Wand of Magic Missiles', 1, 1, null)
  const item = book.sheet(add).items.find(i => i.id === 'i1')
  assert.equal(item.uses.max, 7)
  const used = book.sheet(book.sheet(add).spendCharges('i1', 3)).items.find(i => i.id === 'i1')
  assert.equal(used.uses.left, 4)
})

test('homebrew: make, check, use, share and rename', () => {
  let book = open()
  let h = book.renamed(book.blank('SPELL', 'abc'), 'Spark')
  assert.equal(book.checkDraft(h).problems.BASICS, null)
  assert.match(book.checkDraft(h).problems.EFFECT, /Describe/)
  assert.match(book.checkDraft(book.renamed(h, 'Fireball')).problems.BASICS, /already/)
  h = { ...h, spell: { ...h.spell, text: 'Zap.', classes: ['Wizard'], dice: { ...book.blankDice(), attack: true, damage: '2d8', type: 'Lightning' } } }
  const { homebrew } = book.keep([h], [])
  book = open(homebrew)
  const c = { ...wizard(open(), 1), prepared: ['Spark'], spellbook: ['Spark'] }
  assert.equal(book.sheet(c).casting('Spark', {}).damage.text, '2d8')
  const { code } = book.share(homebrew[0], false)
  const shared = open().readShared('Look at this: ' + code)
  assert.equal(shared.items[0].state, 'NEW')
  assert.equal(shared.resolve({}, newId)[0].spell.name, 'Spark')
  assert.throws(() => open().readShared('nothing'), /\w/)
  const moved = book.keep([book.renamed(homebrew[0], 'Zap')], [c])
  assert.deepEqual([...moved.characters[0].prepared], ['Zap'])
  assert.deepEqual([...book.usesOf(homebrew[0], [c]).characters], ['Testa'])
})

test('homebrew builder helpers', () => {
  const book = open()
  const sword = book.withItemType(book.blank('ITEM', 'x').item, 'Weapon')
  assert.equal(book.itemType(sword), 'Weapon')
  assert.equal(book.weaponParts(book.withWeaponParts(sword, { ...book.weaponParts(sword), dice: '2d6' })).dice, '2d6')
  const b = book.toBonuses([{ type: 'AC', which: '', amount: 2 }])
  assert.equal(b.ac, 2)
  assert.equal(book.bonusLines(b).length, 1)
  assert.equal(book.toBonuses([]), null)
  assert.equal(book.equipmentTextOf([{ name: 'Mace', qty: 2 }], 7, 50), 'Choose A or B: (A) 2 Mace, 7 GP; or (B) 50 GP')
  assert.equal(book.equipmentOf('Choose A or B: (A) 2 Mace, 7 GP; or (B) 50 GP').orGp, 50)
  const feat = book.withFeatureList(book.blank('FEAT', 'f'), [{ level: 1, feature: { ...book.blankFeature('Luck'), limit: 'long' } }])
  assert.equal(book.featuresOf(feat)[0].feature.name, 'Luck')
})

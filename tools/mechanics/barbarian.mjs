import { long, hit, save, ask, skills, BPS } from './_h.mjs'

export default {
  class: {
    spellAbility: 'wis', abilityPriority: ['str', 'con', 'dex', 'wis', 'cha', 'int'],
    features: {
      Rage: {
        text: 'Bonus Action, not in Heavy armor: until the end of your next turn (up to 10 minutes) you have Resistance to Bludgeoning, Piercing and Slashing damage, Advantage on Strength checks and saves, and extra damage on Strength attacks. No Concentration or spells. Extend it each turn by attacking an enemy, forcing a save, or with a Bonus Action.',
        limit: 'short', shortRestRegain: 1, countByLevel: { 1: 2, 3: 3, 6: 4, 12: 5, 17: 6 },
        rolls: [hit('Rage (Strength attacks)', { 1: '2', 9: '3', 16: '4' }, '', { effect: 'rage' })],
        effect: { id: 'rage', name: 'Rage', resist: BPS, adv: ['check:str', 'save:str'], text: 'Resistance to Bludgeoning, Piercing and Slashing damage; Advantage on STR checks and saves; extra damage on STR attacks. You cannot cast spells or keep Concentration.' },
      },
      'Unarmored Defense': { text: 'Without armor your AC is 10 + your Dexterity and Constitution modifiers. A Shield still counts.', unarmored: { ability: 'con' } },
      'Weapon Mastery': { text: 'You can use the mastery properties of the Melee weapons you picked.', picks: [{ type: 'weapon', count: { 1: 2, 4: 3, 10: 4 }, only: ['melee'] }], ...ask('long', 'You can change one of your Weapon Mastery weapons.', 'picks:weapon') },
      'Danger Sense': { text: 'Advantage on Dexterity saves unless you are Incapacitated.', bonuses: { adv: ['save:dex'] } },
      'Reckless Attack': {
        text: 'On your first attack of the turn (no action required): Advantage on Strength attacks until the start of your next turn, but attacks against you have Advantage too.',
        effect: { id: 'reckless-attack', adv: ['weaponAttack', 'attackedBy'], turns: 0, text: 'Advantage on your Strength attacks; attacks against you have Advantage. Until the start of your next turn.' },
      },
      'Primal Knowledge': { text: 'One more skill. While raging you can make Acrobatics, Intimidation, Perception, Stealth and Survival checks as Strength checks.', ...skills(1, ['Animal Handling', 'Athletics', 'Intimidation', 'Nature', 'Perception', 'Survival']) },
      'Extra Attack': { attacks: 2 },
      'Fast Movement': { speedBonus: 10, needs: 'noHeavy' },
      'Feral Instinct': { text: 'Advantage on Initiative rolls.', bonuses: { adv: ['initiative'] } },
      'Brutal Strike': {
        text: 'With Reckless Attack you can give up Advantage on one Strength attack. On a hit it deals extra damage and one effect: Forceful Blow (push 15 ft, you move up to half your Speed towards it without Opportunity Attacks) or Hamstring Blow (Speed -15 ft until the start of your next turn).',
        rolls: [hit('Brutal Strike', { 9: '1d10', 17: '2d10' })],
      },
      'Relentless Rage': { text: 'If you drop to 0 Hit Points while raging, make a Constitution save: DC 10, and 5 higher each time until you rest. On a success you have Hit Points equal to twice your Barbarian level instead.', rolls: [{ label: 'HP you have instead', heal: true, add: 'level', addTimes: 2 }] },
      'Improved Brutal Strike': { text: 'More Brutal Strike effects: Staggering Blow (Disadvantage on its next save, no Opportunity Attacks until the start of your next turn) and Sundering Blow (the next attack by someone else gets +5). From level 17 the extra damage is 2d10 and you can use two different effects.' },
      'Persistent Rage': { text: 'Once per long rest, when you roll Initiative, you can regain all uses of Rage. Your Rage now lasts 10 minutes without extending it, and only ends early when you are Unconscious or put on Heavy armor.', ...long(), refill: { pool: 'Rage' } },
      'Indomitable Might': { text: 'If a Strength check or save totals less than your Strength score, use the score instead.' },
      'Primal Champion': { text: 'Your Strength and Constitution scores increase by 4, to a maximum of 25 (included).', abilityGain: { str: 4, con: 4 } },
    },
  },
  subclasses: {
    berserker: { features: {
      Frenzy: { text: 'With Reckless Attack while raging, the first target you hit on your turn with a Strength attack takes extra damage: as many d6s as your Rage Damage bonus.', rolls: [hit('Frenzy', { 3: '2d6', 9: '3d6', 16: '4d6' })] },
      'Mindless Rage': { text: 'You are immune to the Charmed and Frightened conditions while raging, and entering your Rage ends them on you.' },
      Retaliation: { text: 'Reaction when a creature within 5 ft damages you: one melee attack against it.' },
      'Intimidating Presence': { text: 'Bonus Action: each creature of your choice within 30 ft makes a Wisdom save or is Frightened for 1 minute (new save at the end of each of its turns).', ...long(), restorePool: 'Rage', ...save('wis', 'str') },
    } },
  },
}

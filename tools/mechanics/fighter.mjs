import { pool, heal, roll, ask } from './_h.mjs'
const SW = 'Second Wind'

export default {
  class: {
    spellAbility: 'int', abilityPriority: ['str', 'con', 'dex', 'wis', 'cha', 'int'],
    features: {
      'Fighting Style': { text: 'A Fighting Style feat of your choice. When you gain a Fighter level you can replace it.', picks: [{ type: 'fightingStyle', count: { 1: 1 } }] },
      [SW]: { text: 'Bonus Action: regain Hit Points.', limit: 'short', shortRestRegain: 1, countByLevel: { 1: 2, 4: 3, 10: 4 }, rolls: [heal('1d10', 'level')] },
      'Weapon Mastery': { text: 'You can use the mastery properties of the weapons you picked.', picks: [{ type: 'weapon', count: { 1: 3, 4: 4, 10: 5, 16: 6 } }], ...ask('long', 'You can change one of your Weapon Mastery weapons.', 'picks:weapon') },
      'Action Surge': { text: 'On your turn you can take one more action, except the Magic action. Only once per turn.', limit: 'short', countByLevel: { 2: 1, 17: 2 }, action: 'actionSurge' },
      'Tactical Mind': { text: 'When you fail an ability check, spend a use of Second Wind to add 1d10. If it still fails, the use is not spent.', ...pool(SW), rolls: [roll('Add', '1d10')] },
      'Extra Attack': { attacks: 2 },
      'Tactical Shift': { text: 'When you use Second Wind as a Bonus Action you can move up to half your Speed without Opportunity Attacks.' },
      Indomitable: { text: 'When you fail a save you can reroll it with a bonus equal to your Fighter level. You must use the new roll.', limit: 'long', countByLevel: { 9: 1, 13: 2, 17: 3 } },
      'Tactical Master': { text: 'When you attack with a weapon whose mastery property you can use, you can use Push, Sap or Slow instead for that attack.' },
      'Two Extra Attacks': { attacks: 3 },
      'Studied Attacks': { text: 'After you miss a creature with an attack, you have Advantage on your next attack against it before the end of your next turn.' },
      'Three Extra Attacks': { attacks: 4 },
    },
  },
  options: { fightingStyle: {
    Archery: { text: '+2 on attack rolls with Ranged weapons (included).', bonuses: { rangedAttack: 2 } },
    Defense: { text: '+1 AC while wearing Light, Medium or Heavy armor (included).', bonuses: { armouredAc: 1 } },
    'Great Weapon Fighting': { text: 'Damage dice of 1 or 2 count as 3 for a Melee weapon you hold with two hands (Two-Handed or Versatile).' },
    'Two-Weapon Fighting': { text: 'The extra attack of the Light property adds your ability modifier to its damage.' },
  } },
  subclasses: {
    champion: { features: {
      'Improved Critical': { text: 'Attacks with weapons and Unarmed Strikes are a Critical Hit on a 19 or 20.' },
      'Remarkable Athlete': { text: 'Advantage on Initiative rolls and Strength (Athletics) checks. After a Critical Hit you can move up to half your Speed without Opportunity Attacks.', bonuses: { adv: ['initiative'] } },
      'Additional Fighting Style': { picks: [{ type: 'fightingStyle', count: { 7: 1 } }] },
      'Heroic Warrior': { text: 'In combat, when you start your turn without Heroic Inspiration, you can give it to yourself.' },
      'Superior Critical': { text: 'Attacks with weapons and Unarmed Strikes are a Critical Hit on an 18, 19 or 20.' },
      Survivor: { text: 'Advantage on Death Saves, and an 18 or 19 counts as a 20 on them. At the start of each of your turns while Bloodied (and not at 0) you regain 5 + your Constitution modifier Hit Points.', deathSaveAdv: true, rolls: [heal('5', 'con', { label: 'Heroic Rally' })] },
    } },
  },
}

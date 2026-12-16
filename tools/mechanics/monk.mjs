import { long, pool, heal, roll, temp, save, MARTIAL, times, TYPES } from './_h.mjs'
const F = "Monk's Focus"

export default {
  class: {
    spellAbility: 'wis', abilityPriority: ['dex', 'wis', 'con', 'str', 'int', 'cha'], weapons: ['simple', 'martialLight'],
    features: {
      'Martial Arts': { text: 'Without armor or a Shield, and with only Monk weapons (Simple Melee weapons and Martial Melee weapons with the Light property) or Unarmed Strikes: use Dexterity for attacks and damage, use your Martial Arts die for damage, and make one Unarmed Strike as a Bonus Action. Grapple and Shove can use Dexterity for the save DC.', martialArts: MARTIAL, rolls: [roll('Martial Arts die', MARTIAL)] },
      'Bonus Unarmed Strike': null, 'Martial Arts Die': null, 'Dexterous Attacks': null,
      'Unarmored Defense': { text: 'Without armor or a Shield your AC is 10 + your Dexterity and Wisdom modifiers.', unarmored: { ability: 'wis', shield: false } },
      [F]: { text: 'Focus Points: as many as your Monk level. They fuel your Monk features. Save DC 8 + your Wisdom modifier + Proficiency Bonus.', limit: 'short', count: 'level' },
      'Flurry of Blows': { text: 'Two Unarmed Strikes as a Bonus Action (three from level 10).', ...pool(F) },
      'Patient Defense': { text: 'Bonus Action: Disengage. For 1 Focus Point: Disengage and Dodge, and from level 10 Temporary Hit Points from two Martial Arts dice.', ...pool(F), effect: 'dodge', rolls: [temp({ 10: '2d8', 11: '2d10', 17: '2d12' })] },
      'Step of the Wind': { text: 'Bonus Action: Dash. For 1 Focus Point: Disengage and Dash, and your jump distance is doubled this turn. From level 10 you can take a willing creature within 5 ft with you.', ...pool(F) },
      'Unarmored Movement': { text: 'Extra Speed without armor or a Shield (included).', speedByLevel: { 2: 10, 6: 15, 10: 20, 14: 25, 18: 30 }, needs: 'noArmor' },
      'Uncanny Metabolism': { text: 'When you roll Initiative: regain all Focus Points, and Hit Points equal to your Monk level plus a roll of your Martial Arts die.', ...long(), refill: { pool: F }, rolls: [heal(MARTIAL, 'level')] },
      'Deflect Attacks': { text: 'Reaction when an attack that deals Bludgeoning, Piercing or Slashing damage hits you (any type from level 13): the damage is lower by 1d10 + your Dexterity modifier + your Monk level.', rolls: [roll('Reduce by', '1d10', '', { add: 'level+dex' })] },
      'Slow Fall': { text: 'Reaction when you fall: the damage is 5 times your Monk level lower.' },
      'Extra Attack': { attacks: 2 },
      'Stunning Strike': { text: 'Once per turn when you hit with a Monk weapon or Unarmed Strike: the target makes a Constitution save or is Stunned until the start of your next turn. On a success its Speed is halved and the next attack against it has Advantage, until then.', ...pool(F), ...save('con', 'wis') },
      'Empowered Strikes': { text: 'Your Unarmed Strikes can deal Force damage instead of their normal type.' },
      Evasion: { text: 'Dexterity save for half damage: none on a success, half on a failure. Not while Incapacitated.' },
      'Acrobatic Movement': { text: 'Without armor or a Shield you can move along walls and over liquids on your turn without falling during the move.' },
      'Heightened Focus': null,
      'Self-Restoration': { text: 'At the end of each of your turns you can end Charmed, Frightened or Poisoned on yourself. Going without food and drink gives you no Exhaustion.' },
      'Deflect Energy': { text: 'Deflect Attacks works against every damage type.' },
      'Disciplined Survivor': { text: 'Proficiency in all saving throws. When you fail a save you can spend 1 Focus Point to reroll it, and must use the new roll.', saves: ['str', 'dex', 'con', 'int', 'wis', 'cha'], ...pool(F) },
      'Perfect Focus': { text: "When you roll Initiative and don't use Uncanny Metabolism, you regain Focus Points until you have 4.", refill: { pool: F, amount: '4', upTo: true } },
      'Superior Defense': { text: 'At the start of your turn: for 1 minute, Resistance to all damage except Force.', ...pool(F, 3), effect: { id: 'superior-defense', resist: TYPES, text: 'Resistance to all damage except Force, for 1 minute or until you are Incapacitated.' } },
      'Body and Mind': { text: 'Your Dexterity and Wisdom scores increase by 4, to a maximum of 25 (included).', abilityGain: { dex: 4, wis: 4 } },
    },
    add: { 3: [{ name: 'Redirect Attack', text: "When Deflect Attacks reduces the damage to 0: a creature within 5 ft (melee attack) or 60 ft (ranged) makes a Dexterity save or takes damage of the attack's type.", ...pool(F), ...save('dex', 'wis'), rolls: [roll('Damage', times(2, MARTIAL), "the attack's type", { add: 'dex', save: 'dex' })] }] },
  },
  subclasses: {
    'open-hand': { features: {
      'Open Hand Technique': { text: 'When you hit with a Flurry of Blows attack, choose one. Addle: no Opportunity Attacks until the start of its next turn. Push: Strength save or pushed up to 15 ft. Topple: Dexterity save or Prone.', ...save('str', 'wis') },
      'Wholeness of Body': { text: 'Bonus Action: regain Hit Points.', ...long('wis'), rolls: [heal(MARTIAL, 'wis')] },
      'Fleet Step': { text: 'When you take a Bonus Action other than Step of the Wind, you can also use Step of the Wind right after it.' },
      'Quivering Palm': { text: 'When you hit with an Unarmed Strike: start vibrations that last as many days as your Monk level. End them with an action, or instead of one of your attacks, on the same plane: the target makes a Constitution save against Force damage (half on a success). One creature at a time.', ...pool(F, 4), rolls: [roll('Damage', '10d12', 'Force', { save: 'con' })], ...save('con', 'wis') },
    } },
  },
}

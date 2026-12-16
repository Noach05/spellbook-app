import { long, pool, hit, ask, save } from './_h.mjs'
const CD = 'Channel Divinity'

export default {
  class: {
    spellAbility: 'cha', abilityPriority: ['str', 'cha', 'con', 'wis', 'dex', 'int'], prepareWhen: 'one',
    add: { 1: [{ name: 'Spellcasting', text: 'Cast with Charisma, a Holy Symbol as focus. After a long rest you can replace one prepared spell with another Paladin spell you have slots for.' }] },
    features: {
      'Lay on Hands': { text: 'Bonus Action: touch a creature (or yourself) and give it Hit Points from your pool of 5 times your Paladin level. For 5 points you can end the Poisoned condition instead.', ...long('5*level'), action: 'healPool' },
      'Weapon Mastery': { text: 'You can use the mastery properties of the weapons you picked.', picks: [{ type: 'weapon', count: { 1: 2 } }], ...ask('long', 'You can change your Weapon Mastery weapons.', 'picks:weapon') },
      'Fighting Style': { text: 'A Fighting Style feat of your choice, or Blessed Warrior.', picks: [{ type: 'fightingStyle', count: { 2: 1 } }] },
      "Paladin's Smite": { text: 'Divine Smite is always prepared, and you can cast it once per long rest without a slot.', spells: ['Divine Smite'], spellsFree: 'longRest' },
      [CD]: { text: 'Fuels your Channel Divinity features. Saves use your spell save DC.', limit: 'short', shortRestRegain: 1, countByLevel: { 3: 2, 11: 3 } },
      'Divine Sense': { text: 'Bonus Action: for 10 minutes you know where Celestials, Fiends and Undead within 60 ft are and what they are, and you sense consecrated or desecrated places and objects.', ...pool(CD) },
      'Extra Attack': { attacks: 2 },
      'Faithful Steed': { text: 'Find Steed is always prepared, and you can cast it once per long rest without a slot.', spells: ['Find Steed'], spellsFree: 'longRest' },
      'Aura of Protection': { text: 'You and your allies within 10 ft (30 ft from level 18) add your Charisma modifier (minimum +1) to saves (included for you). Not while you are Incapacitated.', bonuses: { fromAbility: { saves: 'cha' } } },
      'Abjure Foes': { text: 'Magic action: as many creatures as your Charisma modifier, within 60 ft, make a Wisdom save or are Frightened for 1 minute or until they take damage. They can only move, take an action or take a Bonus Action on their turns.', ...pool(CD), ...save('wis', 'cha') },
      'Aura of Courage': { text: 'You and your allies in your Aura of Protection are immune to the Frightened condition.' },
      'Radiant Strikes': { text: 'Hits with a Melee weapon or Unarmed Strike deal extra Radiant damage.', rolls: [hit('Radiant Strikes (melee)', '1d8', 'Radiant', { always: true })] },
      'Restoring Touch': { text: 'Lay on Hands can also end Blinded, Charmed, Deafened, Frightened, Paralyzed or Stunned, for 5 points each.' },
      'Aura Expansion': { text: 'Your Aura of Protection reaches 30 ft.' },
    },
  },
  options: { fightingStyle: {
    'Blessed Warrior': { text: 'Two Cleric cantrips of your choice. They count as Paladin spells for you.', classes: ['paladin'], spellChoice: { key: 'blessedWarrior', list: 'Cleric', picks: [{ level: 0, count: 2 }] } },
  } },
  subclasses: {
    devotion: { features: {
      'Sacred Weapon': { text: 'When you take the Attack action, imbue a Melee weapon you hold for 10 minutes: add your Charisma modifier (minimum +1) to attack rolls with it, it can deal Radiant damage, and it sheds Bright Light 20 ft and Dim Light 20 ft further.', ...pool(CD), effect: { id: 'sacred-weapon', bonuses: { fromAbility: { weaponAttack: 'cha' } }, text: 'Your Charisma modifier is added to attacks with the weapon, which can deal Radiant damage and sheds light. 10 minutes.' } },
      'Aura of Devotion': { text: 'You and your allies in your Aura of Protection are immune to the Charmed condition.' },
      'Smite of Protection': { text: 'When you cast Divine Smite, you and your allies in your Aura of Protection have Half Cover until the start of your next turn.' },
      'Holy Nimbus': { text: 'Bonus Action, 10 minutes: Advantage on saves forced by Fiends and Undead, enemies that start their turn in your Aura of Protection take Radiant damage, and the aura is filled with sunlight.', ...long(), restoreSlot: 5, rolls: [{ label: 'Aura damage', type: 'Radiant', add: 'cha+pb' }] },
    } },
  },
}

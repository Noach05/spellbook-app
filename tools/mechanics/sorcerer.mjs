import { long, pool, ask, opt } from './_h.mjs'
const SP = 'Font of Magic'

export default {
  class: {
    spellAbility: 'cha', abilityPriority: ['cha', 'con', 'dex', 'wis', 'int', 'str'], prepareWhen: 'level',
    add: { 1: [{ name: 'Spellcasting', text: 'Cast with Charisma, an Arcane Focus as focus. When you gain a Sorcerer level you can replace one prepared spell and one cantrip.' }] },
    features: {
      'Innate Sorcery': { text: 'Bonus Action, 1 minute: your spell save DC is 1 higher and you have Advantage on the attack rolls of your Sorcerer spells.', ...long(2), effect: { id: 'innate-sorcery', bonuses: { spellDc: 1 }, adv: ['spellAttack'], text: 'Spell save DC +1 and Advantage on spell attacks. 1 minute.' } },
      [SP]: { text: 'Sorcery Points: as many as your Sorcerer level. Turn a spell slot into points equal to its level (no action), or points into a slot as a Bonus Action. A level 1 slot costs 2, level 2 costs 3, level 3 costs 5 (from Sorcerer level 5), level 4 costs 6 (from 7) and level 5 costs 7 (from 9). Slots you make vanish when you finish a long rest.', ...long('level'), action: 'fontOfMagic' },
      Metamagic: { text: 'Change a spell as you cast it with one of your Metamagic options. When you gain a Sorcerer level you can replace one.', picks: [{ type: 'metamagic', count: { 2: 2, 10: 4, 17: 6 } }] },
      'Sorcerous Restoration': { text: 'After a short rest, regain Sorcery Points up to half your Sorcerer level (rounded down).', ...long(), refill: { pool: SP, amount: 'level/2' }, ...ask('short', 'You can regain Sorcery Points, up to half your Sorcerer level.', 'use') },
      'Sorcery Incarnate': { text: 'With no uses of Innate Sorcery left you can start it for 2 Sorcery Points. While it is active you can use two Metamagic options on each spell.', ...pool(SP, 2), effect: 'innate-sorcery' },
      'Arcane Apotheosis': { text: 'While Innate Sorcery is active, you can use one Metamagic option on each of your turns without spending Sorcery Points.' },
    },
  },
  options: { metamagic: {
    'Careful Spell': { text: 'Creatures of your choice, as many as your Charisma modifier, succeed on their save against your spell and take no damage if a success would mean half.', ...pool(SP) },
    'Distant Spell': { text: 'Double the range of a spell with a range of 5 ft or more, or make a range of Touch 30 ft.', ...pool(SP) },
    'Empowered Spell': { text: "Reroll as many of a spell's damage dice as your Charisma modifier and use the new rolls. You can use this with another Metamagic option.", ...pool(SP) },
    'Extended Spell': { text: 'Double the duration of a spell that lasts 1 minute or longer, up to 24 hours. You have Advantage on saves to keep Concentration on it.', ...pool(SP) },
    'Heightened Spell': { text: 'One target has Disadvantage on saves against the spell.', ...pool(SP, 2) },
    'Quickened Spell': { text: 'Cast a spell with a casting time of an action as a Bonus Action. Not on a turn where you cast another spell of level 1 or higher.', ...pool(SP, 2) },
    'Subtle Spell': { text: 'Cast without Verbal, Somatic or Material components, except materials that have a cost or are consumed.', ...pool(SP) },
    'Twinned Spell': { text: "Raise the spell's effective level by 1, for a spell that can target one more creature with a higher level slot.", ...pool(SP) },
  } },
  subclasses: {
    draconic: { features: {
      'Draconic Resilience': { text: 'Your Hit Point maximum is higher by your Sorcerer level (included). Without armor your AC is 10 + your Dexterity and Charisma modifiers.', hpPerLevel: 1, unarmored: { ability: 'cha' } },
      'Elemental Affinity': { text: 'Choose a damage type of dragons.', options: ['Acid', 'Cold', 'Fire', 'Lightning', 'Poison'].map(t => opt(t, `Resistance to ${t} damage. Add your Charisma modifier to one damage roll of a spell that deals ${t} damage (included in the cast dialog).`, { resist: [t], spellDamageTypes: [t] })) },
      'Dragon Wings': { text: 'Bonus Action: wings for 1 hour, with a Fly Speed of 60 ft.', ...long(), restorePool: SP, restoreCost: 3, effect: { id: 'dragon-wings', text: 'Fly Speed of 60 ft for 1 hour.' } },
      'Dragon Companion': { text: 'You can cast Summon Dragon without Material components, and once per long rest without a slot. You can cast it without Concentration: it then lasts 1 minute.', spells: ['Summon Dragon'], spellsFree: 'longRest' },
    } },
  },
}

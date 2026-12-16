import { long, pool, roll, heal, ask, opt, hit } from './_h.mjs'
const WS = 'Wild Shape', LAND = 'Circle of the Land Spells'
const land = (name, spellsAt) => opt(name, Object.entries(spellsAt).map(([l, s]) => `Level ${l}: ${s.join(', ')}.`).join(' '), { spellsAt })
const aid = { 3: '2d6', 10: '3d6', 14: '4d6' }

export default {
  class: {
    spellAbility: 'wis', abilityPriority: ['wis', 'con', 'dex', 'int', 'cha', 'str'],
    add: { 1: [{ name: 'Spellcasting', text: 'Cast with Wisdom, a Druidic Focus as focus. After a long rest you can change your prepared spells: any Druid spells of levels you have slots for. When you gain a Druid level you can replace one cantrip.' }] },
    features: {
      Druidic: { text: 'You know Druidic and can leave hidden messages in it. Speak with Animals is always prepared.', spells: ['Speak with Animals'] },
      'Primal Order': { text: 'Choose your sacred role.', options: [
        opt('Magician', 'One extra Druid cantrip. Add your Wisdom modifier (minimum +1) to Intelligence (Arcana or Nature) checks.', { cantripBonus: 1, skillBonus: { skills: ['Arcana', 'Nature'], ability: 'wis', min: 1 } }),
        opt('Warden', 'Proficiency with Martial weapons and training with Medium armor.', { proficiencies: { weapons: ['martial'], armor: ['medium'] } })] },
      'Wild Companion': { text: 'Magic action: spend a use of Wild Shape (or a spell slot) to cast Find Familiar without Material components. The familiar is Fey and disappears when you finish a long rest.', ...pool(WS) },
      [WS]: {
        text: 'Bonus Action: become a Beast whose form you know, for half your Druid level in hours. You gain Temporary Hit Points equal to your Druid level and use its stat block, but keep your Hit Points, Intelligence, Wisdom, Charisma, features, and skill and save proficiencies. You cannot cast spells, but you keep Concentration. Known forms: 4 of CR 1/4 without a Fly Speed; 6 of CR 1/2 from level 4; 8 of CR 1, also flying, from level 8. Leave the form as a Bonus Action.',
        limit: 'short', shortRestRegain: 1, countByLevel: { 2: 2, 6: 3, 17: 4 }, tempHp: 'level', ...ask('long', 'You can replace one of your known Wild Shape forms.'),
        effect: { id: 'wild-shape', text: 'You are in a Beast form: use its stat block for AC, Speed, attacks, STR, DEX and CON. You cannot cast spells, but you keep Concentration.' },
      },
      'Wild Resurgence': { text: 'Once on each of your turns, with no uses of Wild Shape left, you can spend a spell slot to get one use back. Once per long rest you can spend a use of Wild Shape to get a level 1 slot back.', ...long(), spends: { [WS]: 1 }, gainSlot: 1, restoreSlot: 1, restoreFor: WS },
      'Elemental Fury': { text: 'Choose how the elements flow through you.', options: [
        opt('Potent Spellcasting', 'Add your Wisdom modifier to the damage of your Druid cantrips (included in the cast dialog).', { cantripDamageMod: true }),
        opt('Primal Strike', "Once on each of your turns, when you hit with a weapon or a Beast form's attack: extra Cold, Fire, Lightning or Thunder damage (your choice).", { rolls: [hit('Primal Strike', { 7: '1d8', 15: '2d8' }, 'Cold, Fire, Lightning or Thunder')] })] },
      'Improved Elemental Fury': { text: 'Potent Spellcasting: Druid cantrips with a range of 10 ft or more reach 300 ft further. Primal Strike: 2d8 instead of 1d8.' },
      'Beast Spells': { text: 'You can cast spells in a Beast form, except ones with a Material component that has a cost or is consumed.' },
      Archdruid: { text: 'When you roll Initiative with no uses of Wild Shape left, you regain one. Once per long rest you can turn uses of Wild Shape into one spell slot: 2 spell levels per use.', refill: { pool: WS, amount: '1', upTo: true } },
    },
  },
  subclasses: {
    land: { features: {
      [LAND]: { text: 'The spells of your land are always prepared.', ...ask('long', 'You can choose another land for your circle spells.', 'option'), options: [
        land('Arid', { 3: ['Blur', 'Burning Hands', 'Fire Bolt'], 5: ['Fireball'], 7: ['Blight'], 9: ['Wall of Stone'] }),
        land('Polar', { 3: ['Fog Cloud', 'Hold Person', 'Ray of Frost'], 5: ['Sleet Storm'], 7: ['Ice Storm'], 9: ['Cone of Cold'] }),
        land('Temperate', { 3: ['Misty Step', 'Shocking Grasp', 'Sleep'], 5: ['Lightning Bolt'], 7: ['Freedom of Movement'], 9: ['Tree Stride'] }),
        land('Tropical', { 3: ['Acid Splash', 'Ray of Sickness', 'Web'], 5: ['Stinking Cloud'], 7: ['Polymorph'], 9: ['Insect Plague'] })] },
      "Land's Aid": { text: 'Magic action, a 10-foot-radius Sphere within 60 ft: creatures of your choice make a Constitution save against Necrotic damage (half on a success), and one creature in the area regains Hit Points.', ...pool(WS),
        rolls: [roll('Damage', aid, 'Necrotic', { save: 'con' }), heal(aid)] },
      'Natural Recovery': { text: 'Once per long rest you can cast one of your circle spells without a slot (tick the use here). Also once per long rest, after a short rest, you can recover spell slots with a combined level of up to half your Druid level (rounded up), none of level 6 or higher.', ...long(), action: 'arcaneRecovery', ...ask('short', 'You can recover spell slots: combined level up to half your Druid level (rounded up).', 'arcaneRecovery') },
      "Nature's Ward": { text: 'You are immune to the Poisoned condition and have the Resistance of your land.', optionOf: LAND, options: [['Arid', 'Fire'], ['Polar', 'Cold'], ['Temperate', 'Lightning'], ['Tropical', 'Poison']]
        .map(([n, t]) => opt(n, `You are immune to the Poisoned condition and have Resistance to ${t} damage.`, { resist: [t] })) },
      "Nature's Sanctuary": { text: "Magic action: spectral trees in a 15-foot Cube within 120 ft for 1 minute. You and your allies have Half Cover there, and your allies have your Nature's Ward Resistance. Move it up to 60 ft as a Bonus Action.", ...pool(WS) },
    } },
  },
}

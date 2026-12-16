import { long, roll, ask, hit, resists, TYPES } from './_h.mjs'
const free = (spell, text) => ({ text, spells: [spell], spellsFree: 'atWill' })
const arcanum = level => ({ name: `Mystic Arcanum (level ${level})`, text: `A level ${level} Warlock spell of your choice, cast once per long rest without a slot.`, spellChoice: { key: 'arcanum' + level, list: 'Warlock', free: 'longRest', picks: [{ level, count: 1 }] } })

export default {
  class: {
    spellAbility: 'cha', abilityPriority: ['cha', 'con', 'dex', 'wis', 'int', 'str'], prepareWhen: 'level', pact: true,
    features: {
      'Eldritch Invocations': { text: 'Invocations of your choice. When you gain a Warlock level you can replace one of them.', picks: [{ type: 'invocation', count: { 1: 1, 2: 3, 5: 5, 7: 6, 9: 7, 12: 8, 15: 9, 18: 10 } }] },
      'Pact Magic': { text: 'Cast with Charisma, an Arcane Focus as focus. All your slots are of the same level and come back on a short rest. When you gain a Warlock level you can replace one prepared spell and one cantrip.' },
      'Magical Cunning': { text: 'A 1-minute rite: regain Pact Magic slots, up to half your maximum (rounded up). All of them from level 20.', ...long(), action: 'magicalCunning' },
      'Contact Patron': { text: "Contact Other Plane is always prepared. Once per long rest you can cast it without a slot to contact your patron, and you succeed on the spell's save.", spells: ['Contact Other Plane'], spellsFree: 'longRest' },
      'Mystic Arcanum': null,
      'Eldritch Master': { text: 'Magical Cunning gives back all your Pact Magic slots.' },
    },
    add: { 11: [arcanum(6)], 13: [arcanum(7)], 15: [arcanum(8)], 17: [arcanum(9)] },
  },
  options: { invocation: {
    'Agonizing Blast': { text: 'Add your Charisma modifier to the damage rolls of one of your damaging Warlock cantrips (included).', pickCantrip: true, spellDamageMod: ['picked'] },
    'Armor of Shadows': free('Mage Armor', 'Cast Mage Armor on yourself without a slot.'),
    'Ascendant Step': free('Levitate', 'Cast Levitate on yourself without a slot.'),
    "Devil's Sight": { text: 'You see normally in Dim Light and Darkness, also magical Darkness, within 120 ft.' },
    'Eldritch Spear': { text: 'One of your damaging Warlock cantrips with a range of 10 ft or more reaches further: 30 ft times your Warlock level.', pickCantrip: true },
    'Fiendish Vigor': free('False Life', 'Cast False Life on yourself without a slot. The die always counts as its maximum.'),
    'Gaze of Two Minds': { text: 'Bonus Action: touch a willing creature and perceive through its senses until the end of your next turn. Extend it with a Bonus Action each turn. Within 60 ft of each other you can cast spells as if you were in its space.' },
    Lifedrinker: { text: 'Once per turn when you hit with your pact weapon: extra damage, and you can spend a Hit Die to regain its roll plus your Constitution modifier.', rolls: [hit('Lifedrinker (pact weapon)', '1d6', 'Necrotic, Psychic or Radiant')] },
    'Mask of Many Faces': free('Disguise Self', 'Cast Disguise Self without a slot.'),
    'Master of Myriad Forms': free('Alter Self', 'Cast Alter Self without a slot.'),
    'Misty Visions': free('Silent Image', 'Cast Silent Image without a slot.'),
    'One with Shadows': free('Invisibility', 'In Dim Light or Darkness, cast Invisibility on yourself without a slot.'),
    'Otherworldly Leap': free('Jump', 'Cast Jump on yourself without a slot.'),
    'Pact of the Blade': { text: 'Bonus Action: conjure a Simple or Martial Melee weapon, or bond with a magic weapon you touch. You are proficient with it and can use it as a focus. It can use Charisma for attack and damage rolls (included when that is higher) and deal Necrotic, Psychic or Radiant damage. The bond ends when you bond with another weapon, when it is more than 5 ft away for 1 minute, or when you die.', attackAbility: 'cha', proficiencies: { weapons: ['martialMelee'] } },
    'Pact of the Chain': free('Find Familiar', 'Cast Find Familiar as a Magic action without a slot. It can also be an Imp, Pseudodragon, Quasit, Skeleton, Slaad Tadpole, Sphinx of Wonder, Sprite or Venomous Snake. With the Attack action you can give up one attack to let the familiar attack with its Reaction.'),
    'Pact of the Tome': { text: 'After a rest you can conjure a Book of Shadows. It is a focus, and while you carry it three cantrips and two level 1 rituals of your choice, from any class, are prepared.', spellChoice: { key: 'pactOfTheTome', list: 'any', picks: [{ level: 0, count: 3 }, { level: 1, count: 2, ritual: true }] }, ...ask('any', 'You can conjure your Book of Shadows.') },
    'Repelling Blast': { text: 'When one of your Warlock cantrips with an attack roll hits a Large or smaller creature, you can push it up to 10 ft straight away.', pickCantrip: true },
    'Thirsting Blade': { text: 'You can attack twice with your pact weapon when you take the Attack action.', attacks: 2 },
    'Visions of Distant Realms': free('Arcane Eye', 'Cast Arcane Eye without a slot.'),
    'Whispers of the Grave': free('Speak with Dead', 'Cast Speak with Dead without a slot.'),
    'Witch Sight': { text: 'Truesight with a range of 30 ft.' },
  } },
  subclasses: {
    fiend: { features: {
      "Dark One's Blessing": { text: 'When you reduce an enemy to 0 Hit Points, or someone else does so within 10 ft of you: Temporary Hit Points equal to your Charisma modifier plus your Warlock level.', tempHp: 'level+cha' },
      "Dark One's Own Luck": { text: 'Add 1d10 to an ability check or save, after seeing the roll. Once per roll.', ...long('cha'), rolls: [roll('Add', '1d10')] },
      'Fiendish Resilience': { text: 'Resistance to a damage type of your choice, until you choose another.', ...ask('any', 'You can choose another damage type to resist.', 'option'), options: resists(TYPES) },
      'Hurl Through Hell': { text: "Once per turn when you hit with an attack: the target makes a Charisma save or disappears until the end of your next turn, is Incapacitated and takes Psychic damage if it isn't a Fiend.", ...long(), restoreSlot: 1, rolls: [roll('Damage', '8d10', 'Psychic', { save: 'cha' })] },
    } },
  },
}

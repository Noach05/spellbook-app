import { long, pool, roll, skills, BARDIC } from './_h.mjs'
const BI = 'Bardic Inspiration'
const expertise = { choice: { type: 'expertise', count: 2, from: 'any' } }

export default {
  class: {
    spellAbility: 'cha', abilityPriority: ['cha', 'dex', 'con', 'wis', 'int', 'str'], prepareWhen: 'level',
    features: {
      [BI]: { text: 'Bonus Action: another creature within 60 ft that can see or hear you gets your Bardic Inspiration die. Once within the next hour, when it fails a D20 Test, it can roll the die and add it.', ...long('cha'), rolls: [roll('Inspiration die', BARDIC)] },
      Expertise: { text: 'Expertise in two of your skill proficiencies.', ...expertise },
      'Jack of All Trades': { text: 'Half your Proficiency Bonus on ability checks with skills you are not proficient in (included).', jackOfAllTrades: true },
      'Font of Inspiration': { text: 'All uses of Bardic Inspiration also come back on a short rest, and you can spend a spell slot to get one back.', shortRestFor: BI, restoreSlot: 1, restoreFor: BI },
      Countercharm: { text: 'Reaction when you or a creature within 30 ft fails a save against being Charmed or Frightened: it rerolls with Advantage.' },
      'Magical Secrets': { text: 'You can also prepare spells from the Cleric, Druid and Wizard lists. They count as Bard spells.', spellLists: ['Cleric', 'Druid', 'Wizard'], noCantrips: true },
      'Superior Inspiration': { text: 'When you roll Initiative you regain uses of Bardic Inspiration until you have two.', refill: { pool: BI, amount: '2', upTo: true } },
      'Words of Creation': { text: 'Power Word Heal and Power Word Kill are always prepared, and can target a second creature within 10 ft of the first.', spells: ['Power Word Heal', 'Power Word Kill'] },
    },
    add: {
      1: [{ name: 'Spellcasting', text: 'Cast with Charisma, a Musical Instrument as focus. When you gain a Bard level you can replace one prepared spell and one cantrip.' }],
      9: [{ name: 'Expertise (level 9)', text: 'Expertise in two more of your skill proficiencies.', ...expertise }],
    },
  },
  subclasses: {
    lore: { features: {
      'Bonus Proficiencies': { ...skills(3) },
      'Cutting Words': { text: 'Reaction when a creature you can see within 60 ft makes a damage roll or succeeds on an ability check or attack roll: roll your Bardic Inspiration die and subtract it.', ...pool(BI), rolls: [roll('Subtract', BARDIC)] },
      'Magical Discoveries': { text: 'Two spells of your choice from the Cleric, Druid or Wizard list (cantrips, or a level you have slots for) are always prepared.', spellChoice: { key: 'magicalDiscoveries', list: 'Cleric/Druid/Wizard', picks: [{ level: 3, count: 2, upTo: true }] } },
      'Peerless Skill': { text: 'When you fail an ability check or attack roll, roll your Bardic Inspiration die and add it. If it still fails, the use is not spent.', ...pool(BI), rolls: [roll('Add', BARDIC)] },
    } },
  },
}

import { short, hit, roll, ask, save } from './_h.mjs'
const SNEAK = Object.fromEntries(Array.from({ length: 10 }, (_, i) => [2 * i + 1, `${i + 1}d6`]))
const expertise = { choice: { type: 'expertise', count: 2, from: 'any' } }

export default {
  class: {
    spellAbility: 'int', abilityPriority: ['dex', 'con', 'int', 'wis', 'cha', 'str'], weapons: ['simple', 'martialFinesse', 'martialLight'],
    features: {
      Expertise: { text: 'Expertise in two of your skill proficiencies.', ...expertise },
      'Sneak Attack': { text: "Once per turn, extra damage when you hit with a Finesse or Ranged weapon and have Advantage, or an ally who isn't Incapacitated is within 5 ft of the target and you don't have Disadvantage.", rolls: [hit('Sneak Attack', SNEAK)] },
      "Thieves' Cant": { text: "You know Thieves' Cant and one other language of your choice." },
      'Weapon Mastery': { text: 'You can use the mastery properties of the weapons you picked.', picks: [{ type: 'weapon', count: { 1: 2 } }], ...ask('long', 'You can change your Weapon Mastery weapons.', 'picks:weapon') },
      'Cunning Action': { text: 'Bonus Action: Dash, Disengage or Hide.' },
      'Steady Aim': { text: "Bonus Action, if you haven't moved this turn: Advantage on your next attack this turn. Your Speed is 0 until the end of the turn.", effect: { id: 'steady-aim', adv: ['attack'], speedZero: true, turns: 0, text: 'Advantage on your next attack this turn; your Speed is 0 until the end of the turn.' } },
      'Cunning Strike': { text: "Give up Sneak Attack dice for an effect. Poison (1d6, you need a Poisoner's Kit): Constitution save or Poisoned for 1 minute, new save each turn. Trip (1d6, Large or smaller): Dexterity save or Prone. Withdraw (1d6): move up to half your Speed without Opportunity Attacks.", ...save('con', 'dex') },
      'Poison (Cost: 1d6)': null, 'Trip (Cost: 1d6)': null, 'Withdraw (Cost: 1d6)': null,
      'Uncanny Dodge': { text: 'Reaction when an attacker you can see hits you: halve the damage (rounded down).' },
      Evasion: { text: 'Dexterity save for half damage: none on a success, half on a failure. Not while Incapacitated.' },
      'Reliable Talent': { text: 'On checks with a skill or tool you are proficient in, a d20 of 9 or lower counts as 10 (included for skills).', reliable: ['proficient'] },
      'Improved Cunning Strike': { text: 'You can use two Cunning Strike effects at once, and pay for both.' },
      'Devious Strikes': { text: 'More Cunning Strike effects. Daze (2d6): Constitution save or on its next turn it can only move, take an action or take a Bonus Action. Knock Out (6d6): Constitution save or Unconscious for 1 minute or until it takes damage, new save each turn. Obscure (3d6): Dexterity save or Blinded until the end of its next turn.', ...save('con', 'dex') },
      'Daze (Cost: 2d6)': null, 'Knock Out (Cost: 6d6)': null, 'Obscure (Cost: 3d6)': null,
      'Slippery Mind': { text: 'Proficiency in Wisdom and Charisma saves.', saves: ['wis', 'cha'] },
      Elusive: { text: "Attacks against you can't have Advantage unless you are Incapacitated." },
      'Stroke of Luck': { text: 'When you fail a D20 Test you can turn the roll into a 20.', ...short() },
    },
    add: { 6: [{ name: 'Expertise (level 6)', text: 'Expertise in two more of your skill proficiencies.', ...expertise }] },
  },
  subclasses: {
    thief: { features: {
      'Fast Hands': { text: "Bonus Action: a Dexterity (Sleight of Hand) check to pick a lock or disarm a trap with Thieves' Tools or to pick a pocket; or the Utilize action; or the Magic action to use a magic item that needs it." },
      'Second-Story Work': { text: 'A Climb Speed equal to your Speed, and jumps can use Dexterity instead of Strength.' },
      'Supreme Sneak': { text: "New Cunning Strike effect, Stealth Attack (1d6): the attack doesn't end Invisible from the Hide action if you end the turn behind Three-Quarters or Total Cover." },
      'Use Magic Device': { text: 'You can attune to four magic items. When you spend charges of an item, roll 1d6: on a 6 they are not spent. You can use any Spell Scroll with Intelligence; above level 1 you need an Intelligence (Arcana) check, DC 10 + the spell level, or the scroll is lost.', attunement: 4, rolls: [roll('Charges (kept on a 6)', '1d6')] },
      "Thief's Reflexes": { text: 'You take two turns in the first round of combat: at your Initiative and at your Initiative minus 10.' },
    } },
  },
}

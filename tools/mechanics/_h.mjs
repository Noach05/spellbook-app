// Short ways to write feature mechanics (see rules/SCHEMA.md for what the fields mean).
export const long = (count, more) => ({ limit: 'long', ...(count ? { count } : {}), ...more })
export const short = (count, more) => ({ limit: 'short', ...(count ? { count } : {}), ...more })
/** Spends [cost] uses of another feature. */
export const pool = (name, cost = 1, more) => ({ pool: name, ...(cost > 1 ? { cost } : {}), ...more })
export const roll = (label, dice, type = '', more) => ({ label, dice, ...(type ? { type } : {}), ...more })
export const heal = (dice, add, more) => ({ label: 'Heal', heal: true, dice, ...(add ? { add } : {}), ...more })
export const temp = (dice, add, more) => ({ label: 'Temporary Hit Points', heal: true, temp: true, dice, ...(add ? { add } : {}), ...more })
/** Extra damage on a weapon hit. */
export const hit = (label, dice, type = '', more) => ({ label, dice, ...(type ? { type } : {}), onHit: true, ...more })
export const ask = (rest, text, action) => ({ restPrompt: [{ rest, text, ...(action ? { action } : {}) }] })
export const opt = (name, text, more) => ({ name, text, ...more })
export const skills = (count, from = 'any') => ({ choice: { type: 'skills', count, from } })
export const save = (ability, dc) => ({ save: { ability, dc } })
export const TYPES = ['Acid', 'Bludgeoning', 'Cold', 'Fire', 'Lightning', 'Necrotic', 'Piercing', 'Poison', 'Psychic', 'Radiant', 'Slashing', 'Thunder']
export const ELEMENTS = ['Acid', 'Cold', 'Fire', 'Lightning', 'Thunder']
export const BPS = ['Bludgeoning', 'Piercing', 'Slashing']
/** One option per damage type, each with Resistance. */
export const resists = types => types.map(t => opt(t, `Resistance to ${t} damage.`, { resist: [t] }))

/** Bardic Inspiration, Martial Arts and the dice of the psionic subclasses, by class level. */
export const BARDIC = { 1: '1d6', 5: '1d8', 10: '1d10', 15: '1d12' }
export const MARTIAL = { 1: '1d6', 5: '1d8', 11: '1d10', 17: '1d12' }
export const times = (n, dice) => Object.fromEntries(Object.entries(dice).map(([l, d]) => [l, n + d.slice(1)]))
export const PSIONIC = { 3: '1d6', 5: '1d8', 11: '1d10', 17: '1d12' }
export const PSIONIC_COUNT = { 3: 4, 5: 6, 9: 8, 13: 10, 17: 12 }

const fill = t => Object.fromEntries(Array.from({ length: 18 }, (_, i) => i + 3).map(l => [l, t[Math.max(...Object.keys(t).map(Number).filter(k => k <= l))]]))
/** Wizard spells for a fighter or rogue. */
export const THIRD_CASTER = {
  spellAbility: 'int', spellList: ['Wizard'], cantrips: fill({ 3: 2, 10: 3 }),
  prepared: fill({ 3: 3, 4: 4, 7: 5, 8: 6, 10: 7, 11: 8, 13: 9, 14: 10, 16: 11, 19: 12, 20: 13 }),
  slots: fill({ 3: [2], 4: [3], 7: [4, 2], 10: [4, 3], 13: [4, 3, 2], 16: [4, 3, 3], 19: [4, 3, 3, 1] }),
}

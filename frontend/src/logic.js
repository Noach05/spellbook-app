// Pure game logic (no React). Mirrors what the Kotlin port needs; covered by logic.test.js.
export const SCHEMA_VERSION = 2
export const COINS = ['pp', 'gp', 'ep', 'sp', 'cp']                 // display order, highest first
export const COIN_CP = { pp: 1000, gp: 100, ep: 50, sp: 10, cp: 1 } // value in copper pieces
export const COIN_NAME = { pp: 'Platinum', gp: 'Gold', ep: 'Electrum', sp: 'Silver', cp: 'Copper' }
export const EMPTY_WALLET = { pp: 0, gp: 0, ep: 0, sp: 0, cp: 0 }

export const totalCp = w => COINS.reduce((t, k) => t + (w[k] || 0) * COIN_CP[k], 0)
export const fmtGp = cp => (cp / 100).toLocaleString(undefined, { maximumFractionDigits: 2 }) + ' gp'
export const coinWeightLb = w => COINS.reduce((t, k) => t + (w[k] || 0), 0) / 50   // 50 coins = 1 lb
export const itemsWeightLb = items => items.reduce((t, i) => t + (i.weight || 0) * (i.qty || 0), 0)
export const carryCapacityLb = str => 15 * str

export const gain = (w, n, coin) => ({ ...w, [coin]: (w[coin] || 0) + n })

// Change is given in pp/gp/sp/cp (never electrum), largest coins first.
const makeChange = (w, cp, below) => {
  for (const k of ['pp', 'gp', 'sp', 'cp']) {
    if (COIN_CP[k] >= below) continue
    const n = Math.floor(cp / COIN_CP[k]); w[k] = (w[k] || 0) + n; cp -= n * COIN_CP[k]
  }
}

// Pay a price (in copper). Spends the smallest coins first, then breaks one larger coin and gives change.
// Returns the new wallet, or null if there is not enough money.
export function pay(wallet, priceCp) {
  if (priceCp < 0 || totalCp(wallet) < priceCp) return null
  const w = { ...EMPTY_WALLET, ...wallet }; let rem = priceCp
  const asc = [...COINS].reverse()
  for (const k of asc) { const n = Math.min(w[k], Math.floor(rem / COIN_CP[k])); w[k] -= n; rem -= n * COIN_CP[k] }
  if (rem > 0) {
    const k = asc.find(c => w[c] > 0 && COIN_CP[c] >= rem)
    w[k] -= 1; makeChange(w, COIN_CP[k] - rem, COIN_CP[k])
  }
  return w
}

// Convert n coins of one type into another. Moving up leaves any remainder in the original coin.
// Returns the new wallet, or null if invalid.
export function convert(wallet, from, to, n) {
  if (from === to || n <= 0 || (wallet[from] || 0) < n) return null
  const value = n * COIN_CP[from], give = Math.floor(value / COIN_CP[to])
  if (give === 0) return null
  const used = (give * COIN_CP[to]) / COIN_CP[from]
  return { ...wallet, [from]: wallet[from] - used, [to]: (wallet[to] || 0) + give }
}

// Rewrite everything as pp/gp/sp/cp using the fewest coins.
export function consolidate(wallet) {
  const w = { ...EMPTY_WALLET }; makeChange(w, totalCp(wallet), Infinity); return w
}

// Fill in fields that older saved characters do not have (call when loading from the backend).
export const normalizeChar = c => ({
  class: 'wizard', background: null, subclass: null, feats: [], skills: [], expertise: [], cantrips: [], spellbook: [],
  prepared: [], slotsUsed: [], featureUses: {}, inventory: [], ...c,
  currency: { ...EMPTY_WALLET, ...(c.currency || {}) }, schemaVersion: SCHEMA_VERSION,
})

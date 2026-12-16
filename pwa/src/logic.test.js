import test from 'node:test'
import assert from 'node:assert/strict'
import { pay, convert, consolidate, totalCp, normalizeChar, carryCapacityLb, coinWeightLb } from './logic.js'

const W = o => ({ pp: 0, gp: 0, ep: 0, sp: 0, cp: 0, ...o })

test('pay exact amount', () => assert.deepEqual(pay(W({ gp: 5 }), 300), W({ gp: 2 })))
test('pay gives change in smaller coins', () => assert.deepEqual(pay(W({ gp: 1 }), 30), W({ sp: 7 })))
test('pay spends small coins first and breaks a larger one', () => assert.deepEqual(pay(W({ gp: 2, sp: 5 }), 230), W({ sp: 2 })))
test('pay fails when too poor', () => assert.equal(pay(W({ gp: 2, sp: 5 }), 300), null))
test('pay never gives electrum as change', () => assert.equal(pay(W({ pp: 1 }), 1).ep, 0))
test('pay keeps total value correct', () => {
  const w = W({ pp: 3, gp: 4, ep: 2, sp: 7, cp: 9 }), after = pay(w, 1234)
  assert.equal(totalCp(after), totalCp(w) - 1234)
})
test('convert down and up', () => {
  assert.deepEqual(convert(W({ gp: 3 }), 'gp', 'sp', 3), W({ sp: 30 }))
  assert.deepEqual(convert(W({ sp: 15 }), 'sp', 'gp', 15), W({ sp: 5, gp: 1 }))
  assert.equal(convert(W({ sp: 5 }), 'sp', 'gp', 5), null)
})
test('consolidate', () => assert.deepEqual(consolidate(W({ cp: 250, sp: 15 })), W({ gp: 4 })))
test('weights', () => { assert.equal(carryCapacityLb(10), 150); assert.equal(coinWeightLb(W({ gp: 100 })), 2) })
test('normalizeChar fills missing fields', () => {
  const c = normalizeChar({ id: 'x', name: 'Old' })
  assert.deepEqual(c.inventory, []); assert.equal(c.currency.gp, 0); assert.equal(c.schemaVersion, 2)
})

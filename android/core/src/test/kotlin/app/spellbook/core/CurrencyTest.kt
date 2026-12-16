package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Coins, weights and older characters. Started as a port of the tests of the first web version. */
class CurrencyTest {
    @Test fun `pay exact amount`() = assertEquals(Wallet(gp = 2), pay(Wallet(gp = 5), 300))

    @Test fun `pay gives change in smaller coins`() = assertEquals(Wallet(sp = 7), pay(Wallet(gp = 1), 30))

    @Test fun `pay spends small coins first and breaks a larger one`() = assertEquals(Wallet(sp = 2), pay(Wallet(gp = 2, sp = 5), 230))

    @Test fun `pay fails when too poor`() = assertNull(pay(Wallet(gp = 2, sp = 5), 300))

    @Test fun `pay never gives electrum as change`() = assertEquals(0, pay(Wallet(pp = 1), 1)!!.ep)

    @Test fun `pay keeps total value correct`() {
        val w = Wallet(pp = 3, gp = 4, ep = 2, sp = 7, cp = 9)
        assertEquals(totalCp(w) - 1234, totalCp(pay(w, 1234)!!))
    }

    @Test fun `convert down and up`() {
        assertEquals(Wallet(sp = 30), convert(Wallet(gp = 3), Coin.GP, Coin.SP, 3))
        assertEquals(Wallet(sp = 5, gp = 1), convert(Wallet(sp = 15), Coin.SP, Coin.GP, 15))
        assertNull(convert(Wallet(sp = 5), Coin.SP, Coin.GP, 5))
    }

    @Test fun consolidate() = assertEquals(Wallet(gp = 4), consolidate(Wallet(cp = 250, sp = 15)))

    @Test fun weights() {
        assertEquals(150, carryCapacityLb(10))
        assertEquals(2.0, coinWeightLb(Wallet(gp = 100)))
    }

    @Test fun `normalizeChar fills missing fields`() {
        val c = CharacterJson.decode("""{ "id": "x", "name": "Old" }""")
        assertEquals(emptyList(), c.inventory)
        assertEquals(0, c.currency.gp)
        assertEquals(2, c.schemaVersion)
    }

    // Kotlin-only extras

    @Test fun `pay rejects negative prices`() = assertNull(pay(Wallet(gp = 1), -1))

    @Test fun `pay with electrum gives change`() = assertEquals(Wallet(sp = 2), pay(Wallet(ep = 1), 30))

    @Test fun `convert electrum`() {
        assertEquals(Wallet(ep = 1, gp = 1), convert(Wallet(ep = 3), Coin.EP, Coin.GP, 3))
        assertEquals(Wallet(ep = 2), convert(Wallet(gp = 1), Coin.GP, Coin.EP, 1))
        assertNull(convert(Wallet(gp = 1), Coin.GP, Coin.GP, 1))
    }

    @Test fun `partial currency fills in zero`() {
        val c = CharacterJson.decode("""{ "id": "x", "currency": { "gp": 3 } }""")
        assertEquals(Wallet(gp = 3), c.currency)
    }

    @Test fun formatting() {
        assertEquals("12.34 gp", fmtGp(1234).replace(',', '.'))
        assertEquals("3 gp · 2 sp", shownWallet(Wallet(gp = 3, sp = 2)))
        assertEquals("no coins", shownWallet(Wallet()))
    }
}

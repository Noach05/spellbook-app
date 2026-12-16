package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BonusLinesTest {
    @Test fun `lines go back and forth`() {
        val b = Bonuses(1, mapOf("str" to 1, "all" to 2), mapOf("Arcana" to 3), mapOf("int" to 2), mapOf("str" to 19), 1, 10, 1, 1, 2, 3, adv = listOf("save:wis"), dis = listOf("attack"))
        assertEquals(b, b.toLines().toBonuses())
        assertEquals(BonusType.entries.toSet(), b.toLines().map { it.type }.toSet())
        assertNull(emptyList<BonusLine>().toBonuses())
        assertEquals(mapOf("str" to 3), listOf(BonusLine(BonusType.SAVE, "str", 1), BonusLine(BonusType.SAVE, "str", 2)).toBonuses()!!.saves)
        assertEquals("+1 Strength saving throws", BonusLine(BonusType.SAVE, "str", 1).text)
        assertEquals("Advantage on Wisdom saves", BonusLine(BonusType.ADVANTAGE, "save:wis").text)
    }

    @Test fun `item types`() {
        for (t in ITEM_TYPES) {
            val i = Equipment("x").withType(t)
            assertEquals(t, i.itemType)
            assertNull(Homebrew("x", item = i.copy(name = "x")).problem(HbStep.DETAILS, Fixtures.srd, emptyList()), t)
        }
        val sword = Equipment("x").withType("Weapon").withWeapon(WeaponParts("1d8", "Slashing", "1d10"))
        assertEquals(Fixtures.srd.item("Longsword")!!.damage, sword.damage)
        assertEquals(WeaponParts("1d8", "Slashing", "1d10"), sword.weaponParts)
        assertEquals(WeaponParts("1d8 + 1d6", "Cold"), sword.withWeapon(WeaponParts("1d8 + 1d6", "Cold")).weaponParts)
        assertEquals("1d8 + 1d6", sword.withWeapon(WeaponParts("1d8+1d6", "Cold")).damageOptions().single().second.toString())
    }
}

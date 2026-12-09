package app.spellbook.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CharacterTest {
    private val r = Fixtures.srd

    // Creation

    @Test fun `assigning a used value swaps the two abilities`() {
        val pool = STANDARD_ARRAY
        val a = assignAbility(pool, WIZARD_ARRAY_ASSIGNMENT, "str", 15)
        assertEquals(15, pool[a.getValue("str")])
        assertEquals(8, pool[a.getValue("int")])
        assertEquals(6, a.values.toSet().size)
    }

    @Test fun `duplicate rolls are matched by value`() {
        val pool = listOf(12, 12, 10, 10, 8, 8)
        val a = assignAbility(pool, DEFAULT_ASSIGNMENT, "str", 10)
        assertEquals(10, pool[a.getValue("str")])
        assertEquals(6, a.values.toSet().size)
        // Picking the value it already has swaps with its twin: the scores stay the same.
        val twin = assignAbility(pool, DEFAULT_ASSIGNMENT, "str", 12)
        assertEquals(ABILITIES.map { pool[DEFAULT_ASSIGNMENT.getValue(it)] }, ABILITIES.map { pool[twin.getValue(it)] })
    }

    @Test fun `background bonus and final scores`() {
        val sage = r.background("Sage")!!
        val two = backgroundBonus(sage, false, "int", "con")
        assertEquals(mapOf("int" to 2, "con" to 1), two)
        val ab = finalAbilities(STANDARD_ARRAY, WIZARD_ARRAY_ASSIGNMENT, two)
        assertEquals(17, ab["int"]); assertEquals(14, ab["con"]); assertEquals(8, ab["str"])
        assertEquals(mapOf("con" to 1, "int" to 1, "wis" to 1), backgroundBonus(sage, true, "int", "con"))
        assertFalse(canCreate("Ann", STANDARD_ARRAY, WIZARD_ARRAY_ASSIGNMENT, false, "int", "int"))
        assertFalse(canCreate(" ", STANDARD_ARRAY, WIZARD_ARRAY_ASSIGNMENT, false, "int", "con"))
        assertFalse(canCreate("Ann", listOf(2, 10, 10, 10, 10, 10), DEFAULT_ASSIGNMENT, true, "int", "con"))
        assertTrue(canCreate("Ann", STANDARD_ARRAY, WIZARD_ARRAY_ASSIGNMENT, false, "int", "con"))
    }

    @Test fun `scores are capped at 20`() =
        assertEquals(20, finalAbilities(listOf(20, 10, 10, 10, 10, 10), DEFAULT_ASSIGNMENT, mapOf("str" to 2))["str"])

    @Test fun `4d6 drop lowest is between 3 and 18`() {
        val rng = Random(1)
        repeat(200) { assertTrue(roll4d6(rng) in 3..18) }
    }

    @Test fun `basic maths`() {
        assertEquals(-1, mod(8)); assertEquals(-1, mod(9)); assertEquals(0, mod(10)); assertEquals(2, mod(15))
        assertEquals(2, proficiency(1)); assertEquals(2, proficiency(4)); assertEquals(3, proficiency(5))
        assertEquals("+2", signed(2)); assertEquals("-1", signed(-1)); assertEquals("+0", signed(0))
    }

    @Test fun `json round trip keeps the backend field names`() {
        val c = Fixtures.golden("level4-evoker.json")
        val text = CharacterJson.encode(c)
        assertTrue("\"class\": \"wizard\"" in text)
        assertTrue("\"schemaVersion\": 2" in text)
        assertEquals(c, CharacterJson.decode(text))
    }

    @Test fun `file store saves lists and deletes`() {
        val dir = kotlin.io.path.createTempDirectory("chars").toFile()
        val store = FileCharacterStore(dir)
        val c = Fixtures.golden("level4-evoker.json")
        store.save(c)
        assertEquals(listOf(c), store.all())
        store.delete(c.id)
        assertEquals(emptyList(), store.all())
    }
}

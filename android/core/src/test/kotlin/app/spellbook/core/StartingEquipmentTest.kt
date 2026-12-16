package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StartingEquipmentTest {
    private val srd = Fixtures.srd
    private val all = if (Fixtures.hasExpanded) Fixtures.all else srd
    private var n = 0

    private fun start(cls: String, bg: String, options: List<StartOption>, picks: Map<Pair<Int, Int>, String>): Character {
        val b = srd.backgrounds.first { it.name == bg }
        return newCharacter("x", "Test", "Human", cls, b, ABILITIES.associateWith { 10 }).withStartingEquipment(srd, options, picks) { "i${n++}" }
    }

    @Test fun `every class and background has options with items the rules know`() {
        val texts = all.classes.values.map { it.name to it.equipment } + all.backgrounds.map { it.name to it.equipment }
        for ((name, text) in texts) {
            val o = all.startOptions(text)
            assertEquals(if (name == "Fighter") listOf("A", "B", "C") else listOf("A", "B"), o.map { it.label }, name)
            assertTrue(o.last().items.isEmpty() && o.last().gp >= 50, name)
            for (i in o.dropLast(1).flatMap { it.items }) if (i.choices.isEmpty()) assertNotNull(all.item(i.name), "$name: ${i.name}")
            assertTrue(o[0].items.size >= 3 && o[0].gp > 0, name)
        }
    }

    @Test fun `amounts and plurals`() {
        val o = srd.startOptions("Choose A or B: (A) 2 Daggers, 20 Arrows, 2 Pouches, Oil (3 flasks), Book (prayers), Gaming Set (same as above), 14 GP; or (B) 50 GP")
        assertEquals(listOf("Dagger" to 2, "Arrow" to 20, "Pouch" to 2, "Oil" to 3, "Book" to 1, "Gaming Set" to 1), o[0].items.map { it.name to it.qty })
        assertEquals("prayers", o[0].items[4].note)
        assertEquals(null, o[0].items[5].note)
        assertTrue("Dice Set" in o[0].items[5].choices)
        assertEquals(14, o[0].gp); assertEquals(50, o[1].gp)
        assertTrue(srd.startOptions(null).isEmpty())
    }

    @Test fun `a cleric puts on the armour and adds up the gold`() {
        val o = listOf(srd.startOptions(srd.classes.getValue("cleric").equipment)[0], srd.startOptions(srd.backgrounds.first { it.name == "Acolyte" }.equipment)[0])
        assertFalse(startPicksDone(o, emptyMap()))
        val picks = o.flatMapIndexed { a, x -> x.items.mapIndexedNotNull { b, i -> if (i.choices.isEmpty()) null else (a to b) to "Amulet" } }.toMap()
        assertTrue(startPicksDone(o, picks))
        val c = start("cleric", "Acolyte", o, picks)
        assertEquals(15, c.currency.gp)
        assertEquals(setOf("Chain Shirt", "Shield"), c.inventory.filter { it.equipped }.map { it.name }.toSet())
        assertEquals(2, c.inventory.single { it.name == "Amulet" }.qty)
        assertEquals(15, SheetInfo(srd, c.copy(level = 1)).armourClass) // 13 + DEX 0 + 2
        assertEquals(10, c.inventory.single { it.name == "Parchment" }.qty)
    }

    @Test fun `two gold options give only gold`() {
        val o = listOf(srd.startOptions(srd.classes.getValue("wizard").equipment)[1], srd.startOptions(srd.backgrounds.first { it.name == "Sage" }.equipment)[1])
        val c = start("wizard", "Sage", o, emptyMap())
        assertTrue(c.inventory.isEmpty()); assertEquals(105, c.currency.gp)
    }
}

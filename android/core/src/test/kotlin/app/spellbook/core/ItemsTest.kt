package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Material components, charges and what items change. */
class ItemsTest {
    private val rules = Fixtures.srd
    private val wizard = Character("x", level = 10)
    private fun spell(n: String) = assertNotNull(rules.spells.find { it.name == n }, n)
    private fun check(s: String, vararg items: Item, targets: Int = 1) = SheetInfo(rules, wizard.copy(inventory = items.toList())).checkComponents(spell(s), targets)

    @Test fun `every price in every spell is read`() {
        val price = Regex("""\d[\d,]*\s*\+?\s*(PP|GP|EP|SP|CP)\b""", RegexOption.IGNORE_CASE)
        for (s in (if (Fixtures.hasExpanded) Fixtures.all else rules).spells) {
            val m = s.pricedMaterials
            assertEquals(price.findAll(s.components).count(), m.size, "${s.name}: ${s.components}")
            for (x in m) {
                assertTrue(x.what.isNotBlank() && x.gp > 0 && x.count > 0, "${s.name}: $x")
                // Bought or added from the cast dialog: it has to count afterwards
                val c = SheetInfo(rules, wizard.copy(inventory = m.mapIndexed { i, y -> y.asItem("$i") })).checkComponents(s)
                if (Regex("weapon").containsMatchIn(x.what)) continue
                assertTrue(c.ok, "${s.name}: '${x.itemName}' doesn't count as ${x.what}")
            }
            if ("consumes" in s.components) assertTrue(m.isEmpty() || m.any { it.consumed } || s.name == "Gentle Repose", s.name)
        }
    }

    @Test fun `a component without a price needs a pouch or focus`() {
        assertTrue(check("Fireball").noFocus)
        assertTrue(check("Fireball", Item("1", "Component Pouch")).ok)
        assertTrue(check("Fireball", Item("1", "Orb")).ok)
        assertTrue(check("Fireball", Item("1", "Quarterstaff", focus = true)).ok)
        assertFalse(check("Fireball", Item("1", "Quarterstaff")).ok)
        assertTrue(check("Magic Missile").ok) // no Material component
        assertFalse(check("Revivify", Item("1", "Component Pouch")).ok) // doesn't replace the diamond
    }

    @Test fun `priced materials must be good enough and are used up when the spell says so`() {
        assertFalse(check("Revivify", Item("1", "Diamond", value = 299.0)).ok)
        assertFalse(check("Revivify", Item("1", "Diamond Dust", value = 300.0)).ok)
        val c = wizard.copy(inventory = listOf(Item("1", "Diamond", qty = 2, value = 300.0), Item("2", "Diamond", value = 1000.0)))
        val used = c.useMaterials(SheetInfo(rules, c).checkComponents(spell("Revivify")))
        assertEquals(listOf("1" to 1, "2" to 1), used.inventory.map { it.id to it.qty }) // the cheaper one
        assertEquals(listOf("2"), used.useMaterials(SheetInfo(rules, used).checkComponents(spell("Revivify"))).inventory.map { it.id })
        // Identify keeps its pearl
        val p = wizard.copy(inventory = listOf(Item("1", "Pearl", value = 100.0)))
        assertEquals(p, p.useMaterials(SheetInfo(rules, p).checkComponents(spell("Identify"))))
    }

    @Test fun `dust adds up`() {
        val c = wizard.copy(inventory = listOf(Item("1", "Diamond dust", qty = 5, value = 25.0)))
        val check = SheetInfo(rules, c).checkComponents(spell("Stoneskin")) // 100 GP
        assertEquals(mapOf("1" to 4), check.priced.single().use)
        assertEquals(1, c.useMaterials(check).inventory.single().qty)
    }

    @Test fun `one for every target, and a chosen replacement`() {
        val onyx = Item("1", "Black Onyx Stone", qty = 2, value = 150.0)
        assertTrue(check("Create Undead", onyx, targets = 2).ok)
        assertFalse(check("Create Undead", onyx, targets = 3).ok)
        val s = SheetInfo(rules, wizard.copy(inventory = listOf(Item("1", "Grandmother's heirloom"))))
        assertFalse(s.checkComponents(spell("Revivify")).ok)
        assertTrue(s.checkComponents(spell("Revivify"), picked = mapOf(0 to "1")).ok)
    }

    @Test fun `charges are read from the text`() {
        assertEquals(ItemCharges(3, RESET_LONG, "1d3"), rules.item("Cloak of Invisibility")!!.chargesInfo())
        assertEquals(ItemCharges(50, RESET_NONE), rules.item("Gem of Brightness")!!.chargesInfo())
        assertNull(rules.item("Longsword")!!.chargesInfo())
    }

    @Test fun `charges come back on a long rest, rolled when they are dice`() {
        val c = Character("x", level = 5, inventory = listOf(
            Item("cloak", "Cloak of Invisibility", chargesUsed = 3), Item("pearl", "Pearl of Power", chargesUsed = 1),
            Item("own", "Odd stone", charges = ItemCharges(4, RESET_SHORT, "2"), chargesUsed = 3), Item("gem", "Gem of Brightness", chargesUsed = 5)))
        val s = SheetInfo(rules, c)
        fun Character.used() = inventory.map { it.chargesUsed }
        assertEquals(listOf(3, 1, 1, 5), c.shortRest(s).used())
        val rested = c.longRest(s)
        assertEquals(listOf(3, 0, 1, 5), rested.used())
        assertEquals(listOf("cloak" to "1d3"), rested.chargeRolls(rules, RESET_LONG).map { (i, d) -> i.id to d })
        assertEquals(1, rested.spendCharges(rules, "cloak", -2).inventory[0].chargesUsed)
        assertEquals(3, c.spendCharges(rules, "cloak").inventory[0].chargesUsed) // never more than it has
    }

    @Test fun `the Amulet of the Devout has a charge`() {
        if (!Fixtures.hasExpanded) return
        for (n in listOf("+1 Amulet of the Devout", "Amulet of the Devout, +1")) {
            val i = Item("1", n, equipped = true, attuned = true)
            assertEquals(ItemCharges(1, RESET_LONG), Fixtures.all.chargesOf(i))
            assertTrue(Fixtures.all.isFocus(i))
            val bare = Character("x", cls = "cleric", level = 5)
            assertEquals(SheetInfo(Fixtures.all, bare).saveDc + 1, SheetInfo(Fixtures.all, bare.copy(inventory = listOf(i))).saveDc)
        }
    }

    @Test fun `item bonuses count while attuned`() {
        val ring = Equipment("Ring of Testing", attunement = true, bonuses = Bonuses(ac = 1, saves = mapOf("str" to 1), skills = mapOf("Arcana" to 2),
            abilities = mapOf("int" to 2), abilityMin = mapOf("str" to 19), initiative = 3, speed = 10, spellDc = 1, adv = listOf("save:dex")))
        val r = rules.copyWith(items = rules.items + ring)
        fun sheet(attuned: Boolean) = SheetInfo(r, Character("x", level = 1, abilities = ABILITIES.associateWith { 10 },
            inventory = listOf(Item("1", "Ring of Testing", equipped = true, attuned = attuned))))
        val off = sheet(false); val on = sheet(true)
        assertEquals(off.armourClass + 1, on.armourClass)
        assertEquals(off.saveBonus("str") + 1 + 4, on.saveBonus("str")) // +1, and STR 19
        assertEquals(off.saveBonus("wis"), on.saveBonus("wis"))
        assertEquals(19 to 12, on.ability("str") to on.ability("int"))
        assertEquals(10, off.ability("str"))
        assertEquals(off.initiative + 3, on.initiative)
        assertEquals(off.saveDc + 1 + 1, on.saveDc)
        assertTrue(on.d20("save", "dex").adv && !off.d20("save", "dex").adv)
    }
}

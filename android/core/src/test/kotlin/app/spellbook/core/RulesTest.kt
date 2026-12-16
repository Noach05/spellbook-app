package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RulesTest {
    @Test fun `wizard class with evoker subclass attached`() {
        val w = Fixtures.srd.classes.getValue("wizard")
        assertEquals("Wizard", w.name)
        assertEquals(6, w.hitDie)
        assertEquals(listOf(4, 3), w.slots[4])
        val evo = assertNotNull(w.subclasses["evocation"])
        assertEquals("Evoker", evo.name)
        assertEquals("Evocation", evo.features[3]!!.first { it.grant != null }.grant!!.school)
    }

    @Test fun `every record is tagged with its pack`() {
        val r = Fixtures.all
        assertTrue(r.spells.all { it.pack != null })
        assertTrue(r.spells.all { it.level in 0..9 })
        assertEquals("srd", r.packs.first().id)
        assertNotNull(r.packs.first().attribution)
    }

    @Test fun `srd only build has no expanded records`() {
        assertTrue(Fixtures.srd.spells.none { it.expanded })
        assertTrue(Fixtures.srd.feats.none { it.pack == "expanded" })
    }

    @Test fun `expanded pack adds records`() {
        if (!Fixtures.hasExpanded) return
        val r = Fixtures.all
        assertTrue(r.feats.any { it.name == "Lucky" && it.pack == "expanded" })
        assertTrue(r.spells.size > Fixtures.srd.spells.size)
    }

    @Test fun `choice from any or a list`() {
        val r = Fixtures.srd
        val human = r.race("Human")!!.traits.first { it.skillGrant != null }.skillGrant!!
        assertEquals(18, human.options(r.skillNames).size)
        val elf = r.race("Elf")!!.traits.first { it.skillGrant != null }.skillGrant!!
        assertEquals(listOf("Insight", "Perception", "Survival"), elf.options(r.skillNames))
    }

}

/** Standard array for a wizard, from the rules: INT 15, DEX 14, CON 13, WIS 12, CHA 10, STR 8. */
val WIZARD_ARRAY: Map<String, Int> = arrayAssignment(Fixtures.srd.classes.getValue("wizard"))

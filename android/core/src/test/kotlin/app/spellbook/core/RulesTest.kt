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

    @Test fun `book tags`() {
        assertEquals("SRD5.5", Spell("A", source = listOf("SRD5.5", "PHB5.5")).bookTag)
        assertEquals("XGE14", Spell("A", source = listOf("XGE14"), pack = "expanded").bookTag)
        assertEquals("XGE14 / TCE14", Subclass("A", source = listOf("XGE14", "TCE14"), pack = "expanded").bookTag)
        assertEquals("Homebrew", Feat("A", pack = HOMEBREW).bookTag)
        assertEquals("SRD5.5", Race("A", pack = "srd").bookTag)
        assertTrue(SheetInfo(Fixtures.srd, Fixtures.golden("level4-evoker.json")).features.filter { it.src != "Feat" }.all { it.book == "SRD5.5" })
    }

    @Test fun `species are grouped by book`() {
        val books = listOf(Book("SRD5.5", "System"), Book("PHB5.5", "Handbook"), Book("XGE14", "Guide"))
        val r = Fixtures.srd.copyWith(books = books, races = listOf(
            Race("Elf", source = listOf("SRD5.5", "PHB5.5")), Race("Aasimar", source = listOf("PHB5.5")), Race("Mine", pack = HOMEBREW), Race("Old", pack = "srd")))
        assertEquals(listOf("SRD5.5: Elf, Old", "PHB5.5: Elf, Aasimar", "Homebrew: Mine"),
            r.speciesBooks.map { b -> b.name + ": " + b.species.joinToString { it.name } })
        assertEquals("Handbook (PHB5.5)", r.speciesBooks[1].label)
        assertEquals(listOf("SRD5.5"), r.onlyBooks(setOf("SRD5.5")).speciesBooks.map { it.name })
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

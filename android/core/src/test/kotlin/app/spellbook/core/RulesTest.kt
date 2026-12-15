package app.spellbook.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Shared fixtures: the real rule packs in backend/rules and golden characters in test resources. */
object Fixtures {
    val rulesDir = File(System.getProperty("rulesDir") ?: "../../backend/rules")
    val hasExpanded get() = File(rulesDir, "expanded").isDirectory
    val srd: Rules by lazy { RulesLoader(FileRuleSource(rulesDir), listOf("srd")).load() }
    val all: Rules by lazy { RulesLoader(FileRuleSource(rulesDir), listOf("srd", "expanded")).load() }
    fun golden(name: String): Character =
        CharacterJson.decode(Fixtures::class.java.getResource("/golden/$name")!!.readText())
}

class RulesTest {
    @Test fun `loader produces the backend keys`() {
        val json = RulesLoader(FileRuleSource(Fixtures.rulesDir), listOf("srd")).loadJson()
        for (k in listOf("classes/wizard", "spells/level-0", "spells/level-1", "races", "feats", "backgrounds", "skills", "_packs")) {
            assertTrue(k in json, "missing key $k")
        }
    }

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

    @Test fun `later pack replaces a record with the same name`() {
        val dir = kotlin.io.path.createTempDirectory("rules").toFile()
        File(dir, "a/feats").mkdirs(); File(dir, "b/feats").mkdirs()
        File(dir, "a/feats/feats.json").writeText("""[{"name":"X","text":"old"},{"name":"Y","text":"y"}]""")
        File(dir, "b/feats/feats.json").writeText("""[{"name":"X","text":"new"}]""")
        val r = RulesLoader(FileRuleSource(dir), listOf("a", "b", "missing")).load()
        assertEquals(listOf("Y", "X"), r.feats.map { it.name })
        assertEquals("new", r.feat("X")!!.text)
        assertEquals("b", r.feat("X")!!.pack)
        assertEquals(listOf("a", "b"), r.packs.map { it.id })
    }
}

/** Standard array for a wizard, from the rules: INT 15, DEX 14, CON 13, WIS 12, CHA 10, STR 8. */
val WIZARD_ARRAY: Map<String, Int> = arrayAssignment(Fixtures.srd.classes.getValue("wizard"))

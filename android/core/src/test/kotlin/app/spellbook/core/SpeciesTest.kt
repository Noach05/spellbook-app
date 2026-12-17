package app.spellbook.core

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What species can do besides the ones in the SRD. The private ones are skipped when that pack isn't there. */
class SpeciesTest {
    private val r get() = Fixtures.all
    private val scores = mapOf("str" to 14, "dex" to 14, "con" to 12, "int" to 10, "wis" to 10, "cha" to 10)
    private fun char(race: String, cls: String = "fighter", level: Int = 1) = Character("x", race = race, cls = cls, level = level, abilities = scores)
    private fun info(c: Character) = SheetInfo(r, c)
    private fun SheetInfo.f(name: String) = features.first { it.name == name }
    private fun item(name: String) = Item(id = name, name = name, equipped = true)

    @Test fun `every species refers to things that exist`() {
        val ids = r.effects.map { it.id }.toSet()
        for (race in r.races) {
            assertEquals(race.traits.map { it.name }.distinct().size, race.traits.size, race.name)
            assertTrue(race.traits.count { it.skillGrant != null } <= 1 && race.traits.count { it.lineage != null } <= 1, race.name)
            for (t in race.traits + race.traits.flatMap { it.options ?: emptyList() }) {
                for (s in t.spellsFor(20) + (t.lineage ?: emptyList()).flatMap { l -> l.spells.map { it.spell } }) assertNotNull(r.spells.find { it.name == s }, "${race.name}: $s")
                t.effect?.let { assertTrue(it in ids, "${race.name}: $it") }
                for (s in t.skills) assertTrue(s in r.skillNames, "${race.name}: $s")
            }
            for (lvl in listOf(1, 3, 5)) for (e in Economy.entries) info(char(race.name, level = lvl)).battleOptions(e)
        }
    }

    @Test fun `natural armour`() {
        assumeTrue(Fixtures.hasExpanded)
        val lizard = char("Lizardfolk")
        assertEquals(15, info(lizard).armourClass) // 13 + 2
        assertEquals(17, info(lizard.copy(inventory = listOf(item("Shield")))).armourClass)
        assertEquals(15, info(lizard.copy(inventory = listOf(item("Leather Armor")))).armourClass) // 11 + 2 is less
        assertEquals(16, info(lizard.copy(inventory = listOf(item("Chain Mail")))).armourClass)
        val tortle = char("Tortle")
        assertEquals(17, info(tortle).armourClass)
        assertEquals(19, info(tortle.copy(inventory = listOf(item("Shield")))).armourClass)
        val shell = info(tortle.useFeature(info(tortle), info(tortle).f("Shell Defense")))
        assertEquals(21, shell.armourClass)
        assertEquals(0, shell.speed)
        assertTrue(shell.hasEffect("prone"))
    }

    @Test fun `claws and bites are Unarmed Strikes`() {
        assumeTrue(Fixtures.hasExpanded)
        fun unarmed(c: Character) = info(c).weapons.first { it.name == UNARMED }.damage
        assertEquals("1d6 slashing", unarmed(char("Tabaxi")))
        assertEquals("1d6 slashing", unarmed(char("Tabaxi", "monk")))
        assertEquals("1d8 slashing", unarmed(char("Tabaxi", "monk", 5)))
        assertTrue(info(char("Human")).weapons.none { it.name == UNARMED })
    }

    @Test fun `spells of a species come with levels and are free once`() {
        assumeTrue(Fixtures.hasExpanded)
        assertEquals(listOf("Druidcraft"), info(char("Fairy")).alwaysPrepared)
        assertEquals(listOf("Druidcraft", "Faerie Fire", "Enlarge/Reduce"), info(char("Fairy", level = 5)).alwaysPrepared)
        assertEquals("longRest", info(char("Fairy", level = 5)).freeCasts["Faerie Fire"]?.mode)
        assertTrue(LevelUpInfo(r, char("Fairy", "druid", 0), LevelUpDraft()).cantripOptions.none { it.name == "Druidcraft" })
    }

    @Test fun `skills of a species`() {
        assumeTrue(Fixtures.hasExpanded)
        assertEquals(1, info(char("Tabaxi")).skillRank("Stealth"))
        val rogue = LevelUpInfo(r, char("Tabaxi", "rogue", 0), LevelUpDraft())
        assertFalse("Stealth" in rogue.classSkillOptions) // already has it
        assertTrue("Stealth" in rogue.expertiseOptions)
        // Astral Knowledge: changes after a long rest, so it isn't written on the character
        val d = LevelUpDraft(options = mapOf("Astral Knowledge" to "Arcana"))
        val gith = LevelUpInfo(r, char("Githyanki", level = 0), d).apply()
        assertFalse("Arcana" in gith.skills)
        assertEquals(1, info(gith).skillRank("Arcana"))
        assertEquals(0, info(gith.copy(featureOptions = mapOf("Astral Knowledge" to "History"))).skillRank("Arcana"))
        assertTrue("Astral Knowledge" in info(gith).restPrompts("long").map { it.first })
    }

    @Test fun `choices inside a species`() {
        assumeTrue(Fixtures.hasExpanded)
        val kobold = char("Kobold", "wizard", 0)
        val open = LevelUpInfo(r, kobold, LevelUpDraft())
        assertTrue(Step.OPTIONS in open.steps)
        assertEquals(1, LevelUpInfo(r, kobold, LevelUpDraft(options = mapOf("Kobold Legacy" to "Craftiness"))).featSkillCount)
        val sorcery = LevelUpInfo(r, kobold, LevelUpDraft(options = mapOf("Kobold Legacy" to "Draconic Sorcery")))
        assertTrue(Step.SPELL_CHOICE in sorcery.steps)
        assertFalse(Step.OPTIONS in LevelUpInfo(r, char("Kobold", "wizard", 1), LevelUpDraft()).steps)
        assertEquals(listOf("Kobold Legacy"), info(char("Kobold")).openChoices.map { it.name }) // an imported character
    }

    @Test fun `shifting and other uses`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = char("Shifter").copy(featureOptions = mapOf("Shifting" to "Beasthide"))
        val s = info(c)
        val f = s.f("Shifting: Beasthide")
        assertEquals(2, f.max)
        val on = info(c.useFeature(s, f))
        assertEquals(4, on.char.hp.temp)
        assertEquals(s.armourClass + 1, on.armourClass)
        assertNull(info(char("Shadar-Kai")).f("Blessing of the Raven Queen").effect)
        assertEquals("raven-queen", info(char("Shadar-Kai", level = 3)).f("Blessing of the Raven Queen").effect)
        assertEquals(4, info(char("Harengon")).initiative) // DEX 2 + proficiency 2
        assertEquals(4, info(char("Harengon").copy(feats = listOf("Alert"))).initiative) // the proficiency bonus counts once
        assertEquals("Surprise Attack", info(char("Bugbear")).hitRolls.single().first.name)
    }
}

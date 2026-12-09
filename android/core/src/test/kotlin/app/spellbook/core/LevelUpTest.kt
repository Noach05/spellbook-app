package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LevelUpTest {
    private val r = Fixtures.srd

    private fun newChar(race: String = "Human", bg: String = "Sage"): Character {
        val b = r.background(bg)!!
        val ab = finalAbilities(STANDARD_ARRAY, WIZARD_ARRAY_ASSIGNMENT, backgroundBonus(b, false, "int", "con"))
        return newCharacter("t-1", "Test", race, "wizard", b, ab) // INT 17, CON 14
    }

    /** Makes every choice the level needs (first options), checking each step can't be skipped. */
    private fun levelUp(c: Character, roll: Int = 4, subclass: String = "evocation", raceFeat: String = "Skilled"): Character {
        var d = LevelUpDraft()
        fun info() = LevelUpInfo(r, c, d)
        var i = 0
        while (true) {
            val inf = info()
            val step = inf.steps[i]
            if (step == Step.SUMMARY) return inf.apply()
            if (step != Step.HP || inf.lvl > 1) assertFalse(inf.canAdvance(step), "$step should need a choice")
            d = when (step) {
                Step.HP -> d.copy(roll = roll)
                Step.RACE_FEAT -> d.copy(raceFeats = listOf(raceFeat))
                Step.SKILLS -> {
                    var x = d.copy(classSkills = info().classSkillOptions.take(inf.classSkillCount))
                    d = x; x = x.copy(raceSkills = info().raceSkillOptions.take(inf.raceSkillCount))
                    d = x; x.copy(featSkills = info().featSkillOptions.take(info().featSkillCount))
                }
                Step.FEAT -> d.copy(feat = "Ability Score Improvement", asi = "int")
                Step.EXPERTISE -> d.copy(expertise = inf.expertiseOptions.take(inf.choice!!.count))
                Step.SUBCLASS -> d.copy(subclass = subclass)
                Step.GRANT -> d.copy(grant = inf.grantOptions.take(inf.grantCount).map { it.name })
                Step.SPELLS -> d.copy(
                    cantrips = inf.cantripOptions.take(inf.gainCantrips).map { it.name },
                    spells = inf.spellOptions.take(inf.gainSpells).map { it.name },
                )
                Step.SUMMARY -> d
            }
            assertTrue(info().canAdvance(step), "$step should be complete")
            i++
        }
    }

    @Test fun `level 1 human sage`() {
        val c0 = newChar()
        val inf = LevelUpInfo(r, c0, LevelUpDraft())
        assertEquals(listOf(Step.HP, Step.RACE_FEAT, Step.SKILLS, Step.SPELLS, Step.SUMMARY), inf.steps)
        assertEquals(6 + 2, inf.hpGain) // max hit die + CON
        val c1 = levelUp(c0)
        assertEquals(1, c1.level)
        assertEquals(Hp(8, 8), c1.hp)
        assertEquals(listOf("Magic Initiate (Wizard)", "Skilled"), c1.feats)
        // 2 background + 2 class + 1 Skillful + 3 Skilled
        assertEquals(8, c1.skills.size)
        assertEquals(c1.skills.size, c1.skills.toSet().size)
        assertEquals(3, c1.cantrips.size)
        assertEquals(6, c1.spellbook.size)
    }

    @Test fun `skilled feat adds skill picks only at level 1`() {
        val c0 = newChar()
        assertEquals(3, LevelUpInfo(r, c0, LevelUpDraft(raceFeats = listOf("Skilled"))).featSkillCount)
        assertEquals(0, LevelUpInfo(r, c0, LevelUpDraft(raceFeats = listOf("Savage Attacker"))).featSkillCount)
    }

    @Test fun `level 2 to 4 evoker`() {
        val c1 = levelUp(newChar())
        val inf2 = LevelUpInfo(r, c1, LevelUpDraft())
        assertEquals(listOf(Step.HP, Step.EXPERTISE, Step.SPELLS, Step.SUMMARY), inf2.steps)
        val c2 = levelUp(c1, roll = 4)
        assertEquals(8 + 4 + 2, c2.hp.max)
        assertEquals(1, c2.expertise.size)
        assertTrue(c2.expertise.first() in c2.skills)

        // Grant step appears only once a subclass with a grant is chosen
        assertEquals(listOf(Step.HP, Step.SUBCLASS, Step.SPELLS, Step.SUMMARY), LevelUpInfo(r, c2, LevelUpDraft()).steps)
        val inf3 = LevelUpInfo(r, c2, LevelUpDraft(subclass = "evocation"))
        assertEquals(listOf(Step.HP, Step.SUBCLASS, Step.GRANT, Step.SPELLS, Step.SUMMARY), inf3.steps)
        assertEquals(2, inf3.grantCount)
        assertTrue(inf3.grantOptions.all { it.school == "Evocation" && it.level in 1..2 })
        val c3 = levelUp(c2)
        assertEquals("evocation", c3.subclass)
        assertEquals(6 + 2 + 2 + 2, c3.spellbook.size)

        val inf4 = LevelUpInfo(r, c3, LevelUpDraft())
        assertEquals(listOf(Step.HP, Step.FEAT, Step.SPELLS, Step.SUMMARY), inf4.steps)
        assertEquals(0, inf4.grantCount) // no new slot level at 4
        val c4 = levelUp(c3)
        assertEquals(19, c4.ability("int"))
        assertEquals(4, c4.cantrips.size)
    }

    @Test fun `average and minimum hp`() {
        val c1 = levelUp(newChar())
        val inf = LevelUpInfo(r, c1, LevelUpDraft(roll = 1))
        assertEquals(4, inf.averageRoll)
        assertEquals(3, inf.hpGain) // 1 + 2
        val weak = c1.copy(abilities = c1.abilities + ("con" to 3)) // CON -4: still at least 1
        assertEquals(1, LevelUpInfo(r, weak, LevelUpDraft(roll = 1)).hpGain)
    }

    @Test fun `dwarven toughness adds 1 hp per level`() {
        val c0 = newChar(race = "Dwarf")
        assertEquals(6 + 2 + 1, LevelUpInfo(r, c0, LevelUpDraft()).hpGain)
        assertEquals(listOf(Step.HP, Step.SKILLS, Step.SPELLS, Step.SUMMARY), LevelUpInfo(r, c0, LevelUpDraft()).steps)
    }

    @Test fun `con increase applies to every level`() {
        val c3 = levelUp(levelUp(levelUp(newChar()))) // CON 14
        val before = c3.hp.max
        val d = LevelUpDraft(roll = 4, feat = "Ability Score Improvement", asi = "con") // CON 16: +1 mod
        val c4 = LevelUpInfo(r, c3, d).apply()
        assertEquals(before + (4 + 2) + 4, c4.hp.max) // roll + old mod, plus 1 for each of 4 levels
    }

    @Test fun `toggle respects the limit`() {
        assertEquals(listOf("a"), toggle(emptyList(), "a", 1))
        assertEquals(listOf("a"), toggle(listOf("a"), "b", 1))
        assertEquals(emptyList(), toggle(listOf("a"), "a", 1))
    }
}

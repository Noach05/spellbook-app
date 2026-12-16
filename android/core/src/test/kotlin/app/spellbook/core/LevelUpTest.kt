package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LevelUpTest {
    private var r = Fixtures.srd // a test may switch to Fixtures.all (expanded content)

    private fun newChar(race: String = "Human", bg: String = "Sage"): Character {
        val b = r.background(bg)!!
        val ab = finalAbilities(STANDARD_ARRAY, WIZARD_ARRAY, backgroundBonus(b, false, "int", "con"))
        return newCharacter("t-1", "Test", race, "wizard", b, ab) // INT 17, CON 14
    }

    /** Two +1s, INT first, never above 20. */
    private fun asiPoints(c: Character): List<String> {
        val a = c.abilities.toMutableMap()
        return List(2) { listOf("int", "con", "dex", "wis", "cha", "str").first { (a[it] ?: 10) < 20 }.also { k -> a[k] = (a[k] ?: 10) + 1 } }
    }

    /** Makes every choice the level needs (first options), checking each step can't be skipped. */
    private fun levelUp(c: Character, roll: Int = 4, subclass: String = "evocation", raceFeat: String = "Skilled", lineage: String = "high"): Character {
        var d = LevelUpDraft()
        fun info() = LevelUpInfo(r, c, d)
        var i = 0
        while (true) {
            val inf = info()
            val step = inf.steps[i]
            if (step == Step.SUMMARY) return inf.apply()
            val optional = step == Step.SPELLS && inf.needCantrips + inf.needSpells == 0 ||
                step == Step.SPELL_CHOICE && inf.spellChoiceFeatures.all { f -> f.spellChoice.picks.all { inf.spellChoiceNeed(f.spellChoice, it) == 0 } }
            if ((step != Step.HP || inf.lvl > 1) && !optional) assertFalse(inf.canAdvance(step), "$step should need a choice")
            d = when (step) {
                Step.HP -> d.copy(roll = roll)
                Step.LINEAGE -> d.copy(lineage = lineage)
                Step.RACE_FEAT -> d.copy(raceFeats = listOf(raceFeat))
                Step.SKILLS -> {
                    var x = d.copy(classSkills = info().classSkillOptions.take(inf.classSkillsNeeded))
                    d = x; x = x.copy(raceSkills = info().raceSkillOptions.take(inf.raceSkillsNeeded))
                    d = x; x.copy(featSkills = info().featSkillOptions.take(info().featSkillsNeeded))
                }
                Step.FEAT -> d.copy(feat = "Ability Score Improvement", asi = asiPoints(c))
                Step.EXPERTISE -> d.copy(expertise = inf.expertiseOptions.take(inf.choice!!.count))
                Step.SUBCLASS -> d.copy(subclass = subclass)
                Step.OPTIONS -> d.copy(options = inf.optionFeatures.associate { f -> f.name to f.options!!.last().name })
                Step.PICKS -> d // the wizard has none
                Step.GRANT -> d.copy(grant = inf.grantOptions.take(inf.grantCount).map { it.name })
                Step.SPELLS -> d.copy(
                    cantrips = inf.cantripOptions.take(inf.needCantrips).map { it.name },
                    spells = inf.spellOptions.sortedByDescending { it.level }.take(inf.needSpells).map { it.name },
                )
                Step.SPELL_CHOICE -> d.copy(featureSpells = inf.spellChoiceFeatures.map { it.spellChoice }.associate { sc ->
                    sc.key to sc.picks.flatMap { p -> inf.spellChoiceOptions(sc, p).take(p.count).map { it.name } }
                })
                Step.SUMMARY -> d
            }
            assertTrue(info().canAdvance(step), "$step should be complete")
            i++
        }
    }

    @Test fun `level 1 human sage`() {
        val c0 = newChar()
        val inf = LevelUpInfo(r, c0, LevelUpDraft())
        assertEquals(listOf(Step.HP, Step.RACE_FEAT, Step.SKILLS, Step.SPELLS, Step.SPELL_CHOICE, Step.SUMMARY), inf.steps)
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
        // Magic Initiate (Wizard) from Sage: 2 more cantrips and a level 1 spell, always prepared, free once per long rest
        val mi = c1.featureSpells.getValue("magicInitiateWizard")
        assertEquals(3, mi.size)
        assertTrue(mi.none { it in c1.cantrips })
        val s1 = SheetInfo(r, c1)
        assertEquals(5, s1.known.count { it.level == 0 })
        assertEquals(setOf(mi.last()), s1.freeCasts.keys)
    }

    @Test fun `skilled feat adds skill picks when taken`() {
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
        assertEquals(listOf(Step.HP, Step.SKILLS, Step.SPELLS, Step.SPELL_CHOICE, Step.SUMMARY), LevelUpInfo(r, c0, LevelUpDraft()).steps)
    }

    @Test fun `con increase applies to every level`() {
        val c3 = levelUp(levelUp(levelUp(newChar()))) // CON 14
        val before = c3.hp.max
        val d = LevelUpDraft(roll = 4, feat = "Ability Score Improvement", asi = listOf("con", "con")) // CON 16: +1 mod
        val c4 = LevelUpInfo(r, c3, d).apply()
        assertEquals(before + (4 + 2) + 4, c4.hp.max) // roll + old mod, plus 1 for each of 4 levels
    }

    private fun levelTo(target: Int, subclass: String): Character {
        var c = newChar()
        while (c.level < target) c = levelUp(c, subclass = subclass)
        return c
    }

    @Test fun `evoker levels 1 to 20`() {
        val c = levelTo(20, "evocation")
        assertEquals(20, c.level)
        assertEquals(5, c.cantrips.size)
        assertEquals(listOf(4, 3, 3, 3, 3, 2, 2, 1, 1), r.classes.getValue("wizard").slots[20])
        // HP: 6 + 2 at level 1, then roll 4 + CON 2 for 19 levels; spare ASI points raise CON 14 to 20 (+3 per level, retroactive)
        assertEquals(20, c.ability("con"))
        assertEquals(8 + 19 * 6 + 3 * 20, c.hp.max)
        // Feats at 4, 8, 12, 16, 19 (origin feats from background and Versatile come first)
        assertEquals(2 + 5, c.feats.size)
        assertEquals(20, c.ability("int"))
        // Spellbook: 6 at level 1, 2 per level after, Evocation Savant 2 at level 3 and 1 per new slot level (5, 7 ... 17)
        assertEquals(6 + 2 * 19 + 2 + 7, c.spellbook.size)
        // Spell Mastery picks a level 1 and level 2 Action spell; Signature Spells two level 3 spells
        val mastery = c.featureSpells.getValue("spellMastery").map { n -> r.spells.first { it.name == n } }
        assertEquals(listOf(1, 2), mastery.map { it.level })
        assertTrue(mastery.all { it.isAction })
        assertEquals(2, c.featureSpells.getValue("signatureSpells").size)
    }

    @Test fun `savant grants a free spell at each new slot level`() {
        r = Fixtures.all
        val c4 = levelTo(4, "evocation")
        val inf5 = LevelUpInfo(r, c4, LevelUpDraft())
        assertTrue(inf5.newSlotLevel)
        assertEquals(1, inf5.grantCount)
        assertTrue(Step.GRANT in inf5.steps)
        val inf6 = LevelUpInfo(r, levelUp(c4), LevelUpDraft())
        assertFalse(inf6.newSlotLevel)
        assertEquals(0, inf6.grantCount)
    }

    @Test fun `diviner levels 1 to 20`() {
        if (!Fixtures.hasExpanded) return
        r = Fixtures.all
        val c = levelTo(20, "divination")
        assertEquals("divination", c.subclass)
        val s = SheetInfo(r, c)
        assertEquals(3, s.portentDice)          // Greater Portent at 14
        assertEquals("Divination", s.expertSchool)
        assertTrue(s.features.any { it.name == "The Third Eye" && it.limit == "short" })
        assertEquals(2, SheetInfo(r, levelTo(3, "divination")).portentDice)
    }

    @Test fun `feats are not offered twice except ability score improvement`() {
        val c4 = levelTo(4, "evocation").copy(feats = listOf("Alert", "Ability Score Improvement"))
        val opts = LevelUpInfo(r, c4.copy(level = 7), LevelUpDraft()).featOptions.map { it.name }
        assertTrue("Ability Score Improvement" in opts)
        assertFalse("Alert" in opts)
    }

    @Test fun `origin feats are offered at feat levels, and skilled then asks for skills`() {
        val c3 = levelTo(3, "evocation")
        val opts = LevelUpInfo(r, c3, LevelUpDraft()).featOptions.map { it.name }
        assertTrue("Alert" in opts && "Ability Score Improvement" in opts)
        assertTrue("Skilled" in opts) // repeatable, although taken at level 1
        val d = LevelUpDraft(roll = 4, feat = "Skilled")
        val inf = LevelUpInfo(r, c3, d)
        assertEquals(listOf(Step.HP, Step.FEAT, Step.SKILLS, Step.SPELLS, Step.SUMMARY), inf.steps)
        assertEquals(3, inf.featSkillsNeeded)
        assertEquals(0, inf.classSkillsNeeded)
        val c4 = LevelUpInfo(r, c3, d.copy(featSkills = inf.featSkillOptions.take(3))).apply()
        assertEquals(c3.skills.size + 3, c4.skills.size)
    }

    @Test fun `ability score improvement can split into two +1s, max 20`() {
        val c3 = levelTo(3, "evocation") // INT 17, CON 14
        val split = LevelUpInfo(r, c3, LevelUpDraft(roll = 4, feat = "Ability Score Improvement", asi = listOf("int", "dex"))).apply()
        assertEquals(18, split.ability("int"))
        assertEquals(c3.ability("dex") + 1, split.ability("dex"))
        val at19 = c3.copy(abilities = c3.abilities + ("int" to 19))
        val inf = LevelUpInfo(r, at19, LevelUpDraft(roll = 4, feat = "Ability Score Improvement", asi = listOf("int", "int")))
        assertFalse(inf.canAdvance(Step.FEAT))
        assertTrue(inf.copy(asi = listOf("int", "con")).canAdvance(Step.FEAT))
    }

    private fun LevelUpInfo.copy(asi: List<String>) = LevelUpInfo(rules, char, d.copy(asi = asi))

    @Test fun `alert adds proficiency to initiative`() {
        val c = levelTo(1, "evocation")
        val base = SheetInfo(r, c).initiative
        assertEquals(base + 2, SheetInfo(r, c.copy(feats = c.feats + "Alert")).initiative)
    }

    @Test fun `resilient raises an ability and adds its save`() {
        r = Fixtures.all
        if (!Fixtures.hasExpanded) return
        val c3 = levelTo(3, "evocation")
        val d = LevelUpDraft(roll = 4, feat = "Resilient")
        assertFalse(LevelUpInfo(r, c3, d).canAdvance(Step.FEAT))
        val c4 = LevelUpInfo(r, c3, d.copy(featAbility = "con")).apply()
        assertEquals(c3.ability("con") + 1, c4.ability("con"))
        assertEquals(listOf("con"), c4.saveProficiencies)
        val s = SheetInfo(r, c4)
        assertTrue(s.saveProficient("con"))
        assertEquals(mod(c4.ability("con")) + s.pb, s.saveBonus("con"))
    }

    @Test fun `epic boons raise an ability up to 30`() {
        val c18 = levelTo(18, "evocation")
        assertEquals(20, c18.ability("int"))
        val inf = LevelUpInfo(r, c18, LevelUpDraft(roll = 4, feat = "Boon of Spell Recall"))
        assertEquals(listOf("int", "wis", "cha"), inf.featAbilityOptions)
        val c19 = LevelUpInfo(r, c18, inf.d.copy(featAbility = "int")).apply()
        assertEquals(21, c19.ability("int"))
    }

    @Test fun `elven lineage spells arrive at levels 1, 3 and 5`() {
        var c = newChar(race = "Elf")
        val inf = LevelUpInfo(r, c, LevelUpDraft())
        assertEquals(Step.LINEAGE, inf.steps[1])
        assertFalse(inf.canAdvance(Step.LINEAGE))
        // High Elf: Prestidigitation is not offered again as a class cantrip
        assertTrue(LevelUpInfo(r, c, LevelUpDraft(lineage = "high")).cantripOptions.none { it.name == "Prestidigitation" })
        c = levelUp(c)
        assertEquals("high", c.lineage)
        var s = SheetInfo(r, c)
        assertEquals(listOf("Prestidigitation"), s.lineageSpells)
        assertTrue(s.known.any { it.name == "Prestidigitation" })
        while (c.level < 5) c = levelUp(c)
        s = SheetInfo(r, c)
        assertEquals(listOf("Prestidigitation", "Detect Magic", "Misty Step"), s.lineageSpells)
        assertEquals(setOf("Detect Magic", "Misty Step"), s.freeCasts.filterValues { it.featureName == "High Elf" }.keys)
        val misty = r.spells.first { it.name == "Misty Step" }
        val used = c.castFree(s, misty)
        assertFalse(SheetInfo(r, used).canCastFree(misty))
        assertFalse(SheetInfo(r, used.shortRest(SheetInfo(r, used))).canCastFree(misty)) // long rest only
        assertTrue(SheetInfo(r, used.longRest()).canCastFree(misty))
        assertTrue(s.features.any { it.name == "Elven Lineage: High Elf" })
    }

    @Test fun `wood elf speed and older elves without a lineage`() {
        val wood = levelUp(newChar(race = "Elf"), lineage = "wood")
        assertEquals(35, SheetInfo(r, wood).speed)
        assertEquals(30, SheetInfo(r, levelUp(newChar())).speed)
        // An elf saved before lineages: the sheet asks, and the next level-up has the step too
        val old = levelUp(levelUp(wood)).copy(lineage = null)
        assertTrue(SheetInfo(r, old).needsLineage)
        val inf = LevelUpInfo(r, old, LevelUpDraft(lineage = "drow"))
        assertTrue(Step.LINEAGE in inf.steps)
        assertEquals(listOf("Dancing Lights", "Faerie Fire"), inf.newLineageSpells)
        assertFalse(SheetInfo(r, old.setLineage("drow")).needsLineage)
    }

    @Test fun `tough adds 2 hp per level, also for earlier levels`() {
        r = Fixtures.all
        if (!Fixtures.hasExpanded) return
        val c3 = levelTo(3, "evocation")
        val c4 = LevelUpInfo(r, c3, LevelUpDraft(roll = 4, feat = "Tough")).apply()
        assertEquals(c3.hp.max + (4 + 2) + 2 + 2 * 3, c4.hp.max) // roll + CON + Tough for 4, then 3 earlier levels
        assertEquals(c4.hp.max + 4 + 2 + 2, LevelUpInfo(r, c4, LevelUpDraft(roll = 4)).apply().hp.max)
    }

    @Test fun `tiefling legacy gives its cantrips and spells`() {
        var c = levelUp(newChar(race = "Tiefling"), lineage = "infernal")
        assertEquals(listOf("Fire Bolt", "Thaumaturgy"), SheetInfo(r, c).lineageSpells)
        while (c.level < 5) c = levelUp(c, lineage = "infernal")
        assertTrue("Hellish Rebuke" in SheetInfo(r, c).freeCasts && "Darkness" in SheetInfo(r, c).freeCasts)
    }

    @Test fun `toggle respects the limit`() {
        assertEquals(listOf("a"), toggle(emptyList(), "a", 1))
        assertEquals(listOf("a"), toggle(listOf("a"), "b", 1))
        assertEquals(emptyList(), toggle(listOf("a"), "a", 1))
    }
}

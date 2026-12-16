package app.spellbook.core

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dark Gifts with their drawbacks, backgrounds with a feat choice, species and Grave Domain. Needs the private pack. */
class DarkGiftTest {
    private val r get() = Fixtures.all
    private val scores = mapOf("str" to 10, "dex" to 12, "con" to 14, "int" to 16, "wis" to 16, "cha" to 8)
    private fun char(race: String = "Human", cls: String = "wizard", level: Int = 5, feats: List<String> = emptyList(), sub: String? = null) =
        Character("x", race = race, cls = cls, level = level, subclass = sub, abilities = scores, hp = Hp(30, 30), feats = feats)
    private fun info(c: Character) = SheetInfo(r, c)
    private fun SheetInfo.f(name: String) = features.first { it.name == name }
    private fun d20(n: Int, label: String = "x") = RollResult(label, listOf(Die(20, n)), 0, "")

    @Test fun `background lets you choose a dark gift`() {
        assumeTrue(Fixtures.hasExpanded)
        val bg = r.background("Haunted One")!!
        val names = r.backgroundFeats(bg).map { it.name }
        assertEquals("Survivor", names.first())
        assertTrue("Echoing Soul" in names)
        assertEquals(listOf("Alert"), r.backgroundFeats(Background("B", listOf("int"), "Alert", skills = listOf("Arcana"))).map { it.name })
        assertEquals(listOf("Echoing Soul"), newCharacter("1", "N", "Elf", "wizard", bg, scores, "Echoing Soul").feats)
        for (b in r.backgrounds) assertTrue(r.backgroundFeats(b).isNotEmpty(), b.name)
    }

    @Test fun `echoing soul - skills, expertise, and swapping it after a long rest`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = Character("x", race = "Dhampir", cls = "wizard", level = 0, abilities = scores, feats = listOf("Echoing Soul"), skills = listOf("Arcana"))
        val d = LevelUpDraft(classSkills = listOf("History", "Insight"), featSkills = listOf("Stealth", "Nature"))
        val i = LevelUpInfo(r, c, d)
        assertEquals(2, i.featSkillsNeeded)
        assertTrue(Step.EXPERTISE in i.steps)
        assertFalse(i.canAdvance(Step.EXPERTISE))
        assertTrue("Stealth" in i.featExpertiseOptions && "Athletics" !in i.featExpertiseOptions)
        val done = LevelUpInfo(r, c, d.copy(featExpertise = "Stealth"))
        assertTrue(done.canAdvance(Step.EXPERTISE))
        val c1 = done.apply()
        assertEquals(2, info(c1).skillRank("Stealth"))
        assertTrue(c1.expertise.isEmpty())
        assertEquals("expertise", info(c1).restPrompts("long").first { it.first == "Echoing Soul" }.second.action)
        assertTrue("Arcana" in info(c1).swapExpertiseOptions("Echoing Soul"))
        val c2 = c1.longRest(info(c1)).setExpertise("Echoing Soul", "Arcana")
        assertEquals(1, info(c2).skillRank("Stealth"))
        assertEquals(2, info(c2).skillRank("Arcana"))
    }

    @Test fun `aberrant anatomy gives Perception and its Expertise`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = Character("x", race = "Dhampir", cls = "cleric", level = 0, abilities = scores, feats = listOf("Aberrant Anatomy"))
        val i = LevelUpInfo(r, c, LevelUpDraft())
        assertFalse(Step.EXPERTISE in i.steps)
        val c1 = i.apply()
        assertEquals(2, info(c1).skillRank("Perception"))
        // The same from the DM, for someone who was proficient already
        val c2 = char().copy(skills = listOf("Perception")).gainFeat(r.feat("Aberrant Anatomy")!!)
        assertEquals(listOf("Perception"), c2.skills)
        assertEquals(2, info(c2).skillRank("Perception"))
    }

    @Test fun `gathered whispers spells`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = char(level = 3).copy(prepared = listOf("Augury")).gainFeat(r.feat("Gathered Whispers")!!)
        val i = info(c)
        assertTrue(c.prepared.isEmpty())
        assertTrue(listOf("Message", "Augury").all { it in i.alwaysPrepared })
        val augury = i.spell("Augury")!!
        assertTrue(i.canCastFree(augury))
        val after = c.castFree(i, augury)
        assertFalse(info(after).canCastFree(augury))
        assertTrue(info(after.longRest(info(after))).canCastFree(augury))
        assertEquals(2, i.f("Unearthly Scream").max)
        assertTrue(i.battleOptions(Economy.REACTION).any { it.name == "Unearthly Scream" })
    }

    @Test fun `natural 1 asks for the drawback save`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = char(feats = listOf("Aberrant Anatomy", "Gathered Whispers")).copy(concentration = "Haste")
        val i = info(c)
        assertEquals(16, i.drawbackDc)
        assertEquals(listOf("Warping Flesh", "Voices from Beyond"), i.drawbacksAfter(d20(1)).map { it.name })
        assertTrue(i.drawbacksAfter(d20(2)).isEmpty())
        // Advantage: only the die that counts
        assertTrue(i.drawbacksAfter(RollResult("x", listOf(Die(20, 1, dropped = true), Die(20, 9)), 0, "")).isEmpty())
        assertTrue(info(c.copy(hp = Hp(30, 0))).drawbacksAfter(d20(1)).isEmpty())
        val flesh = i.f("Warping Flesh")
        assertEquals(c, i.drawbackSave(flesh, 16))
        val failed = i.drawbackSave(flesh, 15)
        assertTrue(info(failed).hasEffect("stunned") && info(failed).incapacitated)
        assertNull(failed.concentration)
        // Until the end of your next turn
        val next = failed.nextTurn(r)
        assertTrue(info(next).incapacitated)
        assertFalse(info(next.nextTurn(r)).incapacitated)
        val voices = info(i.failDrawback(i.f("Voices from Beyond")))
        assertEquals("Haste", voices.char.concentration)
        assertTrue(voices.hasEffect("deafened") && voices.d20("attack").dis && voices.d20("check", "int").dis)
    }

    @Test fun `every drawback has its effect`() {
        assumeTrue(Fixtures.hasExpanded)
        val ds = r.feats.filter { it.category == DARK_GIFT }.flatMap { it.benefits }.mapNotNull { it.drawback }
        assertTrue(ds.size >= 3)
        for (d in ds) assertEquals(DRAWBACK, r.effect(d.effect)?.kind, d.effect)
        assertNull(r.onlyBooks(setOf("PHB5.5")).effect("warping-flesh"))
    }

    @Test fun `survivor rerolls a low initiative once`() {
        assumeTrue(Fixtures.hasExpanded)
        val i = info(char(feats = listOf("Survivor")))
        assertEquals("Hypervigilance", i.initiativeReroll(d20(9, INITIATIVE))?.name)
        assertNull(i.initiativeReroll(d20(10, INITIATIVE)))
        assertNull(i.initiativeReroll(d20(3, "$INITIATIVE, rerolled")))
        assertNull(info(char()).initiativeReroll(d20(3, INITIATIVE)))
        assertEquals("3", i.rollExpr(i.f("Steel Yourself").rolls[0]).toString().removePrefix("+"))
    }

    @Test fun `species`() {
        assumeTrue(Fixtures.hasExpanded)
        val d = info(char("Dhampir"))
        assertEquals(35, d.speed)
        assertEquals(5, d.defence("Necrotic").apply(10))
        assertEquals("1d4 + 2", d.rollExpr(d.f("Vampiric Bite").rolls[0]).toString())
        val h = info(char("Hexblood"))
        assertEquals(setOf("Disguise Self", "Hex"), h.freeCasts.keys)
        assertTrue(h.battleOptions(Economy.BONUS).any { it.name == "Eerie Token" })
        assertTrue(h.battleOptions(Economy.ACTION).any { it.name == "Eerie Token: use it" })
        val l = info(char("Lupin"))
        assertEquals(13, l.featureDc(l.f("Howl").save!!)) // 8 + PB 3 + CON 2
        assertEquals(3, l.f("Howl").max)
        val reborn = char("Reborn").copy(lineage = "cold")
        assertTrue(info(reborn).deathSaveMod.adv)
        assertEquals(5, info(reborn).defence("Cold").apply(10))
        assertTrue(LevelUpInfo(r, reborn.copy(level = 0, lineage = null), LevelUpDraft()).needLineage)
    }

    @Test fun `keeper of souls comes back for a level 6 slot`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = char(cls = "cleric", level = 17, sub = "grave")
        val i = info(c)
        val k = i.f("Keeper of Souls")
        assertEquals("34", i.rollExpr(k.rolls[0]).toString().removePrefix("+"))
        assertEquals(c, c.restoreUse(i, k, 6)) // nothing spent
        val used = c.spendUse(k)
        assertEquals(used, used.restoreUse(info(used), k, 5))
        val back = used.restoreUse(info(used), k, 6)
        assertEquals(1, info(back).usesLeft(k))
        assertEquals(1, info(back).spent[5])
        // Rolls that need a later level stay hidden; flat ones show
        assertTrue(i.rollReady(k.rolls[0]))
        assertFalse(i.rollReady(FeatureRoll("later", mapOf(20 to "1d8"), add = "level")))
    }

    // ---- The second half of the Dark Gifts ----

    @Test fun `a gift's skill comes from its own list`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = Character("x", race = "Dhampir", cls = "wizard", level = 0, abilities = scores, feats = listOf("Symbiotic Being"))
        val i = LevelUpInfo(r, c, LevelUpDraft())
        assertEquals(1, i.featSkillsNeeded)
        assertTrue("Insight" in i.featSkillOptions && "Stealth" !in i.featSkillOptions)
    }

    @Test fun `sustained symbiosis costs a hit die`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = char(feats = listOf("Symbiotic Being"))
        val i = info(c)
        val f = i.f("Sustained Symbiosis")
        assertEquals("1d6", i.rollExpr(f.rolls[0]).toString())
        val used = c.spendUse(f)
        assertEquals(1, used.hitDiceUsed)
        assertEquals(2, info(used).usesLeft(f))
        assertEquals(c.hitDiceUsed, used.spendUse(f, -1).hitDiceUsed)
        assertFalse(info(c.copy(hitDiceUsed = 5)).canUse(f))
    }

    @Test fun `symbiotic agenda can be shaken off when you take damage`() {
        assumeTrue(Fixtures.hasExpanded)
        val i = info(char(feats = listOf("Symbiotic Being")))
        val charmed = i.failDrawback(i.f("Symbiotic Agenda"))
        assertTrue("charmed" in info(charmed).effects.map { it.id })
        assertEquals(listOf("symbiotic-agenda"), info(charmed).takeDamage(listOf(DamagePart(4, "Fire"))).repeatSaves.map { it.id })
        assertTrue(i.takeDamage(listOf(DamagePart(4, "Fire"))).repeatSaves.isEmpty())
        assertTrue(info(charmed).repeatSaves("turnEnd").isEmpty())
    }

    @Test fun `ominous will hands the next turn to the shadow`() {
        assumeTrue(Fixtures.hasExpanded)
        val i = info(char(feats = listOf("Living Shadow")))
        val c = i.failDrawback(i.f("Ominous Will"))
        assertTrue(info(c).incapacitated)
        val turn = c.nextTurn(r)
        assertFalse(info(turn).incapacitated)
        val t = info(turn).effects.single { it.table != null }.table!!
        assertEquals(listOf(1, 6, 6, 8, 8), listOf(1, 2, 6, 7, 8).map { t.row(it)!!.max })
        assertEquals("prone", t.row(7)!!.effect)
        assertTrue(turn.nextTurn(r).conditions.isEmpty())
    }

    @Test fun `second skin casts alter self for you, or stuns`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = char(feats = listOf("Second Skin")).copy(concentration = "Haste")
        val i = info(c)
        val f = i.f("Involuntary Change")
        assertTrue(i.drawbacksAfter(d20(1)).isEmpty()) // its own trigger, not a natural 1
        assertEquals(listOf("Change Catalyst"), i.openChoices.map { it.name })
        assertTrue(info(c.setOption("Change Catalyst", i.openChoices[0].options!![2].name)).openChoices.isEmpty())
        val cast = i.failDrawback(f)
        assertEquals("Haste", cast.concentration)
        assertFalse(info(cast).canCastFree(i.spell("Alter Self")!!))
        assertFalse(info(cast).incapacitated)
        assertTrue(info(info(cast).failDrawback(f)).incapacitated)
    }

    @Test fun `watchers, touch of death and mist walker`() {
        assumeTrue(Fixtures.hasExpanded)
        val w = info(char(feats = listOf("Watchers")))
        assertEquals(setOf("Beast Sense", "Speak with Animals"), w.freeCasts.keys)
        val seen = info(w.failDrawback(w.f("Incessant Watchers")))
        assertTrue(seen.d20("attack").dis && seen.d20("save", "wis").dis)
        assertEquals(1, seen.repeatSaves("turnEnd").size)
        assertTrue(info(char(feats = listOf("Touch of Death"))).deathSaveMod.dis)
        val m = info(char(feats = listOf("Mist Walker")))
        assertEquals(listOf("Poisoned Roots"), m.restSaves("short").map { it.name })
        assertTrue(m.restSaves("long").isEmpty())
    }

    @Test fun `subclass files are complete, also for classes that aren't in the app`() {
        assumeTrue(Fixtures.hasExpanded)
        val spells = r.spells.map { it.name }.toSet()
        val levels = mapOf("artificer" to 3, "bard" to 3, "ranger" to 3, "rogue" to 3, "sorcerer" to 3, "warlock" to 3)
        for (f in Fixtures.rulesDir.resolve("expanded/subclass").listFiles()!!) {
            val s = Rules.json.decodeFromString(Subclass.serializer(), f.readText())
            assertTrue(s.source.isNotEmpty(), f.name)
            for (n in s.spells.values.flatten() + s.features.values.flatten().flatMap { it.spells }) assertTrue(n in spells, "${f.name}: $n")
            levels[f.name.substringBefore('-')]?.let { assertTrue(it in s.features, f.name) }
        }
        assertTrue("rogue" !in r.classes)
    }
}

package app.spellbook.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomebrewTest {
    private val rules = Fixtures.srd
    private fun names(vararg n: String) = JsonArray(n.map { JsonPrimitive(it) })

    private val bolt = Homebrew("spell1", spell = Spell("Moon Bolt", 1, "Evocation", false, "1 Action", "60 feet", "V, S", "1 minute", true, "A bolt of moonlight.", classes = listOf("Wizard"),
        dice = SpellDice(attack = true, damage = "2d6", type = "Radiant", perLevel = "1d6"), effect = Effect("", "", ac = 2, saveDice = "1d4")))
    private val ring = Homebrew("item1", item = Equipment("Ring of Testing", "Ring", rarity = "rare", attunement = true, bonuses = Bonuses(saves = mapOf("str" to 1)), charges = ItemCharges(3, RESET_LONG, "1d3")))
    private val rage = Feature("Moon Fury", text = "Glow.", limit = RESET_LONG, count = JsonPrimitive(2), rolls = listOf(FeatureRoll("Glow", mapOf(1 to "1d6", 5 to "2d6"), add = "str")), bonuses = Bonuses(ac = 1))
    private val knight = Homebrew("class1", cls = Homebrew.blank(HomebrewKind.CLASS, "class1").cls!!.copy(name = "Moon Knight", hitDie = 12, saveProficiencies = listOf("str", "con"), spellAbility = "str",
        skillChoices = Choice("skills", 2, names("Athletics", "Survival", "Nature")), weapons = WEAPON_GROUPS, armor = ARMOUR_GROUPS, features = mapOf(1 to listOf(rage), 2 to listOf(Feature("Thick Hide", hpPerLevel = 1))),
        equipment = equipmentText(listOf("Longsword" to 1, "Dagger" to 2), 7, 50)))
    private val order = Homebrew("sub1", subclass = Subclass("Order of Dusk", features = mapOf(3 to listOf(Feature("Dusk Step", spells = listOf("Moon Bolt"), spellsFree = "longRest")))), of = "hb-class1")
    private val school = Homebrew("sub2", subclass = Subclass("Moon School", spells = mapOf(3 to listOf("Moon Bolt", "Bless"), 5 to listOf("Revivify"))), of = "wizard")
    private val mine = listOf(bolt, ring, knight, order, school)
    private val full = rules.withHomebrew(mine)

    /** Levels a character up with the first choice everywhere. */
    private fun levelTo(r: Rules, start: Character, level: Int): Character {
        var c = start
        while (c.level < level) {
            var d = LevelUpDraft(roll = 5)
            fun info() = LevelUpInfo(r, c, d)
            for (round in 0..2) for (step in info().steps) when (step) {
                Step.FEAT -> if (d.feat == null) d = d.copy(feat = "Ability Score Improvement", asi = listOf("str", "str").filter { c.ability("str") <= 18 }.ifEmpty { listOf("con", "con") })
                Step.SKILLS -> if (d.classSkills.isEmpty() && info().classSkillsNeeded > 0) d = d.copy(classSkills = info().classSkillOptions.take(info().classSkillsNeeded))
                Step.SUBCLASS -> if (d.subclass == null) d = d.copy(subclass = info().subclassOptions.keys.last())
                Step.SPELLS -> if (d.cantrips.isEmpty() && d.spells.isEmpty()) d = d.copy(cantrips = info().cantripOptions.take(info().needCantrips).map { it.name }, spells = info().spellOptions.take(info().needSpells).map { it.name })
                else -> {}
            }
            for (step in info().steps) assertTrue(info().canAdvance(step), "level ${c.level + 1}: $step")
            c = info().apply()
        }
        return c
    }

    private fun knight(r: Rules, level: Int) = levelTo(r, Character("x", cls = "hb-class1", race = "Orc", abilities = ABILITIES.associateWith { 14 }), level)

    @Test fun `the examples have nothing wrong with them`() {
        for (h in mine) assertEquals(emptyList(), h.kind.steps.mapNotNull { h.problem(it, rules, mine) }, h.name)
    }

    @Test fun `spellcasting tables are those of the books`() {
        val cleric = rules.classes.getValue("cleric")
        val full = ClassDef(name = "x", hitDie = 8, casting = Casting(CAST_FULL, 3)).withTables()
        assertEquals(cleric.slots, full.slots)
        assertEquals(cleric.prepared, full.prepared)
        assertEquals(cleric.cantrips, full.cantrips)
        val half = ClassDef(name = "x", hitDie = 8, casting = Casting(CAST_HALF)).withTables()
        assertEquals(listOf(4, 3, 3, 3, 2), half.slots[20])
        assertEquals(listOf(2) to 2, half.slots[1] to half.prepared!![1])
        assertEquals(20, half.slots.size)
    }

    @Test fun `a class without spells works from level 1 to 20`() {
        for (level in listOf(1, 2, 5, 20)) {
            val c = knight(full, level)
            val s = SheetInfo(full, c)
            assertFalse(s.casts)
            assertEquals(level >= 3, c.subclass == "hb-sub1")
            assertEquals(2, s.usesLeft(s.features.first { it.name == "Moon Fury" }))
            assertTrue(s.saveProficient("str") && s.saveProficient("con") && !s.saveProficient("int"))
            assertEquals(s.ability("dex").let(::mod) + 11, s.armourClass) // the feature's +1
            s.battleOptions(Economy.ACTION)
            assertEquals(c, CharacterJson.decode(CharacterJson.encode(c)))
        }
        // d12 + CON, then rolls of 5 + CON; Thick Hide gives 1 per level, also for level 1
        assertEquals(14, knight(full, 1).hp.max)
        assertEquals(14 + 7 + 2, knight(full, 2).hp.max)
        assertEquals(14 + 7 + 2 + 8, knight(full, 3).hp.max)
    }

    @Test fun `abilities are tracked and come back`() {
        val c = knight(full, 5)
        val s = SheetInfo(full, c)
        val f = s.features.first { it.name == "Moon Fury" }
        assertEquals("2d6 + ${mod(s.ability("str"))}", s.rollExpr(f.rolls.single()).toString())
        val used = c.copy(featureCounts = mapOf(f.useKey to 2))
        assertTrue(SheetInfo(full, used).used(f))
        assertTrue(SheetInfo(full, used.shortRest(SheetInfo(full, used))).used(f))
        assertFalse(SheetInfo(full, used.longRest(SheetInfo(full, used))).used(f))
    }

    @Test fun `a class without subclasses doesn't get stuck and asks later`() {
        val alone = rules.withHomebrew(listOf(knight))
        val c = knight(alone, 4)
        assertNull(c.subclass)
        assertTrue(Step.SUBCLASS in LevelUpInfo(full, c, LevelUpDraft()).steps)
    }

    @Test fun `a subclass gives its spells`() {
        val c = Character("x", cls = "wizard", subclass = "hb-sub2", level = 3, inventory = listOf(Item("1", "Crystal")))
        val s = SheetInfo(full, c)
        assertEquals(listOf("Moon Bolt", "Bless"), s.subclassSpells)
        assertTrue(s.known.any { it.name == "Moon Bolt" })
        assertTrue("Revivify" in SheetInfo(full, c.copy(level = 5)).alwaysPrepared)
        assertTrue("Moon Bolt" in full.spellsFor(full.classes.getValue("wizard")).map { it.name })
    }

    @Test fun `a homebrew spell rolls and has its effect`() {
        val sp = full.spells.first { it.name == "Moon Bolt" }
        assertTrue(sp.roll()!!.attack)
        assertEquals("2d6", sp.damageAt(1, 1).toString())
        assertEquals("4d6", sp.damageAt(3, 5).toString())
        val c = Character("x", level = 3)
        val on = c.addEffect(full.effectOfSpell("Moon Bolt")!!)
        assertEquals(SheetInfo(full, c).armourClass + 2, SheetInfo(full, on).armourClass)
        assertEquals(listOf("1d4"), SheetInfo(full, on).d20("save", "dex").dice)
        val ray = Spell("Ray", 0, dice = SpellDice(attack = true, damage = "1d8"))
        assertEquals(listOf("1d8", "2d8", "4d8"), listOf(1, 5, 17).map { ray.damageAt(0, it).toString() })
    }

    @Test fun `a homebrew item counts when attuned and has charges`() {
        fun sheet(attuned: Boolean) = SheetInfo(full, Character("x", level = 1, inventory = listOf(Item("1", "Ring of Testing", equipped = true, attuned = attuned, chargesUsed = 2))))
        assertEquals(sheet(false).saveBonus("str") + 1, sheet(true).saveBonus("str"))
        assertEquals(sheet(false).saveBonus("dex"), sheet(true).saveBonus("dex"))
        assertEquals(1, full.chargesLeft(sheet(true).char.inventory[0]))
        assertEquals(listOf("1d3"), sheet(true).let { it.char.longRest(it) }.chargeRolls(full, RESET_LONG).map { it.second })
    }

    @Test fun `half casters use another class's list`() {
        val h = Homebrew("c2", cls = knight.cls!!.copy(name = "Moon Warden", casting = Casting(CAST_HALF), spellList = listOf("Cleric"), extraSpells = listOf("Fireball")))
        val r = rules.withHomebrew(listOf(h))
        val c = levelTo(r, Character("x", cls = "hb-c2", race = "Orc"), 5)
        val s = SheetInfo(r, c)
        assertTrue(s.casts)
        assertEquals(listOf(4, 2), s.slots)
        assertEquals(6, s.preparedLimit)
        assertTrue(s.all.any { it.name == "Bless" } && s.all.any { it.name == "Fireball" } && s.all.none { it.name == "Magic Missile" })
    }

    @Test fun `starting equipment text is read back`() {
        val o = rules.startOptions(knight.cls!!.equipment)
        assertEquals(listOf("Longsword" to 1, "Dagger" to 2), o[0].items.map { it.name to it.qty })
        assertEquals(listOf(7, 50), o.map { it.gp })
        assertEquals(listOf(50), rules.startOptions(equipmentText(emptyList(), 0, 50)).map { it.gp })
        assertNull(equipmentText(emptyList(), 0, 0))
        for (n in Fixtures.all.startingItemNames()) assertEquals(listOf(n to 3), Fixtures.all.startOptions(equipmentText(listOf(n to 3), 0, 0))[0].items.map { it.name to it.qty }, n)
    }

    @Test fun `components are put together and taken apart`() {
        val p = SpellParts(v = true, s = false, m = true, material = "a silver bell", gp = 50.0, consumed = true)
        val s = Spell("x").withParts(p)
        assertEquals("V, M (a silver bell worth 50+ GP, which the spell consumes)", s.components)
        assertEquals(p, s.parts)
        val free = p.copy(gp = 0.0, consumed = false)
        assertEquals(free, Spell("x").withParts(free).parts)
        val r = rules.withHomebrew(listOf(Homebrew("a", spell = s.copy(level = 1))))
        val c = Character("x", level = 1, inventory = listOf(s.materials.single().asItem("1")))
        assertTrue(SheetInfo(r, c).checkComponents(s).ok)
        assertEquals(emptyList(), c.useMaterials(SheetInfo(r, c).checkComponents(s)).inventory)
    }

    @Test fun `the builder says what is missing`() {
        for (k in HomebrewKind.entries) assertNotNull(Homebrew.blank(k, "new").problem(HbStep.BASICS, rules, mine), k.name)
        assertTrue("already" in bolt.copy(id = "other").problem(HbStep.BASICS, rules, mine)!!)
        assertTrue("already" in bolt.withName("fireball").problem(HbStep.BASICS, rules, mine)!!)
        assertNotNull(Homebrew("x", feat = Feat("Nothing")).problem(HbStep.FEATURES, rules, mine))
        assertNotNull(featureProblem(rage.copy(rolls = listOf(FeatureRoll("a", mapOf(1 to "lots"))))))
        for (t in listOf("1d6", "2d6 + 3", "1d4+1", "1d6 + 1d4 + 2")) assertTrue(isDice(t), t)
        for (t in listOf("", "6", "999d6", "1d7", "d6+", "1d6 fire")) assertFalse(isDice(t), t)
    }

    @Test fun `renaming is followed`() {
        assertEquals(listOf("Sun Bolt", "Bless"), school.renamedUse(HomebrewKind.SPELL, "Moon Bolt", "Sun Bolt").subclass!!.spells[3])
        assertEquals(listOf("Sun Bolt"), order.renamedUse(HomebrewKind.SPELL, "Moon Bolt", "Sun Bolt").subclass!!.features[3]!![0].spells)
        val c = Character("x", prepared = listOf("Moon Bolt"), featureUses = mapOf("freeLong:Moon Bolt" to true), inventory = listOf(Item("1", "Ring of Testing")))
        val d = c.renamedUse(HomebrewKind.SPELL, "Moon Bolt", "Sun Bolt").renamedUse(HomebrewKind.ITEM, "Ring of Testing", "Ring")
        assertEquals(listOf("Sun Bolt"), d.prepared)
        assertEquals(setOf("freeLong:Sun Bolt"), d.featureUses.keys)
        assertEquals("Ring", d.inventory[0].name)
        assertTrue(bolt.usedBy(c) && ring.usedBy(c) && !knight.usedBy(c) && !bolt.usedBy(d))
        assertTrue("2 Knife," in knight.renamedUse(HomebrewKind.ITEM, "Dagger", "Knife").cls!!.equipment!!)
    }

    @Test fun `saving and loading`() {
        val dir: File = Files.createTempDirectory("hb").toFile()
        val store = HomebrewStore(dir)
        mine.forEach(store::save)
        assertEquals(mine.toSet(), store.all().toSet())
        store.delete("spell1")
        File(dir, "broken.json").writeText("{")
        assertEquals(4, store.all().size)
        assertFailsWith<IllegalArgumentException> { store.delete("../x") }
        dir.deleteRecursively()
    }

    // ---- Sharing ----

    @Test fun `a code gives back the same`() {
        val code = shareCode(mine)
        assertEquals(mine, readShareCode(code))
        assertEquals(mine, readShareCode("Hey! Here it is: " + code.chunked(60).joinToString("\n") + " Have fun. See you."))
        for (h in mine) assertTrue(shareCode(listOf(h)).length < MAX_QR, h.name)
    }

    @Test fun `what it needs comes along`() {
        assertEquals(setOf("sub1", "class1", "spell1"), withNeeded(order, mine).map { it.id }.toSet())
        assertEquals(setOf("sub2", "spell1"), withNeeded(school, mine).map { it.id }.toSet()) // not the official spells
        assertEquals(listOf("item1"), withNeeded(ring, mine).map { it.id })
        assertEquals(listOf("sub1"), belongingTo(knight, mine).map { it.id })
    }

    @Test fun `bad codes get a clear message`() {
        val code = shareCode(listOf(bolt))
        fun message(t: String) = assertFailsWith<ShareException> { readShareCode(t) }.message!!
        assertTrue("no homebrew code" in message("hello"))
        assertTrue("incomplete" in message(code.dropLast(20)))
        assertTrue("incomplete" in message(code.dropLast(20) + "."))
        assertTrue("incomplete" in message(code.replaceRange(30, 31, if (code[30] == 'A') "B" else "A")))
        assertTrue("newer version" in message(code.replace("SPELLBOOK1", "SPELLBOOK2")))
        assertTrue("nothing" in message(shareCode(emptyList())))
        assertTrue("too much" in message(shareCode(listOf(bolt.copy(spell = bolt.spell!!.copy(text = "a".repeat(5_000_000)))))))
    }

    @Test fun `strange numbers in a code do no harm`() {
        val evil = readShareCode(shareCode(listOf(
            ring.copy(id = "a", item = ring.item!!.copy(charges = ItemCharges(Int.MAX_VALUE), acBonus = 99)),
            knight.copy(id = "b", cls = knight.cls!!.copy(hitDie = 1000000, slots = mapOf(1 to List(50) { 99 }))),
            bolt.copy(id = "c", spell = bolt.spell!!.copy(name = "Evil", dice = SpellDice(damage = "999999999d999999999"))),
            bolt.copy(id = "../../x"),
        )))
        assertEquals(listOf("a", "b", "c"), evil.map { it.id })
        assertEquals(0, evil[0].item!!.acBonus)
        assertTrue(evil[1].cls!!.slots.isEmpty())
        val items = compareIncoming(evil, rules, emptyList())
        assertTrue(items.all { it.problem != null }, items.toString())
        assertEquals(emptyList(), resolveIncoming(items, emptyMap(), rules, emptyList()) { "n" })
        assertTrue(Dice.roll("x", Dice.parse("99999999999d99999999999 + 99999999999")).dice.size <= 200)
    }

    @Test fun `adding shared things`() {
        val items = compareIncoming(readShareCode(shareCode(withNeeded(order, mine))), rules, emptyList())
        assertTrue(items.all { it.state == Incoming.NEW && it.problem == null })
        assertEquals(3, resolveIncoming(items, emptyMap(), rules, emptyList()) { error("no new ids needed") }.size)
        assertTrue(compareIncoming(mine, rules, mine).all { it.state == Incoming.SAME })
        // A subclass on its own needs its class
        assertNotNull(compareIncoming(listOf(order), rules, emptyList())[0].problem)
    }

    @Test fun `the same name or a newer version is asked about`() {
        var n = 0
        val newId = { "new${++n}" }
        // Somebody else's Moon Bolt, with a subclass that uses it
        val theirs = listOf(bolt.copy(id = "theirs", spell = bolt.spell!!.copy(text = "Other")), school.copy(id = "theirs2", subclass = school.subclass!!.copy(name = "Dusk School")))
        val items = compareIncoming(theirs, rules, mine)
        assertEquals(listOf(Incoming.NAME_TAKEN, Incoming.NEW), items.map { it.state })
        val out = resolveIncoming(items, emptyMap(), rules, mine, newId)
        assertEquals(listOf("Moon Bolt (2)", "Dusk School"), out.map { it.name })
        assertEquals(listOf("Moon Bolt (2)", "Bless"), out[1].subclass!!.spells[3])
        // A changed version of my class, with its subclass
        val changed = listOf(knight.copy(cls = knight.cls!!.copy(hitDie = 10)), order)
        val c = compareIncoming(changed, rules, mine)
        assertEquals(listOf(Incoming.CHANGED, Incoming.SAME), c.map { it.state })
        assertEquals("class1", resolveIncoming(c, mapOf("class1" to Resolve.REPLACE), rules, mine, newId).single().id)
        assertEquals("Moon Knight (2)", resolveIncoming(c, mapOf("class1" to Resolve.KEEP_BOTH), rules, mine, newId).single().name)
        assertEquals(emptyList(), resolveIncoming(c, mapOf("class1" to Resolve.SKIP), rules, mine, newId))
    }
}

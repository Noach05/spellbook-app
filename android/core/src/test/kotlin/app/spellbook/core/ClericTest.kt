package app.spellbook.core

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cleric: preparing from the class list, domains, options and Channel Divinity. Also damage, defences and Dash. */
class ClericTest {
    private val srd = Fixtures.srd
    private val all get() = Fixtures.all

    private fun cleric(level: Int, sub: String? = "life", order: String = "Protector", strikes: String = "Divine Strike", race: String = "Human") = Character(
        id = "c", name = "Cleric", race = race, cls = "cleric", subclass = sub.takeIf { level >= 3 }, level = level,
        abilities = mapOf("str" to 14, "dex" to 12, "con" to 14, "int" to 10, "wis" to 16, "cha" to 12),
        hp = Hp(40, 40), featureOptions = mapOf("Divine Order" to order) + if (level >= 7) mapOf("Blessed Strikes" to strikes) else emptyMap(),
    )
    private fun info(c: Character, r: Rules = srd) = SheetInfo(r, c)
    private fun SheetInfo.f(name: String) = features.first { it.name == name }

    @Test fun `creation to level 3 - options, extra cantrip, no spellbook step`() {
        val cls = srd.classes.getValue("cleric")
        assertEquals("wis", ABILITIES.first { STANDARD_ARRAY[arrayAssignment(cls).getValue(it)] == 15 })
        val c0 = Character("x", race = "Orc", cls = "cleric", abilities = cleric(1).abilities)
        fun up(c: Character, f: (LevelUpInfo) -> LevelUpDraft): Character {
            val a = LevelUpInfo(srd, c, f(LevelUpInfo(srd, c, LevelUpDraft(roll = 5))))
            for (s in a.steps) assertTrue(a.canAdvance(s), "$s at level ${a.lvl}")
            return a.apply()
        }
        assertFalse(LevelUpInfo(srd, c0, LevelUpDraft()).canAdvance(Step.OPTIONS))
        assertEquals(3, LevelUpInfo(srd, c0, LevelUpDraft(options = mapOf("Divine Order" to "Protector"))).needCantrips)
        val c1 = up(c0) { i ->
            val o = mapOf("Divine Order" to "Thaumaturge")
            assertEquals(4, LevelUpInfo(srd, c0, LevelUpDraft(options = o)).needCantrips)
            LevelUpDraft(options = o, classSkills = i.classSkillOptions.take(2), cantrips = i.cantripOptions.take(4).map { it.name })
        }
        assertEquals(10, c1.hp.max) // 8 + CON
        assertEquals("Thaumaturge", c1.featureOptions["Divine Order"])
        assertTrue(c1.spellbook.isEmpty())
        assertEquals(3, info(c1).skillBonus(Skill("Arcana", "int"))) // INT 0 + WIS 3
        val c2 = up(c1) { LevelUpDraft(roll = 5) }
        assertFalse(Step.SPELLS in LevelUpInfo(srd, c1, LevelUpDraft()).steps)
        val i3 = LevelUpInfo(srd, c2, LevelUpDraft(roll = 5, subclass = "life"))
        assertEquals(listOf("Aid", "Bless", "Cure Wounds", "Lesser Restoration"), i3.newSubclassSpells)
        assertEquals("life", i3.apply().subclass)
    }

    @Test fun `every domain levels from 1 to 20`() {
        assumeTrue(Fixtures.hasExpanded)
        for (id in all.classes.getValue("cleric").subclasses.keys) {
            var c = Character("x", race = "Changeling", cls = "cleric", abilities = cleric(1).abilities)
            repeat(20) {
                var d = LevelUpDraft(roll = 5)
                fun i() = LevelUpInfo(all, c, d)
                if (Step.SUBCLASS in i().steps) d = d.copy(subclass = id)
                d = d.copy(options = i().optionFeatures.associate { f -> f.name to f.options!!.last().name })
                if (Step.FEAT in i().steps) d = d.copy(feat = "Tough".takeIf { it !in c.feats } ?: "Ability Score Improvement")
                if (i().feat?.asi == true) d = d.copy(asi = ABILITIES.filter { c.ability(it) < 20 }.take(2))
                d = d.copy(classSkills = i().classSkillOptions.take(i().classSkillsNeeded))
                d = d.copy(raceSkills = i().raceSkillOptions.take(i().raceSkillsNeeded))
                d = d.copy(featSkills = i().featSkillOptions.take(i().featSkillsNeeded))
                d = d.copy(cantrips = i().cantripOptions.take(i().needCantrips).map { it.name })
                for (s in i().steps) assertTrue(i().canAdvance(s), "$id level ${i().lvl}: $s")
                if (i().lvl == 3 && id == "life") c = c.copy(prepared = listOf("Bless", "Sanctuary"))
                c = i().apply()
                if (c.level == 3 && id == "life") assertEquals(listOf("Sanctuary"), c.prepared) // Bless is a domain spell now
            }
            assertEquals(20, c.level)
            assertEquals(6, c.cantrips.size, id) // 5 + Thaumaturge
            assertTrue(c.skills.size >= 4)
            val i = info(c, all)
            assertEquals(22, i.preparedLimit)
            assertTrue(i.subclassSpells.size >= 10 && i.known.map { it.name }.containsAll(i.subclassSpells))
            assertTrue(i.interventionSpells.isNotEmpty() && i.interventionSpells.all { it.level <= 5 })
            for (e in Economy.entries) i.battleOptions(e)
            for (f in i.features) for (r in f.rolls) assertTrue(i.rollExpr(r).let { !it.isEmpty }, "${f.name} ${r.label}")
        }
    }

    @Test fun `prepares from the class list, domain spells are always prepared`() {
        val i = info(cleric(5))
        assertEquals(9, i.preparedLimit)
        assertTrue(i.preparable.isNotEmpty() && i.preparable.all { "Cleric" in it.classes && it.level in 1..3 })
        assertTrue(i.preparable.none { it.name == "Bless" })
        assertTrue(listOf("Bless", "Revivify").all { n -> i.known.any { it.name == n } })
        assertTrue(i.known.none { it.name == "Death Ward" })
        assertTrue(i.learnable.isEmpty() && i.ritualOnly.isEmpty())
        assertEquals(14, i.saveDc)
        // The wizard still prepares from its spellbook only
        val w = SheetInfo(srd, Character("w", cls = "wizard", race = "Human", level = 5, spellbook = listOf("Shield")))
        assertEquals(listOf("Shield"), w.preparable.map { it.name })
    }

    @Test fun `Protector trains heavy armour and martial weapons`() {
        val plate = srd.item("Plate Armor")!!
        assertTrue(info(cleric(1)).proficientWith(plate))
        assertFalse(info(cleric(1, order = "Thaumaturge")).proficientWith(plate))
        assertTrue(info(cleric(1, order = "Thaumaturge")).proficientWith(srd.item("Shield")!!))
    }

    @Test fun `Channel Divinity is one pool, a short rest gives one back`() {
        var c = cleric(6)
        assertEquals(3, info(c).f("Channel Divinity").max)
        c = c.spendUse(info(c).f("Divine Spark")).spendUse(info(c).f("Preserve Life"))
        for (n in listOf("Channel Divinity", "Divine Spark", "Turn Undead", "Preserve Life")) assertEquals(1, info(c).usesLeft(info(c).f(n)), n)
        c = c.shortRest(info(c))
        assertEquals(2, info(c).usesLeft(info(c).f("Turn Undead")))
        c = c.shortRest(info(c)).shortRest(info(c))
        assertEquals(3, info(c).usesLeft(info(c).f("Turn Undead")))
        assertEquals(listOf(2, 2, 3, 4), listOf(2, 5, 17, 18).map { info(cleric(it)).f("Channel Divinity").max })
        assertEquals(3, info(c.spendUse(info(c).f("Turn Undead"), 1).longRest(info(c))).usesLeft(info(c).f("Channel Divinity")))
    }

    @Test fun `feature dice scale with level and Wisdom`() {
        fun roll(lvl: Int, f: String) = info(cleric(lvl)).let { i -> i.rollExpr(i.f(f).rolls[0]).toString() }
        assertEquals("1d8 + 3", roll(2, "Divine Spark"))
        assertEquals("4d8 + 3", roll(18, "Divine Spark"))
        assertEquals("3d8", roll(5, "Turn Undead")) // Sear Undead
        assertTrue(info(cleric(4)).let { i -> i.rollExpr(i.f("Turn Undead").rolls[0]).isEmpty })
        assertEquals("2d8", roll(14, "Blessed Strikes: Divine Strike"))
    }

    @Test fun `healing and cantrip bonuses`() {
        val cure = srd.spells.first { it.name == "Cure Wounds" }
        val flame = srd.spells.first { it.name == "Sacred Flame" }
        assertEquals("2d8 + 6", info(cleric(3)).spellDamage(cure, 1).toString())          // WIS 3 + Disciple of Life 3
        assertEquals("2d8 + 3", info(cleric(3)).spellDamage(cure, 1, free = true).toString())
        assertEquals("${4 * 8 + 3 + 4}", info(cleric(17)).spellDamage(cure, 2).toString().removePrefix("+"))
        assertEquals("2d8", info(cleric(7)).spellDamage(flame, 0).toString())
        assertEquals("2d8 + 3", info(cleric(7, strikes = "Potent Spellcasting")).spellDamage(flame, 0).toString())
        val sw = srd.spells.first { it.name == "Spiritual Weapon" }
        assertEquals("2d8 + 3", info(cleric(5)).spellDamage(sw, 3).toString())
        assertTrue(sw.roll()!!.attack)
        assertEquals("70", srd.spells.first { it.name == "Heal" }.damageAt(6, 11, 3).toString().removePrefix("+"))
        assertEquals("2d8", srd.spells.first { it.name == "Prayer of Healing" }.damageAt(2, 5, 3).toString())
    }

    @Test fun `grave domain`() {
        assumeTrue(Fixtures.hasExpanded)
        val i = info(cleric(6, "grave"), all)
        assertTrue(listOf("Spare the Dying", "False Life", "Vampiric Touch").all { n -> i.known.any { it.name == n } })
        val cure = all.spells.first { it.name == "Cure Wounds" }
        assertEquals("19", i.spellDamage(cure, 1, targetAtZero = true).toString().removePrefix("+"))
        assertEquals("2d8 + 3", i.spellDamage(cure, 1).toString())
        assertEquals("6", i.rollExpr(i.f("Path to the Grave").rolls[0]).toString().removePrefix("+"))
        assertEquals("1d4", i.rollExpr(i.f("Circle of Mortality").rolls[0]).toString())
        assertEquals("1d6", info(cleric(11, "grave"), all).let { it.rollExpr(it.f("Circle of Mortality").rolls[0]) }.toString())
        for (e in listOf(Economy.ACTION, Economy.BONUS)) assertTrue(i.battleOptions(e).any { it.name == "Spare the Dying" }, "$e")
        assertEquals(3, i.f("Sentinel at Death's Door").max)
        assertTrue(i.battleOptions(Economy.BONUS).any { it.name == "Path to the Grave" && it.feature?.pool == "Channel Divinity" })
        assertTrue(i.battleOptions(Economy.REACTION).any { it.name == "Sentinel at Death's Door" })
    }

    @Test fun `every subclass spell and pool exists`() {
        assumeTrue(Fixtures.hasExpanded)
        for (c in all.classes.values) for ((id, s) in c.subclasses) {
            for (n in s.spells.values.flatten()) assertNotNull(all.spells.find { it.name == n }, "$id: $n")
            val names = (c.features.values + s.features.values).flatten().map { it.name }
            for (f in s.features.values.flatten()) f.pool?.let { assertTrue(it in names, "${f.name}: $it") }
        }
        assertTrue(all.effects.filter { it.kind == "spell" }.all { e -> all.spells.any { it.name == e.spell } })
        assertEquals(setOf("life", "light", "trickery", "war", "grave", "knowledge", "forge", "order", "peace", "twilight"), all.classes.getValue("cleric").subclasses.keys)
        assertEquals(setOf("life"), srd.classes.getValue("cleric").subclasses.keys)
        assertTrue(listOf("Dawn", "Holy Weapon", "Ceremony").all { n -> all.spellsFor(all.classes.getValue("cleric")).any { it.name == n } })
    }

    @Test fun `light domain gets Warding Flare back on a short rest from level 6`() {
        assumeTrue(Fixtures.hasExpanded)
        fun after(lvl: Int): Int { val c = cleric(lvl, "light"); val i = info(c, all); val d = c.spendUse(i.f("Warding Flare")); return info(d.shortRest(info(d, all)), all).usesLeft(i.f("Warding Flare")) }
        assertEquals(2, after(3)); assertEquals(3, after(6))
    }

    @Test fun `changeling picks two skills`() {
        assumeTrue(Fixtures.hasExpanded)
        val i = LevelUpInfo(all, Character("x", race = "Changeling", cls = "cleric"), LevelUpDraft())
        assertEquals(2, i.raceSkillsNeeded)
        assertEquals(5, i.raceSkillOptions.size)
    }

    // ---- Damage ----

    private fun tiefling() = cleric(5, race = "Tiefling").copy(lineage = "infernal")

    @Test fun `resistance, vulnerability and immunity`() {
        val i = info(tiefling())
        assertEquals(7, i.takeDamage(listOf(DamagePart(15, "Fire"))).total)
        assertEquals(15, i.takeDamage(listOf(DamagePart(15, "Cold"))).total)
        assertEquals(15, i.takeDamage(listOf(DamagePart(15))).total)
        val r = i.takeDamage(listOf(DamagePart(8, "Slashing"), DamagePart(5, "Fire")))
        assertEquals(10, r.hp); assertEquals(30, r.character.hp.current)
        fun set(k: String) = info(tiefling().setDefence("Fire", k)).takeDamage(listOf(DamagePart(15, "Fire"))).total
        assertEquals(14, set("vulnerable")) // halved to 7, then doubled
        assertEquals(0, set("immune"))
        assertEquals(7, set("resist"))      // two resistances count once
        val rage = info(cleric(5).addEffect(srd.effect("rage")!!))
        assertEquals(5, rage.takeDamage(listOf(DamagePart(10, "Piercing"))).total)
        assertEquals(10, rage.takeDamage(listOf(DamagePart(10, "Psychic"))).total)
        assertEquals(5, info(cleric(5)).takeDamage(listOf(DamagePart(10, "Force")), halved = true).total)
        assertEquals(setOf("Bludgeoning", "Piercing", "Slashing"), rage.defences.keys)
    }

    @Test fun `resistance from an attuned item`() {
        val ring = Item(id = "r", name = "Armor of Fire Resistance", qty = 1, weight = 0.0, equipped = true, attuned = false)
        fun dmg(i: Item) = info(cleric(5).copy(inventory = listOf(i)), all).takeDamage(listOf(DamagePart(10, "Fire"))).total
        assumeTrue(Fixtures.hasExpanded && all.item(ring.name)?.resist?.isNotEmpty() == true)
        assertEquals(10, dmg(ring)); assertEquals(5, dmg(ring.copy(attuned = true)))
    }

    @Test fun `temporary HP go first and don't stack`() {
        val c = cleric(5).gainTempHp(8).gainTempHp(5)
        assertEquals(8, c.hp.temp)
        val r = info(c).takeDamage(listOf(DamagePart(10)))
        assertEquals(8, r.temp); assertEquals(2, r.hp); assertEquals(Hp(40, 38), r.character.hp)
        assertEquals(0, c.longRest(info(c)).hp.temp)
    }

    @Test fun `concentration save`() {
        val c = cleric(5).copy(concentration = "Bless", conditions = mapOf("bless" to 1))
        assertEquals(10, info(c).takeDamage(listOf(DamagePart(5))).concentrationDc)
        assertEquals(15, info(c).takeDamage(listOf(DamagePart(31))).concentrationDc)
        assertEquals(30, concentrationDc(200))
        assertNull(info(cleric(5)).takeDamage(listOf(DamagePart(5))).concentrationDc)
        assertNull(info(c.setDefence("Fire", "immune")).takeDamage(listOf(DamagePart(9, "Fire"))).concentrationDc)
        val down = info(c).takeDamage(listOf(DamagePart(45)))
        assertTrue(down.dropped && down.concentrationLost && !down.dead)
        assertNull(down.concentrationDc); assertNull(down.character.concentration)
        assertTrue("unconscious" in down.character.conditions && "bless" !in down.character.conditions)
        val up = down.character.heal(5)
        assertEquals(5, up.hp.current); assertTrue("unconscious" !in up.conditions && "prone" in up.conditions)
        assertTrue(info(down.character).takeDamage(listOf(DamagePart(3))).deathSaveFailed)
        assertTrue(info(c).takeDamage(listOf(DamagePart(80))).dead)
        assertTrue(info(c.copy(feats = listOf("War Caster")), if (Fixtures.hasExpanded) all else srd).concentrationMod.adv || !Fixtures.hasExpanded)
    }

    @Test fun `Death Ward and Aid`() {
        val r = info(cleric(7).addEffect(srd.effect("death-ward")!!)).takeDamage(listOf(DamagePart(60)))
        assertEquals(1, r.character.hp.current); assertEquals("Death Ward", r.savedBy); assertTrue("death-ward" !in r.character.conditions)
        val aid = srd.spells.first { it.name == "Aid" }
        val c = cleric(5).afterCast(srd, aid, true, 3)
        assertEquals(Hp(40, 50, 0, 10), c.hp)
        assertEquals(Hp(40, 40), c.endEffect(srd, "aid").hp)
    }

    @Test fun `Arcane Ward takes damage before temporary HP`() {
        assumeTrue(Fixtures.hasExpanded)
        val w = Character("w", cls = "wizard", race = "Human", subclass = "abjuration", level = 3, hp = Hp(20, 20, 3), abilities = mapOf("int" to 16), concentration = "Haste")
        val c = w.wardCharge(SheetInfo(all, w), 1) // 2 x 3 + 3 = 9
        val r = SheetInfo(all, c).takeDamage(listOf(DamagePart(14)))
        assertEquals(listOf(9, 3, 2), listOf(r.ward, r.temp, r.hp))
        assertNull(SheetInfo(all, c).takeDamage(listOf(DamagePart(9))).concentrationDc) // the ward took all of it
    }

    // ---- Movement ----

    @Test fun `Dash adds base movement only`() {
        fun max(vararg fx: String, c: Character = cleric(5)) = info(fx.fold(c) { x, id -> x.addEffect(srd.effect(id)!!) }.dash()).movementMax
        assertEquals(60, max())
        assertEquals(90, max("haste"))                 // Speed 60 + base 30
        assertEquals(80, max("longstrider"))           // 40 + 40
        assertEquals(120, max("longstrider", "haste")) // 80 + 40
        assertEquals(30, max("slow"))                  // 15 + 15
        assertEquals(50, max("exhaustion"))            // 25 + 25
        assertEquals(0, max("grappled"))
        val plate = Item(id = "p", name = "Plate Armor", qty = 1, weight = 65.0, equipped = true)
        assertEquals(40, max(c = cleric(5).copy(inventory = listOf(plate)))) // STR 14 < 15: 20 + 20
    }

    @Test fun `War Caster rolls two dice to keep concentrating and for nothing else`() {
        if (!Fixtures.hasExpanded) return
        val c = cleric(5).copy(feats = listOf("War Caster"))
        val s = SheetInfo(all, c)
        assertTrue(s.concentrationMod.adv); assertEquals("adv", s.concentrationMod.extra)
        assertTrue(!s.d20("save", "con").adv && !s.d20("save", "wis").adv)
        assertTrue(!SheetInfo(all, cleric(5)).concentrationMod.adv)
        val r = Dice.d20("Concentration", s.saveBonus("con"), s.concentrationMod.dice, s.concentrationMod.adv, s.concentrationMod.dis)
        assertEquals(2, r.dice.size); assertEquals(1, r.dice.count { it.dropped })
        assertEquals(r.dice.maxOf { it.value } + s.saveBonus("con"), r.total)
    }

    @Test fun `Channel Divinity lists everything it can be spent on`() {
        fun options(c: Character, rules: Rules = all) = SheetInfo(rules, c).let { s -> s.features.find { it.name == "Channel Divinity" }?.let { s.poolOptions(it) }?.map { it.name } }
        assertNull(options(cleric(1)))
        assertEquals(listOf("Divine Spark", "Turn Undead"), options(cleric(2), srd))
        val s = SheetInfo(srd, cleric(5))
        assertTrue(s.features.filter { it.name != "Channel Divinity" }.all { s.poolOptions(it).isEmpty() })
        if (!Fixtures.hasExpanded) return
        assertEquals(setOf("Divine Spark", "Turn Undead", "Path to the Grave"), options(cleric(3).copy(subclass = "grave"))!!.toSet())
    }

    @Test fun `every die has its own shape inside its box`() {
        val corners = mapOf(4 to 3, 6 to 4, 8 to 4, 10 to 6, 12 to 10, 20 to 6)
        for ((sides, n) in corners) {
            val d = dieShape(sides)
            assertEquals(n, d.outline.size, "d$sides")
            assertTrue((d.outline + d.edges.flatMap { listOf(it.first, it.second) }).all { it.first in 0f..1f && it.second in 0f..1f })
        }
        assertEquals(corners.size, corners.keys.map { dieShape(it) }.distinct().size)
        assertEquals(dieShape(10), dieShape(100))
    }
}

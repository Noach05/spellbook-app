package app.spellbook.core

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every class and subclass from level 1 to 20, that the rules data is complete, and the mechanics the classes bring. */
class ClassesTest {
    private val srd = Fixtures.srd
    private val all get() = Fixtures.all

    private fun SheetInfo.f(name: String) = features.firstOrNull { it.name == name } ?: error("No feature $name: ${features.map { it.name }}")
    private fun info(c: Character, r: Rules = srd) = SheetInfo(r, c)

    /** Levels a new character up to [to], always picking the first thing that is allowed. */
    private fun level(r: Rules, cls: String, sub: String? = null, to: Int = 20, want: List<String> = emptyList(), each: (SheetInfo) -> Unit = {}): Character {
        val priority = r.classes.getValue(cls).abilityPriority
        var c = Character("x", race = "Orc", cls = cls, abilities = priority.zip(listOf(16, 14, 14, 12, 10, 8)).toMap())
        repeat(to) {
            var d = LevelUpDraft(roll = 5)
            fun i() = LevelUpInfo(r, c, d)
            if (Step.SUBCLASS in i().steps) d = d.copy(subclass = sub ?: i().subclassOptions.keys.first())
            d = d.copy(options = i().optionFeatures.associate { f -> f.name to (f.options!!.find { it.name in want } ?: f.options!!.first()).name })
            if (Step.FEAT in i().steps) d = d.copy(feat = "Ability Score Improvement")
            if (i().feat?.asi == true) d = d.copy(asi = priority.filter { c.ability(it) < 20 }.take(2).let { if (it.size == 1) it + it else it })
            d = d.copy(classSkills = i().classSkillOptions.take(i().classSkillsNeeded))
            d = d.copy(raceSkills = i().raceSkillOptions.take(i().raceSkillsNeeded))
            for ((_, ch) in i().skillSources) d = d.copy(featSkills = d.featSkills + i().featSkillOptions.filter { it in ch.options(r.skillNames) && it !in d.featSkills }.take(ch.count))
            d = d.copy(expertise = i().expertiseOptions.take(i().choice?.count ?: 0))
            while (i().pickGroups.any { it.open > 0 }) {
                val g = i().pickGroups.first { it.open > 0 }
                val o = g.options.filter { it.name !in g.picked }.let { l -> l.find { it.name in want } ?: l.first() }
                d = d.copy(picks = d.picks + (g.type to (d.picks[g.type] ?: emptyList()) + o.name))
            }
            d = d.copy(cantrips = i().cantripOptions.take(i().needCantrips).map { it.name })
            for (f in i().spellChoiceFeatures) for (p in f.spellChoice.picks)
                d = d.copy(featureSpells = d.featureSpells + (f.spellChoice.key to (d.featureSpells[f.spellChoice.key] ?: emptyList()) +
                    i().spellChoiceOptions(f.spellChoice, p).map { it.name }.filter { it !in d.featureSpells.values.flatten() }.take(p.count)))
            for (s in i().steps) assertTrue(i().canAdvance(s), "$cls $sub level ${i().lvl}: $s")
            c = i().apply()
            each(SheetInfo(r, c))
        }
        return c
    }

    private fun everyClass(r: Rules, classes: Collection<String>) {
        for (cls in classes) for (sub in r.classes.getValue(cls).subclasses.keys) {
            val c = level(r, cls, sub) { i ->
                val at = "$cls $sub ${i.char.level}"
                // Agonizing Blast asks for its cantrip on the sheet
                assertTrue(i.openChoices.all { it.pickCantrip }, "$at: ${i.openChoices.map { it.name }}")
                assertTrue(i.pickGroups.all { it.open == 0 }, "$at: ${i.pickGroups.filter { it.open > 0 }.map { it.type }}")
                assertTrue(i.openSpellPicks.isEmpty(), "$at: ${i.openSpellPicks.map { it.key }}")
                assertEquals(i.features.map { it.name }.distinct().size, i.features.size, "$at: ${i.features.groupBy { it.name }.filter { it.value.size > 1 }.keys}")
                for (e in Economy.entries) i.battleOptions(e)
                for (f in i.features) {
                    for (x in f.rolls) if (i.rollReady(x)) assertFalse(i.rollExpr(x).isEmpty, "$at: ${f.name} ${x.label}")
                    if (f.pool != null) assertTrue(f.max > 0, "$at: ${f.name} has no pool")
                    if (f.limit != null) assertTrue(f.max > 0, "$at: ${f.name} has no uses")
                    for (n in listOfNotNull(f.restorePool, f.refill?.pool) + f.spends.keys) assertNotNull(i.features.find { it.baseName == n }, "$at: ${f.name} needs $n")
                    // Use everything there is and rest again
                    if (i.canUse(f)) i.char.useFeature(i, f).longRest(i).shortRest(i)
                }
                for (w in i.weapons) { i.weaponAttack(w); i.weaponDice(w) }
            }
            assertEquals(20, c.level)
            val i = info(c, r)
            if (i.casts) {
                assertTrue(i.slots.isNotEmpty() && i.slots.any { it > 0 }, "$cls $sub slots")
                assertTrue(i.preparable.size >= i.preparedLimit, "$cls $sub can prepare ${i.preparable.size} of ${i.preparedLimit}")
            }
        }
    }

    @Test fun `every class of the SRD levels from 1 to 20`() {
        assertEquals(setOf("barbarian", "bard", "cleric", "druid", "fighter", "monk", "paladin", "rogue", "sorcerer", "warlock", "wizard"), srd.classes.keys)
        everyClass(srd, srd.classes.keys - "wizard")
    }

    @Test fun `every other subclass levels from 1 to 20`() {
        assumeTrue(Fixtures.hasExpanded)
        everyClass(all, all.classes.keys - setOf("wizard", "cleric"))
        val n = all.classes.values.sumOf { it.subclasses.size }
        assertTrue(n >= 80, "$n subclasses")
    }

    /** Names in the data must exist: a typing mistake would silently do nothing. */
    private fun check(r: Rules) {
        val spells = r.spells.map { it.name }.toSet()
        fun feature(at: String, f: Feature, names: Set<String>) {
            val here = "$at / ${f.name}"
            for (s in f.spells + f.spellsAt.values.flatten() + f.bonusActionSpells) assertTrue(s in spells, "$here: no spell $s")
            for (id in listOfNotNull(f.effect) + f.rolls.mapNotNull { it.effect }) assertNotNull(r.effect(id), "$here: no effect $id")
            for (n in listOfNotNull(f.pool, f.restorePool, f.restoreFor, f.shortRestFor, f.refill?.pool, f.optionOf) + f.spends.keys) assertTrue(n in names, "$here: no feature $n")
            for (s in f.skills + f.expertise + (f.skillBonus?.skills ?: emptyList())) assertTrue(s in r.skillNames, "$here: no skill $s")
            for (x in f.rolls) { assertTrue(x.dice.isNotEmpty() || x.add != null, "$here: empty roll ${x.label}"); assertTrue(x.save == null || x.save in ABILITIES, here) }
            for (t in f.resist + f.immune + f.vulnerable) assertTrue(t in DAMAGE_TYPES, "$here: $t")
            for (p in f.picks) if (p.type != WEAPON_PICKS) assertTrue(r.options.any { it.type == p.type }, "$here: no options ${p.type}")
            for (p in f.picks) if (p.type != WEAPON_PICKS) for (n in p.only) assertNotNull(r.option(n), "$here: no option $n")
            f.options?.forEach { feature(here, it, names) }
        }
        for (c in r.classes.values) {
            val own = c.features.values.flatten().map { it.name }.toSet()
            c.features.values.flatten().forEach { feature(c.name, it, own) }
            for (s in c.subclasses.values) {
                s.features.values.flatten().forEach { feature(s.name, it, own + s.features.values.flatten().map { f -> f.name }) }
                for (n in s.spells.values.flatten()) assertTrue(n in spells, "${s.name}: no spell $n")
            }
        }
        val everything = r.classes.values.flatMap { c -> c.features.values.flatten() + c.subclasses.values.flatMap { it.features.values.flatten() } }.map { it.name }.toSet()
        for (o in r.options) {
            feature(o.type, o.feature, everything)
            assertFalse(o.feature.text.isNullOrBlank(), o.name)
            if (o.requires != null) assertNotNull(r.option(o.requires!!), "${o.name} requires ${o.requires}")
        }
        for (w in r.items) if (w.mastery != null) assertNotNull(r.mastery(w.mastery), w.name)
        for (c in r.classes.values) {
            val start = r.startOptions(c.equipment)
            assertTrue(start.size >= 2, c.name)
            for (o in start) for (i in o.items) {
                assertNotNull(if (i.choices.isEmpty()) r.item(i.name) else r.item(i.choices.first()), "${c.name}: no item ${i.name}")
                assertFalse("GP" in i.name, "${c.name}: ${i.name}")
            }
        }
    }
    @Test fun `the srd data is complete`() = check(srd)
    @Test fun `all data is complete`() { assumeTrue(Fixtures.hasExpanded); check(all) }

    @Test fun `barbarian - rage, unarmoured defence and reckless attack`() {
        var c = level(srd, "barbarian", "berserker", 5)
        assertEquals(10 + 2 + 2 + 0, info(c).armourClass.also { assertEquals(2, mod(c.ability("con"))) })
        assertEquals(40, info(c).speed) // Orc 30 + Fast Movement
        assertEquals(2, info(c).attacks)
        c = c.copy(inventory = listOf(Item("a", "Greataxe", 1, 7.0, equipped = true)))
        val rage = info(c).f("Rage")
        assertEquals(3, rage.max)
        assertTrue(info(c).hitRolls.none { it.second.label.startsWith("Rage") })
        c = c.useFeature(info(c), rage)
        assertEquals(2, info(c).usesLeft(info(c).f("Rage")))
        assertTrue(info(c).hitRolls.any { (_, r) -> r.label.startsWith("Rage") && info(c).rollExpr(r).toString() == "2" })
        assertFalse(info(c).defence("Slashing").normal)
        assertTrue(info(c).d20("save", "str").adv)
        c = c.shortRest(info(c))
        assertEquals(3, info(c).usesLeft(info(c).f("Rage")))
        c = c.useFeature(info(c), info(c).f("Reckless Attack"))
        assertTrue(info(c).attackedWithAdv && info(c).d20("weaponAttack").adv && !info(c).d20("spellAttack").adv)
        assertFalse(info(c.nextTurn(srd)).attackedWithAdv)
        val end = level(srd, "barbarian")
        assertEquals(24, end.ability("str"))
    }

    @Test fun `barbarian - a use comes back for a rage`() {
        var c = level(srd, "barbarian", "berserker", 14)
        val f = info(c).f("Intimidating Presence")
        c = c.useFeature(info(c), f)
        assertFalse(info(c).canUse(info(c).f(f.name)))
        c = c.restoreWithPool(info(c), info(c).f(f.name))
        assertTrue(info(c).canUse(info(c).f(f.name)))
        assertEquals(info(c).f("Rage").max - 1, info(c).usesLeft(info(c).f("Rage")))
    }

    @Test fun `bard - inspiration, half proficiency and magical secrets`() {
        var c = level(srd, "bard", "lore", 5)
        val i = info(c)
        assertEquals(mod(c.ability("cha")), i.f("Bardic Inspiration").max)
        assertEquals("short", i.f("Bardic Inspiration").limit) // Font of Inspiration
        assertEquals("1d8", i.rollExpr(i.f("Cutting Words").rolls.first()).toString())
        assertTrue(i.f("Bardic Inspiration").restoreSlot == 1 && i.f("Font of Inspiration").restoreSlot == 0)
        val none = srd.skills.first { i.skillRank(it.name) == 0 }
        assertEquals(mod(c.ability(none.ability)) + 1, i.skillBonus(none))
        assertTrue(i.preparable.none { it.name == "Guiding Bolt" })
        c = level(srd, "bard", "lore", 10)
        assertTrue(info(c).preparable.any { it.name == "Guiding Bolt" } && info(c).newCantrips.none { it.name == "Sacred Flame" })
        assertEquals(4, c.expertise.size)
    }

    @Test fun `druid - wild shape and the land`() {
        var c = level(srd, "druid", "land", 10, listOf("Polar", "Magician"))
        assertTrue(info(c).alwaysPrepared.containsAll(listOf("Ray of Frost", "Sleet Storm", "Cone of Cold", "Speak with Animals")))
        assertTrue(info(c).defence("Cold").resist.isNotEmpty())
        c = c.setOption("Circle of the Land Spells", "Arid")
        assertTrue("Fireball" in info(c).alwaysPrepared && "Sleet Storm" !in info(c).alwaysPrepared)
        assertTrue(info(c).defence("Fire").resist.isNotEmpty() && info(c).defence("Cold").normal)
        c = c.useFeature(info(c), info(c).f("Wild Shape"))
        assertEquals(10, c.hp.temp)
        assertEquals(2, info(c).usesLeft(info(c).f("Land's Aid")))
        // Wild Resurgence: a use of Wild Shape for a level 1 slot
        c = c.copy(slotsUsed = listOf(1))
        c = c.useFeature(info(c), info(c).f("Wild Resurgence"))
        assertEquals(0, info(c).spent[0])
        assertEquals(1, info(c).usesLeft(info(c).f("Wild Shape")))
        assertTrue(info(c).restPrompts("long").any { it.second.action == "option" })
    }

    @Test fun `fighter - masteries, fighting style and second wind`() {
        var c = level(srd, "fighter", "champion", 5, listOf("Archery", "Longbow", "Longsword"))
        c = c.copy(inventory = listOf("Longbow", "+1 Longsword", "Chain Mail").mapIndexed { n, x -> Item("$n", x, 1, 1.0, equipped = true) })
        val bow = srd.item("Longbow")!!
        assertEquals(mod(c.ability("dex")) + 3 + 2, info(c).weaponAttack(bow))
        assertEquals("Slow", info(c).masteryOf(bow)!!.name)
        srd.item("+1 Longsword")?.let { assertEquals("Sap", info(c).masteryOf(it)!!.name) }
        assertNull(info(c).masteryOf(srd.item("Glaive")!!))
        assertEquals(2, info(c).attacks)
        assertEquals("1d10 + 5", info(c).let { it.rollExpr(it.f("Second Wind").rolls.first()) }.toString())
        c = c.useFeature(info(c), info(c).f("Tactical Mind")).useFeature(info(c), info(c).f("Second Wind"))
        c = c.copy(featureCounts = mapOf("Second Wind" to 2)).shortRest(info(c))
        assertEquals(1, c.featureCounts["Second Wind"])
        assertEquals(4, info(level(srd, "fighter")).attacks)
        c = c.setPicks("fightingStyle", listOf("Defense"))
        assertEquals(17, info(c).armourClass) // Chain Mail 16 + 1
    }

    @Test fun `monk - martial arts, speed and focus`() {
        var c = level(srd, "monk", "open-hand", 6)
        val i = info(c)
        assertEquals(10 + mod(c.ability("dex")) + mod(c.ability("wis")), i.armourClass)
        assertEquals(45, i.speed)
        val fist = i.weapons.first { it.name == UNARMED }
        assertEquals("dex", i.weaponAbility(fist))
        assertEquals("1d8", i.weaponDice(fist).first().second.toString())
        assertEquals("1d8", i.weaponDice(srd.item("Dagger")!!).first().second.toString())
        c = c.copy(inventory = listOf(Item("a", "Leather Armor", 1, 10.0, equipped = true)))
        assertEquals(30, info(c).speed)
        assertEquals("1d4", info(c).weaponDice(srd.item("Dagger")!!).first().second.toString())
        c = c.copy(inventory = emptyList())
        assertEquals(6, info(c).f("Monk's Focus").max)
        val m = level(srd, "monk", "open-hand", 18)
        var x = m.copy(featureCounts = mapOf("Monk's Focus" to 16))
        assertFalse(info(x).canUse(info(x).f("Superior Defense"))) // costs 3, 2 left
        x = x.useFeature(info(x), info(x).f("Uncanny Metabolism"))
        assertTrue(info(x).canUse(info(x).f("Superior Defense")))
        x = x.useFeature(info(x), info(x).f("Superior Defense"))
        assertEquals(3, x.featureCounts["Monk's Focus"])
        assertTrue(info(x).defence("Fire").resist.isNotEmpty() && info(x).defence("Force").normal)
        assertTrue(ABILITIES.all { info(x).saveProficient(it) })
        x = m.copy(featureCounts = mapOf("Monk's Focus" to 17)).let { it.useFeature(info(it), info(it).f("Perfect Focus")) }
        assertEquals(4, info(x).usesLeft(info(x).f("Monk's Focus")))
    }

    @Test fun `paladin - aura, smite and lay on hands`() {
        var c = level(srd, "paladin", "devotion", 6, listOf("Blessed Warrior"))
        val i = info(c)
        assertEquals(mod(c.ability("int")) + mod(c.ability("cha")), i.saveBonus("int"))
        assertEquals(30, i.f("Lay on Hands").max)
        assertTrue(i.canCastFree(i.spell("Divine Smite")!!) && i.canCastFree(i.spell("Find Steed")!!))
        assertEquals(2, c.featureSpells["blessedWarrior"]!!.size)
        c = c.useFeature(i, i.f("Lay on Hands"), 12)
        assertEquals(18, info(c).usesLeft(info(c).f("Lay on Hands")))
        val before = info(c).weaponAttack(srd.item("Mace")!!)
        c = c.useFeature(info(c), info(c).f("Sacred Weapon"))
        assertEquals(before + mod(c.ability("cha")), info(c).weaponAttack(srd.item("Mace")!!))
        assertEquals("one", srd.classes.getValue("paladin").prepareWhen)
    }

    @Test fun `rogue - sneak attack, weapons and reliable talent`() {
        val c = level(srd, "rogue", "thief", 13)
        val i = info(c)
        assertEquals("7d6", i.hitRolls.first { it.second.label == "Sneak Attack" }.let { i.rollExpr(it.second) }.toString())
        assertTrue(i.proficientWith(srd.item("Rapier")!!) && i.proficientWith(srd.item("Scimitar")!!) && !i.proficientWith(srd.item("Glaive")!!))
        val sk = srd.skills.first { i.skillRank(it.name) > 0 }
        assertEquals(10, i.skillCheck(sk).min)
        assertEquals(0, i.skillCheck(srd.skills.first { i.skillRank(it.name) == 0 }).min)
        assertEquals(4, i.maxAttuned)
        assertEquals(4, c.expertise.size)
        val low = Dice.d20("x", 3, min = 10, rng = object : kotlin.random.Random() { override fun nextBits(bitCount: Int) = 0 })
        assertEquals(13, low.total)
    }

    @Test fun `sorcerer - points, slots and innate sorcery`() {
        var c = level(srd, "sorcerer", "draconic", 5, listOf("Fire"))
        val i = info(c)
        val sp = i.f("Font of Magic")
        assertEquals(5, sp.max)
        assertEquals(mapOf(1 to 2, 2 to 3, 3 to 5), i.slotCosts)
        c = c.pointsToSlot(i, sp, 3)
        assertEquals(0, info(c).usesLeft(sp))
        assertEquals(3, info(c).left(2)) // 2 and an extra one
        c = c.slotToPoints(info(c), sp, 2)
        assertEquals(2, info(c).usesLeft(sp))
        c = c.useFeature(info(c), info(c).f("Sorcerous Restoration"))
        assertEquals(4, info(c).usesLeft(sp))
        assertTrue(info(c).restPrompts("short").any { it.second.action == "use" })
        val dc = info(c).saveDc
        c = c.useFeature(info(c), info(c).f("Innate Sorcery"))
        assertEquals(dc + 1, info(c).saveDc)
        assertTrue(info(c).d20("spellAttack").adv && !info(c).d20("weaponAttack").adv)
        assertEquals(10 + mod(c.ability("dex")) + mod(c.ability("cha")), info(c).armourClass)
        val d = level(srd, "sorcerer", "draconic", 6, listOf("Fire"))
        assertEquals(mod(d.ability("cha")), info(d).spellDamage(srd.spells.first { it.name == "Fireball" }, 3)!!.flat)
        assertEquals(0, info(d).spellDamage(srd.spells.first { it.name == "Cone of Cold" }, 5)!!.flat)
        assertNotNull(info(d).features.find { it.src == "Metamagic" && it.pool == "Font of Magic" })
        c = c.longRest(info(c))
        assertTrue(info(c).spent.all { it == 0 })
    }

    @Test fun `warlock - pact slots, invocations and arcanum`() {
        var c = level(srd, "warlock", "fiend", 5, listOf("Agonizing Blast", "Pact of the Blade", "Thirsting Blade", "Armor of Shadows", "Eldritch Blast"))
        assertEquals(listOf(0, 0, 2), info(c).slots)
        assertTrue(c.picks.getValue("invocation").containsAll(listOf("Pact of the Blade", "Thirsting Blade")))
        assertEquals(2, info(c).attacks)
        assertEquals("cha", info(c).weaponAbility(srd.item("Longsword")!!))
        assertTrue(info(c).proficientWith(srd.item("Longsword")!!) && !info(c).proficientWith(srd.item("Longbow")!!))
        assertEquals("atWill", info(c).freeCasts["Mage Armor"]?.mode)
        // Agonizing Blast asks which cantrip
        c = c.copy(cantrips = listOf("Eldritch Blast", "Poison Spray"), featureOptions = c.featureOptions - "Agonizing Blast")
        assertEquals(listOf("Agonizing Blast"), info(c).openChoices.map { it.name }.filter { it == "Agonizing Blast" })
        c = c.setOption("Agonizing Blast", "Eldritch Blast")
        val eb = srd.spells.first { it.name == "Eldritch Blast" }
        assertEquals(mod(c.ability("cha")), info(c).spellDamage(eb, 0)!!.flat)
        c = c.copy(slotsUsed = listOf(0, 0, 2))
        val cunning = c.magicalCunning(info(c), info(c).f("Magical Cunning"))
        assertEquals(1, info(cunning).left(2))
        assertEquals(2, info(c.shortRest(info(c))).left(2))
        c = c.useFeature(info(c), info(c).f("Dark One's Blessing"))
        assertEquals(5 + mod(c.ability("cha")), c.hp.temp)
        val top = level(srd, "warlock", "fiend", 17)
        assertEquals(setOf(6, 7, 8, 9), (6..9).map { n -> info(top).spell(top.featureSpells.getValue("arcanum$n").single())!!.level }.toSet())
        assertTrue((6..9).all { n -> info(top).canCastFree(info(top).spell(top.featureSpells.getValue("arcanum$n").single())!!) })
        // Prerequisites: Thirsting Blade needs level 5 and Pact of the Blade
        assertTrue(info(level(srd, "warlock", null, 2, listOf("Pact of the Blade"))).pickGroups.single { it.type == "invocation" }.options.none { it.name == "Thirsting Blade" })
    }

    @Test fun `what the screens ask and show`() {
        // A Fighter: extra damage on a hit, Action Surge for one turn
        val r = info(level(srd, "rogue", to = 5))
        val bow = srd.item("Shortbow")!!
        assertEquals("${r.weaponDice(bow).single().second + r.rollExpr(r.hitRolls.first { it.second.label == "Sneak Attack" }.second)}".substringBefore(" "),
            r.hitDamage(bow, 0, listOf(r.hitRolls.first { it.second.label == "Sneak Attack" }.second)).toString().substringBefore(" "))
        val f = info(level(srd, "fighter", to = 2))
        val surge = f.battleOptions(Economy.ACTION).first { it.name == "Action Surge" }
        val after = info(f.char.useAction().useOption(f, surge))
        assertTrue(after.canAction && after.actionLabels == listOf("Action", "Extra action") && after.usesLeft(after.f("Action Surge")) == 0)
        assertEquals(1, info(after.char.nextTurn(srd)).actionsMax)
        // When prepared spells change: all of them, one, or only with a level
        fun ready(cls: String) = info(level(srd, cls, to = 3)).let { i -> info(i.char.copy(prepared = i.preparable.take(i.preparedLimit).map { it.name })) }
        assertTrue("your prepared spells" in ready("druid").preparePrompt!! && "one" in ready("paladin").preparePrompt!!)
        assertNull(ready("bard").preparePrompt)
        assertTrue("more" in info(level(srd, "bard", to = 3)).preparePrompt!!)
        assertNull(f.preparePrompt)
        // Costs and names of points
        val m = info(level(srd, "monk", to = 5))
        assertEquals("1 Focus Point", m.f("Stunning Strike").costText)
        assertEquals("Focus Points", m.f("Monk's Focus").unit)
        assertEquals("Natural Recovery", info(level(srd, "druid", "land", 6)).recoveryName)
        // Features without uses can still be used
        val b = info(level(srd, "barbarian", to = 2))
        assertTrue(b.canUse(b.f("Reckless Attack")) && b.f("Reckless Attack").hasControls)
    }

    @Test fun `expanded - casters without a casting class, chosen dice and flat bonuses`() {
        assumeTrue(Fixtures.hasExpanded)
        val k = info(level(all, "fighter", "eldritch-knight", 7), all)
        assertTrue(k.casts && k.slots == listOf(4, 2) && k.preparedLimit == 5 && k.char.cantrips.size == 2)
        assertEquals(8 + k.pb + mod(k.ability("int")), k.saveDc)
        assertFalse(info(level(all, "fighter", "champion", 7), all).casts)
        val b = info(level(all, "fighter", "battle-master", 7), all)
        assertEquals(5, b.f("Combat Superiority").max)
        assertEquals(5, b.optionPicks.count { it.type == "maneuver" })
        val g = info(level(all, "warlock", "genie", 6, listOf("Efreeti")), all)
        assertTrue("Fireball" in g.alwaysPrepared && g.defence("Fire").resist.isNotEmpty())
        assertEquals(g.pb, g.f("Elemental Gift: Efreeti").max)
        assertEquals(g.pb, g.rollExpr(g.hitRolls.first { it.second.label == "Genie's Wrath" }.second).flat)
        val w = info(level(all, "cleric", "knowledge", 3), all)
        assertTrue(w.char.expertise.size >= 2)
        val s = info(level(all, "sorcerer", "divine-soul", 3), all)
        assertTrue(s.preparable.any { it.name == "Guiding Bolt" })
        val v = info(level(all, "paladin", "watchers", 7), all)
        assertEquals(mod(v.ability("dex")) + v.pb, v.initiative)
        val m = info(level(all, "monk", "mercy", 17), all).let { i -> i.char.useFeature(i, i.f("Hand of Ultimate Mercy")) }
        assertEquals(5, m.featureCounts["Monk's Focus"])
        val l = info(level(all, "warlock", "fiend", 2, listOf("Lessons of the First Ones")), all)
        assertTrue(l.gainableFeats.any { it.name == "Skilled" })
        assertTrue(v.gainableFeats.all { it.category == DARK_GIFT })
    }
}

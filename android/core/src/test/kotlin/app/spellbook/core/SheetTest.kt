package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Golden character: a level 4 Human Acolyte Evoker saved by the PWA backend. The numbers must match the PWA sheet. */
class SheetTest {
    private val r = Fixtures.all
    private val c = Fixtures.golden("level4-evoker.json")
    private val s = SheetInfo(r, c)

    @Test fun `stats tab numbers`() {
        assertEquals(12, s.armourClass)      // 10 + DEX 14
        assertEquals(2, s.initiative)
        assertEquals(2, s.pb)
        assertEquals(12, s.saveDc)           // 8 + 2 + INT 14
        assertEquals(4, s.spellAttack)
        assertEquals(4, s.saveBonus("int"))  // proficient
        assertEquals(2, s.saveBonus("str"))  // not proficient
        assertEquals(6, s.skillBonus(Skill("History", "int")))  // expertise
        assertEquals(4, s.skillBonus(Skill("Arcana", "int")))   // proficient
        assertEquals(-1, s.skillBonus(Skill("Deception", "cha")))
        assertTrue(s.canLevelUp)             // max level is 20 since v0.9
    }

    @Test fun `abilities tab lists race, class, subclass and feats`() {
        assertEquals(3 + 4 + 2 + 2, s.features.size)
        assertEquals("arcaneRecovery", s.features.first { it.name == "Arcane Recovery" }.action)
        assertEquals("Evoker", s.features.first { it.name == "Potent Cantrip" }.src)
    }

    @Test fun `spells tab`() {
        assertEquals(listOf(4, 3), s.slots)
        assertEquals(7, s.preparedLimit)
        if (Fixtures.hasExpanded) assertEquals(4 + 7, s.known.size) // Knock is expanded content
        assertTrue(s.learnable.none { it.name in c.spellbook || it.level > 2 })
    }

    @Test fun `casting spends the chosen slot, rituals and cantrips are free`() {
        val missile = r.spells.first { it.name == "Magic Missile" }
        assertEquals(listOf(1, 2), s.castLevels(missile))
        val after = c.cast(s, missile, 2, ritual = false)
        assertEquals(listOf(0, 1), after.slotsUsed)
        assertEquals(c, c.cast(s, missile, 1, ritual = true))
        assertEquals(c, c.cast(s, r.spells.first { it.level == 0 }, 1, ritual = false))

        // With all level 1 slots spent, the default slot is level 2
        val spent1 = c.copy(slotsUsed = listOf(4, 0))
        assertEquals(2, SheetInfo(r, spent1).defaultCastLevel(missile))
    }

    @Test fun `ritual adept lists unprepared ritual spells from the spellbook`() {
        // Identify and Detect Magic are in the book but not prepared
        assertEquals(listOf("Identify", "Detect Magic"), s.ritualOnly.map { it.name })
        assertTrue(s.ritualOnly.none { it in s.known })
        // Preparing one moves it to the normal list
        val prepped = SheetInfo(r, c.copy(prepared = c.prepared + "Identify"))
        assertEquals(listOf("Detect Magic"), prepped.ritualOnly.map { it.name })
        // A class without a ritualCasting feature (any future class) gets none
        val wiz = r.classes.getValue(c.cls)
        val plain = wiz.copy(features = wiz.features.mapValues { (_, fs) -> fs.map { it.copy(ritualCasting = null) } })
        val noRitual = Rules(r.classes + (c.cls to plain), r.spells, r.races, r.feats, r.backgrounds, r.skills, r.packs)
        assertTrue(SheetInfo(noRitual, c).ritualOnly.isEmpty())
    }

    @Test fun `arcane recovery budget and limits`() {
        val spent = c.copy(slotsUsed = listOf(2, 1), featureUses = emptyMap())
        val si = SheetInfo(r, spent)
        assertEquals(2, si.recoveryBudget) // ceil(4 / 2)
        assertTrue(canRecover(listOf(0, 0), 1, si.spent, si.budget()))
        assertFalse(canRecover(listOf(0, 1), 0, si.spent, si.budget())) // budget used up
        assertTrue(canRecover(listOf(1, 0), 0, si.spent, si.budget()))
        assertFalse(canRecover(listOf(2, 0), 0, si.spent, si.budget())) // only 2 spent
        val rec = spent.recover(si, listOf(2, 0))
        assertEquals(listOf(0, 1), rec.slotsUsed)
        assertTrue(SheetInfo(r, rec).arcaneRecoveryUsed)
        assertFalse(SheetInfo(r, rec.longRest()).arcaneRecoveryUsed)
    }

    private fun SheetInfo.budget() = recoveryBudget

    @Test fun `copy cost is halved for the savant school`() {
        val fireball = Spell("Burning Hands", level = 1, school = "Evocation")
        val shield = Spell("Shield", level = 1, school = "Abjuration")
        assertEquals(CopyCost(1.0, 25.0), s.copyCost(fireball))
        assertEquals(CopyCost(2.0, 50.0), s.copyCost(shield))
    }

    @Test fun `spell mastery and signature spells cast without a slot`() {
        val c20 = c.copy(level = 20, featureSpells = mapOf("spellMastery" to listOf("Shield", "Shatter"), "signatureSpells" to listOf("Fireball")))
        val s20 = SheetInfo(r, c20)
        assertTrue(s20.known.any { it.name == "Fireball" })   // always prepared without being in `prepared`
        val fireball = r.spells.first { it.name == "Fireball" }
        val shield = r.spells.first { it.name == "Shield" }
        assertTrue(s20.canCastFree(fireball))
        val after = c20.castFree(s20, fireball)
        assertFalse(SheetInfo(r, after).canCastFree(fireball))   // once per rest
        assertTrue(SheetInfo(r, after.shortRest(SheetInfo(r, after))).canCastFree(fireball))
        assertEquals(c20, c20.castFree(s20, shield))               // mastery: at will, nothing to track
        assertTrue(SheetInfo(r, c20.castFree(s20, shield)).canCastFree(shield))
    }

    @Test fun `portent dice and expert divination`() {
        if (!Fixtures.hasExpanded) return
        val div = c.copy(level = 6, subclass = "divination")
        val s6 = SheetInfo(r, div)
        assertEquals(2, s6.portentDice)
        val rolled = div.rollPortent(2, kotlin.random.Random(3))
        assertEquals(2, rolled.portent.size)
        assertTrue(rolled.portent.all { it in 1..20 })
        assertEquals(1, rolled.usePortent(0).portent.size)
        assertEquals(emptyList(), rolled.longRest().portent)
        // Divination spell cast with a level 2 slot gets a spent level 1 slot back
        val spent = div.copy(slotsUsed = listOf(2, 0, 0))
        val detect = r.spells.first { it.school == "Divination" && it.level == 1 }
        val after = spent.cast(SheetInfo(r, spent), detect, 2, ritual = false)
        assertEquals(listOf(1, 1, 0), after.slotsUsed)
        // ...but not with a level 1 slot
        assertEquals(listOf(3, 0, 0), spent.cast(SheetInfo(r, spent), detect, 1, ritual = false).slotsUsed)
    }

    @Test fun `limited features reset on the right rest`() {
        if (!Fixtures.hasExpanded) return
        val div = c.copy(level = 10, subclass = "divination")
        val s10 = SheetInfo(r, div)
        val eye = s10.features.first { it.name == "The Third Eye" }
        val used = div.copy(featureUses = mapOf("arcaneRecovery" to true)).spendUse(eye)
        assertTrue(SheetInfo(r, used).used(eye))
        assertFalse(SheetInfo(r, used.shortRest(SheetInfo(r, used))).used(eye))
        assertTrue(used.shortRest(SheetInfo(r, used)).featureUses["arcaneRecovery"] == true) // long rest only
    }

    @Test fun `lucky has proficiency bonus luck points, reset on a long rest only`() {
        if (!Fixtures.hasExpanded) return
        val lucky = c // the golden character took Lucky
        val f = SheetInfo(r, lucky).features.first { it.name == "Lucky" }
        assertEquals(2, f.max) // PB at level 4
        var x = lucky.spendUse(f).spendUse(f).spendUse(f) // can't go below 0
        assertEquals(0, SheetInfo(r, x).usesLeft(f))
        assertEquals(1, SheetInfo(r, x.spendUse(f, -1)).usesLeft(f))
        x = x.shortRest(SheetInfo(r, x))
        assertEquals(0, SheetInfo(r, x).usesLeft(f))
        assertEquals(2, SheetInfo(r, x.longRest()).usesLeft(f))
        // At level 17 PB is 6
        assertEquals(6, SheetInfo(r, lucky.copy(level = 17)).features.first { it.name == "Lucky" }.max)
    }

    @Test fun `stonecunning and boon of fate counters`() {
        val dwarf = c.copy(race = "Dwarf", level = 9, feats = c.feats + "Boon of Fate")
        val s = SheetInfo(r, dwarf)
        assertEquals(4, s.features.first { it.name == "Stonecunning" }.max)
        val fate = s.features.first { it.name == "Boon of Fate" }
        assertEquals(1 to "short", fate.max to fate.limit)
        val used = dwarf.spendUse(fate)
        assertEquals(1, SheetInfo(r, used.shortRest(SheetInfo(r, used))).usesLeft(fate))
    }

    @Test fun `humans regain heroic inspiration on a long rest`() {
        val human = SheetInfo(r, c.copy(race = "Human"))
        assertTrue(human.inspirationOnLongRest)
        assertTrue(human.char.longRest(human).heroicInspiration)
        val elf = SheetInfo(r, c.copy(race = "Elf"))
        assertFalse(elf.char.longRest(elf).heroicInspiration)
        assertTrue(elf.char.setInspiration(true).longRest(elf).heroicInspiration) // a DM award stays until used
    }

    @Test fun `equipped armour and shield set the armour class`() {
        assertTrue(r.items.size > 100)
        val dex = mod(c.ability("dex"))
        fun ac(vararg names: String) = SheetInfo(r, c.copy(inventory = names.mapIndexed { i, n -> Item(id = "$i", name = n, qty = 1, weight = 0.0, equipped = true) })).armourClass
        assertEquals(10 + dex, ac())
        assertEquals(11 + dex, ac("Leather Armor"))
        assertEquals(14 + minOf(dex, 2), ac("Scale Mail"))
        assertEquals(16 + 2, ac("chain mail", "Shield")) // heavy armour ignores DEX; names match case-insensitively
        val notWorn = c.copy(inventory = listOf(Item(id = "1", name = "Chain Mail", qty = 1, weight = 55.0, equipped = false)))
        assertEquals(10 + dex, SheetInfo(r, notWorn).armourClass)
    }

    @Test fun `feat ability prerequisites are enforced`() {
        val grappler = r.feat("Grappler")!! // Strength or Dexterity 13+
        val weak = c.copy(abilities = c.abilities + ("str" to 8) + ("dex" to 12))
        assertFalse(grappler.meetsPrerequisite(weak))
        assertTrue(grappler.meetsPrerequisite(weak.copy(abilities = weak.abilities + ("dex" to 13))))
        assertTrue(r.feat("Alert")!!.meetsPrerequisite(weak))
    }

    @Test fun `portent can be typed in`() {
        assertEquals(listOf(3, 20), c.setPortent(listOf(3, 20, 0, 21)).portent)
    }

    @Test fun `srd only drops expanded records`() {
        if (!Fixtures.hasExpanded) return
        val srd = r.onlyPacks(setOf("srd"))
        assertTrue(srd.feats.none { it.name == "Lucky" })
        assertTrue(srd.spells.all { it.pack == "srd" } && srd.spells.isNotEmpty())
        assertTrue("divination" !in srd.classes.getValue("wizard").subclasses)
        assertTrue("evocation" in srd.classes.getValue("wizard").subclasses)
        assertEquals(listOf("srd"), srd.packs.map { it.id })
    }

    @Test fun `old single-use keys move to featureCounts`() {
        val old = normalizeChar(c.copy(featureUses = mapOf("use:Overchannel" to true, "arcaneRecovery" to true)))
        assertEquals(mapOf("Overchannel" to 1), old.featureCounts)
        assertEquals(mapOf("arcaneRecovery" to true), old.featureUses)
    }

    @Test fun `hp and long rest`() {
        val hurt = c.adjustHp(-30)
        assertEquals(0, hurt.hp.current)
        assertEquals(23, hurt.adjustHp(100).hp.current)
        assertEquals(23, hurt.copy(slotsUsed = listOf(1, 1)).longRest().hp.current)
    }

    @Test fun `inventory and weight`() {
        val withRope = c.addItem("i1", " Rope ", 2, 10.0).copy(currency = Wallet(gp = 50))
        assertEquals("Rope", withRope.inventory.single().name)
        assertEquals(21.0, withRope.totalWeightLb())
        val equipped = withRope.patchItem("i1") { it.copy(equipped = true) }
        assertTrue(equipped.inventory.single().equipped)
        assertEquals(emptyList(), equipped.removeItem("i1").inventory)
        assertEquals(225, carryCapacityLb(c.ability("str")))
    }
}

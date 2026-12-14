package app.spellbook.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** v0.11: conditions and spell effects, the turn, dice, weapons, proficiency, attunement, Arcane Ward. */
class EffectsTest {
    private val r = Fixtures.srd
    private val c = Fixtures.golden("level4-evoker.json")   // DEX 14, AC 12, Speed 30
    private fun info(ch: Character = c) = SheetInfo(r, ch)
    private fun on(vararg ids: String, ch: Character = c) = ids.fold(ch) { x, id -> x.addEffect(r.effect(id)!!) }

    @Test fun `all 2024 conditions are in the data`() {
        val ids = r.effects.filter { it.kind == "condition" }.map { it.id }
        for (id in listOf("blinded", "charmed", "deafened", "exhaustion", "frightened", "grappled", "incapacitated", "invisible",
            "paralyzed", "petrified", "poisoned", "prone", "restrained", "stunned", "unconscious")) assertTrue(id in ids, id)
    }

    @Test fun `mage armor sets base AC and ends when armour goes on`() {
        val ma = on("mage-armor")
        assertEquals(15, info(ma).armourClass)          // 13 + DEX 2
        val shield = on("shield", ch = ma)
        assertEquals(20, info(shield).armourClass)       // + 5
        val withArmour = ma.copy(inventory = ma.inventory + Item("a", "Leather Armor"))
        val eq = withArmour.equip(info(withArmour), "a", true)
        assertFalse("mage-armor" in eq.conditions)
        assertEquals(13, info(eq).armourClass)            // Leather 11 + 2
    }

    @Test fun `shield ends at the start of the next turn, lethargy after the next turn`() {
        val s = on("shield").nextTurn(r)
        assertFalse("shield" in s.conditions)
        val h = on("haste").endEffect(r, "haste")
        assertTrue("lethargy" in h.conditions)
        assertTrue(info(h).incapacitated)
        assertEquals(0, info(h).speed)
        val t1 = h.nextTurn(r)
        assertTrue("lethargy" in t1.conditions)          // its next turn: still lethargic
        assertFalse("lethargy" in t1.nextTurn(r).conditions)
    }

    @Test fun `haste doubles speed, adds an action and AC`() {
        val i = info(on("haste"))
        assertEquals(60, i.speed)
        assertEquals(2, i.actionsMax)
        assertEquals(14, i.armourClass)
        assertTrue(i.d20("save", "dex").adv)
        val used = on("haste").useAction()
        assertTrue(info(used).canAction)
        assertFalse(info(used.useAction()).canAction)
    }

    @Test fun `slow - no reactions, an action or a bonus action`() {
        val sl = on("slow")
        val i = info(sl)
        assertEquals(15, i.speed)
        assertEquals(10, i.armourClass)
        assertFalse(i.canReaction)
        assertEquals(info().saveBonus("dex") - 2, i.saveBonus("dex"))
        assertFalse(info(sl.useAction()).canBonus)
        assertFalse(info(sl.useBonus()).canAction)
    }

    @Test fun `stunned allows nothing but saves, and fails STR and DEX saves`() {
        val i = info(on("stunned"))
        assertTrue(i.hasEffect("incapacitated"))
        assertFalse(i.canAction); assertFalse(i.canBonus); assertFalse(i.canReaction)
        assertTrue(i.d20("save", "dex").autoFail)
        assertFalse(i.d20("save", "wis").autoFail)
    }

    @Test fun `bless and bane add dice to attacks and saves`() {
        assertEquals(listOf("1d4"), info(on("bless")).d20("save", "wis").dice)
        assertEquals(listOf("-1d4"), info(on("bane")).d20("attack").dice)
        assertTrue(info(on("bless")).d20("check", "int").dice.isEmpty())
    }

    @Test fun `exhaustion lowers d20 tests and speed, long rest removes a level`() {
        val e = r.effect("exhaustion")!!
        val ex = c.setEffectLevel(e, 2)
        val i = info(ex)
        assertEquals(info().saveBonus("int") - 4, i.saveBonus("int"))
        assertEquals(info().initiative - 4, i.initiative)
        assertEquals(20, i.speed)
        assertEquals(1, ex.longRest(i).conditions["exhaustion"])
    }

    @Test fun `casting a concentration spell replaces the old one and its effect`() {
        val haste = r.spells.first { it.name == "Haste" }
        val bless = r.spells.first { it.name == "Bless" }
        val a = c.afterCast(r, haste, applyToSelf = true)
        assertEquals("Haste", a.concentration)
        assertTrue("haste" in a.conditions)
        val b = a.afterCast(r, bless, applyToSelf = true)
        assertEquals("Bless", b.concentration)
        assertFalse("haste" in b.conditions)
        assertTrue("lethargy" in b.conditions)             // Haste ended
        val end = b.endSpellEffects(r)
        assertTrue(end.conditions.keys.none { r.effect(it)?.kind == "spell" })
        assertNull(end.concentration)
    }

    @Test fun `movement and dash`() {
        val m = c.move(25, info().movementMax)
        assertEquals(5, info(m).movementLeft)
        val d = m.dash()
        assertEquals(35, info(d).movementLeft)
        assertEquals(TurnState(), d.nextTurn(r).turn)
    }

    @Test fun `dice parse and roll`() {
        val e = Dice.parse("2d6 + 3")
        assertEquals(DiceExpr(listOf(DiceTerm(2, 6)), 3), e)
        assertEquals("2d6 + 3", e.toString())
        assertEquals("1d4 + 1", Dice.parse("1d4 + 1").toString())
        val roll = Dice.roll("x", e, Random(1))
        assertTrue(roll.total in 5..15)
        val adv = Dice.d20("save", 3, listOf("1d4"), adv = true, rng = Random(2))
        assertEquals(1, adv.dice.count { it.sides == 20 && it.dropped })
        assertEquals(adv.dice.filter { !it.dropped }.sumOf { it.value } + 3, adv.total)
    }

    @Test fun `spell damage, upcasting and cantrip scaling`() {
        fun sp(n: String) = r.spells.first { it.name == n }
        assertEquals("1d10", sp("Fire Bolt").damageAt(0, 4).toString())
        assertEquals("2d10", sp("Fire Bolt").damageAt(0, 5).toString())
        assertEquals("4d10", sp("Fire Bolt").damageAt(0, 17).toString())
        assertTrue(sp("Fire Bolt").roll()!!.attack)
        assertEquals("8d6", sp("Fireball").damageAt(3, 5).toString())
        assertEquals("10d6", sp("Fireball").damageAt(5, 9).toString())
        assertEquals("dex", sp("Fireball").roll()!!.save)
        assertEquals("1d4 + 1", sp("Magic Missile").damageAt(1, 1).toString())
        assertEquals("4d8 + 3", sp("Cure Wounds").damageAt(2, 3, mod = 3).toString())
        assertNull(sp("Mage Armor").roll())
    }

    @Test fun `weapons - attack bonus uses proficiency only when trained`() {
        val ch = c.copy(inventory = listOf(Item("d", "Dagger"), Item("l", "Longsword")))
        val i = info(ch)
        val dagger = r.item("Dagger")!!
        val sword = r.item("Longsword")!!
        assertTrue(i.proficientWith(dagger))           // Wizards: simple weapons
        assertFalse(i.proficientWith(sword))
        assertEquals(2 + 2, i.weaponAttack(dagger))     // Finesse: DEX 14 + PB
        assertEquals(mod(c.ability("str")), i.weaponAttack(sword))
        assertEquals(listOf("1d8", "1d10"), sword.damageOptions().map { it.second.toString() })
        assertEquals(2, i.battleOptions(Economy.ACTION).count { it.weapon != null })
    }

    @Test fun `armour without training gives disadvantage on STR and DEX`() {
        val ch = c.copy(inventory = listOf(Item("c", "Chain Mail", equipped = true)))
        val i = info(ch)
        assertEquals(listOf("Chain Mail"), i.untrainedArmour.map { it.name })
        assertTrue(i.d20("save", "dex").dis)
        assertFalse(i.d20("save", "int").dis)
    }

    @Test fun `attunement - max three, bonuses only when attuned`() {
        val items = listOf(Item("r", "Ring of Protection", equipped = true), Item("a", "x"), Item("b", "y"), Item("c", "z"))
        val ch = c.copy(inventory = items)
        assertEquals(12, info(ch).armourClass)
        val at = ch.attune("r", true)!!
        assertEquals(13, info(at).armourClass)
        assertEquals(info(ch).saveBonus("wis") + 1, info(at).saveBonus("wis"))
        val three = at.attune("a", true)!!.attune("b", true)!!
        assertNull(three.attune("c", true))
    }

    @Test fun `battle lists by casting time`() {
        val ch = c.copy(prepared = c.prepared + "Shield", spellbook = c.spellbook + "Shield")
        val i = info(ch)
        assertTrue(i.battleOptions(Economy.REACTION).any { it.spell?.name == "Shield" })
        assertTrue(i.battleOptions(Economy.REACTION).any { it.name == "Opportunity Attack" })
        assertTrue(i.battleOptions(Economy.ACTION).any { it.name == "Dodge" && it.effect == "dodge" })
        assertTrue(i.battleOptions(Economy.ACTION).none { it.spell?.name == "Shield" })
    }

    @Test fun `spell sniper range`() {
        val ch = c.copy(feats = c.feats + "Spell Sniper")
        val fb = r.spells.first { it.name == "Fire Bolt" }
        val fireball = r.spells.first { it.name == "Fireball" }
        if (Fixtures.hasExpanded) {
            val i = SheetInfo(Fixtures.all, ch)
            assertEquals("120 feet + 60 feet (Spell Sniper)", i.rangeText(fb))
            assertEquals("150 feet", i.rangeText(fireball))   // no attack roll
        }
        assertEquals("120 feet", info().rangeText(fb))
    }

    @Test fun `prepared spells sorted by level then name`() {
        val k = info().known
        assertEquals(k.sortedWith(compareBy({ it.level }, { it.name })), k)
    }

    @Test fun `learning a spell can pay for it`() {
        val rich = c.copy(currency = Wallet(gp = 100))
        val l = rich.learnAndPay("Fireball", 150.0)
        assertNull(l)
        val ok = rich.learnAndPay("Shield", 50.0)
        assertNotNull(ok)
        assertEquals(50, ok.currency.gp)
        assertTrue("Shield" in ok.spellbook)
    }

    @Test fun `arcane ward - created by an abjuration spell, recharged by the next`() {
        if (!Fixtures.hasExpanded) return
        val ab = c.copy(subclass = "abjuration", spellbook = c.spellbook + "Shield", prepared = c.prepared + "Shield")
        val i = SheetInfo(Fixtures.all, ab)
        assertTrue(i.hasWard)
        assertEquals(2 * 4 + 2, i.wardMax)                // 2 x level + INT 14
        val shield = Fixtures.all.spells.first { it.name == "Shield" }
        val cast = ab.cast(i, shield, 1, ritual = false)
        val i2 = SheetInfo(Fixtures.all, cast)
        assertTrue(i2.wardCreated); assertEquals(10, i2.wardHp)
        val hurt = cast.setWard(i2, 3)
        val again = hurt.cast(SheetInfo(Fixtures.all, hurt), shield, 1, ritual = false)
        assertEquals(5, SheetInfo(Fixtures.all, again).wardHp)
        assertEquals(0, again.longRest(SheetInfo(Fixtures.all, again)).featureCounts[WARD_HP] ?: 0)
    }

    @Test fun `boon of spell recall keeps the slot on a matching d4`() {
        val ch = c.copy(feats = c.feats + "Boon of Spell Recall")
        val i = info(ch)
        val mm = r.spells.first { it.name == "Magic Missile" }
        assertEquals(c.slotsUsed, ch.cast(i, mm, 1, ritual = false, recallRoll = 1).slotsUsed)
        assertEquals(1, ch.cast(i, mm, 1, ritual = false, recallRoll = 3).slotsUsed[0])
    }

    @Test fun `level-up only offers the class's own spell list`() {
        val l = LevelUpInfo(Fixtures.all, c, LevelUpDraft())
        assertTrue(l.spellOptions.all { "Wizard" in it.classes })
        assertTrue(l.cantripOptions.all { "Wizard" in it.classes })
    }

    @Test fun `spell-breaker and phantasmal creatures are always prepared`() {
        if (!Fixtures.hasExpanded) return
        val abj = SheetInfo(Fixtures.all, c.copy(level = 10, subclass = "abjuration"))
        assertTrue("Counterspell" in abj.alwaysPrepared && "Dispel Magic" in abj.alwaysPrepared)
        val ill = SheetInfo(Fixtures.all, c.copy(level = 6, subclass = "illusion"))
        assertTrue("Minor Illusion" in ill.alwaysPrepared)
        assertTrue(listOf("Summon Beast", "Summon Fey").all { it in ill.alwaysPrepared })
        val fb = Fixtures.all.spells.first { it.name == "Minor Illusion" }
        assertEquals("30 feet + 60 feet (Improved Illusions)", ill.rangeText(fb))
    }
}

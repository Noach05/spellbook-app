package app.spellbook.core

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Death saves, Death Ward, Hit Dice, rest prompts and source books. */
class RestTest {
    private val srd = Fixtures.srd
    private val all get() = Fixtures.all
    private val base = Character("x", name = "X", race = "Human", cls = "cleric", level = 5, subclass = "life",
        abilities = mapOf("str" to 10, "dex" to 10, "con" to 14, "int" to 10, "wis" to 16, "cha" to 10), hp = Hp(38, 38))
    private fun info(c: Character, r: Rules = srd) = SheetInfo(r, c)
    private val down = base.copy(hp = Hp(38, 0), conditions = mapOf("unconscious" to 1))
    private fun hit(c: Character, n: Int, crit: Boolean = false, r: Rules = srd) = info(c, r).takeDamage(listOf(DamagePart(n, "Fire")), crit = crit)

    // ---- Death saves ----

    @Test fun `three successes make you stable`() {
        var c = down
        assertTrue(c.dying)
        repeat(2) { val (n, o) = info(c).deathSave(10, 0); assertEquals(DeathSaveOutcome.SUCCESS, o); c = n }
        val (n, o) = info(c).deathSave(9, 1) // Bless and the like count
        assertEquals(DeathSaveOutcome.STABLE, o)
        assertTrue(n.stable && !n.dying && "unconscious" in n.conditions)
        // damage ends stable and is a failure
        val h = hit(n, 3).character
        assertTrue(h.dying)
        assertEquals(DeathSaves(0, 1), h.deathSaves)
    }

    @Test fun `failures, natural 1 and natural 20`() {
        val (a, o) = info(down).deathSave(1, 20)
        assertEquals(DeathSaveOutcome.TWO_FAILURES, o)
        assertEquals(2, a.deathSaves.failures)
        val (b, o2) = info(a).deathSave(9, 0)
        assertEquals(DeathSaveOutcome.DEAD, o2)
        assertTrue(b.dead && !b.dying)
        val (u, o3) = info(a).deathSave(20, 0)
        assertEquals(DeathSaveOutcome.UP, o3)
        assertEquals(1, u.hp.current)
        assertEquals(DeathSaves(), u.deathSaves)
        assertEquals(setOf("prone"), u.conditions.keys)
    }

    @Test fun `damage at 0 HP fails saves, a crit two, massive damage kills`() {
        assertEquals(1, hit(down, 5).character.deathSaves.failures)
        assertEquals(2, hit(down, 5, crit = true).character.deathSaves.failures)
        assertTrue(hit(down, 38).dead)
        assertFalse(hit(down, 37).dead)
        assertTrue(hit(base, 76).dead && hit(base, 76).character.dead)
        assertFalse(hit(base, 75).dead)
        assertEquals(DeathSaves(), hit(down, 5).character.heal(4).deathSaves)
        assertEquals(DeathSaves(), hit(down, 5).character.setHpBonus(5).deathSaves) // Aid wakes you too
    }

    @Test fun `modifiers to death saves`() {
        assertEquals(D20Mod(dice = listOf("1d4")), info(down.copy(conditions = mapOf("bless" to 1, "unconscious" to 1))).deathSaveMod)
        assertTrue(info(down.copy(conditions = mapOf("beacon-of-hope" to 1))).deathSaveMod.adv)
        assertFalse(info(down).deathSaveMod.autoFail)
        assertEquals(-4, info(down.copy(conditions = mapOf("exhaustion" to 2))).saveBonus("death"))
        val p = down.copy(inventory = listOf(Item("1", "Periapt of Wound Closure", 1, 0.0, equipped = true, attuned = true)))
        assertEquals(DeathSaveOutcome.SUCCESS, info(p).deathSave(1, 0).second)
        assumeTrue(Fixtures.hasExpanded)
        assertTrue(info(down.copy(feats = listOf("Durable")), all).deathSaveMod.adv)
    }

    // ---- Death Ward and similar ----

    @Test fun `Death Ward works once against damage and instant kills`() {
        val w = base.copy(conditions = mapOf("death-ward" to 1))
        val r = hit(w, 500)
        assertEquals(1, r.character.hp.current)
        assertEquals("Death Ward", r.savedBy)
        assertFalse(r.dead || r.dropped || "death-ward" in r.character.conditions)
        assertTrue(hit(r.character, 5).dropped)
        val (k, by) = info(w).killOutright()
        assertEquals("Death Ward", by)
        assertEquals(38, k.hp.current)
        val (dead, none) = info(k).killOutright()
        assertNull(none)
        assertTrue(dead.dead)
    }

    @Test fun `Relentless Endurance instead of dropping`() {
        val orc = base.copy(race = "Orc", concentration = "Bless")
        val r = hit(orc, 40)
        assertTrue(r.dropped && r.character.concentration == null)
        val f = r.savers.single()
        val u = r.useSaver(f)
        assertEquals(1, u.character.hp.current)
        assertEquals("Bless", u.character.concentration)
        assertEquals(20, u.concentrationDc)
        assertEquals("Relentless Endurance", u.savedBy)
        assertTrue(hit(u.character, 5).savers.isEmpty()) // once per long rest
        assertTrue(hit(orc, 76).savers.isEmpty()) // killed outright
    }

    // ---- Rests ----

    @Test fun `hit dice`() {
        val c = base.copy(hp = Hp(38, 10))
        assertEquals(5, info(c).hitDiceLeft)
        val one = info(c).spendHitDie(6)
        assertEquals(18, one.hp.current) // 6 + CON 2
        assertEquals(4, info(one).hitDiceLeft)
        assertEquals(38, info(c.copy(hp = Hp(38, 37))).spendHitDie(8).hp.current)
        assertEquals(1, info(c.copy(abilities = c.abilities + ("con" to 6))).hitDieHealing(1))
        val none = c.copy(hitDiceUsed = 5)
        assertEquals(none, info(none).spendHitDie(8))
        assertEquals(5, none.shortRest(info(none)).hitDiceUsed)
        assertEquals(0, none.longRest(info(none)).hitDiceUsed)
        assertFalse(down.canRest)
        assertEquals(0, one.undoHitDie().hitDiceUsed)
    }

    @Test fun `short and long rest prompts`() {
        val w = base.copy(cls = "wizard", subclass = null, level = 5)
        assertEquals(listOf("Memorize Spell"), info(w).restPrompts("short").map { it.first })
        val spent = w.copy(slotsUsed = listOf(2, 0, 0))
        assertEquals(listOf("Arcane Recovery", "Memorize Spell"), info(spent).restPrompts("short").map { it.first })
        assertEquals(listOf("Memorize Spell"), info(spent.copy(featureUses = mapOf("arcaneRecovery" to true))).restPrompts("short").map { it.first })
        assertTrue("Spellcasting" in info(w).restPrompts("long").map { it.first })
        assumeTrue(Fixtures.hasExpanded)
        val l = info(base.copy(feats = listOf("Inspiring Leader")), all)
        assertEquals(8, l.restTempHp(l.restPrompts("short").single().second)) // level 5 + WIS 3
        assertEquals(1, l.restPrompts("long").size)
    }

    /** New content that happens at the end of a rest must be prompted: give it a `restPrompt`. */
    @Test fun `everything done after a rest has a prompt`() {
        val r = if (Fixtures.hasExpanded) all else srd
        val atRest = Regex("(Whenever|When|As) you finish a (Short|Long)[^.]*Rest|[Aa]fter (a|every) (short|long) rest|As part of a Short Rest")
        val missing = mutableListOf<String>()
        fun check(where: String, name: String, text: String?, prompts: List<RestPrompt>, special: Boolean = false) {
            if (text != null && atRest.containsMatchIn(text) && prompts.isEmpty() && !special) missing += "$where: $name"
        }
        // Prepared spells, Portent and Resourceful are built into the long rest dialog
        fun feature(w: String, f: Feature) {
            check(w, f.name, f.text, f.restPrompt, f.name == "Spellcasting" || f.action in setOf("portent", "heroicInspiration"))
            f.options?.forEach { feature(w, it) }
            f.lineage?.forEach { check(w, it.name, it.text, it.restPrompt) }
        }
        for (c in r.classes.values) {
            c.features.values.flatten().forEach { feature(c.name, it) }
            for (s in c.subclasses.values) s.features.values.flatten().forEach { feature(s.name, it) }
        }
        for (x in r.races) x.traits.forEach { feature(x.name, it) }
        for (f in r.feats) { check("Feat", f.name, f.text, f.restPrompt); f.benefits.forEach { feature(f.name, it) } }
        assertEquals(emptyList(), missing)
    }

    // ---- Source books ----

    @Test fun `every record names its books`() {
        val r = if (Fixtures.hasExpanded) all else srd
        val ids = r.books.map { it.name }.toSet()
        val recs = r.classes.values.flatMap { c -> listOf(c.name to c.source) + c.subclasses.values.map { it.name to it.source } } +
            r.spells.map { it.name to it.source } + r.races.map { it.name to it.source } + r.feats.map { it.name to it.source } +
            r.backgrounds.map { it.name to it.source } + r.items.map { it.name to it.source } + r.effects.map { it.name to it.source }
        assertEquals(emptyList(), recs.filter { (_, s) -> s.isEmpty() || !ids.containsAll(s) })
        assertTrue(srd.spells.all { "SRD5.5" in it.source })
        if (Fixtures.hasExpanded) assertTrue(r.spells.filter { it.expanded }.none { "SRD5.5" in it.source })
    }

    @Test fun `books switch content on and off`() {
        assumeTrue(Fixtures.hasExpanded)
        val s = all.onlyBooks(setOf("SRD5.5"))
        assertEquals(srd.spells.map { it.name }.toSet(), s.spells.map { it.name }.toSet())
        assertEquals(srd.items.size, s.items.size)
        assertEquals(setOf("life"), s.classes.getValue("cleric").subclasses.keys)
        assertNull(s.race("Changeling"))
        // SRD content is in the Player's Handbook as well
        val phb = all.onlyBooks(setOf("PHB5.5"))
        assertTrue(phb.spells.any { it.name == "Fireball" } && phb.feat("Lucky") != null && "light" in phb.classes.getValue("cleric").subclasses)
        assertNull(phb.item("Periapt of Wound Closure"))
        assertTrue("grave" !in phb.classes.getValue("cleric").subclasses)
        assertTrue(all.onlyBooks(setOf("MP:MotM14")).classes.isEmpty())
        assertTrue(all.onlyBooks(emptySet()).effect("unconscious") != null) // conditions always stay
    }

    @Test fun `a character tells which books it misses`() {
        assumeTrue(Fixtures.hasExpanded)
        val c = base.copy(race = "Changeling", subclass = "grave", feats = listOf("Tough"))
        assertTrue(all.missing(c, all.books.map { it.name }.toSet()).isEmpty())
        val m = all.missing(c, setOf("SRD5.5"))
        assertEquals(listOf("MP:MotM14"), m["Changeling"])
        assertEquals(listOf("R:HW"), m["Grave Domain"])
        assertEquals(listOf("PHB5.5"), m["Tough"])
        // and the sheet still opens
        info(c, all.onlyBooks(setOf("SRD5.5"))).features
    }
}

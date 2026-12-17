package app.spellbook.core

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Corners of the rules that the classes in the SRD don't all reach, with a small class made for it. */
class RulesDetailsTest {
    private val srd = Fixtures.srd
    private val scores = mapOf("str" to 14, "dex" to 16, "con" to 12, "int" to 8, "wis" to 14, "cha" to 18)

    /** A sheet for a class that only has [features], with [items] equipped. */
    private fun sheet(vararg features: Feature, level: Int = 5, items: List<String> = emptyList(), rules: Rules = srd, cls: ClassDef = ClassDef(name = "Tester", hitDie = 8), change: (Character) -> Character = { it }): SheetInfo {
        val r = rules.withHomebrew(listOf(Homebrew("t", cls = cls.copy(features = mapOf(1 to features.toList())))))
        return SheetInfo(r, change(Character("x", cls = "hb-t", race = "Human", level = level, abilities = scores, inventory = items.map { Item(it, it, equipped = true) })))
    }
    private fun SheetInfo.f(name: String) = features.first { it.baseName == name }
    private fun SheetInfo.then(c: Character) = SheetInfo(rules, c)
    private fun SheetInfo.use(name: String, times: Int = 1) = then(char.useFeature(this, f(name), times))

    @Test fun `the book next to a name`() {
        fun tag(source: List<String>, pack: String?) = Feat("x", source = source, pack = pack).bookTag
        assertEquals(listOf("Homebrew", "SRD5.5", "SRD5.5", "SRD5.5", "Other", "A / B"), listOf(tag(listOf("A"), HOMEBREW), tag(listOf("SRD5.5", "A"), "x"), tag(emptyList(), null),
            tag(emptyList(), "srd"), tag(emptyList(), "expanded"), tag(listOf("A", "B"), "expanded")))
    }

    @Test fun `which spells can be picked`() {
        val ritual = Spell("a", 1, "Divination", ritual = true, time = "1 Action", classes = listOf("Wizard"))
        assertTrue(SpellPick(1, 1).fits(ritual) && !SpellPick(2, 1).fits(ritual) && SpellPick(2, 1, upTo = true).fits(ritual) && !SpellPick(0, 1, upTo = true).fits(ritual))
        assertTrue(SpellPick(1, 1, ritual = true).fits(ritual) && !SpellPick(1, 1, ritual = true).fits(ritual.copy(ritual = false)))
        fun allows(c: SpellChoice) = c.allows(ritual)
        assertTrue(allows(SpellChoice("k")) && allows(SpellChoice("k", list = "any")) && allows(SpellChoice("k", list = "Cleric/Wizard")) && !allows(SpellChoice("k", list = "Cleric")))
        assertTrue(allows(SpellChoice("k", actionOnly = true)) && !SpellChoice("k", actionOnly = true).allows(ritual.copy(time = "1 Bonus Action")))
        assertTrue(allows(SpellChoice("k", schools = listOf("Divination"))) && !allows(SpellChoice("k", schools = listOf("Evocation"))))
    }

    @Test fun `weapon training`() {
        fun w(name: String, vararg groups: String) = srd.item(name)!!.trainedBy(groups.toList())
        assertTrue(w("Rope", *emptyArray()) && w("Dagger", "simple") && !w("Longsword", "simple") && w("Longsword", "Longsword"))
        assertTrue(w("Rapier", "martialFinesse") && !w("Longsword", "martialFinesse"))
        assertTrue(w("Scimitar", "martialLight") && !w("Longsword", "martialLight"))
        assertTrue(w("Longsword", "martialMelee") && !w("Longbow", "martialMelee") && !w("Dagger", "martialMelee"))
    }

    @Test fun `amounts`() {
        fun a(e: String) = amountOf(e, 3, 7) { if (it == "cha") 4 else -1 }
        assertEquals(listOf(3, 35, 3, 11, 12, 1, 8), listOf(a("pb"), a("5*level"), a("level/2"), a("level+cha"), a("pb*cha"), a("what"), a("cha*2")))
        assertEquals(7, a("level/int")) // never divides by less than 1
        assertEquals(1, useCount(null, 2))
        assertEquals(1, useCount(JsonPrimitive("int"), 2) { -1 })
    }

    @Test fun `names of picks and when they change`() {
        assertEquals(listOf("Weapon Mastery", "Eldritch Invocations", "Trick"), listOf(WEAPON_PICKS, "invocation", "trick").map(::pickLabel))
        assertTrue("long rest" in PickGroup(WEAPON_PICKS, 1, emptyList(), emptyList()).changeNote)
        val g = PickGroup("trick", 3, listOf("A"), listOf("A", "B").map { PickOption(it, "", "") })
        assertTrue("gain a level" in g.changeNote)
        assertEquals("Trick" to 1, g.label to g.open) // no more than there are
        val melee = sheet(Feature("Weapons", picks = listOf(Picks(WEAPON_PICKS, mapOf(1 to 2), listOf("melee")))), cls = ClassDef(name = "T", hitDie = 8, weapons = listOf("simple"))).pickGroups.single()
        assertTrue(melee.options.any { it.name == "Dagger" } && melee.options.none { it.name == "Shortbow" || it.name == "Longsword" })
        fun styles(vararg p: Picks) = sheet(Feature("Styles", picks = p.toList())).pickGroups.single().options.map { it.name }
        assertEquals(listOf("Archery"), styles(Picks("fightingStyle", mapOf(1 to 1), listOf("Archery"))))
        assertTrue(styles(Picks("fightingStyle", mapOf(1 to 1), listOf("Archery")), Picks("fightingStyle", mapOf(1 to 1))).size > 1)
        assertEquals(emptyList(), sheet(Feature("Later", picks = listOf(Picks("fightingStyle", mapOf(9 to 1))))).pickGroups)
    }

    @Test fun `armour class without armour`() {
        fun ac(u: Unarmored, vararg items: String) = sheet(Feature("Hide", unarmored = u), items = items.toList()).armourClass
        assertEquals(15, ac(Unarmored("wis")))                                  // 10 + 3 + 2
        assertEquals(17, ac(Unarmored("wis"), "Shield"))
        assertEquals(15, ac(Unarmored("cha", shield = false), "Shield"))        // the shield counts, Charisma doesn't
        assertEquals(17, ac(Unarmored(base = 17, dex = false)))                 // DEX doesn't count
        assertEquals(16, ac(Unarmored(base = 13)))
        assertEquals(16, ac(Unarmored(base = 13), "Leather Armor"))             // 11 + 3 is worse
        assertEquals(18, ac(Unarmored(base = 13), "Plate Armor"))               // better
        assertEquals(18, ac(Unarmored("cha"), "Plate Armor"))                   // not natural armour: only without armour
        val defense = sheet(Feature("Defense", bonuses = Bonuses(armouredAc = 1)), items = listOf("Leather Armor"))
        assertEquals(15, defense.armourClass)
        assertEquals(13, sheet(Feature("Defense", bonuses = Bonuses(armouredAc = 1))).armourClass)
    }

    @Test fun `bonuses with a condition`() {
        fun speed(needs: String?, vararg items: String) = sheet(Feature("Fast", speedByLevel = mapOf(1 to 10), needs = needs), items = items.toList()).speed
        assertEquals(listOf(40, 40, 30, 30), listOf(speed(null), speed("noArmor"), speed("noArmor", "Leather Armor"), speed("noArmor", "Shield")))
        assertEquals(40, speed("noHeavy", "Leather Armor"))
        val strong = mapOf("str" to 18)
        fun heavy(needs: String) = sheet(Feature("Fast", speedByLevel = mapOf(1 to 10), needs = needs), items = listOf("Plate Armor")) { it.copy(abilities = scores + strong) }.speed
        assertEquals(30 to 40, heavy("noHeavy") to heavy("heavy"))
    }

    @Test fun `ability modifiers on other numbers`() {
        val plain = sheet()
        val s = sheet(Feature("Aura", bonuses = Bonuses(fromAbility = mapOf("saves" to "int", "weaponAttack" to "cha", "initiative" to "pb", "ac" to "wis", "speed" to "pb"))))
        assertEquals(plain.saveBonus("wis") + 1, s.saveBonus("wis")) // INT -1 counts as 1
        assertEquals(plain.weaponAttack(srd.item("Dagger")!!) + 4, s.weaponAttack(srd.item("Dagger")!!))
        assertEquals(listOf(plain.initiative + 3, plain.armourClass + 2, plain.speed + 3), listOf(s.initiative, s.armourClass, s.baseSpeed))
    }

    @Test fun `unarmed strikes and martial arts`() {
        val dagger = srd.item("Dagger")!!
        fun SheetInfo.fist() = weapons.first { it.name == UNARMED }
        val monk = sheet(Feature("Arts", martialArts = mapOf(1 to "1d6", 5 to "1d8")))
        assertEquals("1d8 bludgeoning", monk.fist().damage)
        assertEquals("1d8", monk.weaponDice(dagger).first().second.toString())
        assertEquals("1d10", monk.weaponDice(srd.item("Heavy Crossbow")!!).first().second.toString()) // a martial ranged weapon isn't one
        assertEquals("1d8", monk.weaponDice(srd.item("Scimitar")!!).first().second.toString())         // martial, but light
        val dancer = sheet(Feature("Footwork", martialArts = mapOf(1 to "1d8"), martialUnarmed = true))
        assertEquals("1d4", dancer.weaponDice(dagger).first().second.toString())
        assertEquals("1d8 bludgeoning", dancer.fist().damage)
        assertEquals("1d6 piercing", sheet(Feature("Bite", unarmedDie = "1d6 piercing")).fist().damage)
        assertEquals("1d8 piercing", sheet(Feature("Bite", unarmedDie = "1d6 piercing"), Feature("Arts", martialArts = mapOf(1 to "1d8"))).fist().damage)
        assertTrue(sheet().weapons.none { it.name == UNARMED })
        val blade = Equipment("Mind Blade", "Weapon", damage = "1d6 psychic", weaponType = "simple", mastery = "Vex", ownMastery = true, ability = "cha")
        val soul = sheet(Feature("Blades", weapons = listOf(blade)))
        assertEquals("cha" to "Vex", soul.weaponAbility(blade) to soul.masteryOf(blade)?.name)
        assertNull(soul.masteryOf(dagger))
    }

    @Test fun `extra damage on a hit`() {
        val s = sheet(Feature("Smite", rolls = listOf(FeatureRoll("Smite", mapOf(1 to "2d6"), onHit = true))),
            Feature("Fury", limit = RESET_LONG, effect = "rage", rolls = listOf(FeatureRoll("Fury", add = "pb", onHit = true, effect = "rage"))))
        assertEquals(listOf("Smite"), s.hitRolls.map { it.second.label })
        val on = s.use("Fury")
        assertEquals(listOf("Smite", "Fury"), on.hitRolls.map { it.second.label })
        assertEquals("1d4 + 2d6 + ${3 + 3}", on.hitDamage(srd.item("Dagger")!!, 0, on.hitRolls.map { it.second }).toString().replace(Regex(" \\+ \\d+$"), " + 6"))
    }

    @Test fun `uses of a pool, refills and what they cost`() {
        val s = sheet(Feature("Luck", limit = RESET_LONG, count = JsonPrimitive(5)), Feature("Trick", pool = "Luck", cost = 2), Feature("Double", spends = mapOf("Luck" to 1)),
            Feature("Wind", limit = RESET_LONG, refill = Refill("Luck", "pb"), tempHp = "level"), Feature("Full", limit = RESET_LONG, refill = Refill("Luck")),
            Feature("Top up", limit = RESET_LONG, refill = Refill("Luck", "2", upTo = true)), Feature("Broken", refill = Refill("Nothing")), Feature("Text only"))
        assertEquals("2 uses of Luck" to "1 use of Luck", s.f("Trick").costText to s.f("Double").costText)
        assertNull(s.f("Text only").costText)
        assertEquals("Luck", s.f("Trick").unit)
        assertTrue(s.f("Double").doesSomething && s.f("Double").hasControls && s.f("Trick").hasControls && !s.f("Text only").hasControls && !s.f("Text only").doesSomething)
        val spent = s.use("Trick").use("Trick").use("Double")
        assertEquals(0, spent.usesLeft(spent.f("Luck")))
        assertFalse(spent.canUse(spent.f("Trick")) || spent.canUse(spent.f("Double")))
        assertEquals(3 to 5, spent.use("Wind").let { it.usesLeft(it.f("Luck")) to it.char.hp.temp })
        assertEquals(5, spent.use("Full").let { it.usesLeft(it.f("Luck")) })
        assertEquals(2, spent.use("Top up").let { it.usesLeft(it.f("Luck")) })
        assertEquals(5, s.use("Top up").let { it.usesLeft(it.f("Luck")) }) // has more already
        assertEquals(s.char, s.use("Broken").char)
    }

    @Test fun `uses that come back for something else`() {
        val s = sheet(Feature("Rage", limit = RESET_LONG, count = JsonPrimitive(2)), Feature("Roar", limit = RESET_LONG, restorePool = "Rage", restoreCost = 2), Feature("Lost", limit = RESET_LONG, restorePool = "Nothing"))
        fun SheetInfo.restore(n: String) = then(char.restoreWithPool(this, f(n)))
        assertEquals(s.char, s.restore("Roar").char) // not used yet
        val back = s.use("Roar").restore("Roar")
        assertEquals(1 to 0, back.usesLeft(back.f("Roar")) to back.usesLeft(back.f("Rage")))
        val poor = s.use("Roar").use("Rage")
        assertEquals(poor.char, poor.restore("Roar").char)
        assertEquals(s.use("Lost").char, s.use("Lost").restore("Lost").char)
    }

    @Test fun `battle options take their part of the turn`() {
        val s = sheet(Feature("Shout", text = "As a Magic action you shout.", limit = RESET_LONG), Feature("Step", text = "Bonus Action: step.", limit = RESET_LONG), Feature("Block", text = "Reaction: block.", limit = RESET_LONG))
        fun after(n: String) = s.char.usePoolOption(s, s.f(n)).turn
        assertEquals(s.char.useAction().turn, after("Shout"))
        assertEquals(s.char.useBonus().turn, after("Step"))
        assertEquals(s.char.turn, after("Block")) // a Reaction is left to the player
        val busy = s.then(s.char.useAction())
        assertEquals(busy.char.turn, busy.char.usePoolOption(busy, busy.f("Shout")).turn)
        assertEquals(listOf(s.char.useAction(), s.char.useBonus(), s.char.useReaction()), Economy.entries.sortedBy { listOf(Economy.ACTION, Economy.BONUS, Economy.REACTION).indexOf(it) }.map { s.char.use(it) })
        val dodge = s.battleOptions(Economy.ACTION).first { it.effect != null }
        assertTrue(s.char.useOption(s, dodge).conditions.isNotEmpty())
    }

    @Test fun `what rests ask about`() {
        val s = sheet(Feature("Wall: Fire", limit = RESET_LONG), Feature("Land", options = listOf(Feature("Arid"), Feature("Polar"))), Feature("Plain"))
        assertNotNull(s.promptFeature("Wall: Fire"))
        assertNotNull(s.promptFeature("Plain"))
        assertNull(s.promptFeature("Gone"))
        assertEquals("Land", s.promptOptions("Land")?.name)
        assertNull(s.promptOptions("Plain"))
        assertEquals("Arcane Recovery", s.recoveryName)
        fun note(w: String) = sheet(cls = ClassDef(name = "T", hitDie = 8, prepareWhen = w)).prepareNote
        assertTrue("gain a level" in note("level")!! && "one prepared spell" in note("one")!!)
        assertNull(note("longRest"))
    }

    @Test fun `feats outside a level`() {
        val gift = Homebrew("g", feat = Feat("Gift", category = DARK_GIFT))
        val r = srd.withHomebrew(listOf(gift))
        assertEquals(listOf("Gift"), sheet(rules = r).gainableFeats.map { it.name })
        assertEquals(emptyList(), sheet(rules = r) { it.copy(feats = listOf("Gift")) }.gainableFeats)
        val lessons = sheet(Feature("Lessons", action = "originFeat")) { it.copy(feats = listOf("Alert", "Skilled")) }.gainableFeats.map { it.name }
        assertTrue("Alert" !in lessons && "Skilled" in lessons && "Savage Attacker" in lessons) // Skilled is repeatable
    }

    @Test fun `free casts say where they come from`() {
        fun label(mode: String, name: String) = FreeCast(name, mode).label
        assertEquals(listOf("At will", "Mastery", "Signature", "Fey Step", "Elf"), listOf(label("atWill", "x"), label("atWill", "Spell Mastery"), label("shortRest", "Signature Spells"), label("shortRest", "Fey Step"), label("longRest", "Elf")))
    }

    @Test fun `an option keeps the uses of its feature`() {
        val options = listOf(Feature("Fire", text = "Burn."), Feature("Ice", limit = RESET_SHORT, count = JsonPrimitive(3)))
        val breath = Feature("Breath", text = "Breathe.", limit = RESET_LONG, count = JsonPrimitive(2), options = options)
        fun with(o: String?) = sheet(breath) { c -> if (o == null) c else c.copy(featureOptions = mapOf("Breath" to o)) }.features.first { it.baseName.startsWith("Breath") }
        assertEquals(Triple("Breath: Fire", 2, "Burn."), with("Fire").let { Triple(it.name, it.max, it.text) })
        assertEquals(3 to "short", with("Ice").let { it.max to it.limit })
        assertEquals("Breath", with(null).name)
    }

    @Test fun `saves against a feature use the better ability`() {
        val s = sheet(Feature("Stomp", save = FeatureSave("dex", "str/cha")))
        assertEquals(8 + 3 + 4, s.featureDc(s.f("Stomp").save!!))
    }

    @Test fun `expertise never offers what you can't have`() {
        val c = Character("x", cls = "rogue", race = "Orc", abilities = scores)
        val none = LevelUpInfo(srd, c, LevelUpDraft())
        assertEquals(none.expertiseOptions.size, none.expertiseOptions.count { it in none.expertiseOptions.toSet() && it !in c.expertise })
        val some = LevelUpInfo(srd, c, LevelUpDraft(classSkills = listOf("Stealth", "Acrobatics")))
        assertTrue("Stealth" in some.expertiseOptions && "Arcana" !in some.expertiseOptions)
        assertFalse("Stealth" in some.copyDraft { it.copy(expertise = listOf("Stealth")) }.featExpertiseOptions)
        assertFalse(LevelUpInfo(srd, c, LevelUpDraft(picks = mapOf(WEAPON_PICKS to listOf("No such weapon", "Dagger")))).canAdvance(Step.PICKS))
    }
    private fun LevelUpInfo.copyDraft(change: (LevelUpDraft) -> LevelUpDraft) = LevelUpInfo(rules, char, change(d))
}

package app.spellbook.core

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The short texts both versions of the app show about records. */
class TextsTest {
    private val r = Fixtures.srd
    private fun Homebrew.lines() = summaryLines(r).toMap()

    @Test fun `what an item does`() {
        assertEquals(emptyList(), Equipment("Rope").effectLines())
        val all = Equipment("Crown", acBonus = 1, saveBonus = 2, spellAttackBonus = 3, spellDcBonus = 1, weaponBonus = 2,
            resist = listOf("Fire", "Cold"), immune = listOf("Poison"), vulnerable = listOf("Acid"), bonuses = Bonuses(speed = 10))
        assertEquals(listOf("+1 AC", "+2 saves", "+3 spell attacks", "+1 spell save DC", "+2 attack and damage with it", "resist Fire, Cold", "immune Poison",
            "vulnerable Acid", "+10 feet Speed"), all.effectLines())
    }

    @Test fun `bonuses in words`() {
        val b = Bonuses(ac = 1, saves = mapOf("all" to 1, "wis" to 2), skills = mapOf("all" to 1, "Stealth" to -2), abilities = mapOf("str" to 2), abilityMin = mapOf("con" to 19),
            initiative = 5, spellAttack = 1, spellDc = 1, weaponAttack = 1, weaponDamage = 2, rangedAttack = 2, armouredAc = 1,
            fromAbility = mapOf("saves" to "cha", "weaponAttack" to "cha", "ac" to "wis", "initiative" to "pb"),
            adv = listOf("attack", "spellAttack", "weaponAttack", "initiative", "concentration", "save", "check", "save:death", "save:dex"), dis = listOf("check:str"))
        assertEquals(listOf("+1 Armor Class", "+1 all saving throws", "+2 Wisdom saving throws", "+1 all skills", "-2 Stealth", "+2 Strength score", "Constitution is at least 19",
            "+5 Initiative", "+1 spell attacks", "+1 spell save DC", "+1 weapon attack rolls", "+2 weapon damage", "+2 ranged weapon attack rolls", "+1 Armor Class in armour",
            "Charisma modifier on saving throws", "Charisma modifier on weapon attack rolls", "Wisdom modifier on Armor Class", "Proficiency Bonus on initiative",
            "Advantage on attack rolls", "Advantage on spell attack rolls", "Advantage on weapon attack rolls", "Advantage on Initiative", "Advantage on concentration saves",
            "Advantage on all saving throws", "Advantage on all ability checks", "Advantage on death saves", "Advantage on Dexterity saves", "Disadvantage on Strength checks"), b.lines())
    }

    @Test fun `what to read before picking a feat`() {
        val gift = Feat("Dusk Gift", category = DARK_GIFT, prerequisite = "Level 4", text = "You glow.", benefits = listOf(Feature("Glow", text = "Softly.")))
        assertEquals("Dusk Gift (Dark Gift)", gift.label)
        assertEquals("Prerequisite: Level 4\nOnly with your DM's permission.\nYou glow.\nGlow: Softly.", gift.pickText)
        assertEquals("Sturdy" to "You are sturdy.", Feat("Sturdy", text = "You are sturdy.").let { it.label to it.pickText })
    }

    @Test fun `an ability in one line`() {
        assertEquals("Just text.", Feature("a", text = "Just text.").shortText())
        assertEquals("", Feature("a").shortText())
        fun uses(limit: String, count: JsonPrimitive?) = Feature("a", limit = limit, count = count).shortText()
        assertEquals("1 use per long rest", uses(RESET_LONG, null))
        assertEquals("Proficiency Bonus uses per short or long rest", uses(RESET_SHORT, JsonPrimitive("pb")))
        assertEquals("Wisdom modifier uses per long rest", uses(RESET_LONG, JsonPrimitive("wis")))
        assertEquals("3 uses per long rest", uses(RESET_LONG, JsonPrimitive(3)))
        val f = Feature("a", rolls = listOf(FeatureRoll("Glow", mapOf(1 to "1d6")), FeatureRoll("Flat", add = "level")), save = FeatureSave("dex", "wis"), spells = listOf("Bless", "Bane"),
            resist = listOf("Fire"), immune = listOf("Poison"), hpPerLevel = 1, skills = listOf("Stealth"), expertise = listOf("Arcana"), saves = listOf("con"),
            proficiencies = Proficiencies(listOf("martial"), listOf("medium", "shield")), bonuses = Bonuses(ac = 1))
        assertEquals("Glow: 1d6, Flat · Dexterity save · Spells: Bless, Bane · resist Fire, immune to Poison · +1 HP per level · Stealth, Expertise in Arcana · " +
            "Proficient in Constitution saves · martial weapons, medium armour, shields · +1 Armor Class", f.shortText())
        assertEquals("", Feature("a", proficiencies = Proficiencies()).shortText())
    }

    @Test fun `captions of homebrew`() {
        val trait = Feature("Glow")
        val cls = Homebrew("c", cls = ClassDef(name = "Knight", hitDie = 10, features = mapOf(1 to listOf(trait))))
        val sub = Homebrew("s", subclass = Subclass("Dusk", features = mapOf(3 to listOf(trait))), of = "wizard")
        fun c(h: Homebrew) = h.caption(r)
        assertEquals("Cantrip · Evocation", c(Homebrew("a", spell = Spell("x", 0, "Evocation"))))
        assertEquals("Level 2 · Illusion", c(Homebrew("a", spell = Spell("x", 2, "Illusion"))))
        assertEquals("rare · attunement", c(Homebrew("a", item = Equipment("x", "Ring", rarity = "rare", attunement = true))).substringAfter("Ring · "))
        assertEquals("Origin feat", c(Homebrew("a", feat = Feat("x", origin = true))))
        assertEquals("From level 4", c(Homebrew("a", feat = Feat("x", minLevel = 4))))
        assertEquals("Arcana, History · Alert", c(Homebrew("a", background = Background("x", emptyList(), "Alert", skills = listOf("Arcana", "History")))))
        assertEquals("Small · Speed 25 · 1 traits", c(Homebrew("a", species = Race("x", "Small", 25, listOf(trait)))))
        assertEquals("d10 · 1 abilities · 0 subclasses", c(cls))
        assertEquals("d10 · 1 abilities · 1 subclasses", cls.caption(r.withHomebrew(listOf(cls, sub.copy(of = "hb-c")))))
        assertEquals("Wizard · 1 abilities", c(sub))
        assertTrue(c(sub.copy(of = "hb-gone")).startsWith("Its class isn't in the app"))
    }

    @Test fun `summary of a spell`() {
        val s = Spell("x", 1, "Evocation", true, "1 Action", "60 feet", "V, S", "1 minute", text = "A bolt.", higher = "More.", classes = listOf("Wizard", "Bard"),
            dice = SpellDice(attack = true, damage = "2d6", type = "Radiant", addMod = true, perLevel = "1d6"),
            effect = Effect("", "", ac = 2, speed = -10, attackDice = "1d4", saveDice = "1d6", adv = listOf("attack"), dis = listOf("check"), resist = listOf("Fire")))
        val l = Homebrew("a", spell = s).lines()
        assertEquals("Evocation · 1 Action · 60 feet · 1 minute · Ritual", l["Level 1 spell"])
        assertEquals(listOf("V, S", "A bolt.", "More.", "Wizard, Bard"), listOf("Components", "Effect", "With a higher slot", "Spell lists").map { l[it] })
        assertEquals("spell attack · 2d6 Radiant · + spellcasting modifier · +1d6 per higher slot level", l["Dice"])
        assertEquals("AC +2 · Speed -10 · 1d4 on attacks · 1d6 on saves · Advantage: attack rolls · Disadvantage: all ability checks · resist Fire", l["While it lasts"])
        val heal = Homebrew("a", spell = Spell("y", 0, "Abjuration", dice = SpellDice(damage = "1d4", heal = true, save = "con"), effect = Effect("", "", ac = -1, speed = 10))).lines()
        assertTrue("Cantrip" in heal && "Components" !in heal) // nothing for what is empty
        assertEquals("Constitution save · 1d4 healing", heal["Dice"])
        assertEquals("AC -1 · Speed +10", heal["While it lasts"])
    }

    @Test fun `summary of an item`() {
        val l = Homebrew("a", item = Equipment("x", "Weapon", rarity = "rare", attunement = true, weight = 2.5, cost = "10 GP", focus = true, damage = "1d8 slashing", properties = "Finesse",
            armorBase = 14, dexMax = 2, shieldBonus = 2, acBonus = 1, charges = ItemCharges(3, RESET_LONG, "1d3"), text = "Shiny.")).lines()
        assertTrue(l.getValue("Item").endsWith("rare · needs attunement · 2.5 lb · 10 GP · spellcasting focus"))
        assertEquals("1d8 slashing · Finesse", l["Weapon"])
        assertEquals("AC 14 + Dexterity (max 2)", l["Armour"])
        assertEquals(listOf("+2 AC", "+1 AC", "Shiny."), listOf("Shield", "Counted by the app", "Text").map { l[it] })
        assertTrue(l.getValue("Charges").startsWith("3, "))
        fun armour(dex: Int) = Homebrew("a", item = Equipment("x", armorBase = 12, dexMax = dex)).lines()["Armour"]
        assertEquals("AC 12" to "AC 12 + Dexterity", armour(0) to armour(99))
    }

    @Test fun `summary of a feat, background and species`() {
        val feat = Feat("x", minLevel = 4, repeatable = true, prerequisite = "Strength 13", text = "Strong.", abilityIncrease = AbilityIncrease(1, JsonPrimitive("any")))
        val l = Homebrew("a", feat = feat).lines()
        assertEquals("from level 4 · Strength 13 · repeatable", l["Feat"])
        assertTrue(l.getValue("Ability score").startsWith("+1 to one of: Strength, Dexterity"))
        assertEquals(mapOf("Feat" to "origin feat"), Homebrew("a", feat = Feat("x", origin = true)).lines())
        val b = Homebrew("a", background = Background("x", listOf("int", "wis"), "Alert", skills = listOf("Arcana"), tool = "Dice", equipment = "50 GP")).lines()
        assertEquals(mapOf("Abilities" to "Intelligence, Wisdom", "Skills" to "Arcana", "Tool" to "Dice", "Feat" to "Alert", "Starting equipment" to "50 GP"), b)
        assertEquals("Small · Speed 25 feet", Homebrew("a", species = Race("x", "Small", 25)).lines()["Species"])
    }

    @Test fun `summary of a class and subclass`() {
        fun cls(c: Casting?, skills: Choice? = null) = Homebrew("a", cls = ClassDef(name = "x", hitDie = 10, saveProficiencies = listOf("str", "con"), spellAbility = "wis", weapons = listOf("simple"),
            armor = listOf("light", "shield"), skillChoices = skills, casting = c, spellList = listOf("Cleric"), extraSpells = listOf("Fireball"))).lines()
        val full = cls(Casting(CAST_FULL, 3), Choice("skills", 2, JsonPrimitive("any")))
        assertEquals("Hit Die d10 · saves: Strength, Constitution", full["Class"])
        assertEquals("simple weapons, light armour, shields", full["Training"])
        assertEquals("2 from: any", full["Skills"])
        assertEquals("Full caster with Wisdom · 3 cantrips · Cleric list, Fireball", full["Spellcasting"])
        assertTrue(cls(Casting(CAST_HALF))["Spellcasting"]!!.startsWith("Half caster"))
        assertEquals("None", cls(null)["Spellcasting"])
        assertEquals("1 from: Arcana", cls(null, Choice("skills", 1, kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("Arcana")))))["Skills"])
        val s = Homebrew("s", subclass = Subclass("Dusk", note = "Dark.", spells = mapOf(5 to listOf("Fly"), 3 to listOf("Bless", "Bane"), 7 to emptyList())), of = "wizard")
        assertEquals(listOf("Subclass of" to "Wizard", "In one line" to "Dark.", "Spells from level 3" to "Bless, Bane", "Spells from level 5" to "Fly"), s.summaryLines(r))
        assertEquals("a class that isn't in the app now", s.copy(of = null).lines()["Subclass of"])
    }

    @Test fun `the last page of a level-up`() {
        val c = Character("x", cls = "wizard", race = "Dwarf", abilities = ABILITIES.associateWith { 14 })
        val one = LevelUpInfo(r, c, LevelUpDraft(classSkills = listOf("Arcana"), cantrips = listOf("Light"), spells = listOf("Shield"), expertise = listOf("Arcana"))).summary().toMap()
        assertEquals("+${6 + 2 + 1} (max die, CON +2), racial +1", one["Hit points"])
        assertEquals("L1: 2", one["Spell slots"])
        assertTrue("Arcane Recovery (automatic)" in one)
        assertEquals("You can prepare 4. Do this on the Spells tab.", one["Prepared spells"])
        assertEquals(listOf("Arcana", "Arcana", "Light", "Shield"), listOf("New skill proficiencies", "Expertise", "New cantrips", "New spellbook spells").map { one[it] })

        val four = LevelUpInfo(r, c.copy(level = 3, subclass = "evocation"), LevelUpDraft(roll = 4, feat = "Ability Score Improvement", asi = listOf("con", "con"))).summary().toMap()
        assertTrue("roll 4" in four.getValue("Hit points") && "retroactive CON" in four.getValue("Hit points"))
        assertEquals("Ability Score Improvement (+2 Constitution)", four["Feat"])
        assertEquals("Evoker", LevelUpInfo(r, c.copy(level = 2), LevelUpDraft(roll = 4, subclass = "evocation", grant = listOf("Fireball"))).summary().toMap().let { assertEquals("Fireball", it["Free spellbook spells"]); it["Subclass"] })
    }

    @Test fun `the last page shows picks, subclass spells and lineages`() {
        val c = Character("x", cls = "warlock", race = "Elf", abilities = ABILITIES.associateWith { 14 })
        val one = LevelUpInfo(r, c, LevelUpDraft(lineage = "drow", raceSkills = listOf("Insight"), picks = mapOf("invocation" to listOf("Eldritch Mind"), "metamagic" to emptyList()), options = mapOf("Order" to "First"))).summary().toMap()
        assertEquals("Eldritch Mind", one["Eldritch Invocations"])
        assertFalse("Metamagic" in one)
        assertEquals("First", one["Order"])
        assertTrue(one.getValue("Drow spells").startsWith("Dancing Lights"))
        val three = LevelUpInfo(r, c.copy(level = 2, lineage = "drow"), LevelUpDraft(roll = 5, subclass = "fiend")).summary().toMap()
        assertEquals("L2: 2", three["Spell slots"]) // Pact Magic: no line for levels without slots
        assertTrue("You can also change one" in three.getValue("Prepared spells"))
        assertTrue("Burning Hands" in three.getValue("Fiend Patron spells"))
        assertNull(three["Feat"])
        val human = LevelUpInfo(r, c.copy(race = "Human"), LevelUpDraft(raceFeats = listOf("Alert"))).summary().toMap()
        assertEquals("Alert", human["Origin feat"])
        val wizard = LevelUpInfo(r, Character("x", cls = "wizard", level = 3), LevelUpDraft(roll = 4, feat = "Magic Initiate (Cleric)", featureSpells = mapOf("magicInitiateCleric" to listOf("Light", "Bless")))).summary().toMap()
        assertEquals("Magic Initiate (Cleric)", wizard["Feat"])
    }
}

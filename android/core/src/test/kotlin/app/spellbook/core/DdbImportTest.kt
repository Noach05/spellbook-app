package app.spellbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Import from D&D Beyond, with made-up characters in the shape its character service answers with. */
class DdbImportTest {
    private var n = 0
    private fun read(json: String, rules: Rules = Fixtures.srd) = importDdb(json, rules) { "id${n++}" }

    private fun spell(name: String, more: String = "") = """{"definition":{"name":"$name"}$more}"""
    private fun mod(type: String, sub: String, value: Int? = null, from: Int = 1, restriction: String = "") =
        """{"type":"$type","subType":"$sub","value":$value,"componentId":$from,"restriction":"$restriction"}"""

    /** An Elf (Drow) Sage, level 5 Evoker: INT 17 + 1 from a feat, CON 14, 5d6 rolled as 20. */
    private fun wizard(
        classes: String = """[{"level":5,"hitDiceUsed":2,"definition":{"name":"Wizard","sources":[{"sourceId":145}]},"subclassDefinition":{"name":"Evoker"},
            "classFeatures":[{"definition":{"id":900,"requiredLevel":18}}]}]""",
        extra: String = "",
    ) = """{"id":42,"success":true,"message":"","data":{"id":42,"name":" Test Wizard ","inspiration":true,
        "stats":[{"id":1,"value":8},{"id":2,"value":14},{"id":3,"value":13},{"id":4,"value":15},{"id":5,"value":12},{"id":6,"value":10}],
        "bonusStats":[{"id":1,"value":null}],"overrideStats":[{"id":6,"value":11}],
        "baseHitPoints":20,"bonusHitPoints":null,"overrideHitPoints":null,"removedHitPoints":7,"temporaryHitPoints":3,
        "currencies":{"cp":1,"sp":2,"gp":30,"ep":0,"pp":4},
        "race":{"fullName":"Elf","baseRaceName":"Elf","racialTraits":[]},
        "background":{"definition":{"name":"Sage"}},
        "classes":$classes,
        "feats":[{"definition":{"id":70,"name":"Magic Initiate"}},{"definition":{"id":71,"name":"Sage Ability Score Improvements"}},{"definition":{"id":72,"name":"Ability Score Improvement"}},{"definition":{"id":73,"name":"Homebrew Feat"}}],
        "modifiers":{"race":[${mod("proficiency", "perception")}],
            "class":[${mod("proficiency", "investigation")},${mod("proficiency", "intelligence-saving-throws")},${mod("proficiency", "wisdom-saving-throws")},${mod("expertise", "arcana")},${mod("bonus", "intelligence-score", 5, from = 900)}],
            "background":[${mod("proficiency", "arcana")},${mod("proficiency", "history")}],
            "feat":[${mod("bonus", "intelligence-score", 3)},${mod("bonus", "constitution-score", 1)},${mod("proficiency", "dexterity-saving-throws")},${mod("proficiency", "stealth", restriction = "only at night")}],
            "item":[],"condition":[]},
        "choices":{"race":[{"componentTypeId":5,"type":3,"optionValue":2}],"feat":[{"componentTypeId":6,"type":3,"optionValue":9}],"class":[],
            "choiceDefinitions":[{"id":"5-3","options":[{"id":1,"label":"High Elf Lineage"},{"id":2,"label":"Drow Lineage"}]},{"id":"6-3","options":[{"id":9,"label":"Cleric"}]}]},
        "options":{"race":[],"class":null,"feat":[]},
        "classSpells":[{"spells":[${spell("Fire Bolt", ""","prepared":false""")},${spell("Magic Missile", ""","prepared":true""")},${spell("Melf’s Acid Arrow", ""","prepared":false""")},${spell("Made-up Spell", ""","prepared":true""")}]}],
        "spells":{"race":[${spell("Dancing Lights")},${spell("Faerie Fire", ""","limitedUse":{"numberUsed":1}""")}],
            "feat":[${spell("Guidance", ""","componentId":70""")},${spell("Light", ""","componentId":70""")},${spell("Bless", ""","componentId":70""")},${spell("Bless", ""","componentId":70""")}],"class":[],"item":null},
        "spellSlots":[{"level":1,"used":2,"available":0},{"level":2,"used":0},{"level":3,"used":1},{"level":4,"used":0}],
        "actions":{"class":[{"name":"Arcane Recovery","limitedUse":{"numberUsed":1}}],"race":null},
        "conditions":[{"id":4,"level":2},{"id":11,"level":null}],
        "deathSaves":{"failCount":0,"successCount":0,"isStabilized":false},
        "inventory":[
            {"id":1,"quantity":1,"equipped":true,"isAttuned":false,"definition":{"name":"Leather","weight":10,"bundleSize":1,"grantedModifiers":[]}},
            {"id":2,"quantity":40,"equipped":false,"isAttuned":false,"definition":{"name":"Arrows","weight":1,"bundleSize":20}},
            {"id":3,"quantity":1,"equipped":true,"isAttuned":false,"definition":{"name":"Shield, +1","weight":6}},
            {"id":4,"quantity":1,"equipped":true,"isAttuned":false,"definition":{"name":"Belt of Testing","canAttune":true,"weight":1,"grantedModifiers":[${mod("set", "strength-score", 21)}]}}],
        "customItems":[{"name":"Old map","quantity":1,"weight":null}]$extra}}"""

    @Test fun `character number from a link`() {
        assertEquals("12345678", ddbId("https://www.dndbeyond.com/characters/12345678"))
        assertEquals("12345678", ddbId("https://www.dndbeyond.com/characters/12345678/AbCd12"))
        assertEquals("99", ddbId("www.dndbeyond.com/profile/Some_One/characters/99?x=1"))
        assertEquals("12345678", ddbId(" 12345678 "))
        assertNull(ddbId("https://www.dndbeyond.com/monsters/12345"))
        assertNull(ddbId("my wizard"))
        assertNull(ddbId(""))
    }

    @Test fun `wizard comes over`() {
        val i = read(wizard())
        val c = i.character
        assertEquals("Test Wizard", c.name)
        assertEquals(listOf("Elf", "wizard", "Sage", "evocation", "drow"), listOf(c.race, c.cls, c.background, c.subclass, c.lineage))
        assertEquals(mapOf("str" to 8, "dex" to 14, "con" to 14, "int" to 18, "wis" to 12, "cha" to 11), c.abilities) // level 18's +5 doesn't count yet
        assertEquals(Hp(max = 30, current = 23, temp = 3), c.hp)
        assertEquals(listOf("Magic Initiate (Cleric)", "Ability Score Improvement"), c.feats)
        assertEquals(setOf("Perception", "Investigation", "Arcana", "History"), c.skills.toSet())
        assertEquals(listOf("Arcana"), c.expertise)
        assertEquals(listOf("dex"), c.saveProficiencies)
        assertEquals(Wallet(pp = 4, gp = 30, sp = 2, cp = 1), c.currency)
        assertEquals(2, c.hitDiceUsed)
        assertTrue(c.heroicInspiration)
        assertEquals("42", c.ddbId)
        assertEquals(mapOf("exhaustion" to 2, "poisoned" to 1), c.conditions)
        assertTrue(i.notes.any { "Homebrew Feat" in it })
        assertTrue(i.notes.none { "Sage Ability" in it })
    }

    @Test fun `spells land where the app keeps them`() {
        val i = read(wizard())
        val c = i.character
        assertEquals(listOf("Magic Missile", "Melf's Acid Arrow"), c.spellbook)
        assertEquals(listOf("Magic Missile"), c.prepared)
        assertEquals(listOf("Fire Bolt"), c.cantrips) // Dancing Lights comes from the lineage, Guidance and Light from the feat
        assertEquals(listOf("Guidance", "Light", "Bless"), c.featureSpells["magicInitiateCleric"])
        assertEquals(listOf(2, 0, 1), c.slotsUsed)
        assertEquals(true, c.featureUses["arcaneRecovery"])
        val s = SheetInfo(Fixtures.srd, c)
        assertFalse(s.canCastFree(s.spell("Faerie Fire")!!))
        assertTrue(s.canCastFree(s.spell("Bless")!!))
        assertTrue(s.openSpellPicks.isEmpty())
        assertTrue(i.notes.any { "Made-up Spell" in it })
    }

    @Test fun `items are matched to the app's names`() {
        val c = read(wizard()).character
        assertEquals(listOf("Leather Armor", "Arrows", "+1 Shield", "Belt of Testing", "Old map"), c.inventory.map { it.name })
        assertEquals(2.0, c.inventory[1].let { it.qty * it.weight }, 1e-9)
        assertEquals(6, c.inventory.map { it.id }.toSet().size + 1)
        assertEquals(8, c.abilities["str"]) // the belt isn't attuned
    }

    @Test fun `an unknown item keeps its bonuses, while attuned`() {
        val json = wizard().replace("\"customItems\":", """"x":0,"customItems":""").replace("\"inventory\":[", """"inventory":[
            {"id":8,"quantity":0,"definition":{"name":"Torch","bundleSize":1}},
            {"id":9,"quantity":1,"equipped":true,"isAttuned":true,"limitedUse":{"maxUses":1},"definition":{"name":"Testing Amulet","canAttune":true,
                "grantedModifiers":[${mod("bonus", "spell-attacks", 1)},${mod("bonus", "spell-save-dc", 2)}]}},""")
        val i = read(json)
        val c = i.character
        assertTrue(c.inventory.none { it.name == "Torch" }) // used up
        assertEquals(ItemCharges(1, RESET_LONG), Fixtures.srd.chargesOf(c.inventory[0])) // its uses come along
        val on = SheetInfo(Fixtures.srd, c)
        val off = SheetInfo(Fixtures.srd, c.attune(c.inventory[0].id, false)!!)
        assertEquals(listOf(1, 2), listOf(on.spellAttack - off.spellAttack, on.saveDc - off.saveDc))
        assertEquals(c, CharacterJson.decode(CharacterJson.encode(c)))
        val robe = Character("x", level = 1, inventory = listOf(Item("1", "Robe of the Archmagi", equipped = true, attuned = true)))
        assertEquals(SheetInfo(Fixtures.srd, robe.copy(inventory = emptyList())).saveDc + 2, SheetInfo(Fixtures.srd, robe).saveDc)
    }

    @Test fun `cleric with a divine order`() {
        val json = wizard(classes = """[{"level":3,"definition":{"name":"Cleric"},"subclassDefinition":{"name":"Life Domain"}}]""")
            .replace("\"options\":{\"race\":[],\"class\":null", "\"options\":{\"race\":[],\"class\":[{\"definition\":{\"name\":\"Thaumaturge\"}}]")
            .replace(""""spells":[{"definition":{"name":"Fire Bolt"}""", """"spells":[${spell("Bless", ""","alwaysPrepared":true""")},{"definition":{"name":"Fire Bolt"}""")
            .replace("\"name\":\"Arcane Recovery\"", "\"name\":\"Channel Divinity\"")
        val i = read(json)
        val c = i.character
        assertEquals("life", c.subclass)
        assertEquals(mapOf("Divine Order" to "Thaumaturge"), c.featureOptions)
        assertTrue(c.spellbook.isEmpty())
        assertEquals(listOf("Magic Missile"), c.prepared) // Bless is a domain spell
        assertEquals(1, c.featureCounts["Channel Divinity"])
    }

    @Test fun `warlock with invocations and pact slots`() {
        val json = wizard(classes = """[{"level":5,"definition":{"name":"Warlock"},"subclassDefinition":{"name":"Fiend Patron"}}]""")
            .replace("\"options\":{\"race\":[],\"class\":null", """"options":{"race":[],"class":[{"definition":{"name":"Pact of the Blade"}},{"definition":{"name":"Thirsting Blade"}},{"definition":{"name":"Devil\u2019s Sight"}}]""")
            .replace("\"spellSlots\":[", "\"pactMagic\":[{\"level\":3,\"used\":1}],\"spellSlots\":[")
        val i = read(json)
        assertEquals(setOf("Pact of the Blade", "Thirsting Blade", "Devil's Sight"), i.character.picks["invocation"]?.toSet())
        assertEquals(listOf(0, 0, 1), i.character.slotsUsed)
        assertTrue(i.notes.any { "Eldritch Invocations" in it }, i.notes.toString())
    }

    @Test fun `a fighting style is a feat on their side`() {
        val json = wizard(classes = """[{"level":1,"definition":{"name":"Fighter"}}]""").replace("Homebrew Feat", "Defense")
        val i = read(json)
        assertEquals(listOf("Defense"), i.character.picks["fightingStyle"])
        assertTrue(i.notes.none { "Defense" in it }, i.notes.toString())
    }

    @Test fun `missing picks are asked for on the sheet`() {
        val json = wizard().replace("\"componentId\":70", "\"componentId\":5").replace("Drow Lineage", "Something else")
        val i = read(json)
        val s = SheetInfo(Fixtures.srd, i.character)
        assertEquals(listOf(0 to 2, 1 to 1), s.openSpellPicks.map { it.level to it.count })
        assertTrue(i.notes.any { "Elven Lineage" in it } && i.notes.any { "Magic Initiate" in it })
        val done = i.character.pickSpell(s.openSpellPicks[1], "Bane")
        assertEquals(listOf(0), SheetInfo(Fixtures.srd, done).openSpellPicks.map { it.level })
    }

    @Test fun `down at 0 HP`() {
        val c = read(wizard().replace("\"removedHitPoints\":7", "\"removedHitPoints\":99").replace("\"failCount\":0", "\"failCount\":2")).character
        assertEquals(0, c.hp.current)
        assertTrue(c.dying && "unconscious" in c.conditions)
        assertEquals(2, c.deathSaves.failures)
    }

    @Test fun `what can't be imported says why`() {
        fun fails(json: String) = assertFailsWith<DdbException> { read(json) }.message!!
        assertTrue("Ranger" in fails(wizard(classes = """[{"level":1,"definition":{"name":"Ranger"}}]""")))
        assertTrue("multiclass" in fails(wizard(classes = """[{"level":1,"definition":{"name":"Wizard"}},{"level":1,"definition":{"name":"Cleric"}}]""")))
        assertTrue("no class" in fails(wizard(classes = "[]")))
        fails("<html>")
        fails("""{"success":false,"data":{}}""")
    }

    @Test fun `2014 version and unknown names are reported`() {
        val json = wizard(classes = """[{"level":5,"definition":{"name":"Wizard","sources":[{"sourceId":1}]},"subclassDefinition":{"name":"School of Evocation"}}]""")
            .replace("\"fullName\":\"Elf\",\"baseRaceName\":\"Elf\"", "\"fullName\":\"Plasmoid\"").replace("\"name\":\"Sage\"", "\"name\":\"Astronomer\"")
        val i = read(json)
        assertEquals("evocation", i.character.subclass)
        assertTrue(listOf("2014", "Plasmoid", "Astronomer").all { w -> i.notes.any { w in it } })
        SheetInfo(Fixtures.srd, i.character) // still opens
    }

    @Test fun `almost empty answer still gives a character`() {
        val c = read("""{"data":{"classes":[{"level":1,"definition":{"name":"Wizard"}}]}}""").character
        assertEquals(1, c.level)
        assertEquals(c, CharacterJson.decode(CharacterJson.encode(c)))
    }

    @Test fun `the picture comes only from D&D Beyond`() {
        val json = wizard(extra = ""","decorations":{"avatarUrl":"https://www.dndbeyond.com/avatars/1/2/3.jpeg?width=150&height=150"}""")
        assertEquals("https://www.dndbeyond.com/avatars/1/2/3.jpeg", read(json).portraitUrl)
        assertNull(read(wizard()).portraitUrl)
        for (bad in listOf("http://www.dndbeyond.com/a.png", "https://example.com/a.png", "https://notdndbeyond.com/a.png", "https://www.dndbeyond.com@example.com/a.png", "https://www.dndbeyond.com:81/a.png", "file:///a.png", "x", null))
            assertNull(ddbPictureUrl(bad), "$bad")
    }
}

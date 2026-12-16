package app.spellbook.core

import kotlinx.serialization.Serializable

// The steps of the homebrew builder and what has to be filled in on each. The screens only show these.

enum class HbStep(val title: String) {
    BASICS("The basics"), CASTING("Casting it"), COMPONENTS("Components"), EFFECT("What it does"), TARGET("While it lasts"), LISTS("Who can learn it"),
    DETAILS("Weapon or armour"), BONUSES("What it changes"), CHARGES("Charges"), ABILITY("What it gives"), FEAT("Feat"), SKILLS("Skills and training"),
    EXTRAS("Skills and feat"), SPELLCASTING("Spellcasting"), SPELLS("Spells"), FEATURES("Abilities"), EQUIPMENT("Starting equipment"), SUMMARY("Check it"),
}

val HomebrewKind.steps: List<HbStep> get() = when (this) {
    HomebrewKind.SPELL -> listOf(HbStep.BASICS, HbStep.CASTING, HbStep.COMPONENTS, HbStep.EFFECT, HbStep.TARGET, HbStep.LISTS)
    HomebrewKind.ITEM -> listOf(HbStep.BASICS, HbStep.DETAILS, HbStep.BONUSES, HbStep.CHARGES)
    HomebrewKind.FEAT -> listOf(HbStep.BASICS, HbStep.ABILITY, HbStep.FEATURES)
    HomebrewKind.BACKGROUND -> listOf(HbStep.BASICS, HbStep.SKILLS, HbStep.FEAT, HbStep.EQUIPMENT)
    HomebrewKind.SPECIES -> listOf(HbStep.BASICS, HbStep.EXTRAS, HbStep.FEATURES)
    HomebrewKind.CLASS -> listOf(HbStep.BASICS, HbStep.SKILLS, HbStep.SPELLCASTING, HbStep.FEATURES, HbStep.EQUIPMENT)
    HomebrewKind.SUBCLASS -> listOf(HbStep.BASICS, HbStep.SPELLS, HbStep.FEATURES)
} + HbStep.SUMMARY

private const val DIE = "\\d{1,2}d(?:2|3|4|6|8|10|12|20|100)"
private val DICE_TEXT = Regex("$DIE(?: ?\\+ ?$DIE)*(?: ?[+-] ?\\d{1,3})?", RegexOption.IGNORE_CASE)

/** "2d6", "1d4 + 1", "1d6+1d4". */
fun isDice(t: String): Boolean = DICE_TEXT.matches(t.trim())
fun isDiceOrNumber(t: String): Boolean = isDice(t) || Regex("\\d{1,3}").matches(t.trim())

const val MAX_NAME = 60
const val MAX_TEXT = 6000

private const val ASK_DICE = "Write dice like 2d6 or 1d8 + 2."

private fun Bonuses.tooBig(): Boolean =
    (listOf(ac, initiative, spellAttack, spellDc, weaponAttack, weaponDamage) + saves.values + skills.values + abilities.values).any { it !in -20..20 } ||
        speed !in -60..120 || abilityMin.values.any { it !in 0..30 }

/** What is wrong with a feature, or null. */
fun featureProblem(f: Feature): String? = when {
    f.name.isBlank() -> "Give the ability a name."
    f.name.length > MAX_NAME -> "The name is too long."
    (f.text?.length ?: 0) > MAX_TEXT -> "The text is too long."
    f.limit != null && f.count?.content?.toIntOrNull()?.let { it !in 1..50 } == true -> "The number of uses must be 1 to 50."
    f.rolls.any { it.label.isBlank() } -> "Give every roll a name."
    f.rolls.any { r -> r.dice.values.any { !isDice(it) } || (r.dice.isEmpty() && r.add == null) } -> ASK_DICE
    f.rolls.any { r -> r.dice.keys.any { it !in 1..20 } } -> "Dice can change at levels 1 to 20."
    f.bonuses?.tooBig() == true -> "One of the bonuses is too big."
    f.hpPerLevel !in 0..10 -> "That is too much HP per level."
    else -> null
}

/** What still has to be done on [step], or null when it is fine. [checkName]: also that nothing else has this name. */
fun Homebrew.problem(step: HbStep, rules: Rules, mine: List<Homebrew>, checkName: Boolean = true): String? = when (step) {
    HbStep.BASICS -> when {
        name.isBlank() -> "Give it a name."
        name.length > MAX_NAME -> "The name is too long (at most $MAX_NAME letters)."
        kind == HomebrewKind.SUBCLASS && of == null -> "Choose the class it belongs to."
        checkName && nameTaken(this, name, rules, mine) -> "There is already a ${kind.label} called ${name.trim()}. Use another name."
        spell != null && spell.level !in 0..9 -> "The level must be 0 to 9."
        item != null && (item.weight !in 0.0..1e5 || (item.costGp ?: 0.0) !in 0.0..1e7) -> "That weight or price is not possible."
        feat != null && feat.minLevel !in 1..20 -> "The level must be 1 to 20."
        background != null && background.abilities.toSet().size != 3 -> "Choose three abilities."
        species != null && species.speed !in 0..120 -> "The Speed must be 0 to 120."
        cls != null && cls.saveProficiencies.toSet().size != 2 -> "Choose two saving throws."
        cls != null && cls.hitDie !in listOf(6, 8, 10, 12) -> "Choose a Hit Die."
        else -> null
    }
    HbStep.CASTING -> spell?.let { if (it.time.isBlank() || it.range.isBlank() || it.duration.removePrefix("Concentration, up to").isBlank()) "Fill in the casting time, range and duration." else null }
    HbStep.COMPONENTS -> spell?.parts?.let { if (it.m && it.material.isBlank()) "Say what the material is." else null }
    HbStep.EFFECT -> spell?.let { s -> when {
        s.text.isBlank() -> "Describe what the spell does."
        s.text.length > MAX_TEXT -> "The text is too long."
        s.dice != null && s.dice.damage.isNotBlank() && !isDice(s.dice.damage) -> ASK_DICE
        s.dice != null && s.dice.perLevel.isNotBlank() && !isDiceOrNumber(s.dice.perLevel) -> "Write the extra dice like 1d6."
        else -> null
    } }
    HbStep.TARGET -> spell?.effect?.let { e -> when {
        listOfNotNull(e.attackDice, e.saveDice).any { !isDice(it.removePrefix("-")) } -> "Write dice like 1d4."
        e.ac !in -20..20 || e.speed !in -120..120 -> "One of the numbers is too big."
        else -> null
    } }
    HbStep.DETAILS -> item?.let { i -> when {
        i.weaponType != null && i.damageOptions().isEmpty() -> "Fill in the damage, like 1d8."
        i.weaponBonus !in -10..10 -> "The bonus is too big."
        i.armorType != null && i.armorType != "shield" && (i.armorBase ?: 0) !in 10..30 -> "Armour Class must be 10 to 30."
        i.armorType == "shield" && (i.shieldBonus ?: 0) !in 1..10 -> "A shield gives 1 to 10 Armour Class."
        else -> null
    } }
    HbStep.BONUSES -> when {
        item?.bonuses?.tooBig() == true -> "One of the bonuses is too big."
        (item?.text?.length ?: 0) > MAX_TEXT -> "The text is too long."
        else -> null
    }
    HbStep.CHARGES -> item?.charges?.let { c -> when {
        c.max !in 1..100 -> "The number of charges must be 1 to 100."
        c.regain != null && !isDiceOrNumber(c.regain) -> "Write what comes back like 1d6 + 1, or a number."
        else -> null
    } }
    HbStep.ABILITY -> feat?.let { if (it.text.length > MAX_TEXT) "The text is too long." else null }
    HbStep.SKILLS -> when {
        background != null && background.skills.toSet().size != 2 -> "Choose two skills."
        cls != null && cls.skillChoices.let { c -> c != null && c.options(rules.skillNames).size < c.count } -> "Choose at least ${cls.skillChoices?.count} skills to pick from."
        else -> null
    }
    HbStep.FEAT -> background?.let { b -> if (rules.feat(b.feat) == null && mine.none { it.feat?.name == b.feat }) "Choose a feat." else null }
    HbStep.SPELLCASTING -> cls?.let { c ->
        if ((c.casting?.kind ?: CAST_NONE) != CAST_NONE && c.spellList.isEmpty() && c.extraSpells.isEmpty() && mine.none { it.spell?.classes?.contains(c.name) == true })
            "Choose the spells it can use: the list of another class, or pick them yourself." else null
    }
    HbStep.FEATURES -> {
        val fs = allFeatures
        fs.firstNotNullOfOrNull { (l, f) -> featureProblem(f)?.let { "${f.name.ifBlank { "An ability" }}: $it" } ?: if (l !in 1..20) "The level must be 1 to 20." else null }
            ?: fs.groupBy { it.second.name.trim().lowercase() }.values.firstOrNull { it.size > 1 }?.let { "There are two abilities called ${it[0].second.name}. Give one another name: their uses are counted by name." }
            ?: if (feat != null && feat.text.isBlank() && feat.abilityIncrease == null && fs.isEmpty()) "The feat does nothing yet. Add an ability here, or go back and write what it does." else null
    }
    HbStep.LISTS, HbStep.SPELLS, HbStep.EXTRAS, HbStep.EQUIPMENT, HbStep.SUMMARY -> null
}

/** Things that are allowed but probably not meant, for the last step. */
fun Homebrew.warnings(rules: Rules, mine: List<Homebrew>): List<String> = buildList {
    val full = rules.withHomebrew(mine)
    if (spell != null && spell.classes.isEmpty()) add("No class can learn this spell yet. Only a feature, subclass or class that names it gives it.")
    val noSlots = subclass != null && full.classes[of]?.slots?.isEmpty() == true
    if (noSlots && subclass!!.spells.values.flatten().any { n -> (full.spells.find { it.name == n }?.level ?: 0) > 0 })
        add("${full.classes[of]?.name} has no spell slots, so these spells can't be cast with one. Give them through an ability with free casts instead.")
    if (cls != null && mine.none { it.of == ruleId }) add("This class has no subclasses yet. Make one next: characters choose it at level 3.")
    if (cls != null && cls.features.isEmpty()) add("This class has no abilities yet.")
    if (item != null && item.weaponType == null && item.armorType == null && item.bonuses == null && item.charges == null && item.text.isBlank()) add("This item doesn't do anything.")
}

// ---- Helpers for the builder ----

/** The components of a spell apart: V, S, M with what it is, its price and whether it is used up. */
@Serializable
data class SpellParts(val v: Boolean, val s: Boolean, val m: Boolean, val material: String = "", val gp: Double = 0.0, val consumed: Boolean = false)

val Spell.parts: SpellParts get() {
    val letters = components.substringBefore("(").split(",").map { it.trim() }
    val priced = materials.firstOrNull()
    return SpellParts("V" in letters, "S" in letters, "M" in letters, priced?.what ?: components.substringAfter("(", "").substringBeforeLast(")"), priced?.gp ?: 0.0, priced?.consumed ?: false)
}

fun Spell.withParts(p: SpellParts): Spell {
    val extra = if (p.gp > 0) " worth ${fmtNum(p.gp)}+ GP" + (if (p.consumed) ", which the spell consumes" else "") else ""
    return copy(
        components = listOfNotNull(if (p.v) "V" else null, if (p.s) "S" else null, if (p.m) "M (${p.material}$extra)" else null).joinToString(", "),
        materials = if (p.m && p.gp > 0) listOf(Material(p.material, p.gp, consumed = p.consumed, sum = isAmount(p.material))) else emptyList(),
    )
}

/** Starting equipment in the form the rules use: "Choose A or B: (A) Mace, 2 Dagger, 7 GP; or (B) 50 GP". Null when empty. */
fun equipmentText(items: List<Pair<String, Int>>, gp: Int, orGp: Int): String? {
    val a = (items.map { (n, q) -> if (q > 1) "$q $n" else n } + listOfNotNull(if (gp > 0) "$gp GP" else null)).joinToString(", ")
    return when {
        a.isEmpty() && orGp <= 0 -> null
        a.isEmpty() -> "(A) $orGp GP"
        orGp <= 0 -> "(A) $a"
        else -> "Choose A or B: (A) $a; or (B) $orGp GP"
    }
}

/** Items that can be in a starting equipment text: names with a comma or brackets would be read as two things. */
fun Rules.startingItemNames(): List<String> = items.map { it.name }.filter { n -> n.none { it in ",();" } && !Regex("^\\d").containsMatchIn(n) }.sorted()

package app.spellbook.core

import kotlinx.serialization.Serializable

// Bonuses as a list of single lines, the way the homebrew builder edits them: "Saving throws, Strength, +1".

/** What the second choice is for a [BonusType]. */
enum class BonusTarget { NONE, ABILITY, SAVE, SKILL, TEST }

enum class BonusType(val label: String, val target: BonusTarget, val amount: Boolean = true) {
    AC("Armor Class", BonusTarget.NONE),
    SAVE("Saving throws", BonusTarget.SAVE),
    SKILL("Skills", BonusTarget.SKILL),
    ABILITY("Ability score", BonusTarget.ABILITY),
    ABILITY_MIN("Ability score at least", BonusTarget.ABILITY),
    INITIATIVE("Initiative", BonusTarget.NONE),
    SPEED("Speed (feet)", BonusTarget.NONE),
    SPELL_ATTACK("Spell attack rolls", BonusTarget.NONE),
    SPELL_DC("Spell save DC", BonusTarget.NONE),
    WEAPON_ATTACK("Weapon attack rolls (all weapons)", BonusTarget.NONE),
    WEAPON_DAMAGE("Weapon damage (all weapons)", BonusTarget.NONE),
    ADVANTAGE("Advantage", BonusTarget.TEST, amount = false),
    DISADVANTAGE("Disadvantage", BonusTarget.TEST, amount = false),
}

/** [which]: ability key, skill name, "all" or a test ("save:wis"), depending on the type. */
@Serializable
data class BonusLine(val type: BonusType, val which: String = "", val amount: Int = 0) {
    val text: String get() = listOf(this).toBonuses()?.lines()?.firstOrNull() ?: type.label
}

fun Bonuses?.toLines(): List<BonusLine> = if (this == null) emptyList() else buildList {
    fun one(t: BonusType, n: Int) { if (n != 0) add(BonusLine(t, amount = n)) }
    one(BonusType.AC, ac)
    for ((k, n) in saves) add(BonusLine(BonusType.SAVE, k, n))
    for ((k, n) in skills) add(BonusLine(BonusType.SKILL, k, n))
    for ((k, n) in abilities) add(BonusLine(BonusType.ABILITY, k, n))
    for ((k, n) in abilityMin) add(BonusLine(BonusType.ABILITY_MIN, k, n))
    one(BonusType.INITIATIVE, initiative); one(BonusType.SPEED, speed); one(BonusType.SPELL_ATTACK, spellAttack); one(BonusType.SPELL_DC, spellDc)
    one(BonusType.WEAPON_ATTACK, weaponAttack); one(BonusType.WEAPON_DAMAGE, weaponDamage)
    for (t in adv) add(BonusLine(BonusType.ADVANTAGE, t))
    for (t in dis) add(BonusLine(BonusType.DISADVANTAGE, t))
}

/** Lines for the same thing add up; "at least" takes the highest. Null when nothing is left. */
fun List<BonusLine>.toBonuses(): Bonuses? {
    fun sum(t: BonusType) = filter { it.type == t }.sumOf { it.amount }
    fun map(t: BonusType) = filter { it.type == t }.groupBy { it.which }.mapValues { (_, l) -> l.sumOf { it.amount } }.filterValues { it != 0 }
    fun tests(t: BonusType) = filter { it.type == t }.map { it.which }.distinct()
    val b = Bonuses(
        ac = sum(BonusType.AC), saves = map(BonusType.SAVE), skills = map(BonusType.SKILL), abilities = map(BonusType.ABILITY),
        abilityMin = filter { it.type == BonusType.ABILITY_MIN }.groupBy { it.which }.mapValues { (_, l) -> l.maxOf { it.amount } },
        initiative = sum(BonusType.INITIATIVE), speed = sum(BonusType.SPEED), spellAttack = sum(BonusType.SPELL_ATTACK), spellDc = sum(BonusType.SPELL_DC),
        weaponAttack = sum(BonusType.WEAPON_ATTACK), weaponDamage = sum(BonusType.WEAPON_DAMAGE), adv = tests(BonusType.ADVANTAGE), dis = tests(BonusType.DISADVANTAGE),
    )
    return b.takeIf { it != Bonuses() }
}

// ---- Weapons and item types in the builder ----

val ITEM_TYPES = listOf("Wondrous item", "Weapon", "Light armor", "Medium armor", "Heavy armor", "Shield", "Ring", "Wand", "Rod", "Staff", "Potion", "Adventuring gear", "Treasure")
val WEAPON_PROPERTIES = listOf("Ammunition", "Finesse", "Heavy", "Light", "Loading", "Reach", "Thrown", "Two-Handed", "Versatile")

/** The [ITEM_TYPES] entry of an item. */
val Equipment.itemType: String get() = when {
    armorType == "shield" -> "Shield"
    armorType != null -> armorType.replaceFirstChar { it.uppercase() } + " armor"
    weaponType != null && category.startsWith("Weapon") -> "Weapon"
    else -> category
}

/** Sets the type with sensible starting values for weapons and armour. */
fun Equipment.withType(t: String): Equipment {
    val plain = copy(category = t, weaponType = null, damage = null, properties = null, weaponBonus = 0, armorType = null, armorBase = null, dexMax = null, shieldBonus = null,
        ac = null, strength = null, stealthDisadvantage = false)
    return when (t) {
        "Weapon" -> plain.copy(weaponType = "simple").withWeapon(WeaponParts("1d8", "Slashing"))
        "Light armor" -> plain.copy(armorType = "light", armorBase = 11, dexMax = 99)
        "Medium armor" -> plain.copy(armorType = "medium", armorBase = 14, dexMax = 2)
        "Heavy armor" -> plain.copy(armorType = "heavy", armorBase = 16, dexMax = 0)
        "Shield" -> plain.copy(armorType = "shield", shieldBonus = 2)
        else -> plain
    }
}

/** Damage of a weapon apart: [twoHanded] dice only for Versatile weapons. */
@Serializable
data class WeaponParts(val dice: String, val type: String, val twoHanded: String = "")

val Equipment.weaponParts: WeaponParts get() {
    val hands = (damage ?: "").split(";").map { it.substringAfter(":").trim() }
    val type = hands[0].substringAfterLast(" ", "").replaceFirstChar { it.uppercase() }
    return WeaponParts(if (type.isEmpty()) hands[0] else hands[0].substringBeforeLast(" "), type, hands.getOrNull(1)?.substringBeforeLast(" ") ?: "")
}

fun Equipment.withWeapon(p: WeaponParts): Equipment {
    val type = p.type.lowercase()
    return copy(damage = if (p.twoHanded.isBlank()) "${p.dice} $type" else "One-handed: ${p.dice} $type; Two-handed: ${p.twoHanded} $type")
}

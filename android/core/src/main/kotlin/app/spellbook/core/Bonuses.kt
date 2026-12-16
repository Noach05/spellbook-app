package app.spellbook.core

import kotlinx.serialization.Serializable

/**
 * Changes to the numbers on the sheet, for items (while equipped, and attuned if needed), features, traits and feats.
 * The key "all" in [saves] and [skills] counts for every one. [adv] and [dis] use the same words as effects: "attack",
 * "initiative", "save", "check", "save:wis", "check:dex", and "concentration".
 */
@Serializable
data class Bonuses(
    val ac: Int = 0,
    val saves: Map<String, Int> = emptyMap(),
    val skills: Map<String, Int> = emptyMap(),
    /** Added to the ability score (Strength +2). */
    val abilities: Map<String, Int> = emptyMap(),
    /** The ability score is at least this (Gauntlets of Ogre Power: STR 19). */
    val abilityMin: Map<String, Int> = emptyMap(),
    val initiative: Int = 0,
    val speed: Int = 0,
    val spellAttack: Int = 0,
    val spellDc: Int = 0,
    val weaponAttack: Int = 0,
    val weaponDamage: Int = 0,
    /** Attack rolls with ranged weapons (Archery), and AC while wearing armour (Defense). */
    val rangedAttack: Int = 0,
    val armouredAc: Int = 0,
    /** Adds an ability modifier (or "pb") to "saves" or "weaponAttack" (at least 1), or to "initiative", "ac" or "speed". */
    val fromAbility: Map<String, String> = emptyMap(),
    val adv: List<String> = emptyList(),
    val dis: List<String> = emptyList(),
) {
    /** In words, for previews: "+1 Strength saves". */
    fun lines(): List<String> = buildList {
        fun add(n: Int, what: String) { if (n != 0) add("${signed(n)} $what") }
        add(ac, "Armor Class")
        for ((k, n) in saves) add(n, if (k == "all") "all saving throws" else "${ABILITY_NAME[k] ?: k} saving throws")
        for ((k, n) in skills) add(n, if (k == "all") "all skills" else k)
        for ((k, n) in abilities) add(n, "${ABILITY_NAME[k] ?: k} score")
        for ((k, n) in abilityMin) add("${ABILITY_NAME[k] ?: k} is at least $n")
        add(initiative, "Initiative"); add(speed, "feet Speed"); add(spellAttack, "spell attacks"); add(spellDc, "spell save DC")
        add(weaponAttack, "weapon attack rolls"); add(weaponDamage, "weapon damage")
        add(rangedAttack, "ranged weapon attack rolls"); add(armouredAc, "Armor Class in armour")
        for ((k, a) in fromAbility) add("${ABILITY_NAME[a]?.let { "$it modifier" } ?: "Proficiency Bonus"} on ${when (k) { "saves" -> "saving throws"; "weaponAttack" -> "weapon attack rolls"; "ac" -> "Armor Class"; else -> k }}")
        for (t in adv) add("Advantage on ${testName(t)}")
        for (t in dis) add("Disadvantage on ${testName(t)}")
    }
}

/** The tests [Bonuses.adv] can name, for the homebrew builder. */
val TEST_TOKENS: List<String> = listOf("attack", "initiative", "concentration", "save", "check") + ABILITIES.map { "save:$it" } + ABILITIES.map { "check:$it" } + "save:death"

fun testName(t: String): String = when (t) {
    "attack" -> "attack rolls"; "spellAttack" -> "spell attack rolls"; "weaponAttack" -> "weapon attack rolls"; "initiative" -> "Initiative"; "concentration" -> "concentration saves"
    "save" -> "all saving throws"; "check" -> "all ability checks"; "save:death" -> "death saves"
    else -> (ABILITY_NAME[t.substringAfter(":")] ?: t) + if (t.startsWith("save")) " saves" else " checks"
}

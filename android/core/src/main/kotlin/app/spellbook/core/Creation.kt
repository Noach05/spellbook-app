package app.spellbook.core

import kotlin.random.Random

// Character creator logic (the PWA's `Create` component). The creator makes a level 0 character,
// then the app runs level-up 1..N.

enum class AbilityMethod { ARRAY, ROLL, MANUAL }

fun initialPool(method: AbilityMethod, rng: Random = Random.Default): List<Int> = when (method) {
    AbilityMethod.ARRAY -> STANDARD_ARRAY
    AbilityMethod.ROLL -> List(6) { roll4d6(rng) }
    AbilityMethod.MANUAL -> List(6) { 10 }
}

/** Assignment maps each ability to an index into the pool; always a permutation of 0..5. */
val DEFAULT_ASSIGNMENT: Map<String, Int> = ABILITIES.withIndex().associate { (i, k) -> k to i }

/** Standard array in the class's order of importance (`abilityPriority`): the highest value goes to the first ability. */
fun arrayAssignment(cls: ClassDef): Map<String, Int> {
    val order = (cls.abilityPriority.ifEmpty { listOf(cls.spellAbility, "con", "dex") } + ABILITIES).distinct()
    return order.withIndex().associate { (i, k) -> k to i }
}

/**
 * Give ability [k] the value [v]. The ability that currently holds that value gets [k]'s old value (a swap),
 * so duplicates can't occur. Duplicate rolled values are matched by value.
 */
fun assignAbility(pool: List<Int>, assignment: Map<String, Int>, k: String, v: Int): Map<String, Int> {
    val cur = assignment.getValue(k)
    val i = pool.indices.firstOrNull { j -> pool[j] == v && j != cur } ?: return assignment
    val other = ABILITIES.firstOrNull { it != k && assignment[it] == i } ?: return assignment
    return assignment + mapOf(k to i, other to cur)
}

/** +2/+1 to two of the background's abilities, or +1/+1/+1 to all three. */
fun backgroundBonus(bg: Background, threeWay: Boolean, plus2: String, plus1: String): Map<String, Int> =
    if (threeWay) bg.abilities.associateWith { 1 } else mapOf(plus2 to 2) + mapOf(plus1 to 1)

fun finalAbilities(pool: List<Int>, assignment: Map<String, Int>, bonus: Map<String, Int>): Map<String, Int> =
    ABILITIES.associateWith { k -> minOf(20, pool[assignment.getValue(k)] + (bonus[k] ?: 0)) }

fun canCreate(name: String, pool: List<Int>, assignment: Map<String, Int>, threeWay: Boolean, plus2: String, plus1: String): Boolean =
    name.isNotBlank() && assignment.values.toSet().size == 6 && pool.all { it in 3..20 } && (threeWay || plus1 != plus2)

fun newCharacter(id: String, name: String, race: String, cls: String, bg: Background, abilities: Map<String, Int>, feat: String = bg.feat): Character =
    Character(
        id = id, name = name.trim(), race = race, cls = cls, background = bg.name, level = 0, abilities = abilities,
        feats = listOf(feat), skills = bg.skills,
    )

package app.spellbook.core

import kotlinx.serialization.Serializable

// Taking damage and healing: resistances, Arcane Ward, temporary HP, concentration, dropping to 0 HP.

val DAMAGE_TYPES = listOf(
    "Bludgeoning", "Piercing", "Slashing", "Acid", "Cold", "Fire", "Force", "Lightning", "Necrotic", "Poison", "Psychic", "Radiant", "Thunder",
)

/** Anything that changes how you take damage. Lists hold damage types; "all" means every type. */
interface Defensive {
    val resist: List<String>
    val immune: List<String>
    val vulnerable: List<String>
}

/** How one damage type affects you, with the sources ("Infernal", "Rage") for display. */
data class Defence(val immune: List<String>, val resist: List<String>, val vulnerable: List<String>) {
    val normal: Boolean get() = immune.isEmpty() && resist.isEmpty() && vulnerable.isEmpty()
    /** Resistance halves (rounded down) first, then Vulnerability doubles; Immunity beats both. Several sources count once. */
    fun apply(n: Int): Int = when {
        immune.isNotEmpty() -> 0
        else -> (if (resist.isNotEmpty()) n / 2 else n).let { if (vulnerable.isNotEmpty()) it * 2 else it }
    }
    val label: String get() = when {
        immune.isNotEmpty() -> "Immune (${immune.joinToString()})"
        normal -> "Normal"
        else -> listOfNotNull(
            if (resist.isNotEmpty()) "Resistant (${resist.joinToString()})" else null,
            if (vulnerable.isNotEmpty()) "Vulnerable (${vulnerable.joinToString()})" else null,
        ).joinToString(", ")
    }
}

/** Part of one hit: "7 Slashing". An empty [type] is damage of an unknown type: nothing reduces it. */
@Serializable
data class DamagePart(val amount: Int, val type: String = "")

/** What a hit did. [character] already has it applied, except for the concentration save in [concentrationDc]. */
data class DamageResult(
    val character: Character,
    /** Each part with the damage left after defences. */
    val parts: List<Pair<DamagePart, Int>>,
    val total: Int,
    val ward: Int,
    val temp: Int,
    val hp: Int,
    /** Roll a CON save against this DC to keep concentrating; null when no roll is needed. */
    val concentrationDc: Int?,
    /** Concentration ended without a save: you dropped to 0 HP. */
    val concentrationLost: Boolean,
    val dropped: Boolean,
    /** Damage left over at 0 HP was at least your HP maximum. */
    val dead: Boolean,
    /** You were at 0 HP already: this counts as a failed Death Saving Throw. */
    val deathSaveFailed: Boolean,
    /** Effect that kept you at 1 HP (Death Ward). */
    val savedBy: String?,
    /** The sheet before this hit and how it was taken, for [useSaver]. */
    val before: SheetInfo,
    val halved: Boolean = false,
)

/** DC to keep concentration after taking [damage]: 10 or half the damage, at most 30. */
fun concentrationDc(damage: Int): Int = maxOf(10, damage / 2).coerceAtMost(30)

/**
 * Take one hit. Order: [halved] (Sentinel at Death's Door, Uncanny Dodge), then Resistance and Vulnerability per type,
 * then the Arcane Ward, temporary HP and finally HP. At 0 HP already, it is a failed death save, two on a [crit].
 * [saver]: a feature used to stay up instead of dropping to 0 (Relentless Endurance).
 */
fun SheetInfo.takeDamage(parts: List<DamagePart>, halved: Boolean = false, crit: Boolean = false, saver: SheetFeature? = null): DamageResult {
    val after = parts.map { p -> p to defence(p.type).apply((if (halved) p.amount / 2 else p.amount).coerceAtLeast(0)) }
    val total = after.sumOf { it.second }
    val ward = if (wardCreated) minOf(wardHp, total) else 0
    val taken = total - ward
    val temp = minOf(char.hp.temp, taken)
    val rest = taken - temp
    val lost = minOf(char.hp.current, rest)
    var left = char.hp.current - lost
    var c = if (ward > 0) char.setWard(this, wardHp - ward) else char
    val wasDown = char.hp.current == 0
    val ward1 = if (left == 0 && !wasDown) effects.firstOrNull { it.dropTo1 } else null
    if (ward1 != null) { left = 1; c = c.endEffect(rules, ward1.id) }
    else if (left == 0 && !wasDown && saver != null) {
        left = if (saver.dropTo1 == "half") minOf(char.hp.total, 1 + char.hp.total / 2) else 1
        c = c.spendUse(saver)
    }
    c = c.copy(hp = c.hp.copy(current = left, temp = char.hp.temp - temp))
    val dropped = left == 0 && !wasDown
    val concentrating = char.concentration != null
    if (dropped) {
        c = c.endConcentration(rules)
        rules.effect("unconscious")?.let { c = c.addEffect(it) }
        c = c.resetDeathSaves()
    }
    // Damage left over at 0 HP of at least your HP maximum kills outright
    if (left == 0 && rest > 0 && rest - lost >= char.hp.total) c = c.failDeathSave(3)
    else if (wasDown && taken > 0) c = c.failDeathSave(if (crit) 2 else 1)
    return DamageResult(
        c, after, total, ward, temp, char.hp.current - left,
        concentrationDc = if (concentrating && taken > 0 && left > 0) concentrationDc(taken) else null,
        concentrationLost = concentrating && dropped,
        dropped = dropped,
        dead = c.dead,
        deathSaveFailed = wasDown && taken > 0,
        savedBy = ward1?.name ?: if (left > 0 && saver != null && lost == char.hp.current) saver.baseName else null,
        before = this, halved = halved,
    )
}

/** Effects you may save against again because you took damage (Symbiotic Agenda). */
val DamageResult.repeatSaves: List<Effect>
    get() = if (total == 0 || dead) emptyList() else SheetInfo(before.rules, character).repeatSaves("damage")

/** Features that can keep you up after this hit dropped you: Relentless Endurance (not when killed outright), Last Stand. */
val DamageResult.savers: List<SheetFeature>
    get() = if (!dropped) emptyList() else before.features.filter { it.dropTo1 != null && before.usesLeft(it) > 0 && (!dead || it.dropTo1 == "half") }

/** The same hit again, but using [f] instead of dropping to 0 HP. Concentration then needs a save instead of ending. */
fun DamageResult.useSaver(f: SheetFeature): DamageResult = before.takeDamage(parts.map { it.first }, halved, saver = f)

/** Regain HP up to the maximum. Coming back from 0 HP ends Unconscious (you are Prone) and clears the death saves. */
fun Character.heal(n: Int): Character =
    if (n <= 0) this else copy(hp = hp.copy(current = minOf(hp.total, hp.current + n))).wakeFrom(this)

/** After [before] was at 0 HP and this has more. */
private fun Character.wakeFrom(before: Character): Character = when {
    before.hp.current > 0 || hp.current == 0 -> this
    "unconscious" in conditions -> copy(conditions = conditions - "unconscious" + ("prone" to 1), deathSaves = DeathSaves())
    else -> copy(deathSaves = DeathSaves())
}

/** Temporary HP don't add up: keep the higher of what you have and [n]. */
fun Character.gainTempHp(n: Int): Character = copy(hp = hp.copy(temp = maxOf(hp.temp, n)))
fun Character.setTempHp(n: Int): Character = copy(hp = hp.copy(temp = maxOf(0, n)))

/** Extra maximum HP until the next long rest (Aid): current HP move along with it. */
fun Character.setHpBonus(n: Int): Character {
    val b = maxOf(0, n)
    return copy(hp = hp.copy(bonus = b, current = (hp.current + maxOf(0, b - hp.bonus)).coerceAtMost(hp.max + b))).wakeFrom(this)
}

/** Defence set by hand for [type]: "resist", "immune", "vulnerable" or null to clear (Protection from Energy, a DM's ruling). */
fun Character.setDefence(type: String, kind: String?): Character =
    copy(defences = if (kind == null) defences - type else defences + (type to kind))

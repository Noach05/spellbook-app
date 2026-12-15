package app.spellbook.core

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
)

/** DC to keep concentration after taking [damage]: 10 or half the damage, at most 30. */
fun concentrationDc(damage: Int): Int = maxOf(10, damage / 2).coerceAtMost(30)

/**
 * Take one hit. Order: [halved] (Sentinel at Death's Door, Uncanny Dodge), then Resistance and Vulnerability per type,
 * then the Arcane Ward, temporary HP and finally HP.
 */
fun SheetInfo.takeDamage(parts: List<DamagePart>, halved: Boolean = false): DamageResult {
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
    val saver = if (left == 0 && !wasDown) effects.firstOrNull { it.dropTo1 } else null
    if (saver != null) { left = 1; c = c.endEffect(rules, saver.id) }
    c = c.copy(hp = c.hp.copy(current = left, temp = char.hp.temp - temp))
    val dropped = left == 0 && !wasDown
    val concentrating = char.concentration != null
    if (dropped) {
        c = c.endConcentration(rules)
        rules.effect("unconscious")?.let { c = c.addEffect(it) }
    }
    return DamageResult(
        c, after, total, ward, temp, char.hp.current - left,
        concentrationDc = if (concentrating && taken > 0 && left > 0) concentrationDc(taken) else null,
        concentrationLost = concentrating && dropped,
        dropped = dropped,
        dead = left == 0 && rest > 0 && rest - lost >= char.hp.total,
        deathSaveFailed = wasDown && taken > 0,
        savedBy = saver?.name,
    )
}

/** Regain HP up to the maximum. Coming back from 0 HP ends Unconscious and leaves you Prone. */
fun Character.heal(n: Int): Character {
    if (n <= 0) return this
    val c = copy(hp = hp.copy(current = minOf(hp.total, hp.current + n)))
    return if (hp.current == 0 && "unconscious" in conditions) c.copy(conditions = conditions - "unconscious" + ("prone" to 1)) else c
}

/** Temporary HP don't add up: keep the higher of what you have and [n]. */
fun Character.gainTempHp(n: Int): Character = copy(hp = hp.copy(temp = maxOf(hp.temp, n)))
fun Character.setTempHp(n: Int): Character = copy(hp = hp.copy(temp = maxOf(0, n)))

/** Extra maximum HP until the next long rest (Aid): current HP move along with it. */
fun Character.setHpBonus(n: Int): Character {
    val b = maxOf(0, n)
    return copy(hp = hp.copy(bonus = b, current = (hp.current + maxOf(0, b - hp.bonus)).coerceAtMost(hp.max + b)))
}

/** Defence set by hand for [type]: "resist", "immune", "vulnerable" or null to clear (Protection from Energy, a DM's ruling). */
fun Character.setDefence(type: String, kind: String?): Character =
    copy(defences = if (kind == null) defences - type else defences + (type to kind))

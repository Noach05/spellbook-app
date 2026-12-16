package app.spellbook.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A group of dice: [count] d[sides], negative [count] subtracts (Bane: -1d4). */
@Serializable
data class DiceTerm(val count: Int, val sides: Int)

/** A roll like "2d6 + 1d4 + 3". Parsed from text with [Dice.parse]. */
@Serializable
data class DiceExpr(val terms: List<DiceTerm> = emptyList(), val flat: Int = 0) {
    operator fun plus(o: DiceExpr) = DiceExpr(merge(terms + o.terms), flat + o.flat)
    fun plus(n: Int) = copy(flat = flat + n)
    /** Critical hit: twice the dice, the flat bonus once. */
    fun doubled() = copy(terms = terms.map { it.copy(count = it.count * 2) })
    fun times(n: Int) = copy(terms = terms.map { it.copy(count = it.count * n) })
    /** Every die at its highest value, as a flat number. */
    fun maximised() = DiceExpr(emptyList(), flat + terms.sumOf { it.count * it.sides })
    val isEmpty: Boolean get() = terms.isEmpty() && flat == 0

    override fun toString(): String {
        val parts = terms.map { (if (it.count < 0) "-" else "+") + "${kotlin.math.abs(it.count)}d${it.sides}" } +
            (if (flat != 0) listOf(signed(flat)) else emptyList())
        return parts.joinToString(" ").removePrefix("+").replace(" +", " + ").replace(" -", " - ").ifEmpty { "0" }
    }

    private fun merge(t: List<DiceTerm>) = t.groupBy { it.sides }.map { (s, g) -> DiceTerm(g.sumOf { it.count }, s) }.filter { it.count != 0 }
}

/** One rolled die. */
@Serializable
data class Die(val sides: Int, val value: Int, val negative: Boolean = false, val dropped: Boolean = false)

/** The outcome of a roll: every die (dropped ones for advantage), the flat bonus, and the total. */
@Serializable
data class RollResult(val label: String, val dice: List<Die>, val flat: Int, val expr: String) {
    val total: Int get() = dice.filter { !it.dropped }.sumOf { if (it.negative) -it.value else it.value } + flat
    /** The kept d20 of an attack roll, or null. */
    val d20: Int? get() = dice.firstOrNull { it.sides == 20 && !it.dropped }?.value
    val crit: Boolean get() = d20 == 20
    val fumble: Boolean get() = d20 == 1
}

object Dice {
    private val TERM = Regex("""([+-]?)\s*(\d*)d(\d+)|([+-]?)\s*(\d+)""", RegexOption.IGNORE_CASE)

    /** "2d6+3", "1d4 + 1", "-1d4", "d20". Anything else in the text is ignored. */
    fun parse(text: String): DiceExpr {
        var flat = 0
        val terms = mutableListOf<DiceTerm>()
        for (m in TERM.findAll(text)) {
            val g = m.groupValues
            if (g[3].isNotEmpty()) {
                // Limits: typed or shared text can hold any number
                val n = (g[2].ifEmpty { "1" }.toIntOrNull() ?: 200).coerceAtMost(200)
                terms += DiceTerm(if (g[1] == "-") -n else n, (g[3].toIntOrNull() ?: 1000).coerceIn(1, 1000))
            } else if (g[5].isNotEmpty()) {
                val n = g[5].toIntOrNull() ?: 0
                flat += if (g[4] == "-") -n else n
            }
        }
        return DiceExpr(emptyList(), flat) + DiceExpr(terms)
    }

    fun roll(label: String, e: DiceExpr, rng: Random = Random.Default): RollResult = RollResult(
        label,
        e.terms.flatMap { t -> List(kotlin.math.abs(t.count)) { Die(t.sides, rng.nextInt(1, t.sides + 1), t.count < 0) } },
        e.flat, e.toString(),
    )

    /**
     * A D20 Test: d20 + [bonus] + extra dice (Bless). With advantage or disadvantage two d20s are rolled and one is
     * dropped; both cancel out. A d20 under [min] counts as [min].
     */
    fun d20(label: String, bonus: Int, extra: List<String> = emptyList(), adv: Boolean = false, dis: Boolean = false, min: Int = 0,
            rng: Random = Random.Default): RollResult {
        val a = rng.nextInt(1, 21)
        val twice = adv != dis
        val d20s = if (!twice) listOf(Die(20, a)) else {
            val b = rng.nextInt(1, 21)
            val keepFirst = if (adv) a >= b else a <= b
            listOf(Die(20, a, dropped = !keepFirst), Die(20, b, dropped = keepFirst))
        }
        val low = maxOf(0, min - d20s.first { !it.dropped }.value) // Reliable Talent: 9 or lower counts as 10
        val more = extra.map(::parse).fold(DiceExpr()) { x, y -> x + y }
        val r = roll(label, more, rng)
        val expr = "d20" + (if (twice) (if (adv) " (adv)" else " (dis)") else "") +
            (if (bonus != 0) " ${signed(bonus).replace("+", "+ ").replace("-", "- ")}" else "") +
            (if (!more.isEmpty) " + $more".replace("+ -", "- ") else "") +
            (if (low > 0) " (counts as $min)" else "")
        return RollResult(label, d20s + r.dice, bonus + more.flat + low, expr)
    }
}

// ---- What a spell or weapon rolls ----

/** How a spell is resolved: an attack roll, a saving throw (ability key), and its damage or healing. */
data class SpellRoll(val attack: Boolean, val save: String?, val damage: DiceExpr?, val damageType: String, val healing: Boolean,
    /** The text adds your spellcasting ability modifier. */
    val addsMod: Boolean = false)

private val DAMAGE = Regex("""(\d+d\d+(?:\s*\+\s*\d+)?)\s+((?:Acid|Bludgeoning|Cold|Fire|Force|Lightning|Necrotic|Piercing|Poison|Psychic|Radiant|Slashing|Thunder)(?:,? (?:or )?(?:Acid|Bludgeoning|Cold|Fire|Force|Lightning|Necrotic|Piercing|Poison|Psychic|Radiant|Slashing|Thunder))*)?\s*damage""", RegexOption.IGNORE_CASE)
/** "Force damage equal to 1d8 plus your spellcasting ability modifier" (Spiritual Weapon). */
private val DAMAGE_EQUAL = Regex("""(Acid|Bludgeoning|Cold|Fire|Force|Lightning|Necrotic|Piercing|Poison|Psychic|Radiant|Slashing|Thunder) damage equal to (\d+d\d+)( plus your spellcasting ability modifier)?""", RegexOption.IGNORE_CASE)
private val HEAL = Regex("""(?:regains? (?:a number of )?Hit Points equal to (\d+d\d+)( plus your spellcasting ability modifier)?|(?:regains?|restore) (\d+d\d+) Hit Points|restoring (\d+) Hit Points)""", RegexOption.IGNORE_CASE)
private val SAVE = Regex("""(Strength|Dexterity|Constitution|Intelligence|Wisdom|Charisma) saving throw""")
private val UPCAST = Regex("""(?:damage|healing) increases by (\d+(?:d\d+)?) for (?:each|every) (?:spell )?slot level above (\d)""", RegexOption.IGNORE_CASE)
private val CANTRIP = Regex("""increases by (?:\d+d\d+|one die) when you reach level""", RegexOption.IGNORE_CASE)

/**
 * What a spell rolls, written out (homebrew): [attack] roll or [save] (ability key), [damage] dice and [type], or healing.
 * [perLevel]: extra dice per slot level above the spell's own. Cantrips with [grows] gain dice at levels 5, 11 and 17.
 */
@Serializable
data class SpellDice(val attack: Boolean = false, val save: String? = null, val damage: String = "", val type: String = "", val heal: Boolean = false,
    val addMod: Boolean = false, val perLevel: String = "", val grows: Boolean = true)

/** The spell's own [Spell.dice], or the first damage (or healing) roll in its text. Returns null if the spell rolls nothing. */
fun Spell.roll(): SpellRoll? {
    dice?.let { d ->
        val e = Dice.parse(d.damage).takeIf { !it.isEmpty }
        return if (e == null && !d.attack && d.save == null) null else SpellRoll(d.attack, d.save, e, if (d.heal) "healing" else d.type, d.heal, d.addMod)
    }
    val attack = Regex("spell attack", RegexOption.IGNORE_CASE).containsMatchIn(text)
    val save = SAVE.find(text)?.groupValues?.get(1)?.let { n -> ABILITY_NAME.entries.first { it.value == n }.key }
    val heal = HEAL.find(text)
    val dmg = DAMAGE.find(text)
    val eq = DAMAGE_EQUAL.find(text)
    // Life-draining attacks (Vampiric Touch) mention healing after their damage
    if (heal != null && (dmg == null || heal.range.first < dmg.range.first))
        return SpellRoll(false, null, Dice.parse(heal.groupValues.let { g -> g[1] + g[3] + g[4] }), "healing", true, heal.groupValues[2].isNotEmpty())
    if (eq != null && (dmg == null || eq.range.first < dmg.range.first))
        return SpellRoll(attack, save, Dice.parse(eq.groupValues[2]), eq.groupValues[1], false, eq.groupValues[3].isNotEmpty())
    if (dmg == null && !attack) return null
    return SpellRoll(attack, save, dmg?.let { Dice.parse(it.groupValues[1]) }, dmg?.groupValues?.get(2) ?: "", false)
}

/**
 * Damage (or healing) for casting at [slotLevel] by a character of [charLevel]: cantrips gain a die at levels 5, 11
 * and 17; levelled spells add the "increases by XdY for each spell slot level above N" dice. [mod] is added when the
 * text says "plus your spellcasting ability modifier".
 */
fun Spell.damageAt(slotLevel: Int, charLevel: Int, mod: Int = 0): DiceExpr? {
    val r = roll() ?: return null
    var d = r.damage ?: return null
    if (dice != null) {
        if (level > 0) d = d + Dice.parse(dice.perLevel).times(maxOf(0, slotLevel - level))
        else if (dice.grows) d = d.times(1 + listOf(5, 11, 17).count { charLevel >= it })
    } else if (level == 0 && CANTRIP.containsMatchIn(higher)) {
        val steps = 1 + listOf(5, 11, 17).count { charLevel >= it }
        d = d.times(steps)
    } else UPCAST.find(higher)?.let { m ->
        val above = slotLevel - m.groupValues[2].toInt()
        if (above > 0) d = d + Dice.parse(m.groupValues[1]).times(above)
    }
    if (r.addsMod) d = d.plus(mod)
    return d
}

/** "Ammunition (Range 80/320; Arrow)" etc. */
val Equipment.isRanged: Boolean get() = properties?.contains("Ammunition", ignoreCase = true) == true
val Equipment.isFinesse: Boolean get() = properties?.contains("Finesse", ignoreCase = true) == true
val Equipment.isLight: Boolean get() = properties?.contains("Light", ignoreCase = true) == true

/**
 * Weapon damage options: "1d8 slashing", or for Versatile weapons both grips
 * ("One-handed: 1d8 slashing; Two-handed: 1d10 slashing" gives two entries).
 */
fun Equipment.damageOptions(): List<Pair<String, DiceExpr>> =
    (damage ?: "").split(";").map { it.trim() }.filter { Regex("\\d+d\\d+|^\\d+ ").containsMatchIn(it) }.map { part ->
        val label = part.substringBefore(":", "").trim()
        val dmg = part.substringAfter(":").trim()
        (if (label.isEmpty()) dmg else "$label: $dmg") to Dice.parse(dmg.substringBefore(" "))
    }

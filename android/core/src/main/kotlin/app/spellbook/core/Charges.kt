package app.spellbook.core

import kotlinx.serialization.Serializable

// Charges and daily uses of items. "At dawn" is treated as a long rest.

const val RESET_LONG = "long"
const val RESET_SHORT = "short"
const val RESET_NONE = "none"

/**
 * Uses of an item. [reset]: "long", "short" or "none" (never by itself). [regain]: what that rest gives back, dice or a
 * number; null for all of them. With [max] 0 the player has said the item has no charges.
 */
@Serializable
data class ItemCharges(val max: Int, val reset: String = RESET_LONG, val regain: String? = null) {
    /** "regains 1d6 + 1 on a long rest" */
    val resetText: String get() = if (reset == RESET_NONE) "does not recharge by itself"
        else "regains ${regain ?: "all"} on a ${if (reset == RESET_SHORT) "short or long" else "long"} rest"
}

private val MAX_CHARGES = Regex("""(?<![+d] ?)\b(\d+) charges\b""", RegexOption.IGNORE_CASE)
private val REGAIN = Regex("""regains? (all|\d+d\d+(?:\s*[+\u2212-]\s*\d+)?|\d+)(?: of (?:its|the))?(?: expended| lost| spent)?(?: charges?)?[^.]*?\b(dawn|dusk|sunset|midnight|Long Rest|Short Rest|day|daily)""", RegexOption.IGNORE_CASE)
private val ONCE = Regex("""(?:can't|cannot|can’t|can not)[^.]*?\bagain\b[^.]*?until[^.]*?\b(dawn|dusk|sunset|midnight|Long Rest|Short Rest|Short or Long Rest)""", RegexOption.IGNORE_CASE)

private fun resetOf(word: String) = if (word.contains("short", ignoreCase = true)) RESET_SHORT else RESET_LONG

/** Charges of an item in the rules: its own `charges`, or read from its text ("has 7 charges ... regains 1d6 + 1 ... daily at dawn"). */
fun Equipment.chargesInfo(): ItemCharges? {
    charges?.let { return it.takeIf { c -> c.max > 0 } }
    if (rarity == null) return null // ordinary gear: "until the next dawn" there is something else
    MAX_CHARGES.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..100 }?.let { max ->
        val r = REGAIN.find(text) ?: return ItemCharges(max, RESET_NONE)
        return ItemCharges(max, resetOf(r.groupValues[2]), r.groupValues[1].takeIf { !it.equals("all", ignoreCase = true) })
    }
    return ONCE.find(text)?.let { ItemCharges(1, resetOf(it.groupValues[1])) }
}

/** Charges of a carried item: set by the player, else from the rules. Null when it has none. */
fun Rules.chargesOf(i: Item): ItemCharges? = (i.charges ?: item(i)?.chargesInfo())?.takeIf { it.max > 0 }
fun Rules.chargesLeft(i: Item): Int = (chargesOf(i)?.max ?: 0).let { (it - i.chargesUsed).coerceIn(0, it) }

/** Spend [n] charges, or give them back with a negative number. */
fun Character.spendCharges(rules: Rules, id: String, n: Int = 1): Character =
    patchItem(id) { i -> i.copy(chargesUsed = (i.chargesUsed + n).coerceIn(0, rules.chargesOf(i)?.max ?: 0)) }

/** Items that get charges back on a [rest], with how many are spent. */
fun Character.rechargeable(rules: Rules, rest: String): List<Item> = inventory.filter { i ->
    val c = rules.chargesOf(i)
    c != null && i.chargesUsed > 0 && (c.reset == RESET_SHORT || (c.reset == RESET_LONG && rest == RESET_LONG))
}

/** Items that regain a number of charges that has to be rolled: the rest dialog asks for them. */
fun Character.chargeRolls(rules: Rules, rest: String): List<Pair<Item, String>> =
    rechargeable(rules, rest).mapNotNull { i -> rules.chargesOf(i)?.regain?.takeIf { "d" in it.lowercase() }?.let { i to it } }

/** A [rest] gives back every charge that needs no roll. */
fun Character.rechargeItems(rules: Rules, rest: String): Character {
    val rolls = chargeRolls(rules, rest).map { it.first.id }.toSet()
    return rechargeable(rules, rest).filter { it.id !in rolls }.fold(this) { c, i ->
        c.spendCharges(rules, i.id, -(rules.chargesOf(i)?.regain?.trim()?.toIntOrNull() ?: i.chargesUsed))
    }
}

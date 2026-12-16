package app.spellbook.core

import kotlinx.serialization.Serializable

// Material components of spells. A component without a price needs a component pouch or a spellcasting focus; one with a
// price has to be in the inventory, and is used up when the spell says it consumes it.

/**
 * A component with a price: [count] of [what], each worth at least [gp]. [sum]: an amount of something (dust, incense)
 * instead of an object, so several smaller portions add up. [consumed]: the casting uses it up. [perTarget]: one for
 * every target. [also]: other things that will do ("bones" for "marked sticks").
 */
@Serializable
data class Material(
    val what: String,
    val gp: Double,
    val count: Int = 1,
    val consumed: Boolean = false,
    val sum: Boolean = false,
    val perTarget: Boolean = false,
    val also: List<String> = emptyList(),
)

private val PRICE = Regex("""(\d[\d,]*)\s*\+?\s*(PP|GP|EP|SP|CP)\b(\s+worth of)?""", RegexOption.IGNORE_CASE)
private val COIN_GP = mapOf("PP" to 10.0, "GP" to 1.0, "EP" to 0.5, "SP" to 0.1, "CP" to 0.01)
private val COUNT_WORDS = mapOf("one" to 1, "a pair of" to 2, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6)
/** Things you have an amount of, not a piece. */
private val AMOUNT = Regex("""\b(dust|powder|powdered|incense|inks?|oils?|salt|diamonds|gemstones|tokens)\b""", RegexOption.IGNORE_CASE)

private val Spell.materialText: String? get() = Regex("""\bM\b\s*(?:\((.*)\))?\s*$""", RegexOption.DOT_MATCHES_ALL).find(components)?.let { it.groupValues[1].trim() }

/** The spell has a Material component. */
val Spell.needsMaterial: Boolean get() = materialText != null || materials.isNotEmpty()

/** "a diamond", "the powder of a crushed black pearl" without the words that say nothing. */
private fun String.bare(): String = trim().trim(',', ';').replace(Regex("""^(?:and|or|a|an|the|one|some|for each of the spell's targets|which the spell consumes|burning|rare|specially marked|a pinch of|a flask of|pinch of|flask of)\b[\s,]*""", RegexOption.IGNORE_CASE), "")

internal fun isAmount(what: String): Boolean = AMOUNT.containsMatchIn(what)

private fun String.bareAll(): String { var s = this; while (true) { val n = s.bare(); if (n == s) return s; s = n } }

/**
 * Components with a price: the spell's own `materials`, or read from its `components` text: "a diamond worth 300+ GP,
 * which the spell consumes". Every price in the text gives one entry.
 */
val Spell.pricedMaterials: List<Material> get() {
    if (materials.isNotEmpty()) return materials
    val text = materialText ?: return emptyList()
    val prices = PRICE.findAll(text).toList()
    val out = mutableListOf<Material>()
    var from = 0
    prices.forEachIndexed { i, m ->
        val end = prices.getOrNull(i + 1)?.range?.first ?: text.length
        val before = text.substring(from, m.range.first).replace(Regex("""\s*(?:,\s*)?(?:that is |constructed from rare materials )?worth(?: at least)?\s*$""", RegexOption.IGNORE_CASE), "")
        val tail = text.substring(m.range.last + 1, end)
        // "25 gp worth of powdered silver", "one 150+ GP black onyx stone": the thing comes after its price
        val after = before.bareAll().isEmpty()
        val named = if (after) tail.substringBefore(" for each").substringBefore(",") else before
        val phrase = named.substringAfterLast("consumes,").substringAfterLast(" each, and ").let { if (i > 0) it.substringAfterLast(", and ").substringAfterLast("GP and ") else it }
        val countWord = COUNT_WORDS.entries.find { (w, _) -> Regex("""(^|\s|,)$w\b""", RegexOption.IGNORE_CASE).containsMatchIn(phrase) }
        val count = if (Regex("""^\s*each\b""").containsMatchIn(tail)) countWord?.value ?: 1 else 1
        val what = phrase.bareAll().removePrefix("pair of ").let { p -> if (count > 1) COUNT_WORDS.keys.fold(p) { a, w -> a.replace(Regex("^$w ", RegexOption.IGNORE_CASE), "") } else p }
            .removePrefix("that is ").removeSuffix(" and").replace(Regex("\\s*\u2014.*$"), "").trim().trim(',')
        // "..., which the spell consumes" belongs to this price; "all of which" to every one
        val consumed = Regex("consumes").containsMatchIn(tail) || Regex("all of which the spell consumes").containsMatchIn(text)
        val alternatives = if (Regex("\\bor\\b").containsMatchIn(what)) what.split(Regex(",\\s*(?:or\\s+)?|\\s+or\\s+")).map { it.bareAll() }.filter { it.isNotEmpty() } else emptyList()
        val rest = if (tail.contains("either ") || tail.contains("such as ")) tail.substringAfter("either ").substringAfter("such as ").split(Regex(",\\s*(?:or\\s+)?|\\s+or\\s+")).map { it.bareAll().substringBefore(" for ") }.filter { it.isNotEmpty() } else emptyList()
        out += Material(what, m.groupValues[1].replace(",", "").toDouble() * COIN_GP.getValue(m.groupValues[2].uppercase()), count, consumed,
            sum = count == 1 && AMOUNT.containsMatchIn(what), perTarget = Regex("for each").containsMatchIn(text), also = (alternatives + rest).distinct() - what)
        from = m.range.last + 1
    }
    return out
}

// ---- Matching with the inventory ----

private val FOCUS_NAMES = setOf("component pouch", "crystal", "orb", "rod", "staff", "wand", "amulet", "emblem", "reliquary", "holy symbol", "arcane focus", "druidic focus",
    "sprig of mistletoe", "wooden staff", "yew wand")
private val HOLY_NAMES = setOf("amulet", "emblem", "reliquary", "holy symbol")

/** The item can stand in for components without a price: a component pouch or any spellcasting focus. */
fun Rules.isFocus(i: Item): Boolean {
    if (i.focus) return true
    val n = i.name.lowercase()
    val ref = item(i)
    return n in FOCUS_NAMES || "component pouch" in n || "holy symbol" in n || ref?.focus == true ||
        (ref != null && (Regex("spellcasting focus", RegexOption.IGNORE_CASE).containsMatchIn(ref.category) ||
            Regex("(as an?|as your) (arcane|druidic|spellcasting) focus|the holy symbol", RegexOption.IGNORE_CASE).containsMatchIn(ref.text) ||
            // Magic staffs, rods and wands
            (ref.rarity != null && Regex("^(staff|rod|wand)\\b", RegexOption.IGNORE_CASE).containsMatchIn(ref.category))))
}

/** What one of this item is worth in gp: typed in by the player, else the price in the rules. Null when unknown. */
fun Rules.worth(i: Item): Double? = i.value ?: item(i)?.costGp

/** Words that only describe, so they don't make an item a match on their own. */
private val WEAK = setOf("a", "an", "the", "of", "and", "or", "with", "in", "inside", "on", "it", "that", "which", "you", "yourself", "target", "for", "made", "from", "same", "materials", "set", "piece", "special",
    "black", "white", "red", "blue", "green", "crushed", "small", "miniature", "tiny", "rare", "jeweled", "encrusted", "gem-encrusted", "gilded", "bloody", "metal", "forked", "silver", "gold", "platinum", "glass",
    "attuned", "plane", "existence", "image", "engraved", "burning", "pickled", "pinch", "flask", "platinum-inlaid", "gold-inlaid", "feather", "tuft", "fur", "fish", "tail", "marked", "specially", "other", "divinatory",
    "ivory", "mushroom", "worth", "large", "enough", "hold", "creature", "being", "cloned", "sealable", "feet", "constructed", "proficiency", "proficient", "have", "such")

private fun words(s: String): Set<String> = Regex("[a-z][a-z'-]*").findAll(s.lowercase()).map { it.value.removeSuffix("'s").let { w -> if (w.length > 4 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w } }.toSet()
private val POWDER = setOf("dust", "powder", "powdered")

/** [i] is this kind of thing, whatever it is worth. */
fun Rules.isKindOf(m: Material, i: Item): Boolean {
    val ref = item(i)
    return (listOf(m.what) + m.also).any { text ->
        val t = text.lowercase()
        when {
            "holy symbol" in t -> i.name.lowercase() in HOLY_NAMES || "holy symbol" in i.name.lowercase() || Regex("holy symbol", RegexOption.IGNORE_CASE).containsMatchIn(ref?.text ?: "")
            Regex("\\bweapon\\b").containsMatchIn(t) -> ref?.isWeapon == true && (!t.startsWith("melee weapon") || !ref.isRanged)
            t == "jewel" || t == "gem" -> Regex("gemstone", RegexOption.IGNORE_CASE).containsMatchIn(ref?.category ?: "") || words(t).any { it in words(i.name) }
            else -> {
                val want = words(t)
                val have = words(i.name)
                val powder = want.any { it in POWDER }
                // Diamond dust isn't a diamond, and the other way round
                if (powder != have.any { it in POWDER }) false
                else {
                    val strong = want - WEAK - POWDER
                    val key = strong.ifEmpty { want - POWDER }
                    key.any { it in have }
                }
            }
        }
    }
}

/** One requirement and how the inventory meets it: [use] holds item id to how many of it; null when something is missing. */
data class MaterialCheck(val material: Material, val use: Map<String, Int>?)

/** How a spell's components are met. */
data class ComponentCheck(
    /** Needs a pouch or focus and there is none. */
    val noFocus: Boolean,
    /** The pouch or focus used, or null. */
    val focus: String?,
    val priced: List<MaterialCheck>,
) {
    val missing: List<Material> get() = priced.filter { it.use == null }.map { it.material }
    val ok: Boolean get() = !noFocus && missing.isEmpty()
}

/**
 * Checks the components of [s]. [targets]: how many targets for materials needed per target. [picked]: an item the
 * player chose for a material (by its index) because the app didn't recognise it.
 */
fun SheetInfo.checkComponents(s: Spell, targets: Int = 1, picked: Map<Int, String> = emptyMap()): ComponentCheck {
    if (!s.needsMaterial) return ComponentCheck(false, null, emptyList())
    val priced = s.pricedMaterials
    val taken = HashMap<String, Int>()
    val checks = priced.mapIndexed { index, m ->
        val need = m.count * (if (m.perTarget) maxOf(1, targets) else 1)
        fun left(i: Item) = i.qty - (taken[i.id] ?: 0)
        val fits = char.inventory.filter { i -> left(i) > 0 && (if (picked[index] != null) i.id == picked[index] else rules.isKindOf(m, i)) }
        val use = LinkedHashMap<String, Int>()
        if (m.sum) {
            var gp = m.gp * need
            // The smallest portions first, so a big one isn't broken up needlessly
            for ((i, w) in fits.mapNotNull { i -> rules.worth(i)?.takeIf { it > 0 }?.let { i to it } }.sortedBy { it.second }) {
                if (gp <= 0.0001) break
                val n = minOf(left(i), Math.ceil(gp / w - 0.0001).toInt())
                use[i.id] = n
                gp -= n * w
            }
            if (gp > 0.0001) use.clear()
        } else {
            var n = need
            // The cheapest that is good enough. A magic item without a price counts as valuable.
            for ((i, _) in fits.mapNotNull { i -> (rules.worth(i) ?: if (rules.item(i)?.rarity != null || picked[index] != null) Double.MAX_VALUE else null)?.let { i to it } }
                .filter { it.second + 0.0001 >= m.gp }.sortedBy { it.second }) {
                if (n == 0) break
                val k = minOf(left(i), n)
                use[i.id] = k
                n -= k
            }
            if (n > 0) use.clear()
        }
        for ((id, n) in use) taken[id] = (taken[id] ?: 0) + n
        MaterialCheck(m, use.takeIf { it.isNotEmpty() })
    }
    val focus = char.inventory.firstOrNull(rules::isFocus)?.name
    return ComponentCheck(noFocus = priced.isEmpty() && focus == null, focus = focus.takeIf { priced.isEmpty() }, priced = checks)
}

/** Takes the consumed materials of [check] out of the inventory. */
fun Character.useMaterials(check: ComponentCheck): Character {
    val use = check.priced.filter { it.material.consumed && it.use != null }.flatMap { it.use!!.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
    if (use.isEmpty()) return this
    return copy(inventory = inventory.mapNotNull { i -> use[i.id]?.let { n -> if (i.qty > n) i.copy(qty = i.qty - n) else null } ?: i.takeIf { it.id !in use } })
}

/** Name for a material when it goes in the inventory: "Diamond". */
val Material.itemName: String get() = what.replace(Regex(",? (?:that|which|worth|of yourself|of the target)\\b.*$"), "").trim().replaceFirstChar { it.uppercase() }

/** The item to add for [m], for [targets] targets. */
fun Material.asItem(id: String, targets: Int = 1): Item = Item(id, itemName, qty = count * (if (perTarget) maxOf(1, targets) else 1), value = gp)
fun Material.totalGp(targets: Int = 1): Double = gp * count * (if (perTarget) maxOf(1, targets) else 1)

/** "a diamond worth 300+ GP, used up" in short: "Diamond (300+ GP)". */
val Material.label: String get() = "${if (count > 1) "$count × " else ""}${what.replaceFirstChar { it.uppercase() }} (${fmtNum(gp)}+ GP${if (count > 1) " each" else ""})"

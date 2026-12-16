package app.spellbook.core

import kotlinx.serialization.Serializable

/**
 * One thing in a starting equipment option. With [choices] the player picks one of them instead of [name]
 * ("Gaming Set"). [note] is extra information from the rules ("arcane focus").
 */
@Serializable
data class StartItem(val name: String, val qty: Int = 1, val choices: List<String> = emptyList(), val note: String? = null)

/** Option A or B of a class or background: items and gold. */
@Serializable
data class StartOption(val label: String, val items: List<StartItem>, val gp: Int) {
    /** "2 Dagger, Robe, 8 GP" */
    val summary: String get() = (items.map { i -> (if (i.qty > 1) "${i.qty} × " else "") + i.name + (i.note?.let { " ($it)" } ?: "") } +
        listOfNotNull(if (gp > 0) "$gp GP" else null)).joinToString(", ")
}

private val HOLY_SYMBOLS = listOf("Amulet", "Emblem", "Reliquary")

/** Items of a kind the rules only name as a group. */
private fun Rules.kind(name: String): List<String> = when (name) {
    "Artisan's Tools" -> items.filter { it.category == "Artisan's tools" }.map { it.name }
    "Musical Instrument" -> items.filter { it.category == "Instrument" }.map { it.name }
    "Gaming Set" -> items.filter { it.category == "Gaming set" }.map { it.name }
    "Artisan's Tools or Musical Instrument" -> kind("Artisan's Tools") + kind("Musical Instrument")
    "Holy Symbol" -> HOLY_SYMBOLS.filter { item(it) != null }
    else -> emptyList()
}

/** The item called [name], also when that is a plural: "Pouches" is 2 of "Pouch". */
private fun Rules.singular(name: String): String =
    listOf(name, name.removeSuffix("s"), name.removeSuffix("es")).firstNotNullOfOrNull { item(it) }?.name ?: name

private fun Rules.startItem(text: String): StartItem {
    val (count, rest) = Regex("^(\\d+) (.+)$").find(text)?.destructured?.let { (n, r) -> n.toInt() to r } ?: (1 to text)
    // "Artisan's Tools or Musical Instrument chosen for the tool proficiency above"
    val name = rest.substringBefore(" (").substringBefore(" of your choice").substringBefore(" chosen for").trim()
    val inside = rest.substringAfter(" (", "").removeSuffix(")").trim()
    // "Arcane Focus (crystal)", "Druidic Focus (Quarterstaff)": the thing inside is the item
    if (name.endsWith(" Focus")) item(inside)?.let { return StartItem(it.name, count, note = name.lowercase()) }
    // "Oil (3 flasks)" is three of them; "(same as above)" and "(any)" say nothing the player needs here
    val units = Regex("^(\\d+) \\w+$").find(inside)?.groupValues?.get(1)?.toInt()
    val note = inside.takeIf { units == null && it.isNotEmpty() && it != "same as above" && it != "any" }
    return kind(name).let { if (it.isEmpty()) StartItem(singular(name), units ?: count, note = note) else StartItem(name, units ?: count, it, note) }
}

/**
 * Reads an `equipment` text of a class or background: "Choose A or B: (A) Spear, 20 Arrows, Oil (3 flasks), 14 GP; or (B) 50 GP".
 * Empty when there is none.
 */
fun Rules.startOptions(text: String?): List<StartOption> {
    val parts = Regex("\\(([A-Z])\\) (.*?)(?=;? (?:or )?\\([A-Z]\\) |$)").findAll(text ?: return emptyList())
    return parts.map { m ->
        val (label, body) = m.destructured
        val things = body.trim().trimEnd(';').split(Regex(",\\s+(?![^(]*\\))")).map { it.removePrefix("and ").trim() }.filter { it.isNotEmpty() }
        val gold = things.mapNotNull { Regex("^(\\d+) GP$").find(it)?.groupValues?.get(1)?.toInt() }
        StartOption(label, things.filterNot { Regex("^\\d+ GP$").matches(it) }.map { startItem(it) }, gold.sum())
    }.toList()
}

/**
 * Puts the chosen [options] in the inventory and the purse. [picks]: what was chosen for an item with choices, by
 * option index and item index. Armour and shields the class is trained with are put on; things you get twice are counted together.
 */
fun Character.withStartingEquipment(rules: Rules, options: List<StartOption>, picks: Map<Pair<Int, Int>, String>, newId: () -> String): Character {
    val got = LinkedHashMap<String, Int>()
    options.forEachIndexed { o, option ->
        option.items.forEachIndexed { i, item ->
            val name = if (item.choices.isEmpty()) item.name else picks[o to i] ?: item.name
            got[name] = (got[name] ?: 0) + item.qty
        }
    }
    val trained = rules.classes[cls]?.armor.orEmpty()
    val items = got.map { (name, n) ->
        val ref = rules.item(name)
        Item(newId(), name, n, ref?.weight ?: 0.0, equipped = ref?.armorType != null && ref.armorType in trained,
            focus = options.any { o -> o.items.any { it.name == name && it.note?.endsWith(" focus") == true } })
    }
    return copy(inventory = inventory + items, currency = currency.add(Coin.GP, options.sumOf { it.gp }))
}

/** Every item with choices has been chosen. */
fun startPicksDone(options: List<StartOption>, picks: Map<Pair<Int, Int>, String>): Boolean =
    options.withIndex().all { (o, option) -> option.items.withIndex().all { (i, item) -> item.choices.isEmpty() || picks[o to i] in item.choices } }

package app.spellbook.core

/** A feature, trait or feat as shown on the Abilities tab. [src] is where it comes from (race, class, subclass, "Feat"). */
data class SheetFeature(val name: String, val text: String?, val uses: String?, val action: String?, val src: String)

data class CopyCost(val hours: Double, val gp: Double)

/** Derived values for the character sheet. Nothing here is stored on the character. */
class SheetInfo(val rules: Rules, val char: Character) {
    val cls: ClassDef = rules.classOf(char) ?: error("Unknown class ${char.cls}")
    val all = rules.spellsFor(cls)
    val race: Race? = rules.race(char.race)
    val subclass: Subclass? = char.subclass?.let { cls.subclasses[it] }
    val slots: List<Int> = cls.slots[char.level] ?: emptyList()
    /** Spent slots per slot level, same length as [slots]. */
    val spent: List<Int> = slots.indices.map { char.slotsUsed.getOrElse(it) { 0 } }
    fun left(j: Int): Int = slots[j] - spent[j]
    val preparedLimit: Int = cls.prepared?.get(char.level) ?: 0

    val pb = proficiency(char.level)
    val spellMod = mod(char.ability(cls.spellAbility))
    val armourClass = 10 + mod(char.ability("dex"))
    val initiative = mod(char.ability("dex"))
    val saveDc = 8 + pb + spellMod
    val spellAttack = pb + spellMod
    val canLevelUp = char.level < cls.maxLevel

    fun saveProficient(k: String) = k in cls.saveProficiencies
    fun saveBonus(k: String) = mod(char.ability(k)) + if (saveProficient(k)) pb else 0

    /** 0 none, 1 proficient, 2 expertise. */
    fun skillRank(name: String) = when (name) { in char.expertise -> 2; in char.skills -> 1; else -> 0 }
    fun skillBonus(s: Skill) = mod(char.ability(s.ability)) + pb * skillRank(s.name)

    private fun <T> upTo(src: Map<Int, List<T>>): List<T> = src.entries.sortedBy { it.key }.filter { it.key <= char.level }.flatMap { it.value }

    val features: List<SheetFeature> =
        (race?.traits ?: emptyList()).map { SheetFeature(it.name, it.text, it.uses, it.action, char.race) } +
            upTo(cls.features).map { SheetFeature(it.name, it.text, it.uses, it.action, cls.name) } +
            (subclass?.let { s -> upTo(s.features).map { SheetFeature(it.name, it.text, it.uses, it.action, s.name) } } ?: emptyList()) +
            char.feats.map { SheetFeature(it, rules.feat(it)?.text, null, null, "Feat") }

    fun spell(name: String): Spell? = all.find { it.name == name }

    /** Cantrips and prepared spells, the ones on the Spells tab. */
    val known: List<Spell> = (char.cantrips + char.prepared).mapNotNull(::spell)
    val spellbookSpells: List<Spell> = char.spellbook.mapNotNull(::spell)

    /** Spells that can be copied into the spellbook (up to the highest slot level). */
    val learnable: List<Spell> = all.filter { it.level in 1..slots.size && it.name !in char.spellbook }

    /** Copying costs 2 hours and 50 gp per spell level, halved for a school covered by a subclass `grant` (Evocation Savant). */
    fun copyCost(s: Spell): CopyCost {
        val halved = subclass != null && upTo(subclass.features).any { it.grant?.school == s.school }
        val div = if (halved) 2.0 else 1.0
        return CopyCost(hours = 2.0 * s.level / div, gp = 50.0 * s.level / div)
    }

    /** Slot levels the spell can be cast with right now. */
    fun castLevels(s: Spell): List<Int> = slots.indices.map { it + 1 }.filter { it >= s.level && left(it - 1) > 0 }

    /** Lowest slot level with a slot left, or 1. */
    fun defaultCastLevel(s: Spell): Int = castLevels(s).firstOrNull() ?: 1

    // Arcane Recovery: combined slot level <= ceil(level / 2), no slot above 5th.
    val recoveryBudget: Int = (char.level + 1) / 2
    val arcaneRecoveryUsed: Boolean = char.featureUses["arcaneRecovery"] == true
    val anySpent: Boolean = spent.any { it > 0 }
}

fun recoveryTotal(arc: List<Int>): Int = arc.withIndex().sumOf { (j, n) -> n * (j + 1) }

fun canRecover(arc: List<Int>, j: Int, spent: List<Int>, budget: Int): Boolean =
    j + 1 <= 5 && arc[j] < spent[j] && recoveryTotal(arc) + j + 1 <= budget

// Character changes from the sheet. Each returns the new character; the app saves it.

fun Character.adjustHp(n: Int): Character = copy(hp = hp.copy(current = (hp.current + n).coerceIn(0, hp.max)))

fun Character.longRest(): Character = copy(hp = hp.copy(current = hp.max), slotsUsed = emptyList(), featureUses = emptyMap())

/** Spend a slot of [slotLevel] for a levelled spell, unless cast as a ritual. Cantrips cost nothing. */
fun Character.cast(info: SheetInfo, s: Spell, slotLevel: Int, ritual: Boolean): Character {
    if (s.level == 0 || ritual) return this
    val u = info.spent.toMutableList()
    u[slotLevel - 1]++
    return copy(slotsUsed = u)
}

/** The Use/Undo buttons next to a slot row: [delta] is +1 (use) or -1 (undo). */
fun Character.adjustSlot(info: SheetInfo, j: Int, delta: Int): Character {
    val u = info.spent.toMutableList()
    u[j] = (u[j] + delta).coerceIn(0, info.slots[j])
    return copy(slotsUsed = u)
}

fun Character.recover(info: SheetInfo, arc: List<Int>): Character = copy(
    slotsUsed = info.spent.mapIndexed { j, n -> n - arc.getOrElse(j) { 0 } },
    featureUses = featureUses + ("arcaneRecovery" to true),
)

fun Character.learn(spell: String): Character = copy(spellbook = spellbook + spell)

// Inventory

fun Character.addItem(id: String, name: String, qty: Int, weight: Double): Character =
    copy(inventory = inventory + Item(id = id, name = name.trim(), qty = maxOf(1, qty), weight = weight, equipped = false))

fun Character.patchItem(id: String, f: (Item) -> Item): Character = copy(inventory = inventory.map { if (it.id == id) f(it) else it })

fun Character.removeItem(id: String): Character = copy(inventory = inventory.filter { it.id != id })

fun Character.totalWeightLb(): Double = itemsWeightLb(inventory) + coinWeightLb(currency)

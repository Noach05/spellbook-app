package app.spellbook.core

/**
 * A feature, trait or feat as shown on the Abilities tab. [src] is where it comes from (race, class, subclass, "Feat").
 * [limit] "short"/"long" with [max] uses: tracked in `featureCounts[name]`, reset by that rest.
 */
data class SheetFeature(
    val name: String,
    val text: String?,
    val uses: String?,
    val action: String?,
    val src: String,
    val limit: String? = null,
    val max: Int = 0,
)

/** How a spell picked by a spellChoice can be cast without a slot. */
data class FreeCast(val featureName: String, val mode: String) {
    val label: String get() = when (mode) { "atWill" -> "Mastery"; "shortRest" -> "Signature"; else -> featureName }
    /** Key in `featureUses` once used. Short-rest casts use "free:", long-rest casts "freeLong:". */
    fun key(spell: String) = (if (mode == "longRest") "freeLong:" else "free:") + spell
}

/** A spell choice and the feature or feat it comes from. */
data class SpellChoiceSource(val name: String, val text: String?, val spellChoice: SpellChoice)

data class CopyCost(val hours: Double, val gp: Double)

/** Derived values for the character sheet. Nothing here is stored on the character. */
class SheetInfo(val rules: Rules, val char: Character) {
    val cls: ClassDef = rules.classOf(char) ?: error("Unknown class ${char.cls}")
    val all = rules.spellsFor(cls)
    val race: Race? = rules.race(char.race)
    val subclass: Subclass? = char.subclass?.let { cls.subclasses[it] }
    /** Chosen lineage (Elven Lineage), or null. */
    val lineage: Lineage? = race?.lineage(char.lineage)
    /** The race has a lineage choice but none was made (characters from before lineages existed). */
    val needsLineage: Boolean = race?.lineageTrait != null && lineage == null
    val lineageSpells: List<String> = lineage?.spellsAt(char.level) ?: emptyList()
    val speed: Int = lineage?.speed ?: race?.speed ?: 30
    val slots: List<Int> = cls.slots[char.level] ?: emptyList()
    /** Spent slots per slot level, same length as [slots]. */
    val spent: List<Int> = slots.indices.map { char.slotsUsed.getOrElse(it) { 0 } }
    fun left(j: Int): Int = slots[j] - spent[j]
    val preparedLimit: Int = cls.prepared?.get(char.level) ?: 0

    /** Feats the character has, as rules records (unknown names are skipped). */
    val feats: List<Feat> = char.feats.mapNotNull(rules::feat)

    val pb = proficiency(char.level)
    val spellMod = mod(char.ability(cls.spellAbility))
    /** Equipped items that match premade armour or shields by name. */
    val wornArmour: List<Equipment> = char.inventory.filter { it.equipped }.mapNotNull { rules.item(it.name) }
        .filter { it.armorBase != null || it.shieldBonus != null }
    /** Unarmoured 10 + DEX, or the equipped armour (DEX capped by its type), plus a shield. */
    val armourClass: Int = run {
        val dex = mod(char.ability("dex"))
        val body = wornArmour.firstOrNull { it.armorBase != null }
        val base = if (body == null) 10 + dex else body.armorBase!! + when (val m = body.dexMax ?: 99) { 0 -> 0; else -> minOf(dex, m) }
        base + (wornArmour.mapNotNull { it.shieldBonus }.maxOrNull() ?: 0)
    }
    /** Where the AC comes from, for the Stats tab. */
    val armourSource: String = wornArmour.joinToString(" + ") { it.name }.ifEmpty { "No armour" }
    /** DEX modifier, plus the proficiency bonus with Alert. */
    val initiative = mod(char.ability("dex")) + if (feats.any { it.initiativeBonus == "pb" }) pb else 0
    val saveDc = 8 + pb + spellMod
    val spellAttack = pb + spellMod
    val canLevelUp = char.level < cls.maxLevel

    fun saveProficient(k: String) = k in cls.saveProficiencies || k in char.saveProficiencies
    fun saveBonus(k: String) = mod(char.ability(k)) + if (saveProficient(k)) pb else 0

    /** 0 none, 1 proficient, 2 expertise. */
    fun skillRank(name: String) = when (name) { in char.expertise -> 2; in char.skills -> 1; else -> 0 }
    fun skillBonus(s: Skill) = mod(char.ability(s.ability)) + pb * skillRank(s.name)

    private fun <T> upTo(src: Map<Int, List<T>>): List<T> = src.entries.sortedBy { it.key }.filter { it.key <= char.level }.flatMap { it.value }

    private fun Feature.sheet(src: String) =
        SheetFeature(name, text, uses, action, src, limit, if (limit != null) useCount(count, pb) else 0)

    val features: List<SheetFeature> =
        (race?.traits ?: emptyList()).map { t ->
            val l = if (t.lineage != null) lineage else null
            if (l == null) t.sheet(char.race)
            else t.sheet(char.race).copy(
                name = "${t.name}: ${l.name}",
                text = listOf(l.text, l.spells.joinToString(" · ") { "${it.spell} (level ${it.level})" }, t.text ?: "")
                    .filter { it.isNotBlank() }.joinToString("\n"),
            )
        } +
            upTo(cls.features).map { it.sheet(cls.name) } +
            (subclass?.let { s -> upTo(s.features).map { it.sheet(s.name) } } ?: emptyList()) +
            char.feats.distinct().map { n ->
                val f = rules.feat(n)
                val times = char.feats.count { it == n }
                SheetFeature(if (times > 1) "$n ×$times" else n, f?.text, f?.uses, null, "Feat", f?.limit,
                    if (f?.limit != null) useCount(f.count, pb) else 0)
            }

    fun spell(name: String): Spell? = rules.spells.find { it.name == name }

    /** Class and subclass features gained so far (raw rules records). */
    val ownFeatures: List<Feature> = upTo(cls.features) + (subclass?.let { upTo(it.features) } ?: emptyList())

    /** All spell choices the character has: Spell Mastery, Signature Spells, Magic Initiate... */
    val spellChoices: List<SpellChoiceSource> =
        ownFeatures.mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } } +
            feats.mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } }

    /** Spells picked through [spellChoices]. They are always prepared. */
    val alwaysPrepared: List<String> = (spellChoices.flatMap { char.featureSpells[it.spellChoice.key] ?: emptyList() } + lineageSpells).distinct()

    /** Levelled spells that can be cast without a slot, and how. */
    val freeCasts: Map<String, FreeCast> = spellChoices.filter { it.spellChoice.free.isNotEmpty() }
        .flatMap { src -> (char.featureSpells[src.spellChoice.key] ?: emptyList()).map { it to FreeCast(src.name, src.spellChoice.free) } }
        .plus(lineageSpells.map { it to FreeCast(lineage!!.name, "longRest") })
        .filter { (n, _) -> (spell(n)?.level ?: 0) > 0 }
        .toMap()

    /** Free cast available now: at will, or not yet used since the matching rest. */
    fun canCastFree(s: Spell): Boolean = freeCasts[s.name]?.let { it.mode == "atWill" || char.featureUses[it.key(s.name)] != true } ?: false

    /** Cantrips, prepared and always-prepared spells: the ones on the Spells tab. */
    val known: List<Spell> = (char.cantrips + char.prepared + alwaysPrepared).distinct().mapNotNull(::spell)
        .sortedBy { it.level }

    /** Portent dice to roll after a long rest (0 if the character has no Portent). */
    val portentDice: Int = if (ownFeatures.any { it.action == "portent" }) ownFeatures.maxOf { it.dice } else 0

    /** School whose levelled spells refund a lower slot when cast with a slot (Expert Divination), or null. */
    val expertSchool: String? = ownFeatures.firstOrNull { it.action == "expertDivination" }?.school

    /** Spent uses of a limited feature. */
    fun usedCount(f: SheetFeature): Int = (char.featureCounts[f.baseName] ?: 0).coerceAtMost(f.max)
    fun usesLeft(f: SheetFeature): Int = f.max - usedCount(f)
    fun used(f: SheetFeature): Boolean = usesLeft(f) <= 0

    val spellbookSpells: List<Spell> = char.spellbook.mapNotNull { n -> all.find { it.name == n } }

    /** Ritual spells in the spellbook that are not prepared: castable only as rituals. Empty unless a feature has `ritualCasting: "spellbook"`. */
    val ritualOnly: List<Spell> =
        if (ownFeatures.none { it.ritualCasting == "spellbook" }) emptyList()
        else spellbookSpells.filter { it.ritual && it.level > 0 && known.none { k -> k.name == it.name } }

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

    /** Resourceful (Human): Heroic Inspiration after every long rest. */
    val inspirationOnLongRest: Boolean = race?.traits?.any { it.action == "heroicInspiration" } == true
}

/** Feature name without the "×2" suffix used for repeated feats. */
val SheetFeature.baseName: String get() = name.substringBefore(" ×")

fun recoveryTotal(arc: List<Int>): Int = arc.withIndex().sumOf { (j, n) -> n * (j + 1) }

fun canRecover(arc: List<Int>, j: Int, spent: List<Int>, budget: Int): Boolean =
    j + 1 <= 5 && arc[j] < spent[j] && recoveryTotal(arc) + j + 1 <= budget

// Character changes from the sheet. Each returns the new character; the app saves it.

fun Character.adjustHp(n: Int): Character = copy(hp = hp.copy(current = (hp.current + n).coerceIn(0, hp.max)))

/** Long rest: full HP, all slots and uses back, Portent cleared, Heroic Inspiration for Humans. */
fun Character.longRest(info: SheetInfo? = null): Character = copy(
    hp = hp.copy(current = hp.max), slotsUsed = emptyList(), featureUses = emptyMap(), featureCounts = emptyMap(),
    portent = emptyList(), heroicInspiration = heroicInspiration || info?.inspirationOnLongRest == true,
)

/**
 * Short rest: restores free Signature Spell casts and features with `limit: "short"`. Arcane Recovery is used
 * separately from the Abilities tab; hit dice are not tracked.
 */
fun Character.shortRest(info: SheetInfo): Character {
    val shortNames = info.features.filter { it.limit == "short" }.map { it.baseName }.toSet()
    return copy(
        featureUses = featureUses.filterKeys { !it.startsWith("free:") },
        featureCounts = featureCounts.filterKeys { it !in shortNames },
    )
}

/** Spend ([delta] = 1) or give back ([delta] = -1) one use of a limited feature. */
fun Character.spendUse(f: SheetFeature, delta: Int = 1): Character {
    val n = ((featureCounts[f.baseName] ?: 0) + delta).coerceIn(0, f.max)
    return copy(featureCounts = if (n == 0) featureCounts - f.baseName else featureCounts + (f.baseName to n))
}

fun Character.setInspiration(on: Boolean): Character = copy(heroicInspiration = on)

fun Character.setLineage(id: String): Character = copy(lineage = id)

/** Portent: roll [n] d20s after a long rest. */
fun Character.rollPortent(n: Int, rng: kotlin.random.Random = kotlin.random.Random.Default): Character =
    copy(portent = List(n) { rng.nextInt(1, 21) })

/** Portent rolled at the table: the player types the d20 results (1-20). */
fun Character.setPortent(rolls: List<Int>): Character = copy(portent = rolls.filter { it in 1..20 })

/** Use one Portent roll (removes the die at [index]). */
fun Character.usePortent(index: Int): Character = copy(portent = portent.filterIndexed { i, _ -> i != index })

/** Cast without a slot: Spell Mastery (at will), Signature Spells (per short rest), Magic Initiate (per long rest). */
fun Character.castFree(info: SheetInfo, s: Spell): Character {
    val fc = info.freeCasts[s.name] ?: return this
    return if (fc.mode == "atWill") this else copy(featureUses = featureUses + (fc.key(s.name) to true))
}

/** Spend a slot of [slotLevel] for a levelled spell, unless cast as a ritual. Cantrips cost nothing. */
fun Character.cast(info: SheetInfo, s: Spell, slotLevel: Int, ritual: Boolean): Character {
    if (s.level == 0 || ritual) return this
    val u = info.spent.toMutableList()
    u[slotLevel - 1]++
    // Expert Divination: casting a school spell with a level 2+ slot regains the highest spent slot below it (max 5th).
    if (info.expertSchool != null && s.school == info.expertSchool && slotLevel >= 2) {
        val j = (minOf(slotLevel - 1, 5) downTo 1).map { it - 1 }.firstOrNull { u[it] > 0 }
        if (j != null) u[j]--
    }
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

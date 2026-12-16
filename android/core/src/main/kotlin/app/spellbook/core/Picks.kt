package app.spellbook.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

// What classes let you pick from a list and change later (invocations, metamagic, maneuvers, fighting styles, Weapon
// Mastery), and features that bring uses, slots or points back.

/**
 * A feature lets you know this many options of a [type], by class level (only the levels where it changes). Counts of
 * the same type add up. [type] is the `type` in `options/options.json`, or "weapon" for Weapon Mastery. [only] limits the
 * names; for weapons it can be "melee".
 */
@Serializable
data class Picks(val type: String, val count: Map<Int, Int>, val only: List<String> = emptyList())

const val WEAPON_PICKS = "weapon"
private val PICK_LABELS = mapOf(
    WEAPON_PICKS to "Weapon Mastery", "invocation" to "Eldritch Invocations", "metamagic" to "Metamagic", "maneuver" to "Maneuvers",
    "fightingStyle" to "Fighting Style", "rune" to "Runes", "arcaneShot" to "Arcane Shots",
)
fun pickLabel(type: String): String = PICK_LABELS[type] ?: type.replaceFirstChar { it.uppercase() }

/** An option from `options/options.json`: what the list needs to know, and the [feature] you get. */
@Serializable
data class ClassOption(
    val type: String,
    val minLevel: Int = 1,
    /** Name of another option you need first (Thirsting Blade: Pact of the Blade). */
    val requires: String? = null,
    /** Only for these classes (ids); empty for all that can pick this type. */
    val classes: List<String> = emptyList(),
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
    val feature: Feature = Feature(""),
) : Sourced {
    val name: String get() = feature.name

    companion object {
        /** The option's own fields and those of its feature are in one JSON object. */
        fun from(o: JsonObject): ClassOption =
            Rules.json.decodeFromJsonElement<ClassOption>(JsonObject(o - "feature")).copy(feature = Rules.json.decodeFromJsonElement(o))
    }
}

/** What a weapon's mastery property does (`masteries/masteries.json`). */
@Serializable
data class Mastery(val name: String, val text: String)

/** One thing to pick, with what to show about it. */
data class PickOption(val name: String, val text: String, val book: String)

/** Everything of one [type] a character can have: [count] in total, of which [picked] are chosen. */
data class PickGroup(val type: String, val count: Int, val picked: List<String>, val options: List<PickOption>) {
    val label: String get() = pickLabel(type)
    val open: Int get() = maxOf(0, minOf(count, options.size) - picked.size)
    /** When the rules let you change them. */
    val changeNote: String get() = if (type == WEAPON_PICKS) "You can change these when you finish a long rest." else "You can change one when you gain a level."
}

/** The pick groups of [features] for a [level] [cls] that has [picks] so far. */
internal fun Rules.pickGroups(cls: ClassDef, level: Int, features: List<Feature>, picks: Map<String, List<String>>, proficient: (Equipment) -> Boolean): List<PickGroup> {
    val known = picks.values.flatten().toSet()
    return features.flatMap { it.picks }.groupBy { it.type }.map { (type, l) ->
        val only = l.flatMap { it.only }
        val found = if (type == WEAPON_PICKS) items.filter { it.mastery != null && it.rarity == null && proficient(it) && ("melee" !in only || !it.isRanged) }
            .map { w -> PickOption(w.name, "${w.mastery}: ${mastery(w.mastery)?.text ?: ""}", w.bookTag) }
        else options.filter { o -> o.type == type && o.minLevel <= level && (o.requires == null || o.requires in known) && (o.classes.isEmpty() || cls.id in o.classes) &&
            // With a limited list and an open one together everything is allowed
            (l.any { it.only.isEmpty() } || o.name in only) }.map { PickOption(it.name, it.feature.text ?: "", it.bookTag) }
        PickGroup(type, l.sumOf { it.count.atLevel(level) ?: 0 }, picks[type] ?: emptyList(), found.sortedBy { it.name })
    }.filter { it.count > 0 }
}

/** Replace all picks of one type (after a level or a long rest, as the feature says). */
fun Character.setPicks(type: String, names: List<String>): Character = copy(picks = picks + (type to names))

// ---- Amounts ----

/**
 * An amount in the rules data: numbers, "level", "pb" and ability keys (the modifier), with + * and / (rounded down):
 * "5*level", "level/2", "level+cha", "pb".
 */
fun amountOf(expr: String, pb: Int, level: Int, abilityMod: (String) -> Int): Int = expr.split("+").map { term ->
    val parts = Regex("[*/]?[^*/]+").findAll(term.trim()).map { it.value }.toList()
    parts.fold(1) { n, p ->
        val v: Int = when (val w = p.trimStart('*', '/').trim()) { "level" -> level; "pb" -> pb; in ABILITIES -> abilityMod(w); else -> w.toIntOrNull() ?: 1 }
        if (p.startsWith("/")) n.floorDiv(maxOf(1, v)) else n * v
    }
}.sum()
fun SheetInfo.amount(expr: String): Int = amountOf(expr, pb, char.level) { mod(ability(it)) }

// ---- Using a feature ----

private val POOL_UNITS = mapOf("Font of Magic" to "Sorcery Point", "Monk's Focus" to "Focus Point")
/** What one use is called: "Sorcery Points", or the name of the feature the uses are of. */
val SheetFeature.unit: String? get() = POOL_UNITS[useKey]?.let { it + "s" } ?: pool
/** What using it costs out of other features ("2 Focus Points"), or null. */
val SheetFeature.costText: String? get() = (listOfNotNull(pool?.let { it to cost }) + spends.toList())
    .joinToString(" and ") { (p, n) -> POOL_UNITS[p]?.let { "$n $it${if (n == 1) "" else "s"}" } ?: "$n use${if (n == 1) "" else "s"} of $p" }.ifEmpty { null }

/** Using the feature gives uses of [pool] back: [amount] (see [amount]), all when absent; with [upTo] until there are that many. */
@Serializable
data class Refill(val pool: String, val amount: String? = null, val upTo: Boolean = false)

/**
 * Spends one use (or [times]) of [f] and does what comes with it: its effect, temporary HP and refills, the slots of
 * Magical Cunning or the action of Action Surge.
 */
fun Character.useFeature(info: SheetInfo, f: SheetFeature, times: Int = 1): Character {
    if (f.action == "magicalCunning") return magicalCunning(info, f)
    var c = if (f.max > 0) spendUse(f, times) else this
    if (f.action == "actionSurge") c = c.copy(turn = c.turn.copy(extra = c.turn.extra + 1))
    for ((name, n) in f.spends) info.features.find { it.baseName == name }?.let { p -> c = c.spendUse(p, n) }
    if (f.gainSlot in 1..info.slots.size && info.spent[f.gainSlot - 1] > 0) c = c.adjustSlot(info, f.gainSlot - 1, -1)
    f.effect?.let { info.rules.effect(it) }?.let { c = c.addEffect(it) }
    f.tempHp?.let { c = c.gainTempHp(maxOf(1, info.amount(it))) }
    val r = f.refill ?: return c
    val pool = info.features.find { it.baseName == r.pool } ?: return c
    val used = info.usedCount(pool)
    val back = r.amount?.let { info.amount(it) } ?: pool.max
    val now = (if (r.upTo) minOf(used, pool.max - back) else used - back).coerceIn(0, pool.max)
    return c.copy(featureCounts = if (now == 0) c.featureCounts - r.pool else c.featureCounts + (r.pool to now))
}

/** Uses an option of the Battle tab: its part of the turn, its effect and its limited use. */
fun Character.useOption(info: SheetInfo, o: BattleOption): Character {
    val c = if (o.anytime) this else use(o.economy)
    val n = o.feature?.let { c.useFeature(info, it) } ?: c
    return o.effect?.let(info.rules::effect)?.let { n.addEffect(it) } ?: n
}

/** A feature out of a pool (Channel Divinity) used in battle: also the action or Bonus Action it takes. A Reaction is left to the player. */
fun Character.usePoolOption(info: SheetInfo, f: SheetFeature): Character {
    val c = useFeature(info, f)
    return when (featureEconomy(f.text)) { Economy.ACTION -> if (info.canAction) c.useAction() else c; Economy.BONUS -> c.useBonus(); else -> c }
}

/** Marks a part of the turn as used. */
fun Character.use(e: Economy): Character = when (e) { Economy.ACTION -> useAction(); Economy.BONUS -> useBonus(); Economy.REACTION -> useReaction() }

/** The feature a rest prompt is about, to use it there. */
fun SheetInfo.promptFeature(name: String): SheetFeature? = features.find { it.baseName == name || it.baseName.startsWith("$name: ") }
/** The feature with options a rest prompt lets you pick again, or null. */
fun SheetInfo.promptOptions(name: String): Feature? = allFeatures.find { it.name == name && it.options != null }
/** The feature that gives spell slots back after a short rest (Arcane Recovery, Natural Recovery). */
val SheetInfo.recoveryName: String get() = ownFeatures.find { it.action == "arcaneRecovery" }?.name ?: "Arcane Recovery"
/** What to say about prepared spells after a long rest, or null when there is nothing to change. */
val SheetInfo.preparePrompt: String? get() = when {
    preparedLimit == 0 -> null
    char.prepared.size < preparedLimit -> "You can prepare ${preparedLimit - char.prepared.size} more."
    cls.prepareWhen == "longRest" -> "You can change your prepared spells now."
    cls.prepareWhen == "one" -> "You can change one prepared spell for another now."
    else -> null
}
/** When this class can change its prepared spells, for the Prepare dialog; null when that is every long rest. */
val SheetInfo.prepareNote: String? get() = when (cls.prepareWhen) {
    "level" -> "You can change one prepared spell when you gain a level."
    "one" -> "You can change one prepared spell when you finish a long rest."
    else -> null
}
/** Feats that can be gained outside a level: Dark Gifts, and Origin feats with Lessons of the First Ones. */
val SheetInfo.gainableFeats: List<Feat> get() = rules.feats.filter { f ->
    (f.category == DARK_GIFT || f.origin && ownFeatures.any { it.action == "originFeat" }) && (f.name !in char.feats || f.repeatable && f.origin) }

/** The feature that can be spent to get a use of [f] back. */
fun SheetInfo.restorePool(f: SheetFeature): SheetFeature? = f.restorePool?.let { n -> features.find { it.baseName == n } }

/** Get a use of [f] back for uses of another feature (Intimidating Presence: a Rage). */
fun Character.restoreWithPool(info: SheetInfo, f: SheetFeature): Character {
    val pool = info.restorePool(f) ?: return this
    return if (info.usedCount(f) == 0 || info.usesLeft(pool) < f.restoreCost) this else spendUse(f, -1).spendUse(pool, f.restoreCost)
}

// ---- Pact Magic and Sorcery Points ----

/** Magical Cunning: half of the Pact Magic slots come back (rounded up), or all from level 20. */
fun Character.magicalCunning(info: SheetInfo, f: SheetFeature): Character = spendUse(f).copy(
    slotsUsed = info.slots.mapIndexed { j, n -> if (level >= 20) 0 else maxOf(0, info.spent[j] - (n + 1) / 2) })

private val SLOT_COST = listOf(2, 3, 5, 6, 7)
private val SLOT_MIN_LEVEL = listOf(2, 3, 5, 7, 9)
/** Slot level -> Sorcery Points it costs to make one now. */
val SheetInfo.slotCosts: Map<Int, Int> get() = SLOT_COST.indices.filter { char.level >= SLOT_MIN_LEVEL[it] }.associate { it + 1 to SLOT_COST[it] }

/** Font of Magic: a spell slot becomes as many points as its level. */
fun Character.slotToPoints(info: SheetInfo, points: SheetFeature, slotLevel: Int): Character =
    if (info.left(slotLevel - 1) <= 0) this else spendUse(points, -slotLevel).adjustSlot(info, slotLevel - 1, 1)

/** Font of Magic: points become a slot, which can be one more than you normally have. It is gone after a long rest. */
fun Character.pointsToSlot(info: SheetInfo, points: SheetFeature, slotLevel: Int): Character {
    val cost = info.slotCosts[slotLevel] ?: return this
    if (info.usesLeft(points) < cost) return this
    return spendUse(points, cost).copy(slotsUsed = info.spent.mapIndexed { j, n -> if (j == slotLevel - 1) n - 1 else n })
}

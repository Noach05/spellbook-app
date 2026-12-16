package app.spellbook.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

// Homebrew: things the player makes. They are the same records as in the rules files and are merged into the Rules, so
// everything counts in the same way as the content of the books. Checks for the builder: HomebrewSteps.kt.

enum class HomebrewKind(val label: String, val plural: String) {
    SPELL("spell", "Spells"), ITEM("item", "Items"), FEAT("feat", "Feats"), BACKGROUND("background", "Backgrounds"),
    SPECIES("species", "Species"), CLASS("class", "Classes"), SUBCLASS("subclass", "Subclasses"),
}

const val HOMEBREW = "homebrew"

/**
 * One homebrew thing: exactly one of the records is filled in. [id] is random and stays the same when it is renamed or
 * shared, so a newer version can be recognised. [of]: class id of a [subclass].
 */
@Serializable
data class Homebrew(
    val id: String,
    val spell: Spell? = null,
    val item: Equipment? = null,
    val feat: Feat? = null,
    val background: Background? = null,
    val species: Race? = null,
    @SerialName("class") val cls: ClassDef? = null,
    val subclass: Subclass? = null,
    val of: String? = null,
) {
    val kind: HomebrewKind get() = when {
        spell != null -> HomebrewKind.SPELL
        item != null -> HomebrewKind.ITEM
        feat != null -> HomebrewKind.FEAT
        background != null -> HomebrewKind.BACKGROUND
        species != null -> HomebrewKind.SPECIES
        cls != null -> HomebrewKind.CLASS
        else -> HomebrewKind.SUBCLASS
    }
    val name: String get() = spell?.name ?: item?.name ?: feat?.name ?: background?.name ?: species?.name ?: cls?.name ?: subclass?.name ?: ""
    /** Id of a homebrew class or subclass on the character. */
    val ruleId: String get() = "hb-$id"
    /** Not exactly one record: a damaged file. */
    val broken: Boolean get() = listOfNotNull(spell, item, feat, background, species, cls, subclass).size != 1

    fun withName(n: String): Homebrew = copy(spell = spell?.copy(name = n), item = item?.copy(name = n), feat = feat?.copy(name = n),
        background = background?.copy(name = n), species = species?.copy(name = n), cls = cls?.copy(name = n), subclass = subclass?.copy(name = n))

    companion object {
        /** An empty one to start the builder with. */
        fun blank(kind: HomebrewKind, id: String): Homebrew = when (kind) {
            HomebrewKind.SPELL -> Homebrew(id, spell = Spell("", level = 1, school = "Evocation", time = "1 Action", range = "60 feet", components = "V, S", duration = "Instantaneous"))
            HomebrewKind.ITEM -> Homebrew(id, item = Equipment("", category = "Wondrous item", rarity = "uncommon", attunement = true))
            HomebrewKind.FEAT -> Homebrew(id, feat = Feat("", minLevel = 4))
            HomebrewKind.BACKGROUND -> Homebrew(id, background = Background("", abilities = emptyList(), feat = "", skills = emptyList()))
            HomebrewKind.SPECIES -> Homebrew(id, species = Race("", size = "Medium"))
            HomebrewKind.CLASS -> Homebrew(id, cls = ClassDef(name = "", hitDie = 8, skillChoices = Choice("skills", 2), asiLevels = listOf(4, 8, 12, 16, 19),
                subclassLevel = 3, weapons = listOf("simple"), casting = Casting()))
            HomebrewKind.SUBCLASS -> Homebrew(id, subclass = Subclass(""))
        }
    }
}

/** JSON without the defaults: small enough to share. */
val HomebrewJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = false; explicitNulls = false }

// ---- Spellcasting tables for homebrew classes ----

const val CAST_FULL = "full"
const val CAST_HALF = "half"
const val CAST_NONE = "none"

/** How a homebrew class casts: [kind] "full" (like a Wizard), "half" (like a Paladin) or "none". [cantrips] known at level 1. */
@Serializable
data class Casting(val kind: String = CAST_NONE, val cantrips: Int = 0)

/** Slots per spell level, one string for each class level: "42" is 4 of level 1 and 2 of level 2. */
private val FULL_SLOTS = listOf("2", "3", "42", "43", "432", "433", "4331", "4332", "43331", "43332", "433321", "433321", "4333211", "4333211",
    "43332111", "43332111", "433321111", "433331111", "433332111", "433332211")
private val HALF_SLOTS = listOf("2", "2", "3", "3", "42", "42", "43", "43", "432", "432", "433", "433", "4331", "4331", "4332", "4332", "43331", "43331", "43332", "43332")
private val FULL_PREPARED = listOf(4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 16, 17, 17, 18, 18, 19, 20, 21, 22)
private val HALF_PREPARED = listOf(2, 3, 4, 5, 6, 6, 7, 7, 9, 9, 10, 10, 11, 11, 12, 12, 14, 14, 15, 15)

private fun <T> List<T>.byLevel(): Map<Int, T> = withIndex().associate { (i, v) -> i + 1 to v }

/** The class with the slot, prepared spell and cantrip tables that belong to its [ClassDef.casting]. */
fun ClassDef.withTables(): ClassDef {
    val c = casting ?: Casting()
    val full = c.kind == CAST_FULL
    if (!full && c.kind != CAST_HALF) return copy(slots = emptyMap(), prepared = null, cantrips = emptyMap(), spellbook = false, spellbookGain = emptyMap())
    return copy(
        slots = (if (full) FULL_SLOTS else HALF_SLOTS).map { s -> s.map(Char::digitToInt) }.byLevel(),
        prepared = (if (full) FULL_PREPARED else HALF_PREPARED).byLevel(),
        // One more at levels 4 and 10, like the classes in the books
        cantrips = if (c.cantrips == 0) emptyMap() else (1..20).associateWith { l -> c.cantrips + (if (l >= 4) 1 else 0) + (if (l >= 10) 1 else 0) },
        spellbookGain = if (spellbook) (1..20).associateWith { if (it == 1) 6 else 2 } else emptyMap(),
    )
}

// ---- Merging ----

/** These rules with the homebrew [list] in them. A homebrew thing replaces a record of the same name. */
fun Rules.withHomebrew(list: List<Homebrew>): Rules {
    if (list.isEmpty()) return this
    fun <T> merge(old: List<T>, new: List<T>, name: (T) -> String): List<T> {
        val names = new.map { name(it).lowercase() }.toSet()
        return old.filter { name(it).lowercase() !in names } + new
    }
    val none = emptyList<String>()
    val hbSpells = list.mapNotNull { it.spell?.copy(pack = HOMEBREW, source = none) }
    var classes = classes + list.mapNotNull { h -> h.cls?.let { h.ruleId to it.copy(id = h.ruleId, pack = HOMEBREW, source = none).withTables() } }
    for (h in list) {
        val sub = h.subclass ?: continue
        val c = classes[h.of] ?: continue // its class is in a book that is off, or gone
        classes = classes + (c.id.ifEmpty { h.of!! } to c.copy(subclasses = c.subclasses + (h.ruleId to sub.copy(pack = HOMEBREW, source = none))))
    }
    val fx = list.mapNotNull { h -> h.spell?.let { s -> s.effect?.copy(id = h.ruleId, name = s.name, kind = "spell", spell = s.name, pack = HOMEBREW, source = none) } }
    val replaced = hbSpells.map { it.name }.toSet()
    return Rules(
        classes = classes,
        spells = merge(spells, hbSpells) { it.name }.sortedBy { it.level },
        races = merge(races, list.mapNotNull { it.species?.copy(pack = HOMEBREW, source = none) }) { it.name },
        feats = merge(feats, list.mapNotNull { it.feat?.copy(pack = HOMEBREW, source = none) }) { it.name },
        backgrounds = merge(backgrounds, list.mapNotNull { it.background?.copy(pack = HOMEBREW, source = none) }) { it.name },
        skills = skills,
        packs = packs,
        items = merge(items, list.mapNotNull { it.item?.copy(pack = HOMEBREW, source = none) }) { it.name },
        effects = effects.filter { it.spell !in replaced } + fx,
        books = books,
    )
}

// ---- Names, references and use ----

/** Another thing of the same kind already has this name. [rules]: everything in the app; [mine]: all homebrew. */
fun nameTaken(h: Homebrew, name: String, rules: Rules, mine: List<Homebrew>): Boolean {
    val n = name.trim()
    fun List<String>.has() = any { it.equals(n, ignoreCase = true) }
    if (mine.filter { it.id != h.id && it.kind == h.kind && (h.kind != HomebrewKind.SUBCLASS || it.of == h.of) }.map { it.name }.has()) return true
    fun <T> Collection<T>.official(pack: (T) -> String?, name: (T) -> String) = filter { pack(it) != HOMEBREW }.map(name).has()
    return when (h.kind) {
        HomebrewKind.SPELL -> rules.spells.official({ it.pack }) { it.name }
        HomebrewKind.ITEM -> rules.items.official({ it.pack }) { it.name }
        HomebrewKind.FEAT -> rules.feats.official({ it.pack }) { it.name }
        HomebrewKind.BACKGROUND -> rules.backgrounds.official({ it.pack }) { it.name }
        HomebrewKind.SPECIES -> rules.races.official({ it.pack }) { it.name }
        HomebrewKind.CLASS -> rules.classes.values.official({ it.pack }) { it.name }
        HomebrewKind.SUBCLASS -> rules.classes[h.of]?.subclasses?.values?.official({ it.pack }) { it.name } ?: false
    }
}

fun Map<Int, List<Feature>>.byLevels(): List<Pair<Int, Feature>> = entries.sortedBy { it.key }.flatMap { (l, fs) -> fs.map { l to it } }
fun List<Pair<Int, Feature>>.toLevels(): Map<Int, List<Feature>> = groupBy({ it.first }, { it.second }).toSortedMap()

/** The features of a homebrew thing, with the level they come at (1 for species and feats). */
val Homebrew.allFeatures: List<Pair<Int, Feature>> get() =
    (species?.traits ?: emptyList()).map { 1 to it } + (feat?.benefits ?: emptyList()).map { 1 to it } +
        (cls?.features?.byLevels() ?: emptyList()) + (subclass?.features?.byLevels() ?: emptyList())

fun Homebrew.withFeatures(list: List<Pair<Int, Feature>>): Homebrew = copy(
    species = species?.copy(traits = list.map { it.second }), feat = feat?.copy(benefits = list.map { it.second }),
    cls = cls?.copy(features = list.toLevels()), subclass = subclass?.copy(features = list.toLevels()),
)

/** This one uses the thing called [name]. */
private fun Homebrew.usesName(kind: HomebrewKind, name: String): Boolean = when (kind) {
    HomebrewKind.SPELL -> allFeatures.any { name in it.second.spells } || subclass?.spells?.values?.any { name in it } == true || cls?.extraSpells?.contains(name) == true
    HomebrewKind.FEAT -> background?.feat == name
    HomebrewKind.ITEM -> listOfNotNull(cls?.equipment, background?.equipment).any { name in it }
    else -> false
}

/** [h] and the other homebrew it can't do without: the class of a subclass, its spells, the feat of a background. */
fun withNeeded(h: Homebrew, mine: List<Homebrew>): List<Homebrew> {
    val out = linkedMapOf(h.id to h)
    val todo = ArrayDeque(listOf(h))
    while (todo.isNotEmpty()) {
        val x = todo.removeFirst()
        for (o in mine) if (o.id !in out && (x.of == o.ruleId || x.usesName(o.kind, o.name))) { out[o.id] = o; todo += o }
    }
    return out.values.toList()
}

/** What also belongs to a class: its subclasses and the spells on its list. Offered when sharing it. */
fun belongingTo(h: Homebrew, mine: List<Homebrew>): List<Homebrew> =
    if (h.kind != HomebrewKind.CLASS) emptyList() else mine.filter { it.of == h.ruleId || it.spell?.classes?.contains(h.name) == true }

/** Something was renamed: use the new name wherever this one mentions it. */
fun Homebrew.renamedUse(kind: HomebrewKind, from: String, to: String): Homebrew {
    fun List<String>.r() = map { if (it == from) to else it }
    return when (kind) {
        HomebrewKind.SPELL -> withFeatures(allFeatures.map { (l, f) -> l to f.copy(spells = f.spells.r()) }).let { h ->
            h.copy(subclass = h.subclass?.let { s -> s.copy(spells = s.spells.mapValues { it.value.r() }) }, cls = h.cls?.let { it.copy(extraSpells = it.extraSpells.r()) })
        }
        HomebrewKind.FEAT -> if (background?.feat == from) copy(background = background.copy(feat = to)) else this
        HomebrewKind.CLASS -> copy(spell = spell?.let { it.copy(classes = it.classes.r()) })
        HomebrewKind.ITEM -> {
            val word = Regex("(?<=[ ,)])" + Regex.escape(from) + "(?=$|[,;])")
            fun String?.e() = this?.replace(word) { to }
            copy(cls = cls?.let { it.copy(equipment = it.equipment.e()) }, background = background?.let { it.copy(equipment = it.equipment.e()) })
        }
        else -> this
    }
}

/** Characters store spells, feats, species, backgrounds and items by name: follow a rename. */
fun Character.renamedUse(kind: HomebrewKind, from: String, to: String): Character {
    fun List<String>.r() = map { if (it == from) to else it }
    fun <T> Map<String, T>.r() = mapKeys { (k, _) -> when (k) { from -> to; "free:$from" -> "free:$to"; "freeLong:$from" -> "freeLong:$to"; else -> k } }
    return when (kind) {
        HomebrewKind.SPELL -> copy(cantrips = cantrips.r(), spellbook = spellbook.r(), prepared = prepared.r(), featureSpells = featureSpells.mapValues { it.value.r() },
            featureUses = featureUses.r(), concentration = if (concentration == from) to else concentration)
        HomebrewKind.FEAT -> copy(feats = feats.r(), featureCounts = featureCounts.r(), featureOptions = featureOptions.r())
        HomebrewKind.BACKGROUND -> if (background == from) copy(background = to) else this
        HomebrewKind.SPECIES -> if (race == from) copy(race = to) else this
        HomebrewKind.ITEM -> copy(inventory = inventory.map { if (it.name.equals(from, ignoreCase = true)) it.copy(name = to) else it })
        else -> this // by id
    }
}

/** The character has this: warn before deleting it. */
fun Homebrew.usedBy(c: Character): Boolean = when (kind) {
    HomebrewKind.CLASS -> c.cls == ruleId
    HomebrewKind.SUBCLASS -> c.subclass == ruleId
    else -> c.renamedUse(kind, name, "$name ") != c
}

// ---- Storage ----

/** Safe to use as a file name. */
fun isSafeId(id: String): Boolean = Regex("[A-Za-z0-9-]{1,64}").matches(id)

/** One JSON file per homebrew thing, on this device. */
class HomebrewStore(private val dir: File) {
    fun all(): List<Homebrew> = (dir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
        .mapNotNull { f -> runCatching { HomebrewJson.decodeFromString(Homebrew.serializer(), f.readText()) }.getOrNull() }
        .filter { !it.broken }.sortedBy { it.name.lowercase() }

    fun save(h: Homebrew) {
        require(isSafeId(h.id)) { "Bad homebrew id" }
        dir.mkdirs()
        val tmp = File(dir, h.id + ".json.tmp")
        tmp.writeText(HomebrewJson.encodeToString(Homebrew.serializer(), h))
        val target = File(dir, h.id + ".json")
        if (!tmp.renameTo(target)) { target.delete(); if (!tmp.renameTo(target)) throw IOException("Could not save ${h.name}") }
    }

    fun delete(id: String) {
        require(isSafeId(id)) { "Bad homebrew id" }
        File(dir, "$id.json").delete()
    }
}

package app.spellbook.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.floor
import kotlin.random.Random

const val SCHEMA_VERSION = 2

val ABILITIES = listOf("str", "dex", "con", "int", "wis", "cha")
val ABILITY_NAME = mapOf(
    "str" to "Strength", "dex" to "Dexterity", "con" to "Constitution",
    "int" to "Intelligence", "wis" to "Wisdom", "cha" to "Charisma",
)
val STANDARD_ARRAY = listOf(15, 14, 13, 12, 10, 8)

fun mod(score: Int): Int = (score - 10).floorDiv(2)
fun proficiency(level: Int): Int = 2 + (level - 1).floorDiv(4)
fun signed(n: Int): String = if (n >= 0) "+$n" else "$n"
fun levelName(l: Int): String = if (l == 0) "Cantrips" else "Level $l"

/** 4d6, drop the lowest. */
fun roll4d6(rng: Random = Random.Default): Int = List(4) { rng.nextInt(1, 7) }.sorted().drop(1).sum()

/** Formats 2.0 as "2" and 0.5 as "0.5". */
fun fmtNum(d: Double): String = if (d == floor(d)) d.toLong().toString() else d.toString()

@Serializable
data class Hp(
    val max: Int = 0,
    val current: Int = 0,
    /** Temporary HP: lost first, gone after a long rest. */
    val temp: Int = 0,
    /** Extra maximum HP until a long rest (Aid). */
    val bonus: Int = 0,
) {
    /** Maximum HP right now, with [bonus]. */
    val total: Int get() = max + bonus
}

/**
 * Character data, schema version 2 (docs/CHARACTER_SCHEMA.md). The same JSON the backend stores.
 * Defaults fill fields that older characters lack.
 * Derived values (AC, bonuses, DC, slot totals) are never stored.
 */
@Serializable
data class Character(
    val id: String,
    val schemaVersion: Int = SCHEMA_VERSION,
    val name: String = "",
    val race: String = "",
    @SerialName("class") val cls: String = "wizard",
    val background: String? = null,
    val subclass: String? = null,
    val level: Int = 0,
    val abilities: Map<String, Int> = ABILITIES.associateWith { 10 },
    val hp: Hp = Hp(),
    val feats: List<String> = emptyList(),
    val skills: List<String> = emptyList(),
    val expertise: List<String> = emptyList(),
    val cantrips: List<String> = emptyList(),
    val spellbook: List<String> = emptyList(),
    val prepared: List<String> = emptyList(),
    val slotsUsed: List<Int> = emptyList(),
    val featureUses: Map<String, Boolean> = emptyMap(),
    val currency: Wallet = Wallet(),
    val inventory: List<Item> = emptyList(),
    /** Spells picked by a feature's `spellChoice`, by its key (spellMastery, signatureSpells). Always prepared. */
    val featureSpells: Map<String, List<String>> = emptyMap(),
    /** Unused Portent rolls (Diviner). Cleared on a long rest. */
    val portent: List<Int> = emptyList(),
    /** Spent uses of limited features and feats, by name (Lucky, Stonecunning, Overchannel). Reset by the matching rest. */
    val featureCounts: Map<String, Int> = emptyMap(),
    /** Saving throw proficiencies on top of the class ones (Resilient). */
    val saveProficiencies: List<String> = emptyList(),
    /** Heroic Inspiration: reroll one die, then it is gone. Humans regain it on a long rest (Resourceful). */
    val heroicInspiration: Boolean = false,
    /** Lineage id picked for a race trait with `lineage` (Elven Lineage: drow, high, wood). */
    val lineage: String? = null,
    /** Active conditions and spell effects: effect id -> level (Exhaustion) or turns left (Shield), else 1. */
    val conditions: Map<String, Int> = emptyMap(),
    /** Spell you are concentrating on, or null. */
    val concentration: String? = null,
    /** Battle tab: what has been used this turn. */
    val turn: TurnState = TurnState(),
    /** Portrait image file name in the app's storage (not synced to the server). */
    val portrait: String? = null,
    /** Option picked for a feature with `options`, by feature name (Divine Order: Protector). */
    val featureOptions: Map<String, String> = emptyMap(),
    /** Picks from a list by type: invocations, metamagic, maneuvers, fighting styles, and weapons for Weapon Mastery ([Picks]). */
    val picks: Map<String, List<String>> = emptyMap(),
    /** Damage defences set by hand: damage type -> "resist", "immune" or "vulnerable". */
    val defences: Map<String, String> = emptyMap(),
    /** Death saving throws at 0 HP. Cleared when you regain HP. */
    val deathSaves: DeathSaves = DeathSaves(),
    /** Spent Hit Dice; you have one per level. */
    val hitDiceUsed: Int = 0,
    /** Number of the D&D Beyond character this was imported from, to recognise it when importing again. */
    val ddbId: String? = null,
) {
    fun ability(k: String): Int = abilities[k] ?: 10
}

/** Fill in fields that older saved characters do not have (missing fields already get defaults when decoding). */
/** Fill in fields from older saves. v0.9 test builds stored single feature uses as `featureUses["use:Name"]`: moved to [Character.featureCounts]. */
fun normalizeChar(c: Character): Character {
    val old = c.featureUses.filterKeys { it.startsWith("use:") }
    return c.copy(
        schemaVersion = SCHEMA_VERSION,
        featureUses = c.featureUses - old.keys,
        featureCounts = c.featureCounts + old.filterValues { it }.keys.associate { it.removePrefix("use:") to 1 },
    )
}

object CharacterJson {
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun decode(text: String): Character = normalizeChar(json.decodeFromString(Character.serializer(), text))
    fun decodeList(text: String): List<Character> =
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Character.serializer()), text).map(::normalizeChar)

    fun encode(c: Character): String = json.encodeToString(Character.serializer(), c)
}

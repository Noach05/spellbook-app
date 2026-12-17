package app.spellbook.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

// Typed view of the merged rules (the JSON from GET /api/rules, or RulesLoader). Schema: rules/SCHEMA.md.

/** Something from a book, or homebrew. */
interface Sourced {
    /** Books this is in (ids from `books`). */
    val source: List<String>
    val pack: String?
}

/** Short name of the book(s) it is from, for next to its name: "SRD5.5", "XGE14", "Homebrew". Things that are also in the SRD only say so. */
val Sourced.bookTag: String get() = when {
    pack == HOMEBREW -> "Homebrew"
    "SRD5.5" in source || source.isEmpty() && (pack == null || pack == "srd") -> "SRD5.5"
    source.isEmpty() -> "Other"
    else -> source.joinToString(" / ")
}

/** A pick of `count` items. `from` is "any" (all skills) or a list of names. Used by `choice`, `skillChoices`, `skillGrant`. */
@Serializable
data class Choice(val type: String = "", val count: Int = 0, val from: JsonElement? = null,
    /** With type "skills": also Expertise in them (Blessings of Knowledge). */
    val expertise: Boolean = false,
) {
    fun options(all: List<String>): List<String> = when (val f = from) {
        is JsonArray -> f.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        is JsonPrimitive -> if (f.contentOrNull == "any") all else emptyList()
        else -> emptyList()
    }
}

@Serializable
data class Grant(val type: String = "", val school: String = "", val initial: Int = 0, val perNewSlotLevel: Int = 0)

@Serializable
data class FeatGrant(val origin: Boolean = false, val count: Int = 1)

@Serializable
data class SpellPick(
    val level: Int,
    val count: Int,
    /** Also lower levels and cantrips (Magical Discoveries). */
    val upTo: Boolean = false,
    /** Only rituals (Pact of the Tome). */
    val ritual: Boolean = false,
) {
    fun fits(s: Spell): Boolean = (if (upTo) s.level <= level else s.level == level) && (!ritual || s.ritual)
}

/**
 * Choose spells that become always prepared, stored on the character under `featureSpells[key]`.
 * By default they come from your own spellbook (Spell Mastery, Signature Spells); with [list] they come from that
 * class's spell list instead (Magic Initiate), "any" or several ("Cleric/Druid"). [free]: "atWill" (cast at lowest level without a slot), "shortRest" or
 * "longRest" (once without a slot per rest), "" (no free cast). Cantrips are never "free" casts. [actionOnly]: only
 * spells with a casting time of an Action.
 */
@Serializable
data class SpellChoice(
    val key: String,
    val picks: List<SpellPick> = emptyList(),
    val actionOnly: Boolean = false,
    val free: String = "",
    val list: String? = null,
    /** Only spells of these schools (Fey-Touched: Divination or Enchantment). With `list: "any"` any class list counts. */
    val schools: List<String> = emptyList(),
) {
    /** [s] is on [list] and of the right school and casting time; its level is up to the [picks]. */
    fun allows(s: Spell): Boolean = (list == null || list == "any" || list.split("/").any { it in s.classes }) &&
        (!actionOnly || s.isAction) && (schools.isEmpty() || s.school in schools)
}

/** Extra spell range: +[feet] for spells with a range of 10+ feet, only spell attacks ([attackRoll]) or one [school]. */
@Serializable
data class RangeBonus(val feet: Int = 0, val attackRoll: Boolean = false, val school: String? = null)

/**
 * Weapon groups ("simple", "martial", "martialFinesse", "martialLight", "martialMelee") or single weapons ("Scimitar"), and
 * armour types ("light", "medium", "heavy", "shield") you are trained with.
 */
@Serializable
data class Proficiencies(val weapons: List<String> = emptyList(), val armor: List<String> = emptyList())

/** Weapon training in [groups] covers this weapon. Things that are no weapon need none. */
fun Equipment.trainedBy(groups: Collection<String>): Boolean = weaponType == null || weaponType in groups ||
    weaponType == "martial" && ("martialFinesse" in groups && isFinesse || "martialLight" in groups && isLight || "martialMelee" in groups && !isRanged) ||
    groups.any { name.contains(it, ignoreCase = true) }

/** Raise one ability by [amount] up to [max]. [from] is "any" or a list of ability keys ("int", "wis"...). */
@Serializable
data class AbilityIncrease(val amount: Int = 1, val from: JsonElement? = null, val max: Int = 20) {
    fun options(): List<String> = Choice(from = from).options(ABILITIES)
}

/**
 * Number of uses for a `limit` feature, at least 1: "pb" (proficiency bonus), an ability key ("wis": its modifier), a
 * number or an [amountOf] like "5*level"; 1 when absent.
 */
fun useCount(count: JsonPrimitive?, pb: Int, level: Int = 1, abilityMod: (String) -> Int = { 1 }): Int =
    count?.contentOrNull?.let { maxOf(1, amountOf(it, pb, level, abilityMod)) } ?: 1

/** The value for [level] in a table that only lists the levels where it changes. */
fun <T> Map<Int, T>.atLevel(level: Int): T? = entries.filter { it.key <= level }.maxByOrNull { it.key }?.value

/**
 * Dice a feature rolls (Divine Spark, Sear Undead). [dice] by class level, listing only the levels where it changes.
 * [timesAbility]: that many of the dice (WIS modifier d8s). [add]: an [amountOf] to add to the total ("level", "pb+cha"),
 * [addTimes] times. Without [dice] it is a flat number (Path to the Grave: your level).
 */
@Serializable
data class FeatureRoll(
    val label: String,
    val dice: Map<Int, String> = emptyMap(),
    val timesAbility: String? = null,
    val add: String? = null,
    val addTimes: Int = 1,
    val type: String = "",
    val heal: Boolean = false,
    /** With [heal]: temporary Hit Points. */
    val temp: Boolean = false,
    /** Ability key of the target's saving throw against your spell save DC. */
    val save: String? = null,
    /** Roll your class's Hit Die instead of [dice]. */
    val hitDie: Boolean = false,
    /** Extra damage on a weapon hit (Sneak Attack): offered next to the damage of every weapon. */
    val onHit: Boolean = false,
    /** Only while this effect is on (Rage damage); it is then added by itself. */
    val effect: String? = null,
    /** With [onHit]: switched on from the start (Radiant Strikes). */
    val always: Boolean = false,
)

/**
 * Armour Class without armour: [base] + DEX (unless [dex] is off) + [ability]; [shield]: you can still use a shield
 * (Barbarian). With a [base] above 10 it is natural armour, which also counts when the armour you wear is worse (Lizardfolk).
 */
@Serializable
data class Unarmored(val ability: String? = null, val shield: Boolean = true, val base: Int = 10, val dex: Boolean = true)

/** Spells from a subclass of a class that has none (Eldritch Knight). */
@Serializable
data class SubclassCasting(
    val spellAbility: String,
    val spellList: List<String>,
    val cantrips: Map<Int, Int> = emptyMap(),
    val prepared: Map<Int, Int> = emptyMap(),
    val slots: Map<Int, List<Int>> = emptyMap(),
    val prepareWhen: String = "level",
)

/** Extra healing on spells cast with a slot (Disciple of Life): [flat] + [perSlotLevel] x slot level. */
@Serializable
data class HealBonus(val flat: Int = 0, val perSlotLevel: Int = 0)

/** Adds an ability modifier (at least [min]) to checks with [skills] (Thaumaturge). */
@Serializable
data class SkillBonus(val skills: List<String> = emptyList(), val ability: String, val min: Int = 0)

/**
 * A saving throw others make against a feature: [ability] to save with, DC 8 + your proficiency bonus + your [dc]
 * modifier ("str/dex": the better one).
 */
@Serializable
data class FeatureSave(val ability: String, val dc: String)

/**
 * Dark Gift drawback: after a natural 1 on a D20 Test, save with [save] (DC 13 + proficiency bonus) or get [effect].
 * [trigger]: it isn't a natural 1 but this ("My catalyst happened"), only known to the player. [castFree]: failing
 * casts this spell with its free cast, and [effect] only comes when that is used up. [duration]: dice and unit
 * ("1d12 hours"), rolled when you fail.
 */
@Serializable
data class Drawback(val save: String, val effect: String, val trigger: String? = null, val castFree: String? = null, val duration: String? = null)

/** Save (DC 13 + proficiency bonus) at the end of a [rest] ("short"), or it gives no benefits (Poisoned Roots). */
@Serializable
data class RestSave(val rest: String, val save: String)

@Serializable
data class Feature(
    val name: String,
    val uses: String? = null,
    val text: String? = null,
    val action: String? = null,
    val choice: Choice? = null,
    val grant: Grant? = null,
    val skillGrant: Choice? = null,
    val featGrant: FeatGrant? = null,
    val hpPerLevel: Int = 0,
    val spellChoice: SpellChoice? = null,
    /** Things to do or decide at the end of a rest; the rest dialog prompts them. */
    val restPrompt: List<RestPrompt> = emptyList(),
    /** Can be used instead of dropping to 0 HP: "one" or "half" ([SheetFeature.dropTo1]). Needs a `limit`. */
    val dropTo1: String? = null,
    /** Portent dice (the highest value among your features counts). */
    val dice: Int = 0,
    /** "short" or "long": a limited use tracked with a Use button, reset by that rest. */
    val limit: String? = null,
    /** School for school-specific actions (expertDivination). */
    val school: String? = null,
    /** "spellbook": cast ritual spells from the spellbook without preparing them (Wizard Ritual Adept). */
    val ritualCasting: String? = null,
    /** Uses per rest for a `limit` feature: "pb" or a number (default 1). */
    val count: JsonPrimitive? = null,
    /** Race trait with a sub-choice made at level 1 (Elven Lineage). The id is stored as `Character.lineage`. */
    val lineage: List<Lineage>? = null,
    /** Spells you always have prepared from this feature (Spell Breaker). */
    val spells: List<String> = emptyList(),
    /** The same, from these levels on (the lands of a Land druid). */
    val spellsAt: Map<Int, List<String>> = emptyMap(),
    /** "longRest"/"shortRest": [spells] can each be cast once per that rest without a slot (Phantasmal Creatures). */
    val spellsFree: String? = null,
    val rangeBonus: RangeBonus? = null,
    val speedBonus: Int = 0,
    val proficiencies: Proficiencies? = null,
    override val resist: List<String> = emptyList(),
    override val immune: List<String> = emptyList(),
    override val vulnerable: List<String> = emptyList(),
    /** Pick one of these when the feature is gained (Divine Order). Stored in `Character.featureOptions` by feature name. */
    val options: List<Feature>? = null,
    /** The pick follows the one made for the feature with this name (Nature's Ward: the land you chose). */
    val optionOf: String? = null,
    /** Uses per rest by class level, instead of [count] (Channel Divinity). */
    val countByLevel: Map<Int, Int> = emptyMap(),
    /** With `limit: "short"`: a short rest gives back only this many uses (Channel Divinity: 1). 0 = all. */
    val shortRestRegain: Int = 0,
    /** Uses of the feature with this name also come back on a short rest (Improved Warding Flare). */
    val shortRestFor: String? = null,
    /** Name of the limited feature whose uses this one spends (Turn Undead: "Channel Divinity"). */
    val pool: String? = null,
    val rolls: List<FeatureRoll> = emptyList(),
    /** Extra cantrips from the class list (Thaumaturge). */
    val cantripBonus: Int = 0,
    /** Add the spellcasting modifier to the damage of your class's cantrips (Potent Spellcasting). */
    val cantripDamageMod: Boolean = false,
    val healBonus: HealBonus? = null,
    /** Healing dice always count as their maximum: "always" (Supreme Healing) or "atZero" (target at 0 HP). */
    val maxHealing: String? = null,
    val skillBonus: SkillBonus? = null,
    /** Advantage on death saves (Escaped Death), or Disadvantage (Pull of the Grave). */
    val deathSaveAdv: Boolean = false,
    val deathSaveDis: Boolean = false,
    val restSave: RestSave? = null,
    /** Each use also costs a Hit Die (Sustained Symbiosis). */
    val hitDie: Boolean = false,
    /** The pick from [options] can be rolled (Change Catalyst). */
    val optionRoll: Boolean = false,
    val save: FeatureSave? = null,
    val drawback: Drawback? = null,
    /** A spell slot of at least this level gives back a use (Keeper of Souls: 6). 0 = no. */
    val restoreSlot: Int = 0,
    /** Spells you can also cast as a Bonus Action (Circle of Mortality: Spare the Dying). */
    val bonusActionSpells: List<String> = emptyList(),
    /** When you roll Initiative you may reroll a d20 that shows this or lower (Hypervigilance: 9). 0 = no. */
    val initiativeReroll: Int = 0,
    /** Changes to the numbers on the sheet. */
    val bonuses: Bonuses? = null,
    /** Proficiencies this always gives. */
    val skills: List<String> = emptyList(),
    val expertise: List<String> = emptyList(),
    val saves: List<String> = emptyList(),
    /** Uses of [pool] it costs (Focus Points, Sorcery Points). */
    val cost: Int = 1,
    /** Options to know from a list: see [Picks]. */
    val picks: List<Picks> = emptyList(),
    /** Using it puts this effect on you (Rage), temporary HP ([amount]) and gives uses back ([refill]). */
    val effect: String? = null,
    /** Character level from which a species trait has its [effect] (Blessing of the Raven Queen: 3). */
    val effectFrom: Int = 1,
    val tempHp: String? = null,
    val refill: Refill? = null,
    /** Using it also costs uses of these features (Hand of Ultimate Mercy: 5 Focus Points), and gives back a spell slot of level [gainSlot]. */
    val spends: Map<String, Int> = emptyMap(),
    val gainSlot: Int = 0,
    /** A use comes back for a use of the feature with this name (Intimidating Presence: "Rage"). */
    val restorePool: String? = null,
    val restoreCost: Int = 1,
    /** With [restoreSlot]: the feature whose uses come back for a slot, when it isn't this one (Font of Inspiration). */
    val restoreFor: String? = null,
    val unarmored: Unarmored? = null,
    /** Attacks with the Attack action (Extra Attack: 2). */
    val attacks: Int = 0,
    /** Die for Unarmed Strikes and monk weapons by level, with DEX or STR, while not wearing armour or a shield. */
    val martialArts: Map<Int, String> = emptyMap(),
    /** [martialArts] is only for Unarmed Strikes (Dazzling Footwork). */
    val martialUnarmed: Boolean = false,
    /** Magic items you can attune to, when it is more than 3. */
    val attunement: Int = 0,
    /** Die for Unarmed Strikes only (Unarmed Fighting), with another damage type if it has one ("1d6 slashing": claws). */
    val unarmedDie: String? = null,
    /** Weapons this feature gives (Psychic Blades). */
    val weapons: List<Equipment> = emptyList(),
    /** This ability can be used for attacks with your weapons (Pact of the Blade: "cha"). */
    val attackAbility: String? = null,
    /** Half the proficiency bonus on checks with skills you lack. */
    val jackOfAllTrades: Boolean = false,
    /** A d20 of 9 or lower counts as 10 on checks with these skills, or "proficient" for all you are proficient in. */
    val reliable: List<String> = emptyList(),
    /** Raises ability scores when gained, to 25 at most (Primal Champion). */
    val abilityGain: Map<String, Int> = emptyMap(),
    /** More class lists to choose spells from (Magical Secrets). */
    val spellLists: List<String> = emptyList(),
    /** [spellLists] without their cantrips. */
    val noCantrips: Boolean = false,
    /** Adds the spellcasting modifier to the damage of these spells; "picked" is the cantrip of [pickCantrip]. */
    val spellDamageMod: List<String> = emptyList(),
    /** Adds it to the damage of spells that deal one of these types (Elemental Affinity). */
    val spellDamageTypes: List<String> = emptyList(),
    /** It works on one of your damaging cantrips, picked on the sheet (Agonizing Blast). */
    val pickCantrip: Boolean = false,
    /** Extra Speed by level (Unarmored Movement). */
    val speedByLevel: Map<Int, Int> = emptyMap(),
    /** Its Speed and [bonuses] only count with "noArmor" (no armour or shield), "noHeavy" (no heavy armour) or "heavy". */
    val needs: String? = null,
) : Defensive {
    /** Spells it gives a character of [level]. */
    fun spellsFor(level: Int): List<String> = spells + spellsAt.filterKeys { it <= level }.values.flatten()
    /** You pick one of its [options] yourself. */
    val asksOption: Boolean get() = !options.isNullOrEmpty() && optionOf == null
}

/** [spells]: always prepared from these class levels (Domain Spells). They need not be on the class list. */
@Serializable
data class Subclass(
    val name: String,
    val features: Map<Int, List<Feature>> = emptyMap(),
    val spells: Map<Int, List<String>> = emptyMap(),
    /** Shown when choosing it (playtest content, for example). */
    val note: String? = null,
    val casting: SubclassCasting? = null,
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Sourced

/**
 * Classes cast in one of two ways, both from this data: with [spellbook] they learn spells into a book ([spellbookGain])
 * and prepare from it (Wizard); without it they prepare from the whole class list (Cleric). Slots, cantrips, the
 * prepared limit, casting and always-prepared spells are the same code for every class.
 */

@Serializable
data class ClassDef(
    val id: String = "",
    val name: String,
    val hitDie: Int,
    val maxLevel: Int = 20,
    val spellAbility: String = "int",
    val spellbook: Boolean = false,
    val saveProficiencies: List<String> = emptyList(),
    val skillChoices: Choice? = null,
    val asiLevels: List<Int> = emptyList(),
    val subclassLevel: Int? = null,
    val cantrips: Map<Int, Int> = emptyMap(),
    val spellbookGain: Map<Int, Int> = emptyMap(),
    val prepared: Map<Int, Int>? = null,
    val slots: Map<Int, List<Int>> = emptyMap(),
    val features: Map<Int, List<Feature>> = emptyMap(),
    val subclasses: Map<String, Subclass> = emptyMap(),
    /** Abilities from most to least important: the standard array is assigned in this order in the creator. */
    val abilityPriority: List<String> = emptyList(),
    /** Weapon groups the class is proficient with ("simple", "martial"). */
    val weapons: List<String> = emptyList(),
    /** Armour types the class is trained with ("light", "medium", "heavy", "shield"). */
    val armor: List<String> = emptyList(),
    /** Starting equipment, read by [startOptions]: "Choose A or B: (A) Mace, 2 Daggers, 7 GP; or (B) 110 GP". */
    val equipment: String? = null,
    /** Homebrew classes: the spell slot, prepared and cantrip tables come from this ([withTables]). */
    val casting: Casting? = null,
    /** Other classes whose spell lists this one uses, and single spells on top. */
    val spellList: List<String> = emptyList(),
    val extraSpells: List<String> = emptyList(),
    /** Other classes whose spells of level 1 and higher it can prepare (Magical Secrets). */
    val levelledLists: List<String> = emptyList(),
    /** Pact Magic: all slots are of one level and come back on a short rest. */
    val pact: Boolean = false,
    /** When prepared spells can change: "longRest" (all of them), "one" (one per long rest) or "level" (one when you gain a level). */
    val prepareWhen: String = "longRest",
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Sourced

@Serializable
data class Spell(
    val name: String,
    val level: Int = -1,
    val school: String = "",
    val ritual: Boolean = false,
    val time: String = "",
    val range: String = "",
    val components: String = "",
    val duration: String = "",
    val concentration: Boolean = false,
    val text: String = "",
    val higher: String = "",
    val classes: List<String> = emptyList(),
    /** What it rolls, when it shouldn't be read from [text] (homebrew). */
    val dice: SpellDice? = null,
    /** Components with a price, when they shouldn't be read from [components]: see [pricedMaterials]. */
    val materials: List<Material> = emptyList(),
    /** What it does to its target while it lasts (homebrew). Spells from the rules have theirs in `conditions.json`. */
    val effect: Effect? = null,
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Sourced {
    val expanded: Boolean get() = pack != null && pack != "srd"

    /** Casting time of an Action ("1 Action", "1A"), not a bonus action or reaction. */
    val isAction: Boolean get() = Regex("^1 ?(A|Action)(\\b|$)", RegexOption.IGNORE_CASE).containsMatchIn(time)
}

/** A spell a lineage grants at a character level. */
@Serializable
data class LineageSpell(val level: Int, val spell: String)

/** One option of a lineage trait: always-prepared spells by level (levelled ones free once per long rest), optional speed. */
@Serializable
data class Lineage(val id: String, val name: String, val text: String = "", val speed: Int? = null, val spells: List<LineageSpell> = emptyList(),
    val restPrompt: List<RestPrompt> = emptyList(),
    override val resist: List<String> = emptyList(),
    override val immune: List<String> = emptyList(),
    override val vulnerable: List<String> = emptyList(),
) : Defensive

@Serializable
data class Race(val name: String, val size: String = "", val speed: Int = 30, val traits: List<Feature> = emptyList(),
    override val source: List<String> = emptyList(), override val pack: String? = null) : Sourced

@Serializable
data class Feat(
    val name: String,
    val minLevel: Int = 1,
    val origin: Boolean = false,
    val asi: Boolean = false,
    /** Can be taken more than once (Ability Score Improvement). */
    val repeatable: Boolean = false,
    val uses: String? = null,
    val text: String = "",
    val choice: Choice? = null,
    /** "short" or "long": limited uses, reset by that rest (Lucky, Boon of Fate). */
    val limit: String? = null,
    /** Uses per rest: "pb" or a number (default 1). */
    val count: JsonPrimitive? = null,
    /** +N to one ability chosen at level-up (Resilient, Epic Boons). */
    val abilityIncrease: AbilityIncrease? = null,
    /** Also gain saving throw proficiency in the ability chosen for [abilityIncrease] (Resilient). */
    val saveProficiency: Boolean = false,
    /** Prerequisite as written (imported feats). Ability minimums in it are enforced by [Feat.meetsPrerequisite]. */
    val prerequisite: String? = null,
    /** Extra HP per level, also for earlier levels when taken (Tough). */
    val hpPerLevel: Int = 0,
    /** "pb": add the proficiency bonus to Initiative (Alert). */
    val initiativeBonus: String? = null,
    /** Spells picked when the feat is taken (Magic Initiate). */
    val spellChoice: SpellChoice? = null,
    /** Always-prepared spells (Fey-Touched: Misty Step), cast once per [spellsFree] rest without a slot. */
    val spells: List<String> = emptyList(),
    val spellsFree: String? = null,
    /** Casting [spells] without a slot needs no concentration (Alternate Form). */
    val freeNoConcentration: Boolean = false,
    /** Special handling: "spellRecall" (Boon of Spell Recall: d4 after casting with a level 1-4 slot). */
    val action: String? = null,
    val rangeBonus: RangeBonus? = null,
    val speedBonus: Int = 0,
    val proficiencies: Proficiencies? = null,
    override val resist: List<String> = emptyList(),
    override val immune: List<String> = emptyList(),
    override val vulnerable: List<String> = emptyList(),
    /** Advantage on CON saves to keep concentration (War Caster). */
    val concentrationAdv: Boolean = false,
    /** Advantage on death saves (Durable). */
    val deathSaveAdv: Boolean = false,
    val restPrompt: List<RestPrompt> = emptyList(),
    val dropTo1: String? = null,
    /** "Dark Gift": a group of feats a background can let you choose from. Offered with origin feats, if the DM allows. */
    val category: String? = null,
    /** Parts of the feat with their own uses, dice or drawback; each is listed separately on the sheet. */
    val benefits: List<Feature> = emptyList(),
    /** Proficiency and Expertise in these fixed skills (Aberrant Anatomy: Perception). */
    val skills: List<String> = emptyList(),
    val expertise: List<String> = emptyList(),
    /** Expertise in one skill you are proficient in, changeable after a long rest. Stored in `Character.featureOptions`. */
    val swapExpertise: Boolean = false,
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Defensive, Sourced

const val DARK_GIFT = "Dark Gift"

/** HP per level from the feat and its parts. */
val Feat.hpAll: Int get() = hpPerLevel + benefits.sumOf { it.hpPerLevel }

/** Everything the feat does, to read before choosing it. */
val Feat.fullText: String get() = (listOf(text) + benefits.map { "${it.name}: ${it.text ?: ""}" }).filter { it.isNotBlank() }.joinToString("\n")

@Serializable
data class Background(
    val name: String,
    val abilities: List<String>,
    val feat: String,
    /** Feat category ("Dark Gift") you can choose from instead of [feat]. [feat] is then the book's own pick or advice. */
    val featFrom: String? = null,
    val skills: List<String>,
    val tool: String? = null,
    /** Starting equipment, read by [startOptions]. */
    val equipment: String? = null,
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Sourced

/**
 * A premade item (rules `items/items.json`): mundane PHB equipment. Armour has [armorBase] and [dexMax]
 * (0 = no DEX, 99 = full DEX); a shield has [shieldBonus]. Inventory items match these by name.
 */
@Serializable
data class Equipment(
    val name: String,
    val category: String = "",
    val costGp: Double? = null,
    val cost: String = "",
    val weight: Double = 0.0,
    val damage: String? = null,
    val properties: String? = null,
    val ac: String? = null,
    val armorBase: Int? = null,
    val dexMax: Int? = null,
    val shieldBonus: Int? = null,
    val strength: Int? = null,
    val stealthDisadvantage: Boolean = false,
    val text: String = "",
    /** "simple" or "martial" for weapons. */
    val weaponType: String? = null,
    /** Mastery property (Vex, Topple...). */
    val mastery: String? = null,
    /** Ability for attacks with it, when it isn't STR or DEX. */
    val ability: String? = null,
    /** Weapons from features: uses the Martial Arts die (Radiant Sun Bolt), and its mastery works without picking it. */
    val martial: Boolean = false,
    val ownMastery: Boolean = false,
    /** "light", "medium", "heavy" or "shield" for armour. */
    val armorType: String? = null,
    /** Magic items: rarity and whether they need attunement. */
    val rarity: String? = null,
    val attunement: Boolean = false,
    /** Flat bonuses while equipped (and attuned if needed): Ring of Protection, +1 Shield. */
    val acBonus: Int = 0,
    val saveBonus: Int = 0,
    /** Bonus to your spell attacks (Wand of the War Mage) and spell save DC (Robe of the Archmagi). */
    val spellAttackBonus: Int = 0,
    val spellDcBonus: Int = 0,
    /** Periapt of Wound Closure: a death save d20 counts as at least this; HP from Hit Dice are multiplied. */
    val deathSaveMin: Int = 0,
    val hitDieTimes: Int = 1,
    /** Added to attack and damage rolls with this weapon. */
    val weaponBonus: Int = 0,
    /** Other changes while equipped (and attuned if needed). */
    val bonuses: Bonuses? = null,
    /** Read from [text] when absent: [chargesInfo]. */
    val charges: ItemCharges? = null,
    /** Can be used as a spellcasting focus. */
    val focus: Boolean = false,
    override val resist: List<String> = emptyList(),
    override val immune: List<String> = emptyList(),
    override val vulnerable: List<String> = emptyList(),
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Defensive, Sourced {
    val isWeapon: Boolean get() = weaponType != null || (damage != null && category.contains("weapon", ignoreCase = true))
    val isBodyArmour: Boolean get() = armorBase != null
}

/** A source book. [name] is the id in every record's `source` ("PHB5.5"); [free] ones need no purchase. */
@Serializable
data class Book(val name: String, val title: String, val free: Boolean = false)

/** The species of one book, or your homebrew. */
data class SpeciesBook(val name: String, val title: String, val species: List<Race>)

@Serializable
data class Skill(val name: String, val ability: String)

@Serializable
data class Pack(
    val id: String,
    val name: String? = null,
    val license: String? = null,
    val distributable: Boolean = false,
    val attribution: String? = null,
)

class Rules(
    val classes: Map<String, ClassDef>,
    /** All spells, ordered by level then pack order. */
    val spells: List<Spell>,
    val races: List<Race>,
    val feats: List<Feat>,
    val backgrounds: List<Background>,
    val skills: List<Skill>,
    val packs: List<Pack>,
    /** Premade equipment for the Items tab. */
    val items: List<Equipment> = emptyList(),
    /** Conditions and spell effects for the Effects tab (`conditions/conditions.json`). */
    val effects: List<Effect> = emptyList(),
    /** Source books (`books/books.json`), each with a switch in Settings. */
    val books: List<Book> = emptyList(),
    /** Ids of the books that are switched on ([onlyBooks]); null for the full rules. */
    val booksOn: Set<String>? = null,
    /** Invocations, metamagic, maneuvers and such (`options/options.json`). */
    val options: List<ClassOption> = emptyList(),
    val masteries: List<Mastery> = emptyList(),
) {
    private val optionsByName: Map<String, ClassOption> by lazy { options.associateBy { it.name } }
    fun option(name: String): ClassOption? = optionsByName[name]
    fun mastery(name: String?): Mastery? = masteries.find { it.name == name }

    /** Also finds "+1 Amulet" for "Amulet, +1" (D&D Beyond's way of writing it). */
    fun item(name: String): Equipment? = byName[name.lowercase()] ?: PLUS.find(name)?.destructured?.let { (n, p) -> byName["$p $n".lowercase()] }
    private val byName: Map<String, Equipment> by lazy { items.associateBy { it.name.lowercase() } }
    /** The record of a carried item, or one made from its own [Item.bonus] when the rules don't have it. */
    fun item(i: Item): Equipment? = item(i.name) ?: i.bonus?.let {
        Equipment(i.name, weight = i.weight, attunement = it.attunement, acBonus = it.ac, saveBonus = it.save, spellAttackBonus = it.spellAttack, spellDcBonus = it.spellDc)
    }
    fun effect(id: String): Effect? = effects.find { it.id == id }
    /** The effect a spell puts on its target (Mage Armor, Haste...), if any. */
    fun effectOfSpell(spell: String): Effect? = effects.find { it.spell == spell }

    /**
     * Only what is in at least one of the books in [on] (the switches in Settings). Skills, conditions and actions
     * always stay: the sheet needs them. A record without `source` is only kept when it comes from the srd pack.
     */
    fun onlyBooks(on: Set<String>): Rules {
        fun ok(source: List<String>, pack: String?) = if (source.isEmpty()) pack == null || pack == "srd" else source.any { it in on }
        return Rules(
            classes = classes.filterValues { ok(it.source, it.pack) }
                .mapValues { (_, c) -> c.copy(subclasses = c.subclasses.filterValues { ok(it.source, it.pack) }) },
            spells = spells.filter { ok(it.source, it.pack) },
            races = races.filter { ok(it.source, it.pack) },
            feats = feats.filter { ok(it.source, it.pack) },
            backgrounds = backgrounds.filter { ok(it.source, it.pack) },
            skills = skills,
            packs = packs,
            items = items.filter { ok(it.source, it.pack) },
            effects = effects.filter { (it.spell == null && it.kind != DRAWBACK && it.kind != FEATURE_EFFECT) || ok(it.source, it.pack) },
            books = books,
            booksOn = on,
            options = options.filter { ok(it.source, it.pack) },
            masteries = masteries,
        )
    }

    /** These rules with some lists replaced. */
    fun copyWith(classes: Map<String, ClassDef> = this.classes, spells: List<Spell> = this.spells, races: List<Race> = this.races, feats: List<Feat> = this.feats,
        backgrounds: List<Background> = this.backgrounds, items: List<Equipment> = this.items, books: List<Book> = this.books): Rules =
        Rules(classes, spells, races, feats, backgrounds, skills, packs, items, effects, books, booksOn, options, masteries)

    /** Book id -> number of things from it in these rules. */
    val bookCounts: Map<String, Int> by lazy {
        (classes.values.flatMap { c -> listOf(c.source) + c.subclasses.values.map { it.source } } + spells.map { it.source } + races.map { it.source } +
            feats.map { it.source } + backgrounds.map { it.source } + items.map { it.source } + options.map { it.source }).flatten().groupingBy { it }.eachCount()
    }

    /**
     * What [c] uses that is only in books that are off: name -> books that have it. Call this on the full rules.
     * The sheet leaves these things out, so its numbers can be wrong.
     */
    fun missing(c: Character, on: Set<String>): Map<String, List<String>> {
        val cls = classes[c.cls]
        val sub = c.subclass?.let { cls?.subclasses?.get(it) }
        val spellNames = (c.cantrips + c.spellbook + c.prepared + c.featureSpells.values.flatten()).toSet()
        val used = listOfNotNull(cls?.let { it.name to it.source }, sub?.let { it.name to it.source },
            race(c.race)?.let { it.name to it.source }, background(c.background)?.let { it.name to it.source }) +
            c.feats.distinct().mapNotNull(::feat).map { it.name to it.source } +
            spells.filter { it.name in spellNames || it.name in sub?.spells.orEmpty().filterKeys { l -> l <= c.level }.values.flatten() }.map { it.name to it.source } +
            c.picks.values.flatten().mapNotNull(::option).map { it.name to it.source } +
            c.inventory.mapNotNull { item(it.name) }.map { it.name to it.source }
        return used.filter { (_, s) -> s.isNotEmpty() && s.none { it in on } }.toMap()
    }

    /** The class as it is for [c] now: with the spells of its subclass (Eldritch Knight) and the spell lists its features add. */
    fun classOf(c: Character): ClassDef? {
        val cls = classes[c.cls] ?: return null
        val sub = c.subclass?.let { cls.subclasses[it] }
        val cast = sub?.casting?.takeIf { cls.slots.isEmpty() }
        val own = if (cast == null) cls else cls.copy(spellAbility = cast.spellAbility, spellList = cast.spellList, cantrips = cast.cantrips, prepared = cast.prepared,
            slots = cast.slots, prepareWhen = cast.prepareWhen)
        val lists = (cls.features.entries.toList() + (sub?.features?.entries ?: emptySet())).filter { it.key <= c.level }.flatMap { it.value }.filter { it.spellLists.isNotEmpty() }
        return if (lists.isEmpty()) own else own.copy(spellList = (own.spellList + lists.filter { !it.noCantrips }.flatMap { it.spellLists }).distinct(),
            levelledLists = lists.filter { it.noCantrips }.flatMap { it.spellLists }.distinct())
    }
    fun spellsFor(cls: ClassDef): List<Spell> = spells.filter { s -> cls.name in s.classes || s.name in cls.extraSpells || cls.spellList.any { it in s.classes } || s.level > 0 && cls.levelledLists.any { it in s.classes } }
    fun race(name: String?): Race? = races.find { it.name == name }
    /**
     * The species per book, to pick the book first: books in their own order, then homebrew. A species that is in two
     * books is under both. Books that are off aren't listed.
     */
    val speciesBooks: List<SpeciesBook> by lazy {
        val known = books.filter { booksOn == null || it.name in booksOn }.map { b -> SpeciesBook(b.name, b.title, races.filter { r -> b.name in r.source || r.source.isEmpty() && r.bookTag == b.name }) }
        val rest = races.filter { r -> known.none { r in it.species } }.groupBy { it.bookTag }.map { (n, l) -> SpeciesBook(n, if (n == "Homebrew") "Your own species" else "Other species", l) }
        (known + rest).filter { it.species.isNotEmpty() }.map { b -> b.copy(species = b.species.sortedBy { it.name }) }
    }
    fun feat(name: String?): Feat? = feats.find { it.name == name }
    /** Feats to choose from with a background: one, unless it has `featFrom`. Empty when its only feat isn't in the rules. */
    fun backgroundFeats(bg: Background): List<Feat> =
        (listOfNotNull(feat(bg.feat)) + (bg.featFrom?.let { c -> feats.filter { it.category == c } } ?: emptyList())).distinctBy { it.name }
    fun background(name: String?): Background? = backgrounds.find { it.name == name }
    val skillNames: List<String> get() = skills.map { it.name }

    companion object {
        private val PLUS = Regex("^(.*), (\\+\\d)$")
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }

        fun parse(text: String): Rules = from(json.parseToJsonElement(text).jsonObject)

        /** Builds the typed model from the merged-rules JSON object (keys: classes/<id>, spells/level-N, races, ...). */
        fun from(o: JsonObject): Rules {
            fun <T> list(key: String, f: (JsonElement) -> T): List<T> = (o[key] as? JsonArray)?.map(f) ?: emptyList()
            val classes = o.filterKeys { it.startsWith("classes/") }.map { (k, v) ->
                val id = k.removePrefix("classes/")
                val c = json.decodeFromJsonElement<ClassDef>(v)
                id to c.copy(id = c.id.ifEmpty { id })
            }.toMap()
            val spells = o.keys.filter { it.startsWith("spells/level-") }
                .sortedBy { it.removePrefix("spells/level-").toIntOrNull() ?: 0 }
                .flatMap { k ->
                    val lvl = k.removePrefix("spells/level-").toIntOrNull() ?: 0
                    list(k) { json.decodeFromJsonElement<Spell>(it) }.map { s -> if (s.level < 0) s.copy(level = lvl) else s }
                }
            return Rules(
                classes = classes,
                spells = spells,
                races = list("races") { json.decodeFromJsonElement<Race>(it) },
                feats = list("feats") { json.decodeFromJsonElement<Feat>(it) },
                backgrounds = list("backgrounds") { json.decodeFromJsonElement<Background>(it) },
                skills = list("skills") { json.decodeFromJsonElement<Skill>(it) },
                packs = list("_packs") { json.decodeFromJsonElement<Pack>(it) },
                items = list("items") { json.decodeFromJsonElement<Equipment>(it) },
                effects = list("conditions") { json.decodeFromJsonElement<Effect>(it) },
                books = list("books") { json.decodeFromJsonElement<Book>(it) },
                options = list("options") { ClassOption.from(it.jsonObject) },
                masteries = list("masteries") { json.decodeFromJsonElement<Mastery>(it) },
            )
        }
    }
}

/** The race trait with a lineage choice (Elven Lineage), if any. */
val Race.lineageTrait: Feature? get() = traits.find { it.lineage != null }
fun Race.lineage(id: String?): Lineage? = lineageTrait?.lineage?.find { it.id == id }
/** Spells a lineage has granted by character [level]. */
fun Lineage.spellsAt(level: Int): List<String> = spells.filter { it.level <= level }.map { it.spell }

private val ABILITY_KEYS = mapOf("Strength" to "str", "Dexterity" to "dex", "Constitution" to "con", "Intelligence" to "int", "Wisdom" to "wis", "Charisma" to "cha")

/** Ability minimums in the prerequisite ("Strength 13 or higher or ... Dexterity 13 or higher"): any one is enough. Other requirements are not checked. */
fun Feat.meetsPrerequisite(c: Character): Boolean {
    val mins = Regex("(Strength|Dexterity|Constitution|Intelligence|Wisdom|Charisma) (\\d+)").findAll(prerequisite ?: return true)
        .map { ABILITY_KEYS.getValue(it.groupValues[1]) to it.groupValues[2].toInt() }.toList()
    return mins.isEmpty() || mins.any { (k, n) -> c.ability(k) >= n }
}

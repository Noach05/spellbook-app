package app.spellbook.core

import kotlinx.serialization.Serializable

// Death saving throws, Hit Dice, and what to prompt at the end of a rest.

// ---- Death saves ----

/** Death saving throws at 0 HP. [stable]: no more saves, still Unconscious. Three [failures]: dead. */
@Serializable
data class DeathSaves(val successes: Int = 0, val failures: Int = 0, val stable: Boolean = false)

enum class DeathSaveOutcome(val label: String) {
    SUCCESS("Success"),
    FAILURE("Failure"),
    TWO_FAILURES("Natural 1: two failures"),
    STABLE("Third success: you are stable"),
    DEAD("Third failure: you die"),
    UP("Natural 20: you are back with 1 HP"),
}

val Character.dead: Boolean get() = deathSaves.failures >= 3
val Character.stable: Boolean get() = hp.current == 0 && !dead && deathSaves.stable
/** At 0 HP and not stable or dead: roll a death save at the start of each of your turns. */
val Character.dying: Boolean get() = hp.current == 0 && hp.total > 0 && !dead && !deathSaves.stable

/** Modifiers to death saves: those on every save (Bless, Exhaustion), Beacon of Hope, and Advantage from a feat or trait. */
val SheetInfo.deathSaveMod: D20Mod
    get() = d20("save", "death").let { m -> m.copy(
        adv = m.adv || feats.any { it.deathSaveAdv } || allFeatures.any { it.deathSaveAdv },
        dis = m.dis || allFeatures.any { it.deathSaveDis },
    ) }

/** A d20 lower than this counts as this (Periapt of Wound Closure: 10); 0 when nothing does that. */
val SheetInfo.deathSaveMin: Int get() = activeItems.maxOfOrNull { it.deathSaveMin } ?: 0

/**
 * One death save: [d20] is the number on the (kept) die, [bonus] everything added to it. 10 or higher succeeds. A
 * natural 1 is two failures, a natural 20 gives 1 HP. Three successes: stable, three failures: dead.
 */
fun SheetInfo.deathSave(d20: Int, bonus: Int): Pair<Character, DeathSaveOutcome> {
    val die = maxOf(d20, deathSaveMin)
    val ds = char.deathSaves
    if (die == 20) return char.heal(1) to DeathSaveOutcome.UP
    if (die != 1 && die + bonus >= 10)
        return if (ds.successes >= 2) char.stabilise() to DeathSaveOutcome.STABLE
        else char.copy(deathSaves = ds.copy(successes = ds.successes + 1)) to DeathSaveOutcome.SUCCESS
    val c = char.failDeathSave(if (die == 1) 2 else 1)
    return c to (if (c.dead) DeathSaveOutcome.DEAD else if (die == 1) DeathSaveOutcome.TWO_FAILURES else DeathSaveOutcome.FAILURE)
}

fun Character.failDeathSave(n: Int = 1): Character =
    copy(deathSaves = deathSaves.copy(failures = minOf(3, deathSaves.failures + n), stable = false))

/** Stable at 0 HP: three successes, Spare the Dying or a DC 10 Medicine check. */
fun Character.stabilise(): Character = copy(deathSaves = DeathSaves(stable = true))

/** Wipe the marks, to correct a mistake. */
fun Character.resetDeathSaves(): Character = copy(deathSaves = DeathSaves())

/**
 * Killed without damage (Power Word Kill). Death Ward stops that and ends: then the name of the effect is returned
 * and nothing else happens.
 */
fun SheetInfo.killOutright(): Pair<Character, String?> {
    effects.firstOrNull { it.dropTo1 }?.let { return char.endEffect(rules, it.id) to it.name }
    val c = char.endConcentration(rules)
    return c.copy(hp = c.hp.copy(current = 0, temp = 0), deathSaves = DeathSaves(failures = 3)) to null
}

// ---- Hit Dice ----

/** You have one Hit Die per level; a long rest gives them all back. */
val SheetInfo.hitDiceLeft: Int get() = (char.level - char.hitDiceUsed).coerceIn(0, char.level)

/** HP from a Hit Die that shows [roll]: plus CON on a short rest ([addCon]), at least 1; doubled by the Periapt of Wound Closure. */
fun SheetInfo.hitDieHealing(roll: Int, addCon: Boolean = true): Int =
    maxOf(1, roll + if (addCon) mod(ability("con")) else 0) * (activeItems.maxOfOrNull { it.hitDieTimes } ?: 1)

/** Spend one Hit Die that shows [roll]. Nothing changes when there are none left or you are at 0 HP on a rest. */
fun SheetInfo.spendHitDie(roll: Int, addCon: Boolean = true): Character =
    if (hitDiceLeft == 0 || char.hp.current == 0) char
    else char.heal(hitDieHealing(roll, addCon)).copy(hitDiceUsed = char.hitDiceUsed + 1)

/** Take back a Hit Die spent by mistake (the HP stay). */
fun Character.undoHitDie(): Character = copy(hitDiceUsed = maxOf(0, hitDiceUsed - 1))

/** A rest only starts with at least 1 HP. */
val Character.canRest: Boolean get() = hp.current > 0

/** Saves to make before a [rest] counts (Poisoned Roots). */
fun SheetInfo.restSaves(rest: String): List<Feature> = allFeatures.filter { it.restSave?.rest == rest }

// ---- Rest prompts ----

/**
 * Something to do or decide at the end of a rest, in the rules data (`restPrompt`). [rest]: "short", "long" or "any".
 * The rest dialog always shows [text]; the other fields add a button.
 */
@Serializable
data class RestPrompt(
    val rest: String,
    val text: String,
    /** "arcaneRecovery", "prepareOne" (swap one prepared spell), "cantrip" (swap one cantrip) "expertise" (another skill for `swapExpertise`),
     * "option" (another of the feature's `options`), "use" (use the feature now) or "picks:weapon" (change picks of that type). */
    val action: String? = null,
    /** Dice of extra healing (Chef: 1d8). */
    val heal: String? = null,
    /** Temporary HP: your level plus the best of these ability modifiers (Inspiring Leader). */
    val tempHp: List<String> = emptyList(),
)

/** What to prompt after a [rest] ("short" or "long"), with the feature, feat or lineage it comes from. */
fun SheetInfo.restPrompts(rest: String): List<Pair<String, RestPrompt>> =
    ((race?.traits ?: emptyList()).map { it.name to it.restPrompt } + listOfNotNull(lineage?.let { it.name to it.restPrompt }) +
        ownFeatures.map { it.name to it.restPrompt } + feats.distinct().map { it.name to it.restPrompt } + featBenefits.map { it.second.name to it.second.restPrompt })
        .flatMap { (n, l) -> l.filter { it.rest == rest || it.rest == "any" }.map { n to it } }
        .filter { (_, p) -> p.action != "arcaneRecovery" || (!arcaneRecoveryUsed && anySpent) }

fun SheetInfo.restTempHp(p: RestPrompt): Int = char.level + p.tempHp.maxOf { mod(ability(it)) }

/** Skills that can have the changeable Expertise of [feat]: proficient, and no Expertise from anything else. */
fun SheetInfo.swapExpertiseOptions(feat: String): List<String> =
    rules.skillNames.filter { (it in char.skills && skillRank(it) < 2) || it == char.featureOptions[feat] }
fun Character.setExpertise(feat: String, skill: String): Character = copy(featureOptions = featureOptions + (feat to skill))

/** Class cantrips you could learn instead of one you have. */
val SheetInfo.newCantrips: List<Spell>
    get() = all.filter { it.level == 0 && known.none { k -> k.name == it.name } }.sortedWith(BY_LEVEL_NAME)

fun Character.swapCantrip(old: String, new: String): Character = copy(cantrips = cantrips.map { if (it == old) new else it })

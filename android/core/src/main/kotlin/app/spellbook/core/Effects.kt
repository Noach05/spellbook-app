package app.spellbook.core

import kotlinx.serialization.Serializable

/** Save with [save] on "damage" or "turnEnd" to end an effect. */
@Serializable
data class RepeatSave(val save: String, val on: String)

/** Something to roll for while an effect is on (Shadow's Will): the first row whose [TableRow.max] is at least the roll. */
@Serializable
data class EffectTable(val dice: String, val rows: List<TableRow>) {
    fun row(roll: Int): TableRow? = rows.firstOrNull { roll <= it.max }
}

/** [effect]: id of an effect this result puts on you. */
@Serializable
data class TableRow(val max: Int, val text: String, val effect: String? = null)

/**
 * A condition or spell effect (rules `conditions/conditions.json`). Active effects are stored on the character in
 * `conditions` (id -> value) and every stat on the sheet takes them into account.
 *
 * Roll tokens in [adv], [dis] and [autoFail]: "attack", "check", "initiative", "save" (all saves), "save:dex" (one
 * ability), "attackedBy" (attack rolls against you), "spellAttack", "weaponAttack".
 */
@Serializable
data class Effect(
    val id: String,
    val name: String,
    /** "condition", "spell" (ended by "End all spell effects") or "action" (Dodge). */
    val kind: String = "condition",
    val text: String = "",
    /** Spell that puts this effect on its target: casting it offers to apply the effect. */
    val spell: String? = null,
    /** Levels for a stacking condition (Exhaustion: 6). 0 = on or off. */
    val levels: Int = 0,
    /** Ends by itself: 0 = at the start of your next turn (Shield), 1 = at the end of your next turn (Lethargy). */
    val turns: Int? = null,
    /** Other conditions that come with this one (Stunned: Incapacitated). */
    val implies: List<String> = emptyList(),
    val ac: Int = 0,
    /** Base AC = this + DEX while not wearing armour (Mage Armor). */
    val acBase: Int? = null,
    /** AC can't be lower than this (Barkskin). */
    val acMin: Int? = null,
    val speed: Int = 0,
    val speedMult: Double = 1.0,
    val speedZero: Boolean = false,
    /** Dice added to attack rolls / saving throws ("1d4", "-1d4"). */
    val attackDice: String? = null,
    val saveDice: String? = null,
    /** Flat change to saving throws per ability (Slow: dex -2). */
    val saveFlat: Map<String, Int> = emptyMap(),
    val adv: List<String> = emptyList(),
    val dis: List<String> = emptyList(),
    val autoFail: List<String> = emptyList(),
    /** A d20 lower than this counts as this on your D20 Tests (Trance of Order: 10). */
    val d20Min: Int = 0,
    /** No actions, Bonus Actions or Reactions (Incapacitated). */
    val incapacitated: Boolean = false,
    val noReactions: Boolean = false,
    /** An action or a Bonus Action each turn, not both (Slow). */
    val actionOrBonus: Boolean = false,
    /** One more action each turn (Haste). */
    val extraAction: Boolean = false,
    /** Effect applied when this one ends (Haste: lethargy). */
    val endsInto: String? = null,
    /** Ends when you put on body armour (Mage Armor). */
    val endOnArmour: Boolean = false,
    override val resist: List<String> = emptyList(),
    override val immune: List<String> = emptyList(),
    override val vulnerable: List<String> = emptyList(),
    /** When you would drop to 0 HP you drop to 1 instead and the effect ends (Death Ward). */
    val dropTo1: Boolean = false,
    /** The cast dialog offers to put it on you by default; false for hostile spells and ones meant for others. */
    val self: Boolean = true,
    /** Maximum HP per slot level above 1 when cast (Aid: 5). */
    val maxHpPerSlot: Int = 0,
    /** Save again to end it, DC 13 + proficiency bonus: on "damage" (whenever you take some) or "turnEnd". */
    val repeatSave: RepeatSave? = null,
    val table: EffectTable? = null,
    /** Other changes to the sheet while it is on (Innate Sorcery: spell save DC). */
    val bonuses: Bonuses? = null,
    /** Books this is in (ids from `books`): shown when any of them is switched on. */
    override val source: List<String> = emptyList(),
    override val pack: String? = null,
) : Defensive, Sourced

/** Modifiers to one kind of D20 Test, from conditions, spell effects and items. */
@Serializable
data class D20Mod(
    val flat: Int = 0,
    val dice: List<String> = emptyList(),
    val adv: Boolean = false,
    val dis: Boolean = false,
    val autoFail: Boolean = false,
    /** A d20 lower than this counts as this (Reliable Talent: 10). */
    val min: Int = 0,
) {
    /** "+1d4 (adv)" etc., empty when nothing applies beyond the flat number. */
    val extra: String get() = listOfNotNull(
        dice.joinToString(" ") { if (it.startsWith("-")) it else "+$it" }.ifEmpty { null },
        if (min > 0) "min $min" else null,
        when { autoFail -> "auto-fail"; adv && !dis -> "adv"; dis && !adv -> "dis"; else -> null },
    ).joinToString(" ")
}

/** What has been used this turn on the Battle tab. Reset by Next turn. */
@Serializable
data class TurnState(
    /** Feet of movement used. */
    val moved: Int = 0,
    /** Actions used (Haste gives 2). */
    val actions: Int = 0,
    val bonus: Boolean = false,
    val reaction: Boolean = false,
    /** Dash taken this turn: each adds [SheetInfo.dashSpeed] to the movement. */
    val dashes: Int = 0,
    /** Extra actions from Action Surge. */
    val extra: Int = 0,
)

/** Active effect ids, with the ones they imply. */
fun activeEffectIds(c: Character, rules: Rules): Set<String> {
    val out = linkedSetOf<String>()
    fun add(id: String) {
        if (!out.add(id)) return
        rules.effect(id)?.implies?.forEach(::add)
    }
    c.conditions.filterValues { it > 0 }.keys.forEach(::add)
    return out
}

// ---- Character changes ----

/** Start value of an effect: its level 1, or the number of turn boundaries before it ends. */
private fun startValue(e: Effect): Int = if (e.levels > 0) 1 else (e.turns?.let { it + 1 } ?: 1)

fun Character.addEffect(e: Effect): Character = copy(conditions = conditions + (e.id to startValue(e)))

/** Exhaustion level (0 removes it). */
fun Character.setEffectLevel(e: Effect, n: Int): Character {
    val v = n.coerceIn(0, maxOf(1, e.levels))
    return copy(conditions = if (v == 0) conditions - e.id else conditions + (e.id to v))
}

/** End an effect. Haste turns into Lethargy; ending the effect of the spell you concentrate on ends concentration. */
fun Character.endEffect(rules: Rules, id: String): Character {
    val e = rules.effect(id)
    var c = copy(conditions = conditions - id)
    if (id in conditions && (e?.maxHpPerSlot ?: 0) > 0) c = c.setHpBonus(0)
    if (e?.spell != null && e.spell == concentration) c = c.copy(concentration = null)
    e?.endsInto?.let { rules.effect(it) }?.let { c = c.addEffect(it) }
    return c
}

/** Ends every spell effect on the character (and concentration). */
fun Character.endSpellEffects(rules: Rules): Character {
    var c = this
    for (id in conditions.keys) if (rules.effect(id)?.kind == "spell") c = c.endEffect(rules, id)
    return c.copy(concentration = null)
}

/** Stop concentrating: the effect of that spell on you ends too. */
fun Character.endConcentration(rules: Rules): Character {
    val spell = concentration ?: return this
    val e = rules.effectOfSpell(spell)
    return (if (e != null && e.id in conditions) endEffect(rules, e.id) else this).copy(concentration = null)
}

/**
 * After casting [s]: a concentration spell replaces the one you were concentrating on, and with [applyToSelf] the
 * spell's effect (Mage Armor, Haste...) goes on you. [concentrate] false: this casting needs no concentration.
 */
fun Character.afterCast(rules: Rules, s: Spell, applyToSelf: Boolean, slotLevel: Int = s.level, concentrate: Boolean = true): Character {
    var c = this
    if (s.concentration && concentrate) c = c.endConcentration(rules).copy(concentration = s.name)
    val e = rules.effectOfSpell(s.name)
    if (applyToSelf && e != null) {
        c = c.addEffect(e)
        if (e.maxHpPerSlot > 0) c = c.setHpBonus(e.maxHpPerSlot * (slotLevel - 1))
    }
    return c
}

/** Equipping body armour ends Mage Armor. */
fun Character.endArmourEffects(rules: Rules): Character {
    var c = this
    for (id in conditions.keys) if (rules.effect(id)?.endOnArmour == true) c = c.endEffect(rules, id)
    return c
}

// ---- Turn ----

fun Character.useAction(): Character = copy(turn = turn.copy(actions = turn.actions + 1))
fun Character.useBonus(on: Boolean = true): Character = copy(turn = turn.copy(bonus = on))
fun Character.useReaction(on: Boolean = true): Character = copy(turn = turn.copy(reaction = on))
fun Character.undoAction(): Character = copy(turn = turn.copy(actions = maxOf(0, turn.actions - 1)))
fun Character.move(feet: Int, max: Int): Character = copy(turn = turn.copy(moved = (turn.moved + feet).coerceIn(0, maxOf(max, turn.moved))))
/** Dash: uses an action, adds your base movement to this turn's movement. */
fun Character.dash(): Character = copy(turn = turn.copy(actions = turn.actions + 1, dashes = turn.dashes + 1))

/** Next turn: movement and actions reset; effects that last a number of turns count down (Shield, Lethargy, Dodge). */
fun Character.nextTurn(rules: Rules): Character {
    val timed = conditions.filterKeys { rules.effect(it)?.turns != null }
    val ticked = timed.mapValues { it.value - 1 }
    val next = copy(turn = TurnState(), conditions = conditions - timed.keys + ticked.filterValues { it > 0 })
    // Ominous Will: what follows when it runs out
    return ticked.filterValues { it <= 0 }.keys.mapNotNull { rules.effect(it)?.endsInto?.let(rules::effect) }.fold(next) { c, e -> c.addEffect(e) }
}

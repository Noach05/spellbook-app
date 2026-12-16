package app.spellbook.core

/** Which part of the turn an option uses. */
enum class Economy { ACTION, BONUS, REACTION }

/**
 * Something the character can do in combat, for the Battle tab lists. Exactly one of [spell], [weapon] or neither
 * (a standard action or a feature) is set.
 */
data class BattleOption(
    val name: String,
    val detail: String,
    val economy: Economy,
    val spell: Spell? = null,
    val weapon: Equipment? = null,
    /** Effect to apply when used (Dodge). */
    val effect: String? = null,
    /** "dash": adds base movement to this turn's movement. */
    val special: String? = null,
    /** The feature, for its dice and its limited or Channel Divinity uses. */
    val feature: SheetFeature? = null,
    /** It takes no part of the turn (Action Surge). */
    val anytime: Boolean = false,
)

private val STANDARD_ACTIONS = listOf(
    Triple("Attack", "Make an attack with a weapon or an Unarmed Strike.", null),
    Triple("Dash", "Add your base movement to this turn (Haste does not double it).", "dash"),
    Triple("Disengage", "Your movement doesn't provoke Opportunity Attacks this turn.", null),
    Triple("Dodge", "Attacks against you have Disadvantage, DEX saves Advantage, until your next turn.", "dodge"),
    Triple("Help", "Give an ally Advantage on its next check or attack against a creature within 5 ft of you.", null),
    Triple("Hide", "DC 15 DEX (Stealth) check while out of sight; on a success you are Invisible.", null),
    Triple("Influence", "CHA or WIS check to sway a creature's attitude.", null),
    Triple("Magic", "Cast a spell, use a magic item or a magical feature.", null),
    Triple("Ready", "Prepare an action and its trigger; it uses your Reaction when the trigger happens.", null),
    Triple("Search", "WIS check (Insight, Medicine, Perception, Survival) to find something.", null),
    Triple("Study", "INT check (Arcana, History, Investigation, Nature, Religion) to recall or analyse.", null),
    Triple("Utilize", "Use a nonmagical object.", null),
)

/** Casting time of a spell as action economy; null for longer casting times (1 minute or more). */
fun Spell.economy(): Economy? = when {
    Regex("bonus", RegexOption.IGNORE_CASE).containsMatchIn(time) -> Economy.BONUS
    Regex("reaction", RegexOption.IGNORE_CASE).containsMatchIn(time) -> Economy.REACTION
    isAction -> Economy.ACTION
    else -> null
}

/** Action type a feature's rules text describes ("As a Bonus Action", "take a Reaction", "Magic action"), or null. */
fun featureEconomy(text: String?): Economy? {
    val t = text ?: return null
    return when {
        Regex("Bonus Action", RegexOption.IGNORE_CASE).containsMatchIn(t) -> Economy.BONUS
        Regex("\\bReaction\\b").containsMatchIn(t) -> Economy.REACTION
        Regex("\\b(Magic|Utilize) action|take an action|as an action", RegexOption.IGNORE_CASE).containsMatchIn(t) -> Economy.ACTION
        else -> null
    }
}

/** Everything the character can do with [e]: standard actions, weapons, spells (prepared, free, cantrips) and features. */
fun SheetInfo.battleOptions(e: Economy): List<BattleOption> = buildList {
    if (e == Economy.ACTION) {
        for (w in weapons) {
            val dmg = weaponDice(w).joinToString(" / ") { it.first }
            add(BattleOption(w.name, "Attack ${signed(weaponAttack(w))} · $dmg${masteryOf(w)?.let { " · ${it.name}" } ?: ""}${if (!proficientWith(w)) " · not proficient" else ""}", e, weapon = w))
        }
        STANDARD_ACTIONS.forEach { (n, t, sp) -> add(BattleOption(n, if (n == "Attack" && attacks > 1) "Make $attacks attacks, each with a weapon or an Unarmed Strike." else t, e, effect = if (sp == "dodge") "dodge" else null, special = if (sp == "dash") "dash" else null)) }
    }
    if (e == Economy.BONUS) {
        val light = weapons.filter { it.isLight && !it.isRanged }
        if (light.size >= 2) add(BattleOption("Light weapon attack", "After attacking with a Light weapon: attack with a different Light weapon (no ability modifier to damage unless negative).", e))
    }
    if (e == Economy.REACTION) {
        add(BattleOption("Opportunity Attack", "When a creature you can see leaves your reach: one melee attack.", e))
        add(BattleOption("Readied action", "Take the action you readied when its trigger happens.", e))
    }
    val asBonus = if (e == Economy.BONUS) allFeatures.flatMap { it.bonusActionSpells } else emptyList()
    for (s in known) if (s.economy() == e || s.name in asBonus) {
        val how = s.roll()?.let { r -> listOfNotNull(if (r.attack) "attack ${signed(spellAttack)}" else null, r.save?.let { "DC $saveDc ${it.uppercase()}" }).joinToString(" · ") } ?: ""
        add(BattleOption(s.name, listOf(levelName(s.level), rangeText(s), how).filter { it.isNotEmpty() }.joinToString(" · "), e, spell = s))
    }
    if (e == Economy.ACTION) for (f in features) if (f.action == "actionSurge") add(BattleOption(f.name, f.text ?: "", e, feature = f, anytime = true))
    for (f in features) if (featureEconomy(f.text) == e && f.name !in map { it.name }) {
        add(BattleOption(f.name, (f.text ?: "").replace("**", "").lineSequence().first().take(160), e, feature = f))
    }
}

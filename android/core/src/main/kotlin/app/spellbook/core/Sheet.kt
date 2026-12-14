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
    val slots: List<Int> = cls.slots[char.level] ?: emptyList()
    /** Spent slots per slot level, same length as [slots]. */
    val spent: List<Int> = slots.indices.map { char.slotsUsed.getOrElse(it) { 0 } }
    fun left(j: Int): Int = slots[j] - spent[j]
    val preparedLimit: Int = cls.prepared?.get(char.level) ?: 0

    /** Feats the character has, as rules records (unknown names are skipped). */
    val feats: List<Feat> = char.feats.mapNotNull(rules::feat)

    val pb = proficiency(char.level)
    val spellMod = mod(char.ability(cls.spellAbility))

    private fun <T> upTo(src: Map<Int, List<T>>): List<T> = src.entries.sortedBy { it.key }.filter { it.key <= char.level }.flatMap { it.value }

    /** Class and subclass features gained so far (raw rules records). */
    val ownFeatures: List<Feature> = upTo(cls.features) + (subclass?.let { upTo(it.features) } ?: emptyList())

    // ---- Conditions and spell effects ----

    /** Active effect ids, including implied ones (Stunned brings Incapacitated). */
    val effectIds: Set<String> = activeEffectIds(char, rules)
    val effects: List<Effect> = effectIds.mapNotNull(rules::effect)
    val exhaustion: Int = char.conditions["exhaustion"] ?: 0
    fun hasEffect(id: String) = id in effectIds
    /** Effects that are on only because another one implies them (shown greyed, ended with their source). */
    val impliedOnly: Set<String> = effectIds - char.conditions.keys

    // ---- Proficiencies ----

    private val profSources: List<Proficiencies> = ownFeatures.mapNotNull { it.proficiencies } + feats.mapNotNull { it.proficiencies }
    val weaponProficiencies: Set<String> = (cls.weapons + profSources.flatMap { it.weapons }).toSet()
    val armourProficiencies: Set<String> = (cls.armor + profSources.flatMap { it.armor }).toSet()
    /** Trained with this weapon or armour. Items without a weapon or armour type need no training. */
    fun proficientWith(e: Equipment): Boolean =
        (e.weaponType == null || e.weaponType in weaponProficiencies) && (e.armorType == null || e.armorType in armourProficiencies)

    // ---- Equipment ----

    /** Equipped items with their rules record (premade items matched by name). */
    val equipped: List<Pair<Item, Equipment>> = char.inventory.filter { it.equipped }.mapNotNull { i -> rules.item(i.name)?.let { i to it } }
    /** Magic items whose bonuses count: equipped, and attuned if they need it. */
    val activeItems: List<Equipment> = equipped.filter { (i, e) -> !e.attunement || i.attuned }.map { it.second }
    val attunedCount: Int = char.inventory.count { it.attuned }
    /** Equipped items that match premade armour or shields by name. */
    val wornArmour: List<Equipment> = equipped.map { it.second }.filter { it.armorBase != null || it.shieldBonus != null }
    val bodyArmour: Equipment? = wornArmour.firstOrNull { it.armorBase != null }
    /** Wearing armour you aren't trained with: no spellcasting, Disadvantage on STR and DEX tests. */
    val untrainedArmour: List<Equipment> = wornArmour.filter { !proficientWith(it) }
    private val itemSaveBonus: Int = activeItems.sumOf { it.saveBonus }

    /**
     * Unarmoured 10 + DEX (or Mage Armor 13 + DEX), or the equipped armour (DEX capped by its type), plus a shield,
     * magic item and effect bonuses (Shield, Haste, Slow), with Barkskin's minimum.
     */
    val armourClass: Int = run {
        val dex = mod(char.ability("dex"))
        val body = bodyArmour
        val unarmoured = (effects.mapNotNull { it.acBase } + 10).maxOf { it } + dex
        val base = if (body == null) unarmoured else body.armorBase!! + when (val m = body.dexMax ?: 99) { 0 -> 0; else -> minOf(dex, m) }
        val total = base + (wornArmour.mapNotNull { it.shieldBonus }.maxOrNull() ?: 0) + activeItems.sumOf { it.acBonus } + effects.sumOf { it.ac }
        maxOf(total, effects.mapNotNull { it.acMin }.maxOrNull() ?: 0)
    }
    /** Where the AC comes from, for the Stats tab. */
    val armourSource: String = (wornArmour.map { it.name } +
        activeItems.filter { it.acBonus != 0 && it !in wornArmour }.map { it.name } +
        effects.filter { it.ac != 0 || it.acMin != null || (it.acBase != null && bodyArmour == null) }.map { it.name })
        .joinToString(" + ").ifEmpty { "No armour" }

    /** Modifiers to a D20 Test: [kind] "save", "check", "attack" or "initiative"; [ability] for saves and checks. */
    fun d20(kind: String, ability: String? = null): D20Mod {
        val tokens = setOfNotNull(kind, ability?.let { "$kind:$it" })
        val armourDis = untrainedArmour.isNotEmpty() && ability in setOf("str", "dex")
        return D20Mod(
            flat = -2 * exhaustion + (if (kind == "save" && ability != null) effects.sumOf { it.saveFlat[ability] ?: 0 } else 0),
            dice = effects.mapNotNull { if (kind == "attack") it.attackDice else if (kind == "save") it.saveDice else null },
            adv = effects.any { e -> e.adv.any { it in tokens } },
            dis = armourDis || effects.any { e -> e.dis.any { it in tokens } },
            autoFail = effects.any { e -> e.autoFail.any { it in tokens } },
        )
    }
    /** Attack rolls against you have Advantage / Disadvantage. */
    val attackedWithAdv: Boolean = effects.any { "attackedBy" in it.adv }
    val attackedWithDis: Boolean = effects.any { "attackedBy" in it.dis }

    /** DEX modifier, plus the proficiency bonus with Alert, minus Exhaustion. */
    val initiative = mod(char.ability("dex")) + (if (feats.any { it.initiativeBonus == "pb" }) pb else 0) + d20("initiative").flat
    val saveDc = 8 + pb + spellMod
    val spellAttack = pb + spellMod + d20("attack").flat
    val canLevelUp = char.level < cls.maxLevel

    fun saveProficient(k: String) = k in cls.saveProficiencies || k in char.saveProficiencies
    fun saveBonus(k: String) = mod(char.ability(k)) + (if (saveProficient(k)) pb else 0) + itemSaveBonus + d20("save", k).flat

    /** 0 none, 1 proficient, 2 expertise. */
    fun skillRank(name: String) = when (name) { in char.expertise -> 2; in char.skills -> 1; else -> 0 }
    fun skillBonus(s: Skill) = mod(char.ability(s.ability)) + pb * skillRank(s.name) + d20("check", s.ability).flat

    // ---- Speed and the turn ----

    /** Walking speed before effects: race or lineage, plus feats (Speedy). */
    val baseSpeed: Int = (lineage?.speed ?: race?.speed ?: 30) + feats.sumOf { it.speedBonus } + ownFeatures.sumOf { it.speedBonus }
    /** Speed with effects: Longstrider, Exhaustion, Haste x2, Slow x1/2, Speed 0 conditions. */
    val speed: Int = if (effects.any { it.speedZero }) 0 else {
        val flat = maxOf(0, baseSpeed + effects.sumOf { it.speed } - 5 * exhaustion)
        (effects.fold(flat.toDouble()) { v, e -> v * e.speedMult }).toInt() / 5 * 5
    }
    val incapacitated: Boolean = effects.any { it.incapacitated }
    val actionsMax: Int = if (incapacitated) 0 else 1 + effects.count { it.extraAction }
    private val oneOfActionOrBonus = effects.any { it.actionOrBonus }
    val canAction: Boolean = char.turn.actions < actionsMax && !(oneOfActionOrBonus && char.turn.bonus)
    val canBonus: Boolean = !incapacitated && !char.turn.bonus && !(oneOfActionOrBonus && char.turn.actions > 0)
    val noReactions: Boolean = incapacitated || effects.any { it.noReactions }
    val canReaction: Boolean = !noReactions && !char.turn.reaction
    /** Movement this turn: Speed, plus Speed again for each Dash. */
    val movementMax: Int = speed * (1 + char.turn.dashes)
    val movementLeft: Int = maxOf(0, movementMax - char.turn.moved)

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

    /** All spell choices the character has: Spell Mastery, Signature Spells, Magic Initiate... */
    val spellChoices: List<SpellChoiceSource> =
        ownFeatures.mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } } +
            feats.mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } }

    /** Spells a feature or feat always gives (Spell Breaker, Fey-Touched's Misty Step), by source name, with its free-cast rest. */
    private val grantedSpells: List<Triple<String, String, String?>> =
        ownFeatures.flatMap { f -> f.spells.map { Triple(it, f.name, f.spellsFree) } } +
            feats.flatMap { f -> f.spells.map { Triple(it, f.name, f.spellsFree) } }

    /** Spells picked through [spellChoices], lineage and feature spells. They are always prepared. */
    val alwaysPrepared: List<String> = (spellChoices.flatMap { char.featureSpells[it.spellChoice.key] ?: emptyList() } +
        lineageSpells + grantedSpells.map { it.first }).distinct()

    /** Levelled spells that can be cast without a slot, and how. */
    val freeCasts: Map<String, FreeCast> = spellChoices.filter { it.spellChoice.free.isNotEmpty() }
        .flatMap { src -> (char.featureSpells[src.spellChoice.key] ?: emptyList()).map { it to FreeCast(src.name, src.spellChoice.free) } }
        .plus(lineageSpells.map { it to FreeCast(lineage!!.name, "longRest") })
        .plus(grantedSpells.filter { it.third != null }.map { (n, src, mode) -> n to FreeCast(src, mode!!) })
        .filter { (n, _) -> (spell(n)?.level ?: 0) > 0 }
        .toMap()

    /** Free cast available now: at will, or not yet used since the matching rest. */
    fun canCastFree(s: Spell): Boolean = freeCasts[s.name]?.let { it.mode == "atWill" || char.featureUses[it.key(s.name)] != true } ?: false

    /** Cantrips, prepared and always-prepared spells: the ones on the Spells tab. */
    val known: List<Spell> = (char.cantrips + char.prepared + alwaysPrepared).distinct().mapNotNull(::spell)
        .sortedWith(BY_LEVEL_NAME)

    /** Range with bonuses: "120 feet + 60 feet (Spell Sniper)". */
    fun rangeText(s: Spell): String {
        val feet = Regex("^(\\d+) feet").find(s.range)?.groupValues?.get(1)?.toInt() ?: return s.range
        if (feet < 10) return s.range
        val attack = s.roll()?.attack == true
        val bonuses = (ownFeatures.mapNotNull { f -> f.rangeBonus?.let { f.name to it } } + feats.mapNotNull { f -> f.rangeBonus?.let { f.name to it } })
            .filter { (_, b) -> (!b.attackRoll || attack) && (b.school == null || b.school == s.school) }
        return s.range + bonuses.joinToString("") { (n, b) -> " + ${b.feet} feet ($n)" }
    }

    /** Portent dice to roll after a long rest (0 if the character has no Portent). */
    val portentDice: Int = if (ownFeatures.any { it.action == "portent" }) ownFeatures.maxOf { it.dice } else 0

    /** School whose levelled spells refund a lower slot when cast with a slot (Expert Divination), or null. */
    val expertSchool: String? = ownFeatures.firstOrNull { it.action == "expertDivination" }?.school

    /** Spent uses of a limited feature. */
    fun usedCount(f: SheetFeature): Int = (char.featureCounts[f.baseName] ?: 0).coerceAtMost(f.max)
    fun usesLeft(f: SheetFeature): Int = f.max - usedCount(f)
    fun used(f: SheetFeature): Boolean = usesLeft(f) <= 0

    val spellbookSpells: List<Spell> = char.spellbook.mapNotNull { n -> all.find { it.name == n } }
    /** Spellbook sorted by level, then name (Prepare dialog). */
    val spellbookSorted: List<Spell> = spellbookSpells.sortedWith(BY_LEVEL_NAME)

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

    /** Boon of Spell Recall: roll a d4 after casting with a level 1-4 slot. */
    val spellRecall: Boolean = feats.any { it.action == "spellRecall" }

    // ---- Arcane Ward (Abjurer) ----
    val hasWard: Boolean = ownFeatures.any { it.action == "arcaneWard" }
    val wardMax: Int = if (hasWard) maxOf(0, 2 * char.level + spellMod) else 0
    /** The ward exists until the next long rest once created. */
    val wardCreated: Boolean = char.featureUses["arcaneWard"] == true
    val wardHp: Int = (char.featureCounts[WARD_HP] ?: 0).coerceIn(0, wardMax)

    // ---- Weapons ----

    /** Ability for a weapon attack: DEX for ranged, the better of STR and DEX for Finesse, else STR. */
    fun weaponAbility(w: Equipment): String = when {
        w.isRanged -> "dex"
        w.isFinesse -> if (char.ability("dex") > char.ability("str")) "dex" else "str"
        else -> "str"
    }
    /** Attack bonus: ability modifier, plus proficiency if trained, plus Exhaustion. */
    fun weaponAttack(w: Equipment): Int = mod(char.ability(weaponAbility(w))) + (if (proficientWith(w)) pb else 0) + d20("attack").flat
    fun weaponDamageMod(w: Equipment): Int = mod(char.ability(weaponAbility(w)))
    /** Weapons in the inventory (premade items with damage). */
    val weapons: List<Equipment> = char.inventory.mapNotNull { rules.item(it.name) }.filter { it.isWeapon && it.damage != null }.distinctBy { it.name }
}

/** Spells by level, then alphabetically. */
val BY_LEVEL_NAME: Comparator<Spell> = compareBy<Spell>({ it.level }, { it.name })

/** `featureCounts` key holding the Arcane Ward's hit points. */
const val WARD_HP = "Arcane Ward HP"

/** Feature name without the "×2" suffix used for repeated feats. */
val SheetFeature.baseName: String get() = name.substringBefore(" ×")

fun recoveryTotal(arc: List<Int>): Int = arc.withIndex().sumOf { (j, n) -> n * (j + 1) }

fun canRecover(arc: List<Int>, j: Int, spent: List<Int>, budget: Int): Boolean =
    j + 1 <= 5 && arc[j] < spent[j] && recoveryTotal(arc) + j + 1 <= budget

// Character changes from the sheet. Each returns the new character; the app saves it.

fun Character.adjustHp(n: Int): Character = copy(hp = hp.copy(current = (hp.current + n).coerceIn(0, hp.max)))

/**
 * Long rest: full HP, all slots and uses back, Portent cleared, Heroic Inspiration for Humans. Spell effects,
 * concentration and timed effects end; Exhaustion drops by 1. The Arcane Ward is gone.
 */
fun Character.longRest(info: SheetInfo? = null): Character {
    val rules = info?.rules
    val keep = conditions.filterKeys { id ->
        val e = rules?.effect(id)
        e == null || (e.kind == "condition" && e.turns == null)
    }.toMutableMap()
    keep["exhaustion"]?.let { if (it <= 1) keep.remove("exhaustion") else keep["exhaustion"] = it - 1 }
    return copy(
        hp = hp.copy(current = hp.max), slotsUsed = emptyList(), featureUses = emptyMap(), featureCounts = emptyMap(),
        portent = emptyList(), heroicInspiration = heroicInspiration || info?.inspirationOnLongRest == true,
        conditions = keep, concentration = null, turn = TurnState(),
    )
}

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

/**
 * Spend a slot of [slotLevel] for a levelled spell, unless cast as a ritual. Cantrips cost nothing.
 * [recallRoll]: the d4 for Boon of Spell Recall; equal to a level 1-4 slot, the slot isn't spent.
 * Arcane Ward: an Abjuration spell cast with a slot creates the ward (first time after a long rest) or restores 2 HP per slot level.
 */
fun Character.cast(info: SheetInfo, s: Spell, slotLevel: Int, ritual: Boolean, recallRoll: Int? = null): Character {
    if (s.level == 0 || ritual) return this
    val c = if (info.hasWard && s.school == "Abjuration") wardCharge(info, slotLevel) else this
    val u = info.spent.toMutableList()
    if (info.spellRecall && slotLevel in 1..4 && recallRoll == slotLevel) return c
    u[slotLevel - 1]++
    // Expert Divination: casting a school spell with a level 2+ slot regains the highest spent slot below it (max 5th).
    if (info.expertSchool != null && s.school == info.expertSchool && slotLevel >= 2) {
        val j = (minOf(slotLevel - 1, 5) downTo 1).map { it - 1 }.firstOrNull { u[it] > 0 }
        if (j != null) u[j]--
    }
    return c.copy(slotsUsed = u)
}

/** Arcane Ward: created at full HP if not yet made since the long rest, otherwise +2 HP per slot level. */
fun Character.wardCharge(info: SheetInfo, slotLevel: Int): Character =
    if (!info.wardCreated) copy(featureUses = featureUses + ("arcaneWard" to true), featureCounts = featureCounts + (WARD_HP to info.wardMax))
    else setWard(info, info.wardHp + 2 * slotLevel)

fun Character.setWard(info: SheetInfo, hp: Int): Character = copy(featureCounts = featureCounts + (WARD_HP to hp.coerceIn(0, info.wardMax)))

/** Bonus Action: spend a slot of [slotLevel] to restore 2 HP per level to the ward. */
fun Character.wardSpendSlot(info: SheetInfo, slotLevel: Int): Character {
    val u = info.spent.toMutableList()
    u[slotLevel - 1]++
    return setWard(info, info.wardHp + 2 * slotLevel).copy(slotsUsed = u)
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

/** Copy a spell into the spellbook and pay its cost from the wallet (null if the coins don't cover it). */
fun Character.learnAndPay(spell: String, gp: Double): Character? {
    val w = pay(currency, Math.round(gp * 100).toInt()) ?: return null
    return copy(spellbook = spellbook + spell, currency = w)
}

// Inventory

fun Character.addItem(id: String, name: String, qty: Int, weight: Double): Character =
    copy(inventory = inventory + Item(id = id, name = name.trim(), qty = maxOf(1, qty), weight = weight, equipped = false))

fun Character.patchItem(id: String, f: (Item) -> Item): Character = copy(inventory = inventory.map { if (it.id == id) f(it) else it })

const val MAX_ATTUNED = 3

/** Equip or unequip. Putting on body armour ends Mage Armor. */
fun Character.equip(info: SheetInfo, id: String, on: Boolean): Character {
    val c = patchItem(id) { it.copy(equipped = on) }
    val armour = c.inventory.find { it.id == id }?.let { info.rules.item(it.name) }?.isBodyArmour == true
    return if (on && armour) c.endArmourEffects(info.rules) else c
}

/** Attune (at most [MAX_ATTUNED] items) or end attunement. Returns null when already at the maximum. */
fun Character.attune(id: String, on: Boolean): Character? {
    if (on && inventory.count { it.attuned } >= MAX_ATTUNED) return null
    return patchItem(id) { it.copy(attuned = on) }
}

fun Character.setPortrait(file: String?): Character = copy(portrait = file)

fun Character.removeItem(id: String): Character = copy(inventory = inventory.filter { it.id != id })

fun Character.totalWeightLb(): Double = itemsWeightLb(inventory) + coinWeightLb(currency)

package app.spellbook.core

import kotlin.math.roundToInt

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
    /** Limited feature whose uses this one spends ([max] is then that feature's). */
    val pool: String? = null,
    /** Uses a short rest gives back when it isn't all of them. */
    val shortRestRegain: Int = 0,
    val rolls: List<FeatureRoll> = emptyList(),
    /** Stay up instead of dropping to 0 HP: "one" (1 HP) or "half" (1 plus half your maximum). */
    val dropTo1: String? = null,
    /** Saving throw against it; the DC is [SheetInfo.featureDc]. */
    val save: FeatureSave? = null,
    val drawback: Drawback? = null,
    /** A spell slot of at least this level gives back a use. */
    val restoreSlot: Int = 0,
    /** Each use also costs a Hit Die. */
    val hitDie: Boolean = false,
    /** Uses one use costs (out of [pool]). */
    val cost: Int = 1,
    val effect: String? = null,
    val tempHp: String? = null,
    val refill: Refill? = null,
    /** Uses of other features it costs too, and the level of the slot it gives back ([Feature.spends]). */
    val spends: Map<String, Int> = emptyMap(),
    val gainSlot: Int = 0,
    /** Name of the feature that can be spent to get a use back. */
    val restorePool: String? = null,
    val restoreCost: Int = 1,
    /** Short name of the book it is from ([bookTag]). */
    val book: String = "",
)

/** How a spell picked by a spellChoice can be cast without a slot. */
data class FreeCast(val featureName: String, val mode: String) {
    val label: String get() = when (mode) {
        "atWill" -> if (featureName == "Spell Mastery") "Mastery" else "At will"
        "shortRest" -> if (featureName == "Signature Spells") "Signature" else featureName
        else -> featureName
    }
    /** Key in `featureUses` once used. Short-rest casts use "free:", long-rest casts "freeLong:". */
    fun key(spell: String) = (if (mode == "longRest") "freeLong:" else "free:") + spell
}

/** A spell choice and the feature or feat it comes from. */
data class SpellChoiceSource(val name: String, val text: String?, val spellChoice: SpellChoice)

/** Part of a spell choice that hasn't been made: [count] more spells of [level] for [source], out of [options]. */
data class OpenSpellPick(val source: String, val key: String, val level: Int, val count: Int, val options: List<Spell>)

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
    /** The class has spell slots. Without them the sheet leaves out slots and preparing. */
    val casts: Boolean = cls.slots.isNotEmpty()
    val preparedLimit: Int = cls.prepared?.get(char.level) ?: 0

    /** Feats the character has, as rules records (unknown names are skipped). */
    val feats: List<Feat> = char.feats.mapNotNull(rules::feat)

    val pb = proficiency(char.level)
    val spellMod: Int by lazy { mod(ability(cls.spellAbility)) }
    /** Every [Bonuses] that counts now: active items, features, traits and feats. */
    val bonuses: List<Bonuses> by lazy { activeItems.mapNotNull { it.bonuses } + allFeatures.filter(::applies).mapNotNull { it.bonuses } + effects.mapNotNull { it.bonuses } }
    /** What the armour you wear allows ([Feature.needs]). */
    private fun applies(f: Feature): Boolean = when (f.needs) { "noArmor" -> unarmoured; "noHeavy" -> bodyArmour?.armorType != "heavy"; "heavy" -> bodyArmour?.armorType == "heavy"; else -> true }
    /** No armour and no shield. */
    val unarmoured: Boolean by lazy { wornArmour.isEmpty() }
    private fun fromAbility(what: String): Int = bonuses.sumOf { b -> b.fromAbility[what]?.let { k -> (if (k == "pb") pb else mod(ability(k))).let { if (what == "saves" || what == "weaponAttack") maxOf(1, it) else it } } ?: 0 }
    /** The ability score with items and features. [Character.ability] is the one without. */
    fun ability(k: String): Int = maxOf(char.ability(k) + bonuses.sumOf { it.abilities[k] ?: 0 }, bonuses.maxOfOrNull { it.abilityMin[k] ?: 0 } ?: 0)
    /** Features that always give these proficiencies. */
    private val givenSkills: Set<String> by lazy { allFeatures.flatMap { it.skills + it.expertise }.toSet() }
    private val givenExpertise: Set<String> by lazy { allFeatures.flatMap { it.expertise }.toSet() }

    private fun <T> upTo(src: Map<Int, List<T>>): List<T> = src.entries.sortedBy { it.key }.filter { it.key <= char.level }.flatMap { it.value }

    /** Invocations, metamagic, maneuvers and such that the character has. */
    val optionPicks: List<ClassOption> = char.picks.filterKeys { it != WEAPON_PICKS }.values.flatten().mapNotNull(rules::option).map { o ->
        if (!o.feature.pickCantrip) o else o.copy(feature = o.feature.copy(options = all.filter { it.level == 0 && it.name in char.cantrips && it.roll()?.damage != null }
            .map { Feature(it.name, text = o.feature.text, spellDamageMod = if ("picked" in o.feature.spellDamageMod) listOf(it.name) else emptyList()) }))
    }
    /** Class and subclass features gained so far, with what was picked for them (raw rules records). */
    val ownFeatures: List<Feature> = (upTo(cls.features) + (subclass?.let { upTo(it.features) } ?: emptyList()) + optionPicks.map { it.feature })
        .flatMap { f -> listOfNotNull(f, chosenOption(f)) }
    /** The option picked for a feature with `options` (Divine Order), or null. */
    private fun chosenOption(f: Feature): Feature? = f.options?.find { it.name == char.featureOptions[f.optionOf ?: f.name] }

    /** Species traits, with what was picked for them (Shifting: Beasthide). */
    val raceTraits: List<Feature> = (race?.traits ?: emptyList()).flatMap { f -> listOfNotNull(f, chosenOption(f)) }
    /** Parts of feats with their own uses (Survivor: Steel Yourself), with the feat's name. */
    val featBenefits: List<Pair<String, Feature>> = feats.distinct().flatMap { f -> f.benefits.map { f.name to it } }
    /** Everything written as a feature: race traits, class and subclass features, parts of feats. */
    val allFeatures: List<Feature> = raceTraits + ownFeatures + featBenefits.map { it.second }

    /** Features with a pick that hasn't been made: a feat's, or on an imported character. */
    val openChoices: List<Feature> = allFeatures.filter { it.asksOption && chosenOption(it) == null }

    // ---- Conditions and spell effects ----

    /** Active effect ids, including implied ones (Stunned brings Incapacitated). */
    val effectIds: Set<String> = activeEffectIds(char, rules)
    val effects: List<Effect> = effectIds.mapNotNull(rules::effect)
    val exhaustion: Int = char.conditions["exhaustion"] ?: 0
    fun hasEffect(id: String) = id in effectIds
    /** Effects that are on only because another one implies them (shown greyed, ended with their source). */
    val impliedOnly: Set<String> = effectIds - char.conditions.keys

    // ---- Proficiencies ----

    private val profSources: List<Proficiencies> = allFeatures.mapNotNull { it.proficiencies } + feats.mapNotNull { it.proficiencies }
    val weaponProficiencies: Set<String> = (cls.weapons + profSources.flatMap { it.weapons }).toSet()
    val armourProficiencies: Set<String> = (cls.armor + profSources.flatMap { it.armor }).toSet()
    /** Trained with this weapon or armour. Items without a weapon or armour type need no training. */
    fun proficientWith(e: Equipment): Boolean =
        e.trainedBy(weaponProficiencies) && (e.armorType == null || e.armorType in armourProficiencies)

    /** What can be picked from a list, with how many: invocations, maneuvers, weapons for Weapon Mastery... */
    val pickGroups: List<PickGroup> by lazy { rules.pickGroups(cls, char.level, allFeatures, char.picks, ::proficientWith) }

    // ---- Equipment ----

    /** Equipped items with their rules record (premade items matched by name). */
    val equipped: List<Pair<Item, Equipment>> = char.inventory.filter { it.equipped }.mapNotNull { i -> rules.item(i)?.let { i to it } }
    /** Magic items whose bonuses count: equipped, and attuned if they need it. */
    val activeItems: List<Equipment> = equipped.filter { (i, e) -> !e.attunement || i.attuned }.map { it.second }
    val attunedCount: Int = char.inventory.count { it.attuned }
    /** Magic items you can be attuned to: 3, or more for a Thief. */
    val maxAttuned: Int = maxOf(MAX_ATTUNED, ownFeatures.maxOfOrNull { it.attunement } ?: 0)
    /** Equipped items that match premade armour or shields by name. */
    val wornArmour: List<Equipment> = equipped.map { it.second }.filter { it.armorBase != null || it.shieldBonus != null }
    val bodyArmour: Equipment? = wornArmour.firstOrNull { it.armorBase != null }
    /** Wearing armour you aren't trained with: no spellcasting, Disadvantage on STR and DEX tests. */
    val untrainedArmour: List<Equipment> = wornArmour.filter { !proficientWith(it) }
    private val itemSaveBonus: Int = activeItems.sumOf { it.saveBonus }

    // ---- Damage defences ----

    private val defenceSources: List<Pair<String, Defensive>> =
        raceTraits.map { char.race to it } + listOfNotNull(lineage?.let { it.name to it }) +
            ownFeatures.map { it.name to it } + feats.map { it.name to it } + featBenefits.map { it.second.name to it.second } + effects.map { it.name to it } + activeItems.map { it.name to it }
    /** Resistance, Immunity and Vulnerability to [type] with their sources. Unknown ("") damage has none. */
    fun defence(type: String): Defence {
        if (type.isEmpty()) return Defence(emptyList(), emptyList(), emptyList())
        fun from(kind: String, get: (Defensive) -> List<String>) =
            (defenceSources.filter { (_, d) -> get(d).any { it == type || it == "all" } }.map { it.first } +
                listOfNotNull(if (char.defences[type] == kind) "set by hand" else null)).distinct()
        return Defence(from("immune") { it.immune }, from("resist") { it.resist }, from("vulnerable") { it.vulnerable })
    }
    /** The damage types that don't do normal damage, for display. */
    val defences: Map<String, Defence> = DAMAGE_TYPES.associateWith(::defence).filterValues { !it.normal }

    /**
     * Unarmoured 10 + DEX (or Mage Armor 13 + DEX), or the equipped armour (DEX capped by its type), plus a shield,
     * magic item and effect bonuses (Shield, Haste, Slow), with Barkskin's minimum.
     */
    val armourClass: Int = run {
        val dex = mod(ability("dex"))
        val body = bodyArmour
        val shield = wornArmour.any { it.shieldBonus != null }
        fun own(u: Unarmored) = u.base + (u.ability?.let { mod(ability(it)) } ?: 0) + (if (u.dex) dex else 0)
        val mine = allFeatures.mapNotNull { it.unarmored }.filter { it.shield || !shield }
        val without = ((effects.mapNotNull { it.acBase } + 10).map { it + dex } + mine.map(::own)).max()
        val base = if (body == null) without else maxOf(bonuses.sumOf { it.armouredAc } + body.armorBase!! + when (val m = body.dexMax ?: 99) { 0 -> 0; else -> minOf(dex, m) },
            mine.filter { it.base > 10 }.maxOfOrNull(::own) ?: 0)
        val total = base + (wornArmour.mapNotNull { it.shieldBonus }.maxOrNull() ?: 0) + activeItems.sumOf { it.acBonus } + bonuses.sumOf { it.ac } + fromAbility("ac") + effects.sumOf { it.ac }
        maxOf(total, effects.mapNotNull { it.acMin }.maxOrNull() ?: 0)
    }
    /** Where the AC comes from, for the Stats tab. */
    val armourSource: String = (wornArmour.map { it.name } +
        activeItems.filter { (it.acBonus != 0 || (it.bonuses?.ac ?: 0) != 0) && it !in wornArmour }.map { it.name } +
        allFeatures.filter { f -> f.bonuses?.let { it.ac != 0 || (it.armouredAc != 0 && bodyArmour != null) } == true || (f.unarmored != null && bodyArmour == null) }.map { it.name } +
        effects.filter { it.ac != 0 || it.acMin != null || (it.acBase != null && bodyArmour == null) }.map { it.name })
        .joinToString(" + ").ifEmpty { "No armour" }

    /** Modifiers to a D20 Test: [kind] "save", "check", "attack" or "initiative"; [ability] for saves and checks. */
    fun d20(kind: String, ability: String? = null): D20Mod {
        val attack = kind.endsWith("ttack") // "spellAttack" and "weaponAttack" are also "attack"
        val tokens = setOfNotNull(kind, "attack".takeIf { attack }, ability?.let { "$kind:$it" })
        val armourDis = untrainedArmour.isNotEmpty() && ability in setOf("str", "dex")
        return D20Mod(
            flat = -2 * exhaustion + (if (kind == "save" && ability != null) effects.sumOf { it.saveFlat[ability] ?: 0 } else 0),
            dice = effects.mapNotNull { if (attack) it.attackDice else if (kind == "save") it.saveDice else null },
            adv = effects.any { e -> e.adv.any { it in tokens } } || bonuses.any { b -> b.adv.any { it in tokens } },
            dis = armourDis || effects.any { e -> e.dis.any { it in tokens } } || bonuses.any { b -> b.dis.any { it in tokens } },
            autoFail = effects.any { e -> e.autoFail.any { it in tokens } },
            min = effects.maxOfOrNull { it.d20Min } ?: 0,
        )
    }
    /** The roll for a check with [sk]: Reliable Talent makes low rolls count as 10. */
    fun skillCheck(sk: Skill): D20Mod = d20("check", sk.ability).let { m ->
        if (ownFeatures.any { f -> sk.name in f.reliable || "proficient" in f.reliable && skillRank(sk.name) > 0 }) m.copy(min = 10) else m
    }
    /** Attack rolls against you have Advantage / Disadvantage. */
    val attackedWithAdv: Boolean = effects.any { "attackedBy" in it.adv }
    val attackedWithDis: Boolean = effects.any { "attackedBy" in it.dis }

    /** DEX modifier, plus the proficiency bonus with Alert, minus Exhaustion. */
    val initiative = mod(ability("dex")) + (if (feats.any { it.initiativeBonus == "pb" } && bonuses.none { it.fromAbility["initiative"] == "pb" }) pb else 0) + bonuses.sumOf { it.initiative } + fromAbility("initiative") + d20("initiative").flat
    val saveDc = 8 + pb + spellMod + activeItems.sumOf { it.spellDcBonus } + bonuses.sumOf { it.spellDc }
    val spellAttack = pb + spellMod + activeItems.sumOf { it.spellAttackBonus } + bonuses.sumOf { it.spellAttack } + d20("spellAttack").flat
    val canLevelUp = char.level < cls.maxLevel

    fun saveProficient(k: String) = k in cls.saveProficiencies || k in char.saveProficiencies || allFeatures.any { k in it.saves }
    fun saveBonus(k: String) = mod(ability(k)) + (if (saveProficient(k)) pb else 0) + itemSaveBonus +
        bonuses.sumOf { (it.saves[k] ?: 0) + (it.saves["all"] ?: 0) } + fromAbility("saves") + d20("save", k).flat

    /** Expertise, with the changeable one of a feat (Echoing Soul). */
    private val expertise: Set<String> = (char.expertise + feats.filter { it.swapExpertise }.mapNotNull { char.featureOptions[it.name] }).toSet()
    /** 0 none, 1 proficient, 2 expertise. */
    fun skillRank(name: String) = when (name) { in expertise, in givenExpertise -> 2; in char.skills, in givenSkills -> 1; else -> 0 }
    fun skillBonus(s: Skill) = mod(ability(s.ability)) + pb * skillRank(s.name) + (if (skillRank(s.name) == 0 && ownFeatures.any { it.jackOfAllTrades }) pb / 2 else 0) + d20("check", s.ability).flat +
        bonuses.sumOf { (it.skills[s.name] ?: 0) + (it.skills["all"] ?: 0) } +
        ownFeatures.mapNotNull { it.skillBonus }.filter { s.name in it.skills }.sumOf { maxOf(it.min, mod(ability(it.ability))) }

    /** CON save to keep concentration, with Advantage from War Caster. */
    val concentrationMod: D20Mod = d20("save", "con").let { m -> m.copy(
        adv = m.adv || feats.any { it.concentrationAdv } || bonuses.any { "concentration" in it.adv },
        dis = m.dis || bonuses.any { "concentration" in it.dis },
    ) }

    // ---- Speed and the turn ----

    /** Walking speed before effects: race or lineage, plus feats (Speedy). */
    val baseSpeed: Int = (lineage?.speed ?: race?.speed ?: 30) + feats.sumOf { it.speedBonus } + ownFeatures.filter(::applies).sumOf { it.speedBonus + (it.speedByLevel.atLevel(char.level) ?: 0) } + bonuses.sumOf { it.speed } + fromAbility("speed")
    /** Wearing heavy armour without the Strength for it costs 10 feet. */
    val armourSlows: Boolean = bodyArmour?.strength?.let { ability("str") < it } == true
    private val speedZero: Boolean = effects.any { it.speedZero }
    /** Base movement: [baseSpeed] with everything that adds or takes away feet (Longstrider, Exhaustion, heavy armour). */
    val baseMovement: Int = maxOf(0, baseSpeed + effects.sumOf { it.speed } - 5 * exhaustion - (if (armourSlows) 10 else 0))
    private fun scaled(mults: List<Double>): Int = if (speedZero) 0 else (mults.fold(baseMovement.toDouble()) { v, m -> v * m }).toInt() / 5 * 5
    /** Speed: base movement times the effects that multiply it (Haste x2, Slow x1/2); 0 with a Speed 0 condition. */
    val speed: Int = scaled(effects.map { it.speedMult })
    /** What each Dash adds: base movement. Haste doesn't double it; Slow still halves it and Speed 0 makes it 0. */
    val dashSpeed: Int = scaled(effects.map { it.speedMult }.filter { it < 1 })
    val incapacitated: Boolean = effects.any { it.incapacitated }
    val actionsMax: Int = if (incapacitated) 0 else 1 + char.turn.extra + effects.count { it.extraAction }
    /** What each of those actions is called, at least one. */
    val actionLabels: List<String> = List(maxOf(1, actionsMax)) { j -> if (j == 0) "Action" else if (j <= char.turn.extra) "Extra action" else "Haste action" }
    private val oneOfActionOrBonus = effects.any { it.actionOrBonus }
    val canAction: Boolean = char.turn.actions < actionsMax && !(oneOfActionOrBonus && char.turn.bonus)
    val canBonus: Boolean = !incapacitated && !char.turn.bonus && !(oneOfActionOrBonus && char.turn.actions > 0)
    val noReactions: Boolean = incapacitated || effects.any { it.noReactions }
    val canReaction: Boolean = !noReactions && !char.turn.reaction
    /** Movement this turn: Speed, plus base movement for each Dash. */
    val movementMax: Int = speed + dashSpeed * char.turn.dashes
    val movementLeft: Int = maxOf(0, movementMax - char.turn.moved)

    private fun Feature.maxUses(): Int = if (limit == null) 0 else countByLevel.atLevel(char.level) ?: useCount(count, pb, char.level) { mod(ability(it)) }
    private fun Feature.sheet(src: String, book: String) = SheetFeature(
        name, text, uses, action, src, if (ownFeatures.any { it.shortRestFor == name }) "short" else limit,
        max = pool?.let { p -> ownFeatures.find { it.name == p }?.maxUses() } ?: maxUses(),
        pool = pool, shortRestRegain = shortRestRegain, rolls = rolls, dropTo1 = dropTo1,
        save = save, drawback = drawback, hitDie = hitDie, book = book,
        restoreSlot = if (restoreFor != null) 0 else maxOf(restoreSlot, ownFeatures.find { it.restoreFor == name }?.restoreSlot ?: 0),
        cost = cost, effect = effect?.takeIf { char.level >= effectFrom }, tempHp = tempHp, refill = refill, restorePool = restorePool, restoreCost = restoreCost, spends = spends, gainSlot = gainSlot,
    )
    /** A feature with a picked option shows as "Divine Order: Protector" with the option's text. */
    private fun Feature.sheetChosen(src: String, book: String): SheetFeature =
        chosenOption(this)?.let { o -> if (o.limit == null && o.pool == null) o.copy(limit = limit, count = count, countByLevel = countByLevel, shortRestRegain = shortRestRegain, pool = pool, cost = cost) else o }
            ?.sheet(src, book)?.let { it.copy(name = "$name: ${it.name}", text = it.text ?: text, drawback = it.drawback ?: drawback) } ?: sheet(src, book)

    /** The roll can be made at this level: it has dice by now, or it is a flat number. */
    fun rollReady(r: FeatureRoll): Boolean = r.dice.isEmpty() || r.dice.atLevel(char.level) != null
    /** The dice of a feature roll at this level: "2d8 + 3". */
    fun rollExpr(r: FeatureRoll): DiceExpr {
        val dice = Dice.parse(if (r.hitDie) "1d${cls.hitDie}" else r.dice.atLevel(char.level) ?: "0").let { d -> r.timesAbility?.let { d.times(maxOf(1, mod(ability(it)))) } ?: d }
        return dice.plus(r.addTimes * (r.add?.let(::amount) ?: 0))
    }
    fun featureDc(s: FeatureSave): Int = 8 + pb + s.dc.split("/").maxOf { mod(ability(it)) }

    val features: List<SheetFeature> =
        (race?.traits ?: emptyList()).map { t ->
            val l = if (t.lineage != null) lineage else null
            val book = race?.bookTag ?: ""
            if (l == null) t.sheetChosen(char.race, book)
            else t.sheet(char.race, book).copy(
                name = "${t.name}: ${l.name}",
                text = listOf(l.text, l.spells.joinToString(" · ") { "${it.spell} (level ${it.level})" }, t.text ?: "")
                    .filter { it.isNotBlank() }.joinToString("\n"),
            )
        } +
            upTo(cls.features).map { it.sheetChosen(cls.name, cls.bookTag) } +
            (subclass?.let { s -> upTo(s.features).map { it.sheetChosen(s.name, s.bookTag) } } ?: emptyList()) +
            optionPicks.map { it.feature.sheetChosen(pickLabel(it.type), it.bookTag) } +
            char.feats.distinct().flatMap { n ->
                val f = rules.feat(n)
                val times = char.feats.count { it == n }
                val uses = if (f?.swapExpertise == true) char.featureOptions[n]?.let { "Expertise: $it" } ?: "no Expertise chosen" else f?.uses
                listOf(SheetFeature(if (times > 1) "$n ×$times" else n, f?.text, uses, f?.action, "Feat", f?.limit,
                    if (f?.limit != null) useCount(f.count, pb, char.level) { k -> mod(ability(k)) } else 0, dropTo1 = f?.dropTo1, book = f?.bookTag ?: "")) +
                    (f?.benefits?.map { it.sheetChosen(n, f.bookTag) } ?: emptyList())
            }

    fun spell(name: String): Spell? = rules.spells.find { it.name == name }

    /** All spell choices the character has: Spell Mastery, Signature Spells, Magic Initiate... */
    val spellChoices: List<SpellChoiceSource> =
        (raceTraits + ownFeatures).mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } } +
            feats.mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } }

    /** [s] is on the list, school and casting time that [sc] asks for (not counting its level). */
    fun fits(sc: SpellChoice, s: Spell): Boolean =
        (sc.list != null || s.name in char.spellbook) && sc.allows(s)

    /** Spell choices still to make: normally none, but an imported character can lack them. */
    val openSpellPicks: List<OpenSpellPick> get() = spellChoices.flatMap { src ->
        val have = char.featureSpells[src.spellChoice.key] ?: emptyList()
        src.spellChoice.picks.mapNotNull { p ->
            val options = rules.spells.filter { p.fits(it) && it.name !in alwaysPrepared && it.name !in char.cantrips && fits(src.spellChoice, it) }
            val need = minOf(p.count - have.count { spell(it)?.let(p::fits) == true }, options.size)
            if (need > 0) OpenSpellPick(src.name, src.spellChoice.key, p.level, need, options) else null
        }
    }

    /** Spells a feature or feat always gives (Spell Breaker, Fey-Touched's Misty Step), by source name, with its free-cast rest. */
    private val grantedSpells: List<Triple<String, String, String?>> =
        allFeatures.flatMap { f -> f.spellsFor(char.level).map { Triple(it, f.name, f.spellsFree) } } +
            feats.flatMap { f -> f.spells.map { Triple(it, f.name, f.spellsFree) } }

    /** Subclass spells gained so far (Domain Spells). */
    val subclassSpells: List<String> = subclass?.let { upTo(it.spells) } ?: emptyList()

    /** Spells picked through [spellChoices], lineage, subclass and feature spells. They are always prepared. */
    val alwaysPrepared: List<String> = (spellChoices.flatMap { char.featureSpells[it.spellChoice.key] ?: emptyList() } +
        lineageSpells + subclassSpells + grantedSpells.map { it.first }).distinct()

    /** Levelled spells that can be cast without a slot, and how. */
    val freeCasts: Map<String, FreeCast> = spellChoices.filter { it.spellChoice.free.isNotEmpty() }
        .flatMap { src -> (char.featureSpells[src.spellChoice.key] ?: emptyList()).map { it to FreeCast(src.name, src.spellChoice.free) } }
        .plus(lineageSpells.map { it to FreeCast(lineage!!.name, "longRest") })
        .plus(grantedSpells.filter { it.third != null }.map { (n, src, mode) -> n to FreeCast(src, mode!!) })
        .filter { (n, _) -> (spell(n)?.level ?: 0) > 0 }
        .toMap()

    /** Free cast available now: at will, or not yet used since the matching rest. */
    fun canCastFree(s: Spell): Boolean = freeCasts[s.name]?.let { it.mode == "atWill" || char.featureUses[it.key(s.name)] != true } ?: false

    /** This free cast needs no concentration (Second Skin's Alter Self). */
    fun freeWithoutConcentration(s: Spell): Boolean = feats.any { it.freeNoConcentration && s.name in it.spells }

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
    fun usedCount(f: SheetFeature): Int = (char.featureCounts[f.useKey] ?: 0).coerceAtMost(f.max)
    fun usesLeft(f: SheetFeature): Int = f.max - usedCount(f)
    fun used(f: SheetFeature): Boolean = f.limited && usesLeft(f) < f.cost
    /** Everything this character can spend a use of [f] on (Channel Divinity: Divine Spark, Turn Undead, the subclass's). */
    fun poolOptions(f: SheetFeature): List<SheetFeature> = features.filter { it.pool == f.baseName }
    /** A use is left, and a Hit Die if it costs one. */
    fun canUse(f: SheetFeature): Boolean = !used(f) && (!f.hitDie || hitDiceLeft > 0) && f.spends.all { (n, cost) -> features.find { it.baseName == n }?.let(::usesLeft) ?: 0 >= cost }

    val spellbookSpells: List<Spell> = char.spellbook.mapNotNull { n -> all.find { it.name == n } }
    /** Spellbook sorted by level, then name (Prepare dialog). */
    val spellbookSorted: List<Spell> = spellbookSpells.sortedWith(BY_LEVEL_NAME)

    /** Levelled spells you can prepare: your spellbook, or the whole class list for classes without one. Always-prepared ones don't need it. */
    val preparable: List<Spell> = (if (cls.spellbook) spellbookSpells else all)
        .filter { it.level in 1..slots.size && it.name !in alwaysPrepared }.sortedWith(BY_LEVEL_NAME)

    /** Healing dice count as their maximum for a target at 0 HP (Circle of Mortality). */
    val maxHealAtZero: Boolean = ownFeatures.any { it.maxHealing == "atZero" }
    /**
     * Damage or healing of a spell cast with [slotLevel] (0: cantrip), with your features: Potent Spellcasting, Disciple
     * of Life, maximum healing. [free]: cast without a slot, so slot bonuses don't count.
     */
    fun spellDamage(s: Spell, slotLevel: Int, targetAtZero: Boolean = false, free: Boolean = false): DiceExpr? {
        var d = s.damageAt(slotLevel, char.level, spellMod) ?: return null
        if (s.roll()?.healing != true)
            return d.plus(spellMod * ((if (s.level == 0 && cls.name in s.classes && ownFeatures.any { it.cantripDamageMod } || ownFeatures.any { s.name in it.spellDamageMod }) 1 else 0) +
                ownFeatures.count { f -> f.spellDamageTypes.any { it in s.roll()!!.damageType } }))
        if (s.level > 0 && !free) for (b in ownFeatures.mapNotNull { it.healBonus }) d = d.plus(b.flat + b.perSlotLevel * slotLevel)
        return if (ownFeatures.any { it.maxHealing == "always" } || (targetAtZero && maxHealAtZero)) d.maximised() else d
    }

    /** Spells Divine Intervention can cast: this class's, level 5 or lower, not cast as a Reaction. */
    val interventionSpells: List<Spell> = all.filter { it.level in 1..5 && it.economy() != Economy.REACTION }.sortedWith(BY_LEVEL_NAME)

    /** Ritual spells in the spellbook that are not prepared: castable only as rituals. Empty unless a feature has `ritualCasting: "spellbook"`. */
    val ritualOnly: List<Spell> =
        if (ownFeatures.none { it.ritualCasting == "spellbook" }) emptyList()
        else spellbookSpells.filter { it.ritual && it.level > 0 && known.none { k -> k.name == it.name } }

    /** Spells that can be copied into the spellbook (up to the highest slot level). */
    val learnable: List<Spell> = if (!cls.spellbook) emptyList() else all.filter { it.level in 1..slots.size && it.name !in char.spellbook }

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

    /** Martial Arts die, while you wear no armour and no shield. */
    private val martialDie: String? = if (!unarmoured) null else ownFeatures.mapNotNull { it.martialArts.atLevel(char.level) }.maxByOrNull { Dice.parse(it).terms.first().sides }
    private val martialWeapons: Boolean = ownFeatures.any { it.martialArts.isNotEmpty() && !it.martialUnarmed }
    private fun martial(w: Equipment) = martialDie != null && (w.name == UNARMED || w.martial || martialWeapons && !w.isRanged && (w.weaponType == "simple" || w.weaponType == "martial" && w.isLight))
    /**
     * Ability for a weapon attack: DEX for ranged, the better of STR and DEX for Finesse and Martial Arts, else STR. A
     * feature can allow another one (Pact of the Blade: CHA), which is used when it is better.
     */
    fun weaponAbility(w: Equipment): String {
        if (w.ability != null) return w.ability
        val own = if (w.isRanged) listOf("dex") else if (w.isFinesse || martial(w)) listOf("str", "dex") else listOf("str")
        return (own + ownFeatures.mapNotNull { it.attackAbility }).maxByOrNull { ability(it) }!!
    }
    /** The damage dice of [w] with your features: Martial Arts can make them larger. */
    fun weaponDice(w: Equipment): List<Pair<String, DiceExpr>> = w.damageOptions().map { (label, d) ->
        val die = martialDie?.takeIf { martial(w) }?.let(Dice::parse)
        if (die == null || w.name == UNARMED || (d.terms.firstOrNull()?.let { it.count * it.sides } ?: 0) >= die.terms.first().sides) label to d
        else "$die ${w.weaponParts.type.lowercase()} (Martial Arts)" to die
    }
    /** Mastery property you can use with [w], if you picked that kind of weapon. */
    fun masteryOf(w: Equipment): Mastery? {
        if (w.ownMastery) return rules.mastery(w.mastery)
        val base = char.picks[WEAPON_PICKS]?.filter { w.name.contains(it, ignoreCase = true) }?.maxByOrNull { it.length } ?: return null
        return rules.mastery(w.mastery ?: rules.item(base)?.mastery)
    }
    /** Attacks you make with one Attack action. */
    val attacks: Int = maxOf(1, allFeatures.maxOfOrNull { it.attacks } ?: 1)
    /** Extra damage you can add to a weapon hit, with the feature it is from. Those of an active effect (Rage) always count. */
    val hitRolls: List<Pair<SheetFeature, FeatureRoll>> = features.flatMap { f -> f.rolls.filter { it.onHit && rollReady(it) && (it.effect == null || hasEffect(it.effect)) }.map { f to it } }
    /** Attack bonus: ability modifier, plus proficiency if trained, plus Exhaustion. */
    fun weaponAttack(w: Equipment): Int = mod(ability(weaponAbility(w))) + (if (proficientWith(w)) pb else 0) + w.weaponBonus + bonuses.sumOf { it.weaponAttack + if (w.isRanged) it.rangedAttack else 0 } +
        fromAbility("weaponAttack") + d20("weaponAttack").flat
    /** Damage of a hit with [w]: [option] is one of its [weaponDice], [extra] the [hitRolls] that count. */
    fun hitDamage(w: Equipment, option: Int, extra: List<FeatureRoll> = emptyList()): DiceExpr =
        extra.fold(weaponDice(w)[option].second.plus(weaponDamageMod(w))) { d, r -> d + rollExpr(r) }
    fun weaponDamageMod(w: Equipment): Int = mod(ability(weaponAbility(w))) + w.weaponBonus + bonuses.sumOf { it.weaponDamage }
    /** Unarmed Strike, for characters that are good at it. */
    private val unarmed: Equipment? = if (allFeatures.none { it.martialArts.isNotEmpty() || it.unarmedDie != null }) null else {
        val dice = listOfNotNull(martialDie) + allFeatures.mapNotNull { it.unarmedDie }
        val best = dice.map { it.substringBefore(" ") }.maxByOrNull { Dice.parse(it).terms.first().sides } ?: "1"
        Equipment(UNARMED, category = "Weapon", damage = "$best ${dice.firstOrNull { " " in it }?.substringAfter(" ") ?: "bludgeoning"}")
    }
    /** Weapons in the inventory (premade items with damage), Unarmed Strikes and weapons from features. */
    val weapons: List<Equipment> = (char.inventory.mapNotNull { rules.item(it.name) }.filter { it.isWeapon && it.damage != null } + ownFeatures.flatMap { it.weapons } + listOfNotNull(unarmed)).distinctBy { it.name }

    /** Effects that aren't conditions or spells: Dodge, and those of this character's features and drawbacks. */
    val otherEffects: List<Effect> get() {
        val mine = drawbacks.mapNotNull { it.drawback?.effect } + features.mapNotNull { it.effect } + char.conditions.keys
        return rules.effects.filter { it.kind != "spell" && it.kind != "condition" && (it.kind != DRAWBACK && it.kind != FEATURE_EFFECT || it.id in mine) }
    }
}

const val UNARMED = "Unarmed Strike"

/** Spells by level, then alphabetically. */
val BY_LEVEL_NAME: Comparator<Spell> = compareBy<Spell>({ it.level }, { it.name })

/** `featureCounts` key holding the Arcane Ward's hit points. */
const val WARD_HP = "Arcane Ward HP"

/** Its uses are counted: its own or those of a [SheetFeature.pool]. */
val SheetFeature.limited: Boolean get() = limit != null || pool != null
/** Using it does something by itself: an effect, temporary HP, or uses and slots that come back. */
val SheetFeature.doesSomething: Boolean get() = effect != null || tempHp != null || refill != null || spends.isNotEmpty() || gainSlot > 0
/** It has uses to track, something to switch on or dice to roll. */
val SheetFeature.hasControls: Boolean get() = limited || doesSomething || rolls.isNotEmpty() || save != null || drawback != null

/** Feature name without the "×2" suffix used for repeated feats. */
val SheetFeature.baseName: String get() = name.substringBefore(" ×")
/** `featureCounts` key its uses are counted under: the shared pool's, if it has one. */
val SheetFeature.useKey: String get() = pool ?: baseName

fun recoveryTotal(arc: List<Int>): Int = arc.withIndex().sumOf { (j, n) -> n * (j + 1) }

fun canRecover(arc: List<Int>, j: Int, spent: List<Int>, budget: Int): Boolean =
    j + 1 <= 5 && arc[j] < spent[j] && recoveryTotal(arc) + j + 1 <= budget

// Character changes from the sheet. Each returns the new character; the app saves it.

fun Character.adjustHp(n: Int): Character = copy(hp = hp.copy(current = (hp.current + n).coerceIn(0, hp.total)))

/**
 * Long rest: full HP, all Hit Dice, slots and uses back, Portent cleared, Heroic Inspiration for Humans. Spell effects,
 * concentration and timed effects end; Exhaustion drops by 1. The Arcane Ward is gone.
 */
fun Character.longRest(info: SheetInfo? = null): Character {
    val rules = info?.rules
    val keep = conditions.filterKeys { id ->
        val e = rules?.effect(id)
        e == null || (e.kind == "condition" && e.turns == null)
    }.toMutableMap()
    if (hp.current == 0) keep.remove("unconscious")
    keep["exhaustion"]?.let { if (it <= 1) keep.remove("exhaustion") else keep["exhaustion"] = it - 1 }
    return copy(
        hp = hp.copy(current = hp.max, temp = 0, bonus = 0), hitDiceUsed = 0, deathSaves = DeathSaves(), slotsUsed = emptyList(), featureUses = emptyMap(), featureCounts = emptyMap(),
        portent = emptyList(), heroicInspiration = heroicInspiration || info?.inspirationOnLongRest == true,
        conditions = keep, concentration = null, turn = TurnState(),
    ).let { c -> if (rules != null) c.rechargeItems(rules, RESET_LONG) else c }
}

/**
 * Short rest: restores Pact Magic slots, free Signature Spell casts and features with `limit: "short"`. Hit Dice and Arcane Recovery are
 * choices: the rest dialog asks for them ([spendHitDie], [restPrompts]).
 */
fun Character.shortRest(info: SheetInfo): Character {
    val short = info.features.filter { it.limit == "short" }.associateBy { it.baseName }
    return copy(
        featureUses = featureUses.filterKeys { !it.startsWith("free:") },
        slotsUsed = if (info.cls.pact) emptyList() else slotsUsed,
        featureCounts = featureCounts.mapValues { (k, n) ->
            val f = short[k]
            when { f == null -> n; f.shortRestRegain > 0 -> n - f.shortRestRegain; else -> 0 }
        }.filter { (k, n) -> k !in short || n > 0 },
    ).rechargeItems(info.rules, RESET_SHORT)
}

/** Spend ([delta] = 1) or give back ([delta] = -1) uses of a limited feature, with its Hit Die if it costs one. */
fun Character.spendUse(f: SheetFeature, delta: Int = 1): Character {
    val n = ((featureCounts[f.useKey] ?: 0) + delta * f.cost).coerceIn(0, f.max)
    val changed = n - (featureCounts[f.useKey] ?: 0)
    return copy(featureCounts = if (n == 0) featureCounts - f.useKey else featureCounts + (f.useKey to n),
        hitDiceUsed = if (f.hitDie) (hitDiceUsed + changed).coerceIn(0, level) else hitDiceUsed)
}

/** Pick [option] for a feature with `options`. */
fun Character.setOption(feature: String, option: String): Character = copy(featureOptions = featureOptions + (feature to option))

/** Make part of a spell choice (Magic Initiate). The spell is then always prepared. */
fun Character.pickSpell(p: OpenSpellPick, spell: String): Character =
    copy(featureSpells = featureSpells + (p.key to (featureSpells[p.key] ?: emptyList()) + spell), prepared = prepared - spell)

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

/** Keeper of Souls: spend a slot of [slotLevel] (at least the feature's `restoreSlot`) to get a use back. */
fun Character.restoreUse(info: SheetInfo, f: SheetFeature, slotLevel: Int): Character =
    if (f.restoreSlot == 0 || slotLevel < f.restoreSlot || info.left(slotLevel - 1) <= 0 || info.usedCount(f) == 0) this
    else spendUse(f, -1).adjustSlot(info, slotLevel - 1, 1)

/** The Use/Undo buttons next to a slot row: [delta] is +1 (use) or -1 (undo). */
fun Character.adjustSlot(info: SheetInfo, j: Int, delta: Int): Character {
    val u = info.spent.toMutableList()
    u[j] = (u[j] + delta).coerceIn(minOf(0, u[j]), info.slots[j]) // below 0: extra slots made with Sorcery Points
    return copy(slotsUsed = u)
}

fun Character.recover(info: SheetInfo, arc: List<Int>): Character = copy(
    slotsUsed = info.spent.mapIndexed { j, n -> n - arc.getOrElse(j) { 0 } },
    featureUses = featureUses + ("arcaneRecovery" to true),
)

fun Character.learn(spell: String): Character = copy(spellbook = spellbook + spell)

/** Copy a spell into the spellbook and pay its cost from the wallet (null if the coins don't cover it). */
fun Character.learnAndPay(spell: String, gp: Double): Character? {
    val w = pay(currency, (gp * 100).roundToInt()) ?: return null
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

/** Attune (at most [max] items, [SheetInfo.maxAttuned]) or end attunement. Returns null when already at the maximum. */
fun Character.attune(id: String, on: Boolean, max: Int = MAX_ATTUNED): Character? {
    if (on && inventory.count { it.attuned } >= max) return null
    return patchItem(id) { it.copy(attuned = on) }
}

fun Character.setPortrait(file: String?): Character = copy(portrait = file)

fun Character.removeItem(id: String): Character = copy(inventory = inventory.filter { it.id != id })

fun Character.totalWeightLb(): Double = itemsWeightLb(inventory) + coinWeightLb(currency)

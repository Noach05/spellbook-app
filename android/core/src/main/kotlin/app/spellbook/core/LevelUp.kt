package app.spellbook.core

import kotlinx.serialization.Serializable

/** Choices made so far in the level-up stepper. */
@Serializable
data class LevelUpDraft(
    val roll: Int? = null,
    val feat: String? = null,
    /** Ability Score Improvement: two +1s (the same ability twice is +2). */
    val asi: List<String> = emptyList(),
    /** Ability chosen for a feat's `abilityIncrease` (Resilient, Epic Boons). */
    val featAbility: String? = null,
    /** Lineage id for a race trait with `lineage` (Elven Lineage). */
    val lineage: String? = null,
    val subclass: String? = null,
    val grant: List<String> = emptyList(),
    val classSkills: List<String> = emptyList(),
    val raceSkills: List<String> = emptyList(),
    val expertise: List<String> = emptyList(),
    val raceFeats: List<String> = emptyList(),
    val featSkills: List<String> = emptyList(),
    val cantrips: List<String> = emptyList(),
    val spells: List<String> = emptyList(),
    /** Picks for spellChoice features, by key. */
    val featureSpells: Map<String, List<String>> = emptyMap(),
    /** Picked option per feature with `options` (Divine Order), by feature name. */
    val options: Map<String, String> = emptyMap(),
    /** Skill for a new feat with `swapExpertise` (Echoing Soul). */
    val featExpertise: String? = null,
    /** New picks from a list (invocations, maneuvers, Weapon Mastery), by type. */
    val picks: Map<String, List<String>> = emptyMap(),
)

enum class Step { HP, LINEAGE, RACE_FEAT, SUBCLASS, FEAT, SKILLS, EXPERTISE, OPTIONS, PICKS, GRANT, SPELLS, SPELL_CHOICE, SUMMARY }

/** Add or remove [name]; adding is ignored once [limit] items are picked. */
fun toggle(list: List<String>, name: String, limit: Int): List<String> = when {
    name in list -> list - name
    list.size < limit -> list + name
    else -> list
}

/**
 * Everything the level-up screen needs for taking [char] from level N to N+1 with the choices in [d].
 * Steps are computed from the rules and skipped when they don't apply.
 */
class LevelUpInfo(val rules: Rules, val char: Character, val d: LevelUpDraft) {
    val lvl = char.level + 1
    val cls: ClassDef = rules.classOf(char.copy(level = lvl, subclass = d.subclass ?: char.subclass)) ?: error("Unknown class ${char.cls}")
    val all = rules.spellsFor(cls)
    val conMod = mod(char.ability("con"))
    val gainSpells = cls.spellbookGain[lvl] ?: 0
    val slots: List<Int> = cls.slots[lvl] ?: emptyList()
    val maxSlotLevel = slots.size
    val feat: Feat? = rules.feat(d.feat)
    val subclassId: String? = d.subclass ?: char.subclass
    val subclass: Subclass? = subclassId?.let { cls.subclasses[it] }
    val autoFeatures: List<Feature> = (cls.features[lvl] ?: emptyList()) + (subclass?.features?.get(lvl) ?: emptyList())

    /** Features gained now that ask to pick one option (Divine Order, Blessed Strikes). */
    val optionFeatures: List<Feature> = ((if (lvl == 1) rules.race(char.race)?.traits ?: emptyList() else emptyList()) + autoFeatures).filter { it.asksOption }
    private val pickedOptions: List<Feature> = optionFeatures.mapNotNull { f -> f.options!!.find { it.name == d.options[f.name] } }

    /** Class and subclass features up to and including this level. */
    private val features: List<Feature> = (cls.features.entries.toList() + (subclass?.features?.entries ?: emptySet())).filter { it.key <= lvl }.flatMap { it.value }
    private val training = features.mapNotNull { it.proficiencies } + pickedOptions.mapNotNull { it.proficiencies } + char.feats.mapNotNull { rules.feat(it)?.proficiencies }
    /** Lists with something new to pick at this level, with everything picked so far ([PickGroup.open] is what is left). */
    val pickGroups: List<PickGroup> = rules.pickGroups(cls, lvl, features, (char.picks.keys + d.picks.keys).associateWith { (char.picks[it] ?: emptyList()) + (d.picks[it] ?: emptyList()) }) { w ->
        w.trainedBy(cls.weapons + training.flatMap { it.weapons })
    }.filter { it.count > (char.picks[it.type]?.size ?: 0) }
    private val newPicks: List<Feature> = d.picks.values.flatten().mapNotNull { rules.option(it)?.feature }

    /** New cantrips from the class table, plus extra ones from a feature (Thaumaturge). */
    val gainCantrips: Int = (cls.cantrips[lvl] ?: 0) - (cls.cantrips[lvl - 1] ?: 0) + (autoFeatures + pickedOptions + newPicks).sumOf { it.cantripBonus }
    /** Always-prepared subclass spells gained at this level (Domain Spells). */
    val newSubclassSpells: List<String> = subclass?.spells?.get(lvl) ?: emptyList()

    // Savant-style subclass grant: `initial` free spellbook spells when the feature is gained, then `perNewSlotLevel`
    // each time a new spell slot level is reached (5, 7, 9... for a full caster). Spell level is capped by the highest slot level.
    private val grantEntry = subclass?.features?.entries?.sortedBy { it.key }
        ?.filter { it.key <= lvl }?.find { e -> e.value.any { it.grant != null } }
    val grantFeature: Feature? = grantEntry?.value?.find { it.grant != null }
    val grant: Grant? = grantFeature?.grant
    val newSlotLevel = maxSlotLevel > (cls.slots[lvl - 1]?.size ?: 0)
    val grantOptions: List<Spell> = grant?.let { g ->
        all.filter { it.school == g.school && it.level in 1..maxSlotLevel && it.name !in char.spellbook }
    } ?: emptyList()
    val grantCount: Int = if (grant == null || grantEntry == null) 0 else minOf(
        when {
            grantEntry.key == lvl -> grant.initial
            newSlotLevel -> grant.perNewSlotLevel
            else -> 0
        },
        grantOptions.size,
    )

    /** Feats gained this level: the feat step and race feats, plus the background feat at level 1. */
    val newFeats: List<Feat> = (listOfNotNull(d.feat) + d.raceFeats + (if (lvl == 1) char.feats else emptyList())).mapNotNull(rules::feat)

    /** Spell picks at this level: features (Spell Mastery, Signature Spells) and new feats (Magic Initiate). */
    val spellChoiceFeatures: List<SpellChoiceSource> =
        (autoFeatures + pickedOptions + newPicks).mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } } +
            newFeats.mapNotNull { f -> f.spellChoice?.let { SpellChoiceSource(f.name, f.text, it) } }

    val ownedSkills: List<String> = char.skills + d.classSkills + d.raceSkills + d.featSkills
    val choiceFeature: Feature? = autoFeatures.find { it.choice != null && it.choice.type != "skills" }
    val choice: Choice? = choiceFeature?.choice
    val traits: List<Feature> = rules.race(char.race)?.traits ?: emptyList()
    val raceFeatTrait: Feature? = traits.find { it.featGrant != null }
    /** Lineage choice (Elven Lineage): asked at level 1, or at the next level-up for older characters without one. */
    val lineageTrait: Feature? = rules.race(char.race)?.lineageTrait
    val needLineage: Boolean = lineageTrait != null && rules.race(char.race)?.lineage(char.lineage) == null
    val lineage: Lineage? = rules.race(char.race)?.lineage(d.lineage ?: char.lineage)
    /** Lineage spells gained at this level. */
    val newLineageSpells: List<String> = lineage?.spells?.filter { it.level == lvl || (needLineage && it.level < lvl) }?.map { it.spell } ?: emptyList()
    private val lineageCantrips: List<String> = lineage?.spellsAt(lvl) ?: emptyList()
    val raceFeatCount: Int = raceFeatTrait?.featGrant?.count ?: 0
    /** Extra HP per level from race traits (Dwarven Toughness). */
    val hpBonus: Int = traits.sumOf { it.hpPerLevel } + (char.feats + listOfNotNull(d.feat) + d.raceFeats).mapNotNull(rules::feat).sumOf { it.hpAll } +
        (cls.features.entries.toList() + (subclass?.features?.entries ?: emptySet())).filter { it.key <= lvl }.sumOf { e -> e.value.sumOf { it.hpPerLevel } }
    /** A feat like Tough taken now also counts for the earlier levels. */
    val featHpRetro: Int = ((listOfNotNull(d.feat) + d.raceFeats).mapNotNull(rules::feat).sumOf { it.hpAll } + autoFeatures.sumOf { it.hpPerLevel }) * (lvl - 1)
    /** Skill picks granted by new feats like Skilled and by features (Primal Knowledge), with their names. */
    val skillSources: List<Pair<String, Choice>> = (newFeats.map { it.name to it.choice } + (autoFeatures + pickedOptions).map { it.name to it.choice })
        .mapNotNull { (n, c) -> c?.takeIf { it.type == "skills" }?.let { n to it } }
    val featSkillCount: Int = skillSources.sumOf { it.second.count }
    /** Skills and Expertise new feats always give (Aberrant Anatomy: Perception). */
    private val fixedSkills: List<String> = newFeats.flatMap { it.skills } + (autoFeatures + pickedOptions.filter { o -> traits.none { t -> t.options?.contains(o) == true } }).flatMap { it.skills }
    /** Skills the species always gives. The sheet adds them by itself. */
    private val traitSkills: List<String> = traits.flatMap { it.skills }
    private val fixedExpertise: List<String> = newFeats.flatMap { it.expertise }
    /** New feat with one Expertise to pick (Echoing Soul). */
    val expertiseFeat: Feat? = newFeats.find { it.swapExpertise }
    val raceSkillTrait: Feature? = traits.find { it.skillGrant != null }
    val raceSkillCount: Int = raceSkillTrait?.skillGrant?.count ?: 0
    val classSkillCount: Int = cls.skillChoices?.count ?: 0

    val steps: List<Step> = buildList {
        add(Step.HP)
        if (needLineage) add(Step.LINEAGE)
        if (lvl == 1 && raceFeatCount > 0) add(Step.RACE_FEAT)
        // Before the skills: a subclass can give some. A homebrew class can have no subclasses yet: the choice then comes
        // at the next level once there is one.
        if (cls.subclasses.isNotEmpty() && (lvl == cls.subclassLevel || (cls.pack == HOMEBREW && char.subclass == null && lvl > (cls.subclassLevel ?: 99)))) add(Step.SUBCLASS)
        if (lvl in cls.asiLevels) add(Step.FEAT)
        if ((lvl == 1 && cls.skillChoices != null) || featSkillCount > 0) add(Step.SKILLS)
        if (choice != null || expertiseFeat != null) add(Step.EXPERTISE)
        if (optionFeatures.isNotEmpty()) add(Step.OPTIONS)
        if (pickGroups.isNotEmpty()) add(Step.PICKS)
        if (grantCount > 0) add(Step.GRANT)
        if (gainCantrips > 0 || gainSpells > 0) add(Step.SPELLS)
        if (spellChoiceFeatures.isNotEmpty()) add(Step.SPELL_CHOICE)
        add(Step.SUMMARY)
    }

    val hpGain: Int = (if (lvl == 1) cls.hitDie + conMod else maxOf(1, (d.roll ?: 0) + conMod)) + hpBonus
    val averageRoll: Int = cls.hitDie / 2 + 1

    // Options per step
    private val allSkills = rules.skillNames
    val raceFeatOptions: List<Feat> get() = rules.feats.filter { (it.origin || it.category == DARK_GIFT) && it.name !in char.feats }.sortedBy { !it.origin }
    val classSkillOptions: List<String> get() = (cls.skillChoices?.options(allSkills) ?: emptyList())
        .filter { it !in char.skills && it !in traitSkills && it !in fixedSkills && it !in d.raceSkills && it !in d.featSkills }
    val raceSkillOptions: List<String> get() = (raceSkillTrait?.skillGrant?.options(allSkills) ?: emptyList())
        .filter { it !in char.skills && it !in traitSkills && it !in fixedSkills && it !in d.classSkills && it !in d.featSkills }
    val featSkillOptions: List<String> get() = allSkills.filter { n -> skillSources.any { (_, c) -> n in c.options(allSkills) } }
        .filter { it !in char.skills && it !in traitSkills && it !in fixedSkills && it !in d.classSkills && it !in d.raceSkills }
    val expertiseOptions: List<String> get() = (choice?.options(allSkills) ?: emptyList())
        .filter { (it in ownedSkills || it in traitSkills) && it !in char.expertise && it !in fixedExpertise && it != d.featExpertise }
    val expertiseNeeded: Int get() = minOf(choice?.count ?: 0, (d.expertise + expertiseOptions).distinct().size)
    val featExpertiseOptions: List<String> get() = allSkills
        .filter { (it in ownedSkills || it in fixedSkills || it in traitSkills) && it !in char.expertise && it !in fixedExpertise && it !in d.expertise }
    /** Feats for the feat step: general feats of this level or lower and origin feats, each once unless repeatable. */
    val featOptions: List<Feat> get() = rules.feats.filter { (it.origin || it.minLevel <= lvl) && (it.repeatable || it.name !in char.feats) && it.meetsPrerequisite(char) }
    /** Abilities that can take the feat's `abilityIncrease` (not already at the maximum). */
    val featAbilityOptions: List<String> get() = feat?.abilityIncrease?.let { ai -> ai.options().filter { char.ability(it) < ai.max } } ?: emptyList()
    /** ASI: each +1 must keep the ability at 20 or lower. */
    fun asiAllowed(points: List<String>): Boolean = points.groupingBy { it }.eachCount().all { (k, n) -> char.ability(k) + n <= 20 }
    /** Class and race skills are picked at level 1 only; feat skills whenever the feat is gained. */
    val classSkillsNeeded: Int get() = if (lvl == 1) classSkillCount else 0
    val raceSkillsNeeded: Int get() = if (lvl == 1) raceSkillCount else 0
    val featSkillsNeeded: Int get() = minOf(featSkillCount, featSkillOptions.size)
    /** Enough of the picks are from the list of a feat that has one (Symbiotic Being). */
    private val featSkillsFit: Boolean get() = skillSources.all { (_, c) ->
        val from = c.options(allSkills)
        d.featSkills.count { it in from } >= minOf(c.count, featSkillOptions.count { it in from })
    }
    val subclassOptions: Map<String, Subclass> get() = cls.subclasses
    /** Cantrips a feature already gives (Improved Illusions: Minor Illusion). */
    private val featureCantrips: List<String> = (cls.features.filterKeys { it <= lvl }.values.flatten() +
        (subclass?.features?.filterKeys { it <= lvl }?.values?.flatten() ?: emptyList())).flatMap { it.spellsFor(lvl) } +
        traits.flatMap { it.spellsFor(lvl) } + (char.feats.mapNotNull(rules::feat) + newFeats).flatMap { f -> f.spells + f.benefits.flatMap { it.spells } } +
        (subclass?.spells?.filterKeys { it <= lvl }?.values?.flatten() ?: emptyList())
    val cantripOptions: List<Spell> get() = all.filter { it.level == 0 && it.name !in char.cantrips && it.name !in lineageCantrips && it.name !in featureCantrips && char.featureSpells.values.none { v -> it.name in v } }
    val spellOptions: List<Spell> get() = all.filter { it.level in 1..maxSlotLevel && it.name !in char.spellbook && it.name !in d.grant }

    // The rules data may have fewer spells than the class gains (no spells above level 3 yet): ask only for what exists.
    val needCantrips: Int get() = minOf(gainCantrips, cantripOptions.size)
    val needSpells: Int get() = minOf(gainSpells, spellOptions.size)

    /** Spellbook spells (including this level's new ones) that [pick] can choose. */
    fun spellChoiceOptions(sc: SpellChoice, pick: SpellPick): List<Spell> {
        if (sc.list != null) {
            // From a class list (Magic Initiate): skip cantrips you already know
            val have = char.cantrips + d.cantrips + char.featureSpells.values.flatten() + lineageCantrips
            return rules.spells.filter {
                sc.allows(it) && pick.fits(it) && it.name !in have
            }
        }
        val book = char.spellbook + d.grant + d.spells
        return all.filter { it.name in book && pick.fits(it) && sc.allows(it) }
    }
    fun spellChoiceNeed(sc: SpellChoice, pick: SpellPick): Int = minOf(pick.count, spellChoiceOptions(sc, pick).size)
    fun spellChoicePicked(sc: SpellChoice, pick: SpellPick): List<String> {
        val opts = spellChoiceOptions(sc, pick).map { it.name }
        return (d.featureSpells[sc.key] ?: emptyList()).filter { it in opts }
    }

    fun canAdvance(step: Step): Boolean = when (step) {
        Step.HP -> lvl == 1 || d.roll != null
        Step.LINEAGE -> lineage != null
        Step.RACE_FEAT -> d.raceFeats.size == raceFeatCount
        Step.SKILLS -> d.classSkills.size == classSkillsNeeded && d.raceSkills.size == raceSkillsNeeded && d.featSkills.size == featSkillsNeeded && featSkillsFit
        Step.EXPERTISE -> d.expertise.size == expertiseNeeded && (expertiseFeat == null || d.featExpertise in featExpertiseOptions)
        Step.FEAT -> d.feat != null &&
            (feat?.asi != true || (d.asi.size == 2 && asiAllowed(d.asi))) &&
            (feat?.abilityIncrease == null || featAbilityOptions.isEmpty() || d.featAbility in featAbilityOptions)
        Step.SUBCLASS -> d.subclass != null
        Step.OPTIONS -> pickedOptions.size == optionFeatures.size
        Step.PICKS -> pickGroups.all { g -> g.open == 0 && (d.picks[g.type] ?: emptyList()).all { n -> g.options.any { it.name == n } } }
        Step.GRANT -> d.grant.size == grantCount
        Step.SPELLS -> d.cantrips.size == needCantrips && d.spells.size == needSpells
        Step.SPELL_CHOICE -> spellChoiceFeatures.all { f ->
            val sc = f.spellChoice!!
            sc.picks.all { p -> spellChoicePicked(sc, p).size == spellChoiceNeed(sc, p) }
        }
        Step.SUMMARY -> true
    }

    /** The character after this level. A CON increase is applied to every level retroactively. */
    fun apply(): Character {
        var abilities = char.abilities
        if (feat?.asi == true) for (k in d.asi) abilities = abilities + (k to minOf(20, (abilities[k] ?: 10) + 1))
        val ai = feat?.abilityIncrease
        val fa = d.featAbility?.takeIf { it in featAbilityOptions }
        if (ai != null && fa != null) abilities = abilities + (fa to minOf(ai.max, (abilities[fa] ?: 10) + ai.amount))
        for (f in autoFeatures) for ((k, n) in f.abilityGain) abilities = abilities + (k to maxOf(abilities[k] ?: 10, minOf(25, (abilities[k] ?: 10) + n)))
        val saves = if (feat?.saveProficiency == true && fa != null && fa !in char.saveProficiencies) char.saveProficiencies + fa
            else char.saveProficiencies
        val retro = (mod(abilities["con"] ?: 10) - conMod) * lvl
        val gained = hpGain + retro + featHpRetro
        return char.copy(
            level = lvl,
            abilities = abilities,
            subclass = subclassId,
            lineage = d.lineage ?: char.lineage,
            skills = (ownedSkills + fixedSkills).distinct(),
            expertise = (char.expertise + d.expertise + fixedExpertise + skillSources.filter { it.second.expertise }.flatMap { (_, c) -> d.featSkills.filter { it in c.options(allSkills) }.take(c.count) }).distinct(),
            feats = char.feats + listOfNotNull(d.feat) + d.raceFeats,
            hp = char.hp.copy(max = char.hp.max + gained, current = char.hp.current + gained),
            featureOptions = char.featureOptions + d.options.filterKeys { k -> optionFeatures.any { it.name == k } } +
                listOfNotNull(expertiseFeat?.let { f -> d.featExpertise?.let { f.name to it } }),
            picks = char.picks + d.picks.filterValues { it.isNotEmpty() }.mapValues { (k, v) -> (char.picks[k] ?: emptyList()) + v },
            cantrips = char.cantrips + d.cantrips,
            spellbook = char.spellbook + d.grant + d.spells,
            // Spells you prepared yourself that the subclass or a feat now always prepares free their place
            prepared = char.prepared - (newSubclassSpells + newFeats.flatMap { it.spells } + (traits + autoFeatures + pickedOptions + newPicks).flatMap { it.spellsFor(lvl) }).toSet(),
            slotsUsed = emptyList(),
            deathSaves = DeathSaves(),
            conditions = if (char.hp.current == 0) char.conditions - "unconscious" else char.conditions,
            saveProficiencies = saves,
            featureSpells = char.featureSpells + spellChoiceFeatures.map { it.spellChoice!! }
                .associate { sc -> sc.key to sc.picks.flatMap { spellChoicePicked(sc, it) } },
        )
    }
}

/**
 * A feat gained outside a level-up: a Dark Gift the DM bestows. [skills]: picks for the feat's skill `choice`;
 * [expertise]: the skill for `swapExpertise`.
 */
fun Character.gainFeat(f: Feat, skills: List<String> = emptyList(), expertise: String? = null): Character {
    if (f.name in feats && !f.repeatable) return this
    return copy(
        feats = feats + f.name,
        skills = (this.skills + f.skills + skills).distinct(),
        expertise = (this.expertise + f.expertise).distinct(),
        featureOptions = if (f.swapExpertise && expertise != null) featureOptions + (f.name to expertise) else featureOptions,
        prepared = prepared - f.spells.toSet(),
    )
}

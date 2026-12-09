package app.spellbook.core

/** Choices made so far in the level-up stepper. */
data class LevelUpDraft(
    val roll: Int? = null,
    val feat: String? = null,
    val asi: String? = null,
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
)

enum class Step { HP, RACE_FEAT, SKILLS, FEAT, EXPERTISE, SUBCLASS, GRANT, SPELLS, SPELL_CHOICE, SUMMARY }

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
    val cls: ClassDef = rules.classOf(char) ?: error("Unknown class ${char.cls}")
    val lvl = char.level + 1
    val all = rules.spellsFor(cls)
    val conMod = mod(char.ability("con"))
    val gainCantrips = (cls.cantrips[lvl] ?: 0) - (cls.cantrips[lvl - 1] ?: 0)
    val gainSpells = cls.spellbookGain[lvl] ?: 0
    val slots: List<Int> = cls.slots[lvl] ?: emptyList()
    val maxSlotLevel = slots.size
    val feat: Feat? = rules.feat(d.feat)
    val subclassId: String? = d.subclass ?: char.subclass
    val subclass: Subclass? = subclassId?.let { cls.subclasses[it] }
    val autoFeatures: List<Feature> = (cls.features[lvl] ?: emptyList()) + (subclass?.features?.get(lvl) ?: emptyList())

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

    /** Features that pick spells from the spellbook at this level (Spell Mastery, Signature Spells). */
    val spellChoiceFeatures: List<Feature> = autoFeatures.filter { it.spellChoice != null }

    val ownedSkills: List<String> = char.skills + d.classSkills + d.raceSkills + d.featSkills
    val choiceFeature: Feature? = autoFeatures.find { it.choice != null }
    val choice: Choice? = choiceFeature?.choice
    val traits: List<Feature> = rules.race(char.race)?.traits ?: emptyList()
    val raceFeatTrait: Feature? = traits.find { it.featGrant != null }
    val raceFeatCount: Int = raceFeatTrait?.featGrant?.count ?: 0
    /** Extra HP per level from race traits (Dwarven Toughness). */
    val hpBonus: Int = traits.sumOf { it.hpPerLevel }
    /** Skill picks granted by feats like Skilled (origin feats arrive at level 1). */
    val featSkillCount: Int = if (lvl != 1) 0 else (char.feats + d.raceFeats).mapNotNull { rules.feat(it) }
        .filter { it.choice?.type == "skills" }.sumOf { it.choice!!.count }
    val raceSkillTrait: Feature? = traits.find { it.skillGrant != null }
    val raceSkillCount: Int = raceSkillTrait?.skillGrant?.count ?: 0
    val classSkillCount: Int = cls.skillChoices?.count ?: 0

    val steps: List<Step> = buildList {
        add(Step.HP)
        if (lvl == 1 && raceFeatCount > 0) add(Step.RACE_FEAT)
        if (lvl == 1 && (cls.skillChoices != null || featSkillCount > 0)) add(Step.SKILLS)
        if (lvl in cls.asiLevels) add(Step.FEAT)
        if (choice != null) add(Step.EXPERTISE)
        if (lvl == cls.subclassLevel) add(Step.SUBCLASS)
        if (grantCount > 0) add(Step.GRANT)
        if (gainCantrips > 0 || gainSpells > 0) add(Step.SPELLS)
        if (spellChoiceFeatures.isNotEmpty()) add(Step.SPELL_CHOICE)
        add(Step.SUMMARY)
    }

    val hpGain: Int = (if (lvl == 1) cls.hitDie + conMod else maxOf(1, (d.roll ?: 0) + conMod)) + hpBonus
    val averageRoll: Int = cls.hitDie / 2 + 1

    // Options per step
    private val allSkills = rules.skillNames
    val raceFeatOptions: List<Feat> get() = rules.feats.filter { it.origin && it.name !in char.feats }
    val classSkillOptions: List<String> get() = (cls.skillChoices?.options(allSkills) ?: emptyList())
        .filter { it !in char.skills && it !in d.raceSkills && it !in d.featSkills }
    val raceSkillOptions: List<String> get() = (raceSkillTrait?.skillGrant?.options(allSkills) ?: emptyList())
        .filter { it !in char.skills && it !in d.classSkills && it !in d.featSkills }
    val featSkillOptions: List<String> get() = allSkills
        .filter { it !in char.skills && it !in d.classSkills && it !in d.raceSkills }
    val expertiseOptions: List<String> get() = (choice?.options(allSkills) ?: emptyList())
        .filter { it in ownedSkills && it !in char.expertise }
    val featOptions: List<Feat> get() = rules.feats.filter { !it.origin && it.minLevel <= lvl && (it.repeatable || it.name !in char.feats) }
    val subclassOptions: Map<String, Subclass> get() = cls.subclasses
    val cantripOptions: List<Spell> get() = all.filter { it.level == 0 && it.name !in char.cantrips }
    val spellOptions: List<Spell> get() = all.filter { it.level in 1..maxSlotLevel && it.name !in char.spellbook && it.name !in d.grant }

    // The rules data may have fewer spells than the class gains (no spells above level 3 yet): ask only for what exists.
    val needCantrips: Int get() = minOf(gainCantrips, cantripOptions.size)
    val needSpells: Int get() = minOf(gainSpells, spellOptions.size)

    /** Spellbook spells (including this level's new ones) that [pick] can choose. */
    fun spellChoiceOptions(sc: SpellChoice, pick: SpellPick): List<Spell> {
        val book = char.spellbook + d.grant + d.spells
        return all.filter { it.name in book && it.level == pick.level && (!sc.actionOnly || it.isAction) }
    }
    fun spellChoiceNeed(sc: SpellChoice, pick: SpellPick): Int = minOf(pick.count, spellChoiceOptions(sc, pick).size)
    fun spellChoicePicked(sc: SpellChoice, pick: SpellPick): List<String> {
        val opts = spellChoiceOptions(sc, pick).map { it.name }
        return (d.featureSpells[sc.key] ?: emptyList()).filter { it in opts }
    }

    fun canAdvance(step: Step): Boolean = when (step) {
        Step.HP -> lvl == 1 || d.roll != null
        Step.RACE_FEAT -> d.raceFeats.size == raceFeatCount
        Step.SKILLS -> d.classSkills.size == classSkillCount && d.raceSkills.size == raceSkillCount && d.featSkills.size == featSkillCount
        Step.EXPERTISE -> d.expertise.size == (choice?.count ?: 0)
        Step.FEAT -> d.feat != null && (feat?.asi != true || d.asi != null)
        Step.SUBCLASS -> d.subclass != null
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
        val asi = d.asi
        if (feat?.asi == true && asi != null) abilities = abilities + (asi to minOf(20, char.ability(asi) + 2))
        val retro = (mod(abilities["con"] ?: 10) - conMod) * lvl
        val gained = hpGain + retro
        return char.copy(
            level = lvl,
            abilities = abilities,
            subclass = subclassId,
            skills = ownedSkills,
            expertise = char.expertise + d.expertise,
            feats = char.feats + listOfNotNull(d.feat) + d.raceFeats,
            hp = Hp(max = char.hp.max + gained, current = char.hp.current + gained),
            cantrips = char.cantrips + d.cantrips,
            spellbook = char.spellbook + d.grant + d.spells,
            slotsUsed = emptyList(),
            featureSpells = char.featureSpells + spellChoiceFeatures.map { it.spellChoice!! }
                .associate { sc -> sc.key to sc.picks.flatMap { spellChoicePicked(sc, it) } },
        )
    }
}

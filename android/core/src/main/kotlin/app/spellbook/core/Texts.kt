package app.spellbook.core

// Short texts about records, shown by both the Android app and the web version.

/** What an item in the rules does to the sheet, in words. */
fun Equipment.effectLines(): List<String> = listOfNotNull(
    if (acBonus != 0) "+$acBonus AC" else null,
    if (saveBonus != 0) "+$saveBonus saves" else null,
    if (spellAttackBonus != 0) "+$spellAttackBonus spell attacks" else null,
    if (spellDcBonus != 0) "+$spellDcBonus spell save DC" else null,
    if (weaponBonus != 0) "+$weaponBonus attack and damage with it" else null,
    if (resist.isNotEmpty()) "resist ${resist.joinToString()}" else null,
    if (immune.isNotEmpty()) "immune ${immune.joinToString()}" else null,
    if (vulnerable.isNotEmpty()) "vulnerable ${vulnerable.joinToString()}" else null,
) + (bonuses?.lines() ?: emptyList())

val Feat.label: String get() = if (category == DARK_GIFT) "$name ($DARK_GIFT)" else name
/** What to read before picking a feat. */
val Feat.pickText: String
    get() = (prerequisite?.let { "Prerequisite: $it\n" } ?: "") + (if (category == DARK_GIFT) "Only with your DM's permission.\n" else "") + fullText

/** What an ability does, in one line. */
fun Feature.shortText(): String = (listOfNotNull(
    limit?.let { "${countText()} per ${if (it == RESET_SHORT) "short or long" else "long"} rest" },
    rolls.takeIf { it.isNotEmpty() }?.joinToString { r -> r.label + (r.dice.values.firstOrNull()?.let { ": $it" } ?: "") },
    save?.let { "${ABILITY_NAME[it.ability]} save" },
    spells.takeIf { it.isNotEmpty() }?.let { "Spells: ${it.joinToString()}" },
    (resist.map { "resist $it" } + immune.map { "immune to $it" }).takeIf { it.isNotEmpty() }?.joinToString(),
    if (hpPerLevel > 0) "+$hpPerLevel HP per level" else null,
    (skills + expertise.map { "Expertise in $it" }).takeIf { it.isNotEmpty() }?.joinToString(),
    saves.takeIf { it.isNotEmpty() }?.let { "Proficient in " + it.joinToString { a -> ABILITY_NAME.getValue(a) } + " saves" },
    proficiencies?.let { p -> (p.weapons.map { "$it weapons" } + p.armor.map { if (it == "shield") "shields" else "$it armour" }).joinToString() }?.ifEmpty { null },
) + (bonuses?.lines() ?: emptyList())).joinToString(" · ").ifEmpty { text ?: "" }

private fun Feature.countText(): String = when (val c = count?.content) {
    null -> "1 use"
    "pb" -> "Proficiency Bonus uses"
    in ABILITIES -> "${ABILITY_NAME[c]} modifier uses"
    else -> "$c uses"
}

fun Homebrew.caption(rules: Rules): String = when (kind) {
    HomebrewKind.SPELL -> spell!!.let { (if (it.level == 0) "Cantrip" else "Level ${it.level}") + " · ${it.school}" }
    HomebrewKind.ITEM -> item!!.let { listOfNotNull(it.itemType, it.rarity, if (it.attunement) "attunement" else null).joinToString(" · ") }
    HomebrewKind.FEAT -> if (feat!!.origin) "Origin feat" else "From level ${feat!!.minLevel}"
    HomebrewKind.BACKGROUND -> background!!.let { "${it.skills.joinToString()} · ${it.feat}" }
    HomebrewKind.SPECIES -> species!!.let { "${it.size} · Speed ${it.speed}" } + " · ${allFeatures.size} traits"
    HomebrewKind.CLASS -> "d${cls!!.hitDie} · ${allFeatures.size} abilities · ${rules.classes[ruleId]?.subclasses?.size ?: 0} subclasses"
    HomebrewKind.SUBCLASS -> (rules.classes[of]?.name ?: "Its class isn't in the app, or is in a book that is off") + " · ${allFeatures.size} abilities"
}

fun Homebrew.summaryLines(rules: Rules): List<Pair<String, String>> = buildList {
    fun line(t: String, v: String?) { if (!v.isNullOrBlank()) add(t to v) }
    fun names(l: List<String>) = l.joinToString { ABILITY_NAME[it] ?: it }
    spell?.let { s ->
        line(if (s.level == 0) "Cantrip" else "Level ${s.level} spell", listOfNotNull(s.school, s.time, s.range, s.duration, if (s.ritual) "Ritual" else null).joinToString(" · "))
        line("Components", s.components)
        line("Effect", s.text)
        line("With a higher slot", s.higher)
        s.dice?.let { d -> line("Dice", listOfNotNull(if (d.attack) "spell attack" else d.save?.let { "${ABILITY_NAME[it]} save" }, d.damage.ifBlank { null }?.let { "$it ${if (d.heal) "healing" else d.type}" },
            if (d.addMod) "+ spellcasting modifier" else null, d.perLevel.ifBlank { null }?.let { "+$it per higher slot level" }).joinToString(" · ")) }
        s.effect?.let { e -> line("While it lasts", (listOfNotNull(if (e.ac != 0) "AC ${if (e.ac > 0) "+" else ""}${e.ac}" else null, if (e.speed != 0) "Speed ${if (e.speed > 0) "+" else ""}${e.speed}" else null,
            e.attackDice?.let { "$it on attacks" }, e.saveDice?.let { "$it on saves" }) + e.adv.map { "Advantage: ${testName(it)}" } + e.dis.map { "Disadvantage: ${testName(it)}" } + e.resist.map { "resist $it" }).joinToString(" · ")) }
        line("Spell lists", s.classes.joinToString())
    }
    item?.let { i ->
        line("Item", listOfNotNull(i.itemType, i.rarity, if (i.attunement) "needs attunement" else null, if (i.weight > 0) "${fmtNum(i.weight)} lb" else null, i.cost.ifBlank { null }, if (i.focus) "spellcasting focus" else null).joinToString(" · "))
        line("Weapon", i.damage?.let { listOfNotNull(it, i.properties).joinToString(" · ") })
        if (i.armorBase != null) line("Armour", "AC ${i.armorBase}" + when (i.dexMax) { 0 -> ""; 2 -> " + Dexterity (max 2)"; else -> " + Dexterity" })
        if (i.shieldBonus != null) line("Shield", "+${i.shieldBonus} AC")
        line("Counted by the app", i.effectLines().joinToString(" · "))
        line("Charges", i.charges?.let { "${it.max}, ${it.resetText}" })
        line("Text", i.text)
    }
    feat?.let { f ->
        line("Feat", listOfNotNull(if (f.origin) "origin feat" else "from level ${f.minLevel}", f.prerequisite, if (f.repeatable) "repeatable" else null).joinToString(" · "))
        line("Text", f.text)
        line("Ability score", f.abilityIncrease?.let { "+${it.amount} to one of: ${names(it.options())}" })
    }
    background?.let { b ->
        line("Abilities", names(b.abilities)); line("Skills", b.skills.joinToString()); line("Tool", b.tool); line("Feat", b.feat); line("Starting equipment", b.equipment)
    }
    species?.let { r -> line("Species", "${r.size} · Speed ${r.speed} feet") }
    cls?.let { c ->
        line("Class", "Hit Die d${c.hitDie} · saves: ${names(c.saveProficiencies)}")
        line("Training", (c.weapons.map { "$it weapons" } + c.armor.map { if (it == "shield") "shields" else "$it armour" }).joinToString())
        c.skillChoices?.let { line("Skills", "${it.count} from: ${it.options(rules.skillNames).let { o -> if (o.size == rules.skillNames.size) "any" else o.joinToString() }}") }
        val k = c.casting ?: Casting()
        line("Spellcasting", when (k.kind) { CAST_FULL -> "Full caster"; CAST_HALF -> "Half caster"; else -> "None" } +
            if (k.kind == CAST_NONE) "" else " with ${ABILITY_NAME[c.spellAbility]} · ${k.cantrips} cantrips · " + (c.spellList.map { "$it list" } + c.extraSpells).joinToString())
        line("Starting equipment", c.equipment)
    }
    subclass?.let { s ->
        line("Subclass of", rules.classes[of]?.name ?: "a class that isn't in the app now")
        line("In one line", s.note)
        for ((l, n) in s.spells.entries.sortedBy { it.key }) if (n.isNotEmpty()) line("Spells from level $l", n.joinToString())
    }
}

/** What this level brings, as titles with a text: the last page of the level-up. */
fun LevelUpInfo.summary(): List<Pair<String, String>> = buildList {
    fun card(title: String, text: String?) { add(title to (text ?: "")) }
    val conBonus = if ((feat?.asi == true && "con" in d.asi) || d.featAbility == "con") " plus retroactive CON bonus" else ""
    val racial = if (hpBonus > 0) ", racial +${hpBonus}" else ""
    card("Hit points", "+${hpGain} (${if (lvl == 1) "max die" else "roll ${d.roll}"}, CON ${signed(conMod)})$conBonus$racial")
    for (f in autoFeatures) card("${f.name} (automatic)", f.text)
    if (slots.isNotEmpty()) card("Spell slots", slots.withIndex().filter { it.value > 0 }.joinToString("  ") { (j, n) -> "L${j + 1}: $n" })
    cls.prepared?.get(lvl)?.let { card("Prepared spells", "You can prepare $it. Do this on the Spells tab." + if (cls.prepareWhen == "level" && lvl > 1) " You can also change one spell you have for another." else "") }
    lineage?.let { l -> if (newLineageSpells.isNotEmpty()) card("${l.name} spells", newLineageSpells.joinToString(", ") + ". Always prepared; levelled ones free once per long rest.") }
    if (d.raceFeats.isNotEmpty()) card("Origin feat", d.raceFeats.joinToString(", "))
    val newSkills = d.classSkills + d.raceSkills + d.featSkills
    if (newSkills.isNotEmpty()) card("New skill proficiencies", newSkills.joinToString(", "))
    if (d.expertise.isNotEmpty()) card("Expertise", d.expertise.joinToString(", "))
    expertiseFeat?.let { f -> d.featExpertise?.let { card("${f.name}: Expertise", it) } }
    d.subclass?.let { card("Subclass", cls.subclasses[it]?.name ?: it) }
    for ((k, v) in d.options) card(k, v)
    for ((k, v) in d.picks) if (v.isNotEmpty()) card(pickLabel(k), v.joinToString(", "))
    if (newSubclassSpells.isNotEmpty()) card("${subclass?.name} spells", newSubclassSpells.joinToString(", ") + ". Always prepared, on top of your limit.")
    d.feat?.let { f ->
        val ups = d.asi.groupingBy { it }.eachCount().map { (k, n) -> "+$n ${ABILITY_NAME[k]}" } +
            listOfNotNull(d.featAbility?.let { "+${feat?.abilityIncrease?.amount ?: 1} ${ABILITY_NAME[it]}" })
        card("Feat", f + if (ups.isEmpty()) "" else " (${ups.joinToString(", ")})")
    }
    if (d.cantrips.isNotEmpty()) card("New cantrips", d.cantrips.joinToString(", "))
    if (d.grant.isNotEmpty()) card("Free spellbook spells", d.grant.joinToString(", "))
    if (d.spells.isNotEmpty()) card("New spellbook spells", d.spells.joinToString(", "))
    for (f in spellChoiceFeatures) {
        val sc = f.spellChoice
        val picked = sc.picks.flatMap { spellChoicePicked(sc, it) }
        if (picked.isNotEmpty()) card(f.name, picked.joinToString(", "))
    }
}

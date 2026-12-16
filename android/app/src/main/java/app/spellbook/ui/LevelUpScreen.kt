package app.spellbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITIES
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.Character
import app.spellbook.core.DARK_GIFT
import app.spellbook.core.Feat
import app.spellbook.core.fullText
import app.spellbook.core.LevelUpDraft
import app.spellbook.core.LevelUpInfo
import app.spellbook.core.Rules
import app.spellbook.core.Step
import app.spellbook.core.signed
import app.spellbook.core.toggle
import kotlin.random.Random

/** Level-up stepper: steps come from the rules (LevelUpInfo) and are skipped when they don't apply. */
@Composable
fun LevelUpScreen(rules: Rules, char: Character, onDone: (Character) -> Unit) {
    var d by remember { mutableStateOf(LevelUpDraft()) }
    var own by remember { mutableStateOf("") }
    var i by remember { mutableStateOf(0) }
    val info = LevelUpInfo(rules, char, d)
    val cls = info.cls
    val lvl = info.lvl
    val steps = info.steps
    if (i >= steps.size) i = steps.size - 1 // a choice removed a later step
    val step = steps[i]
    val scroll = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        LinearProgressIndicator(progress = { (i + 1f) / steps.size }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("LEVEL ${lvl - 1} → $lvl", style = MaterialTheme.typography.headlineSmall)
            when (step) {
                Step.HP -> if (lvl == 1) {
                    Text("Level 1 takes the maximum: ${cls.hitDie} + CON ${signed(info.conMod)}" +
                        (if (info.hpBonus > 0) " + ${info.hpBonus} racial" else "") + " = ${info.hpGain} HP.")
                } else {
                    MutedText("Hit die d${cls.hitDie}. Your CON modifier (${signed(info.conMod)}) is added to the roll.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ own = ""; d = d.copy(roll = Random.nextInt(1, cls.hitDie + 1)) }) { Text("Roll for me") }
                        OutlinedButton({ own = ""; d = d.copy(roll = info.averageRoll) }) { Text("Average (${info.averageRoll})") }
                    }
                    NumberField("I rolled it myself (1–${cls.hitDie})", own, { v ->
                        own = v
                        d = d.copy(roll = v.toIntOrNull()?.takeIf { it in 1..cls.hitDie })
                    }, Modifier.fillMaxWidth())
                    d.roll?.let { Text("Roll $it ${signed(info.conMod)} CON" + (if (info.hpBonus > 0) " + ${info.hpBonus} racial" else "") + " = +${info.hpGain} HP", fontWeight = FontWeight.Bold) }
                }

                Step.LINEAGE -> {
                    val t = info.lineageTrait!!
                    Text("${t.name}: choose one.")
                    t.text?.let { MutedText(it) }
                    for (l in t.lineage!!) ChoiceWithText(d.lineage == l.id, l.name,
                        listOf(l.text, l.spells.joinToString(" · ") { "${it.spell} (level ${it.level})" }).filter { it.isNotBlank() }.joinToString("\n")) {
                        d = d.copy(lineage = l.id, cantrips = emptyList(), featureSpells = emptyMap())
                    }
                }

                Step.RACE_FEAT -> {
                    Text("${info.raceFeatTrait!!.name}: choose an origin feat (${d.raceFeats.size}/${info.raceFeatCount}).")
                    for (f in info.raceFeatOptions) ChoiceWithText(f.name in d.raceFeats, f.label, f.pickText) {
                        d = d.copy(raceFeats = toggle(d.raceFeats, f.name, info.raceFeatCount), featSkills = emptyList(), featExpertise = null)
                    }
                }

                Step.SKILLS -> {
                    if (info.classSkillsNeeded > 0) {
                        val n0 = info.classSkillsNeeded
                        Text("Choose $n0 class skills: ${d.classSkills.size}/$n0")
                        for (n in info.classSkillOptions) ChoiceButton(n in d.classSkills, n, { d = d.copy(classSkills = toggle(d.classSkills, n, n0)) })
                    }
                    if (info.raceSkillsNeeded > 0) {
                        Text("${info.raceSkillTrait!!.name}: choose ${info.raceSkillCount} skill(s): ${d.raceSkills.size}/${info.raceSkillCount}")
                        for (n in info.raceSkillOptions) ChoiceButton(n in d.raceSkills, n, { d = d.copy(raceSkills = toggle(d.raceSkills, n, info.raceSkillCount)) })
                    }
                    if (info.featSkillsNeeded > 0) {
                        val need = info.featSkillsNeeded
                        Text("${info.featSkillFeats.joinToString { it.name }}: choose $need skills: ${d.featSkills.size}/$need")
                        for (n in info.featSkillOptions) ChoiceButton(n in d.featSkills, n, { d = d.copy(featSkills = toggle(d.featSkills, n, need)) })
                    }
                }

                Step.EXPERTISE -> {
                    info.expertiseFeat?.let { f ->
                        SelectField("${f.name}: Expertise in", d.featExpertise, info.featExpertiseOptions, { it }, { d = d.copy(featExpertise = it) }, Modifier.fillMaxWidth())
                        MutedText("You can change this skill after every long rest.")
                    }
                    val count = info.choice?.count ?: 0
                    if (count > 0) Text("${info.choiceFeature!!.name}: choose $count skill(s) for Expertise (double proficiency): ${d.expertise.size}/$count")
                    if (count > 0 && info.expertiseOptions.isEmpty()) MutedText("You are not proficient in any of the listed skills.")
                    if (count > 0) for (n in info.expertiseOptions) ChoiceButton(n in d.expertise, n, { d = d.copy(expertise = toggle(d.expertise, n, count)) })
                }

                Step.FEAT -> {
                    Text("Choose a feat.")
                    for (f in info.featOptions) ChoiceWithText(d.feat == f.name, f.label + (if (f.origin) " (origin)" else ""), f.pickText) {
                        d = d.copy(feat = f.name, asi = emptyList(), featAbility = null, featSkills = emptyList(), featExpertise = null, featureSpells = emptyMap())
                    }
                    if (info.feat?.asi == true) {
                        MutedText("Pick the same ability twice for +2, or two abilities for +1 each. Max 20.")
                        val opts = ABILITIES.filter { char.ability(it) < 20 }
                        val label = { k: String -> "${ABILITY_NAME.getValue(k)} (${char.ability(k)})" }
                        val first = d.asi.getOrNull(0)
                        SelectField("First +1", first, opts, label, { d = d.copy(asi = listOfNotNull(it, d.asi.getOrNull(1))) }, Modifier.fillMaxWidth())
                        if (first != null) SelectField("Second +1", d.asi.getOrNull(1), opts, label, { d = d.copy(asi = listOf(first, it)) }, Modifier.fillMaxWidth())
                        if (d.asi.size == 2 && !info.asiAllowed(d.asi)) Text("That would raise an ability above 20.", color = Danger)
                    }
                    info.feat?.abilityIncrease?.let { ai ->
                        SelectField("+${ai.amount} to… (max ${ai.max})", d.featAbility, info.featAbilityOptions,
                            { "${ABILITY_NAME.getValue(it)} (${char.ability(it)})" }, { d = d.copy(featAbility = it) }, Modifier.fillMaxWidth())
                        if (info.feat?.saveProficiency == true) MutedText("You also gain proficiency in that ability's saving throws.")
                    }
                }

                Step.SUBCLASS -> {
                    Text("Choose your subclass.")
                    for ((id, sc) in info.subclassOptions) ChoiceWithText(d.subclass == id, sc.name,
                        listOfNotNull(sc.note, sc.features[lvl]?.joinToString(", ") { it.name },
                            sc.spells[lvl]?.let { "Always prepared: " + it.joinToString(", ") }).joinToString("\n")) {
                        d = d.copy(subclass = id, grant = emptyList(), options = emptyMap())
                    }
                }

                Step.OPTIONS -> for (f in info.optionFeatures) {
                    Text(f.name, fontWeight = FontWeight.Bold)
                    f.text?.let { MutedText(it) }
                    for (o in f.options!!) ChoiceWithText(d.options[f.name] == o.name, o.name, o.text ?: "") {
                        d = d.copy(options = d.options + (f.name to o.name), cantrips = emptyList())
                    }
                }

                Step.GRANT -> {
                    val g = info.grant!!
                    Text("${info.grantFeature!!.name}: add ${info.grantCount} ${g.school} spell(s) of level ${info.maxSlotLevel} or lower to your spellbook for free (${d.grant.size}/${info.grantCount}).")
                    FilteredSpellPicker(info.grantOptions, d.grant, { n -> d = d.copy(grant = toggle(d.grant, n, info.grantCount), spells = d.spells - n) })
                }

                Step.SPELLS -> {
                    if (info.gainCantrips > 0) {
                        Text("Cantrips: ${d.cantrips.size}/${info.needCantrips}")
                        if (info.needCantrips < info.gainCantrips) MutedText("Only ${info.needCantrips} new cantrip(s) in the current rules data.")
                        FilteredSpellPicker(info.cantripOptions, d.cantrips, { n -> d = d.copy(cantrips = toggle(d.cantrips, n, info.needCantrips)) })
                    }
                    if (info.gainSpells > 0) {
                        Text("Spellbook (up to level ${info.maxSlotLevel}): ${d.spells.size}/${info.needSpells}")
                        if (info.needSpells < info.gainSpells) MutedText("Only ${info.needSpells} new spell(s) up to level ${info.maxSlotLevel} in the current rules data. Import more spells to fill your book.")
                        FilteredSpellPicker(info.spellOptions, d.spells, { n -> d = d.copy(spells = toggle(d.spells, n, info.needSpells)) })
                    }
                }

                Step.SPELL_CHOICE -> for (f in info.spellChoiceFeatures) {
                    val sc = f.spellChoice
                    Text(f.name, fontWeight = FontWeight.Bold)
                    f.text?.let { MutedText(it) }
                    for (p in sc.picks) {
                        val opts = info.spellChoiceOptions(sc, p)
                        val need = info.spellChoiceNeed(sc, p)
                        val picked = info.spellChoicePicked(sc, p)
                        Text("${if (p.level == 0) "Cantrips" else "Level ${p.level}"}: ${picked.size}/$need")
                        if (opts.isEmpty()) MutedText(if (sc.list != null) "No ${sc.list} spells of this level in the current rules data." else "No eligible level ${p.level} spell in your spellbook.")
                        FilteredSpellPicker(opts, picked, { n ->
                            val others = (d.featureSpells[sc.key] ?: emptyList()) - picked.toSet()
                            d = d.copy(featureSpells = d.featureSpells + (sc.key to others + toggle(picked, n, need)))
                        })
                    }
                }

                Step.SUMMARY -> Summary(info)
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (i > 0) TextButton({ i-- }) { Text("Back") }
            if (step == Step.SUMMARY) Button({ onDone(info.apply()) }) { Text("Confirm level $lvl") }
            else Button({ i++ }, enabled = info.canAdvance(step)) { Text("Next") }
        }
    }
}

private val Feat.label: String get() = if (category == DARK_GIFT) "$name ($DARK_GIFT)" else name
/** What to read before picking a feat. */
private val Feat.pickText: String
    get() = (prerequisite?.let { "Prerequisite: $it\n" } ?: "") + (if (category == DARK_GIFT) "Only with your DM's permission.\n" else "") + fullText

@Composable
private fun Summary(info: LevelUpInfo) {
    val d = info.d
    val lvl = info.lvl
    val conBonus = if ((info.feat?.asi == true && "con" in d.asi) || d.featAbility == "con") " plus retroactive CON bonus" else ""
    val racial = if (info.hpBonus > 0) ", racial +${info.hpBonus}" else ""
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InfoCard("Hit points", "+${info.hpGain} (${if (lvl == 1) "max die" else "roll ${d.roll}"}, CON ${signed(info.conMod)})$conBonus$racial")
        for (f in info.autoFeatures) InfoCard("${f.name} (automatic)", f.text)
        if (info.slots.isNotEmpty()) InfoCard("Spell slots", info.slots.mapIndexed { j, n -> "L${j + 1}: $n" }.joinToString("  "))
        info.cls.prepared?.get(lvl)?.let { InfoCard("Prepared spells", "You can prepare $it. Do this on the Spells tab.") }
        info.lineage?.let { l -> if (info.newLineageSpells.isNotEmpty()) InfoCard("${l.name} spells", info.newLineageSpells.joinToString(", ") + ". Always prepared; levelled ones free once per long rest.") }
        if (d.raceFeats.isNotEmpty()) InfoCard("Origin feat", d.raceFeats.joinToString(", "))
        val newSkills = d.classSkills + d.raceSkills + d.featSkills
        if (newSkills.isNotEmpty()) InfoCard("New skill proficiencies", newSkills.joinToString(", "))
        if (d.expertise.isNotEmpty()) InfoCard("Expertise", d.expertise.joinToString(", "))
        info.expertiseFeat?.let { f -> d.featExpertise?.let { InfoCard("${f.name}: Expertise", it) } }
        d.subclass?.let { InfoCard("Subclass", info.cls.subclasses[it]?.name ?: it) }
        for ((k, v) in d.options) InfoCard(k, v)
        if (info.newSubclassSpells.isNotEmpty()) InfoCard("${info.subclass?.name} spells", info.newSubclassSpells.joinToString(", ") + ". Always prepared, on top of your limit.")
        d.feat?.let { f ->
            val ups = d.asi.groupingBy { it }.eachCount().map { (k, n) -> "+$n ${ABILITY_NAME[k]}" } +
                listOfNotNull(d.featAbility?.let { "+${info.feat?.abilityIncrease?.amount ?: 1} ${ABILITY_NAME[it]}" })
            InfoCard("Feat", f + if (ups.isEmpty()) "" else " (${ups.joinToString(", ")})")
        }
        if (d.cantrips.isNotEmpty()) InfoCard("New cantrips", d.cantrips.joinToString(", "))
        if (d.grant.isNotEmpty()) InfoCard("Free spellbook spells", d.grant.joinToString(", "))
        if (d.spells.isNotEmpty()) InfoCard("New spellbook spells", d.spells.joinToString(", "))
        for (f in info.spellChoiceFeatures) {
            val sc = f.spellChoice
            val picked = sc.picks.flatMap { info.spellChoicePicked(sc, it) }
            if (picked.isNotEmpty()) InfoCard(f.name, picked.joinToString(", "))
        }
    }
}


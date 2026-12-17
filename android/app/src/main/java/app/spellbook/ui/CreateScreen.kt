package app.spellbook.ui

import app.spellbook.core.bookTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITIES
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.AbilityMethod
import app.spellbook.core.Character
import app.spellbook.core.DARK_GIFT
import app.spellbook.core.DEFAULT_ASSIGNMENT
import app.spellbook.core.Rules
import app.spellbook.core.StartOption
import app.spellbook.core.arrayAssignment
import app.spellbook.core.assignAbility
import app.spellbook.core.backgroundBonus
import app.spellbook.core.canCreate
import app.spellbook.core.finalAbilities
import app.spellbook.core.fullText
import app.spellbook.core.initialPool
import app.spellbook.core.newCharacter
import app.spellbook.core.startOptions
import app.spellbook.core.startPicksDone
import app.spellbook.core.withStartingEquipment
import java.util.UUID

/** Name, class, species, start level, ability scores and background. Makes a level 0 character; level-up runs next. */
@Composable
fun CreateScreen(rules: Rules, onStart: (Character, Int) -> Unit) {
    val classIds = rules.classes.keys.toList()
    val bgs = rules.backgrounds
    var name by remember { mutableStateOf("") }
    var cls by remember { mutableStateOf(classIds.first()) }
    var speciesBook by remember { mutableStateOf(0) }
    var race by remember { mutableStateOf(rules.speciesBooks.firstOrNull()?.species?.first()?.name ?: "") }
    var lvl by remember { mutableStateOf(1) }
    var method by remember { mutableStateOf(AbilityMethod.ARRAY) }
    var pool by remember { mutableStateOf(initialPool(AbilityMethod.ARRAY)) }
    // Text of the six "my own rolls" fields, so they can be empty while typing
    val manual = remember { mutableStateListOf("10", "10", "10", "10", "10", "10") }
    var assignment by remember { mutableStateOf(arrayAssignment(rules.classes.getValue(classIds.first()))) }
    var bgIndex by remember { mutableStateOf(0) }
    val bg = bgs.getOrNull(bgIndex)
    var threeWay by remember { mutableStateOf(false) }
    var plus2 by remember { mutableStateOf(bgs.firstOrNull()?.abilities?.getOrNull(0) ?: "int") }
    var plus1 by remember { mutableStateOf(bgs.firstOrNull()?.abilities?.getOrNull(1) ?: "con") }

    fun setMethod(m: AbilityMethod) {
        method = m
        assignment = if (m == AbilityMethod.ARRAY) arrayAssignment(rules.classes.getValue(cls)) else DEFAULT_ASSIGNMENT
        pool = initialPool(m)
        if (m == AbilityMethod.MANUAL) for (i in 0..5) manual[i] = "10"
    }
    // Feat picked for a background that offers a choice; otherwise the background's own
    var feat by remember { mutableStateOf<String?>(null) }
    fun pickBg(i: Int) { bgIndex = i; feat = null; plus2 = bgs[i].abilities[0]; plus1 = bgs[i].abilities[1] }

    if (bg == null) { Text("The rules have no backgrounds.", Modifier.padding(16.dp)); return }
    val bonus = backgroundBonus(bg, threeWay, plus2, plus1)
    val feats = rules.backgroundFeats(bg)
    val chosenFeat = if (bg.featFrom == null) bg.feat else (feat ?: bg.feat).takeIf { n -> feats.any { it.name == n } }
    val ok = race.isNotEmpty() && chosenFeat != null && canCreate(name, pool, assignment, threeWay, plus2, plus1)
    val ab = finalAbilities(pool, assignment, bonus)

    // Starting equipment: an option of the class and one of the background (-1 = nothing), and the items picked from a group
    val clsOptions = remember(rules, cls) { rules.startOptions(rules.classes.getValue(cls).equipment) }
    val bgOptions = remember(rules, bg) { rules.startOptions(bg.equipment) }
    var clsPick by remember(cls) { mutableStateOf(0) }
    var bgPick by remember(bg) { mutableStateOf(0) }
    var clsItems by remember(cls) { mutableStateOf(emptyMap<Int, String>()) }
    var bgItems by remember(bg) { mutableStateOf(emptyMap<Int, String>()) }
    val none = StartOption("", emptyList(), 0)
    val gear = listOf(clsOptions.getOrNull(clsPick) ?: none, bgOptions.getOrNull(bgPick) ?: none)
    val gearPicks = clsItems.mapKeys { 0 to it.key } + bgItems.mapKeys { 1 to it.key }
    val gearDone = startPicksDone(gear, gearPicks)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("NEW CHARACTER", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it }, label = { Text("Character name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        SelectField("Class", cls, classIds, { rules.classes.getValue(it).name }, {
            cls = it
            // The array follows the class: its main ability gets the 15
            if (method == AbilityMethod.ARRAY) assignment = arrayAssignment(rules.classes.getValue(it))
        }, Modifier.fillMaxWidth(), book = { rules.classes.getValue(it).bookTag })
        // The book first, so the list of species stays short
        val from = rules.speciesBooks.getOrNull(speciesBook)
        SelectField("Species from", from, rules.speciesBooks, { it.title }, { b ->
            speciesBook = rules.speciesBooks.indexOf(b)
            if (b.species.none { it.name == race }) race = b.species.first().name
        }, Modifier.fillMaxWidth(), book = { it.name })
        SelectField("Species", race, from?.species?.map { it.name } ?: emptyList(), { it }, { race = it }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (l in listOf(1, 3)) ChoiceButton(lvl == l, "Level $l", { lvl = l }, Modifier.weight(1f))
        }

        Section("Ability scores")
        Segmented(listOf(AbilityMethod.ARRAY to "Standard array", AbilityMethod.ROLL to "Roll for me", AbilityMethod.MANUAL to "My own rolls"), method, ::setMethod)
        if (method == AbilityMethod.ROLL) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("4d6 drop lowest: ", style = MaterialTheme.typography.bodyMedium)
            Text(pool.joinToString(", "), fontWeight = FontWeight.Bold)
            TextButton({ setMethod(AbilityMethod.ROLL) }) { Text("Reroll") }
        }
        if (method == AbilityMethod.MANUAL) {
            MutedText("Enter the six totals you rolled at the table (3–20).")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..5) NumberField("", manual[i], { v ->
                    manual[i] = v
                    pool = pool.mapIndexed { j, x -> if (j == i) v.toIntOrNull() ?: 0 else x }
                }, Modifier.weight(1f))
            }
        }
        MutedText("Assign values to abilities. Picking a value that is already used swaps the two.")
        val values = pool.distinct().sortedDescending()
        for (k in ABILITIES) {
            SelectField(ABILITY_NAME.getValue(k), pool[assignment.getValue(k)], values, { it.toString() },
                { v -> assignment = assignAbility(pool, assignment, k, v) }, Modifier.fillMaxWidth())
        }

        Section("Background")
        SelectField("Background", bgIndex, bgs.indices.toList(), { bgs[it].name }, ::pickBg, Modifier.fillMaxWidth(), book = { bgs[it].bookTag })
        MutedText("Skills: ${bg.skills.joinToString(", ")}" + (if (bg.featFrom == null) " · Feat: ${bg.feat}" else ""))
        if (bg.featFrom != null) {
            SelectField("Feat", chosenFeat, feats.map { it.name }, { it }, { feat = it }, Modifier.fillMaxWidth(), book = { rules.feat(it)?.bookTag })
            val f = rules.feat(chosenFeat)
            if (f == null) MutedText("Choose a ${bg.featFrom}.")
            else {
                if (f.category == DARK_GIFT) MutedText("A $DARK_GIFT needs your DM's permission.")
                MutedText(f.fullText)
            }
        }
        Segmented(listOf(false to "+2 / +1", true to "+1 / +1 / +1"), threeWay) { threeWay = it }
        if (!threeWay) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectField("+2 to", plus2, bg.abilities, { ABILITY_NAME.getValue(it) }, { plus2 = it }, Modifier.weight(1f))
            SelectField("+1 to", plus1, bg.abilities, { ABILITY_NAME.getValue(it) }, { plus1 = it }, Modifier.weight(1f), isError = plus1 == plus2)
        } else MutedText("+1 to ${bg.abilities.joinToString(", ") { ABILITY_NAME.getValue(it) }}")
        Text("Final: " + ABILITIES.joinToString(" · ") { "${it.uppercase()} ${ab[it]}" }, style = MaterialTheme.typography.bodyMedium)

        Section("Starting equipment")
        StartChoice("From your class", clsOptions, clsPick, { clsPick = it }, clsItems) { i, n -> clsItems = clsItems + (i to n) }
        StartChoice("From your background", bgOptions, bgPick, { bgPick = it }, bgItems) { i, n -> bgItems = bgItems + (i to n) }
        if (!gearDone) Text("Choose which item you get for each group above.", color = Warn, style = MaterialTheme.typography.bodySmall)
        MutedText("This goes in your inventory and purse. Armour you are trained with is put on; change that on the Inventory tab.")

        Button(
            onClick = {
                val c = newCharacter(UUID.randomUUID().toString(), name, race, cls, bg, ab, chosenFeat!!)
                onStart(c.withStartingEquipment(rules, gear, gearPicks) { UUID.randomUUID().toString() }, lvl)
            },
            enabled = ok && gearDone, modifier = Modifier.fillMaxWidth(),
        ) { Text("Continue") }
    }
}

/** One set of starting equipment: option A, B or nothing, and which item you take where the rules name a group. */
@Composable
private fun StartChoice(title: String, options: List<StartOption>, picked: Int, onPick: (Int) -> Unit, items: Map<Int, String>, onItem: (Int, String) -> Unit) {
    if (options.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        options.forEachIndexed { j, o -> ChoiceWithText(picked == j, "Option ${o.label}", o.summary) { onPick(j) } }
        ChoiceWithText(picked == -1, "Nothing", "Your DM gives you something else.") { onPick(-1) }
        options.getOrNull(picked)?.items?.forEachIndexed { i, item ->
            if (item.choices.isNotEmpty()) SelectField("Which ${item.name}?", items[i], item.choices, { it }, { v -> onItem(i, v) },
                Modifier.fillMaxWidth(), isError = items[i] == null)
        }
    }
}

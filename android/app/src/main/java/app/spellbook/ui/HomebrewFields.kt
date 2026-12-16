package app.spellbook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITIES
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.ARMOUR_GROUPS
import app.spellbook.core.BonusLine
import app.spellbook.core.BonusTarget
import app.spellbook.core.BonusType
import app.spellbook.core.Bonuses
import app.spellbook.core.DAMAGE_TYPES
import app.spellbook.core.Feature
import app.spellbook.core.FeatureRoll
import app.spellbook.core.FeatureSave
import app.spellbook.core.Proficiencies
import app.spellbook.core.RESET_LONG
import app.spellbook.core.RESET_SHORT
import app.spellbook.core.RestPrompt
import app.spellbook.core.Rules
import app.spellbook.core.TEST_TOKENS
import app.spellbook.core.WEAPON_GROUPS
import app.spellbook.core.featureProblem
import app.spellbook.core.signed
import app.spellbook.core.testName
import app.spellbook.core.toBonuses
import app.spellbook.core.toLines
import kotlinx.serialization.json.JsonPrimitive

// Inputs shared by the steps of the homebrew builder.

@Composable
fun TextInput(label: String, value: String, onChange: (String) -> Unit, lines: Int = 1, hint: String? = null, isError: Boolean = false) =
    OutlinedTextField(value, onChange, label = { Text(label) }, placeholder = hint?.let { { Text(it, color = Muted) } }, singleLine = lines == 1, minLines = lines,
        isError = isError, modifier = Modifier.fillMaxWidth())

/** A whole number; empty counts as 0. */
@Composable
fun IntField(label: String, value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    var text by remember { mutableStateOf(if (value == 0) "" else "$value") }
    NumberField(label, text, { text = it.take(6); onChange(it.take(6).toIntOrNull() ?: 0) }, modifier)
}

/** Name, − and + for small numbers. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, show: (Int) -> String = { "$it" }) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        SmallButton("−", { onChange(value - 1) }, enabled = value > range.first, color = Ink)
        Text(show(value), Modifier.padding(horizontal = 12.dp), fontWeight = FontWeight.Bold)
        SmallButton("+", { onChange(value + 1) }, enabled = value < range.last, color = Ink)
    }

@Composable
fun SwitchRow(title: String, caption: String?, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (caption != null) MutedText(caption)
        }
        Switch(on, onChange)
    }

/** Buttons to pick any number of things. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipPick(options: List<Pair<T, String>>, selected: Collection<T>, onToggle: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((v, label) in options) ChoiceButton(v in selected, { onToggle(v) }) { Text(label, style = MaterialTheme.typography.labelMedium) }
    }

fun <T> List<T>.flip(x: T): List<T> = if (x in this) this - x else this + x

val ABILITY_OPTIONS = ABILITIES.map { it to ABILITY_NAME.getValue(it) }

/** One line of a list the player made, with edit and remove. */
@Composable
fun EntryRow(title: String, caption: String?, onEdit: (() -> Unit)?, onRemove: () -> Unit) = Panel(onClick = onEdit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (!caption.isNullOrBlank()) Text(caption, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 3)
        }
        if (onEdit != null) TextButton(onEdit) { Text("Edit") }
        TextButton(onRemove) { Text("Remove", color = Danger) }
    }
}

/** Scrolling dialog with Cancel and a confirm button; [problem] is shown and blocks it. */
@Composable
fun FormDialog(title: String, confirm: String, problem: String?, onDismiss: () -> Unit, onConfirm: () -> Unit, content: @Composable () -> Unit) = AlertDialog(
    onDismissRequest = {}, // typed text isn't lost by a tap next to it
    title = { Text(title) },
    text = {
        Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
            if (problem != null) Text(problem, color = Warn, style = MaterialTheme.typography.bodySmall)
        }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    confirmButton = { Button(onConfirm, enabled = problem == null) { Text(confirm) } },
)

// ---- Changes to the numbers on the sheet ----

@Composable
fun BonusEditor(bonuses: Bonuses?, rules: Rules, onChange: (Bonuses?) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val lines = bonuses.toLines()
    for (l in lines) EntryRow(l.text, null, null) { onChange((lines - l).toBonuses()) }
    OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text("Add a change to the sheet") }
    if (adding) {
        var type by remember { mutableStateOf<BonusType?>(null) }
        var which by remember { mutableStateOf<String?>(null) }
        var n by remember { mutableStateOf(1) }
        val options: List<String> = when (type?.target) {
            BonusTarget.ABILITY -> ABILITIES
            BonusTarget.SAVE -> listOf("all") + ABILITIES
            BonusTarget.SKILL -> listOf("all") + rules.skillNames
            BonusTarget.TEST -> TEST_TOKENS
            else -> emptyList()
        }
        fun name(w: String) = when {
            type?.target == BonusTarget.TEST -> testName(w)
            w == "all" -> if (type?.target == BonusTarget.SKILL) "All skills" else "All saving throws"
            else -> ABILITY_NAME[w] ?: w
        }
        val problem = when {
            type == null -> "Choose what it changes."
            options.isNotEmpty() && which == null -> "Choose which one."
            type!!.amount && n == 0 -> "Fill in how much."
            else -> null
        }
        FormDialog("What does it change?", "Add", problem, { adding = false }, {
            onChange((lines + BonusLine(type!!, which ?: "", if (type!!.amount) n else 0)).toBonuses())
            adding = false
        }) {
            SelectField("Change", type, BonusType.entries, { it.label }, {
                type = it
                which = null
                n = when (it) { BonusType.ABILITY_MIN -> 19; BonusType.SPEED -> 10; else -> 1 }
            }, Modifier.fillMaxWidth())
            if (options.isNotEmpty()) SelectField(if (type?.target == BonusTarget.TEST) "On" else "Which", which, options, ::name, { which = it }, Modifier.fillMaxWidth())
            when (type) {
                null, BonusType.ADVANTAGE, BonusType.DISADVANTAGE -> {}
                BonusType.ABILITY_MIN -> Stepper("The score is at least", n, 1..30, { n = it })
                BonusType.SPEED -> Stepper("Feet", n / 5, -12..24, { n = it * 5 }, { signed(it * 5) })
                else -> Stepper("Bonus", n, -10..10, { n = it }, ::signed)
            }
            if (which == "con" && type?.target == BonusTarget.ABILITY) MutedText("Constitution saves change. Your maximum HP doesn't: change that yourself on the Stats tab.")
        }
    }
}

@Composable
fun DamageTypes(title: String, selected: List<String>, onChange: (List<String>) -> Unit) {
    MutedText(title)
    ChipPick(DAMAGE_TYPES.map { it to it }, selected) { onChange(selected.flip(it)) }
}

// ---- Spells ----

/** Chosen spells with a button that opens the searchable list. */
@Composable
fun SpellList(label: String, names: List<String>, rules: Rules, onChange: (List<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (names.isNotEmpty()) Text(names.joinToString(", "))
    OutlinedButton({ open = true }, Modifier.fillMaxWidth()) { Text(if (names.isEmpty()) label else "Change these spells") }
    if (open) {
        var picked by remember { mutableStateOf(names) }
        FormDialog("Choose spells", "Done (${picked.size})", null, { open = false }, { onChange(picked); open = false }) {
            FilteredSpellPicker(rules.spells, picked, { picked = picked.flip(it) })
        }
    }
}

// ---- Abilities (features and traits) ----

/** The abilities of a species, feat, class or subclass. [levels]: each comes at a level ([from] is the first possible one). */
@Composable
fun FeatureList(list: List<Pair<Int, Feature>>, levels: Boolean, from: Int, rules: Rules, onChange: (List<Pair<Int, Feature>>) -> Unit) {
    var editing by remember { mutableStateOf<Int?>(null) } // index, or -1 for a new one
    list.forEachIndexed { i, (l, f) ->
        EntryRow((if (levels) "Level $l: " else "") + f.name, f.shortText(), { editing = i }) { onChange(list.filterIndexed { j, _ -> j != i }) }
    }
    Button({ editing = -1 }, Modifier.fillMaxWidth()) { Text("Add an ability") }
    editing?.let { i ->
        FeatureDialog(list.getOrNull(i) ?: (from to Feature("")), levels, rules, { editing = null }) { new ->
            onChange((if (i < 0) list + new else list.mapIndexed { j, old -> if (j == i) new else old }).sortedBy { it.first })
            editing = null
        }
    }
}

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeatureDialog(start: Pair<Int, Feature>, levels: Boolean, rules: Rules, onDismiss: () -> Unit, onSave: (Pair<Int, Feature>) -> Unit) {
    var level by remember { mutableStateOf(start.first) }
    var f by remember { mutableStateOf(start.second) }
    // Each part is folded away until it is needed
    var rolls by remember { mutableStateOf(f.rolls.isNotEmpty()) }
    var sheet by remember { mutableStateOf(f.bonuses != null) }
    var spells by remember { mutableStateOf(f.spells.isNotEmpty()) }
    var defences by remember { mutableStateOf(f.resist.isNotEmpty() || f.immune.isNotEmpty()) }
    var training by remember { mutableStateOf(f.skills.isNotEmpty() || f.expertise.isNotEmpty() || f.saves.isNotEmpty() || f.proficiencies != null || f.hpPerLevel > 0) }
    FormDialog(if (start.second.name.isEmpty()) "New ability" else "Edit ability", "Save", featureProblem(f), onDismiss, { onSave(level to f.copy(name = f.name.trim())) }) {
        TextInput("Name", f.name, { f = f.copy(name = it) })
        if (levels) Stepper("You get it at level", level, 1..20, { level = it })
        TextInput("What it does", f.text ?: "", { f = f.copy(text = it.ifEmpty { null }) }, lines = 3)
        MutedText("To show it on the Battle tab, start with how you use it:")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((label, t) in listOf("Action" to "As a Magic action, ", "Bonus Action" to "As a Bonus Action, ", "Reaction" to "As a Reaction, "))
                SmallButton(label, { f = f.copy(text = t + (f.text ?: "")) }, color = Ink)
        }

        SwitchRow("Limited uses", "The app counts them and gives them back after a rest.", f.limit != null) { f = f.copy(limit = if (it) RESET_LONG else null, count = null) }
        if (f.limit != null) {
            val fixed = f.count == null || f.count?.content?.toIntOrNull() != null
            SelectField("How many uses", if (fixed) "n" else f.count?.content, listOf("n", "pb") + ABILITIES,
                { when (it) { "n" -> "A fixed number"; "pb" -> "Your Proficiency Bonus"; else -> "Your ${ABILITY_NAME[it]} modifier" } },
                { f = f.copy(count = if (it == "n") JsonPrimitive(1) else JsonPrimitive(it)) }, Modifier.fillMaxWidth())
            if (fixed) Stepper("Uses", f.count?.content?.toIntOrNull() ?: 1, 1..50, { f = f.copy(count = JsonPrimitive(it)) })
            MutedText("They come back after a")
            Segmented(listOf(RESET_LONG to "Long rest", RESET_SHORT to "Short or long rest"), f.limit) { f = f.copy(limit = it) }
        }

        SwitchRow("Dice to roll", "Damage, healing or anything else.", rolls) { rolls = it; if (!it) f = f.copy(rolls = emptyList()) else if (f.rolls.isEmpty()) f = f.copy(rolls = listOf(FeatureRoll(f.name.ifBlank { "Roll" }, mapOf(1 to "1d6")))) }
        if (rolls) RollEditor(f.rolls, if (levels) level else 1) { f = f.copy(rolls = it) }

        SwitchRow("Others make a saving throw", "The app shows the DC: 8 + Proficiency Bonus + your modifier.", f.save != null) { f = f.copy(save = if (it) FeatureSave("dex", "cha") else null) }
        f.save?.let { sv ->
            SelectField("They roll", sv.ability, ABILITIES, { ABILITY_NAME.getValue(it) }, { f = f.copy(save = sv.copy(ability = it)) }, Modifier.fillMaxWidth())
            SelectField("Your modifier in the DC", sv.dc, ABILITIES, { ABILITY_NAME.getValue(it) }, { f = f.copy(save = sv.copy(dc = it)) }, Modifier.fillMaxWidth())
        }

        SwitchRow("Changes numbers on the sheet", "Always on, like +1 to Armor Class or Advantage on a save.", sheet) { sheet = it; if (!it) f = f.copy(bonuses = null) }
        if (sheet) BonusEditor(f.bonuses, rules) { f = f.copy(bonuses = it) }

        SwitchRow("Gives spells", "Always prepared.", spells) { spells = it; if (!it) f = f.copy(spells = emptyList(), spellsFree = null) }
        if (spells) {
            SpellList("Choose spells", f.spells, rules) { f = f.copy(spells = it) }
            MutedText("Cast each of them once without a spell slot?")
            Segmented(listOf(null to "No", "shortRest" to "Once per short rest", "longRest" to "Once per long rest"), f.spellsFree) { f = f.copy(spellsFree = it) }
        }

        SwitchRow("Resistance or Immunity", null, defences) { defences = it; if (!it) f = f.copy(resist = emptyList(), immune = emptyList()) }
        if (defences) {
            DamageTypes("Half damage from", f.resist) { f = f.copy(resist = it) }
            DamageTypes("No damage from", f.immune) { f = f.copy(immune = it) }
        }

        SwitchRow("Training and HP", "Skills, saves, weapons, armour, extra HP.", training) {
            training = it
            if (!it) f = f.copy(skills = emptyList(), expertise = emptyList(), saves = emptyList(), proficiencies = null, hpPerLevel = 0)
        }
        if (training) {
            MutedText("Proficient in these skills")
            ChipPick(rules.skillNames.map { it to it }, f.skills) { f = f.copy(skills = f.skills.flip(it)) }
            MutedText("Expertise in these skills")
            ChipPick(rules.skillNames.map { it to it }, f.expertise) { f = f.copy(expertise = f.expertise.flip(it)) }
            MutedText("Proficient in these saving throws")
            ChipPick(ABILITY_OPTIONS, f.saves) { f = f.copy(saves = f.saves.flip(it)) }
            val p = f.proficiencies ?: Proficiencies()
            fun set(n: Proficiencies) { f = f.copy(proficiencies = n.takeIf { it != Proficiencies() }) }
            MutedText("Trained with")
            ChipPick(WEAPON_OPTIONS, p.weapons) { set(p.copy(weapons = p.weapons.flip(it))) }
            ChipPick(ARMOUR_OPTIONS, p.armor) { set(p.copy(armor = p.armor.flip(it))) }
            Stepper("Extra HP per level", f.hpPerLevel, 0..10, { f = f.copy(hpPerLevel = it) })
        }

        val rp = f.restPrompt.firstOrNull()
        SwitchRow("Remind me after a rest", "For something you do or choose when you finish a rest.", rp != null) { f = f.copy(restPrompt = if (it) listOf(RestPrompt(RESET_LONG, "")) else emptyList()) }
        if (rp != null) {
            Segmented(listOf(RESET_LONG to "Long rest", RESET_SHORT to "Short rest"), rp.rest) { f = f.copy(restPrompt = listOf(rp.copy(rest = it))) }
            TextInput("What to do", rp.text, { f = f.copy(restPrompt = listOf(rp.copy(text = it))) }, lines = 2)
        }
    }
}

val WEAPON_OPTIONS = WEAPON_GROUPS.map { it to it.replaceFirstChar(Char::uppercase) + " weapons" }
val ARMOUR_OPTIONS = ARMOUR_GROUPS.map { it to if (it == "shield") "Shields" else it.replaceFirstChar(Char::uppercase) + " armour" }

/** The dice of an ability. [level]: where the first dice start. */
@Composable
private fun RollEditor(rolls: List<FeatureRoll>, level: Int, onChange: (List<FeatureRoll>) -> Unit) {
    rolls.forEachIndexed { i, r ->
        fun set(n: FeatureRoll) = onChange(rolls.mapIndexed { j, x -> if (j == i) n else x })
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput("Name of the roll", r.label, { set(r.copy(label = it)) })
                // Kept as a list while typing, so rows don't jump when a level is changed
                val rows = r.dice.entries.sortedBy { it.key }.map { it.key to it.value }
                fun setRows(n: List<Pair<Int, String>>) = set(r.copy(dice = n.toMap()))
                rows.forEachIndexed { k, (l, dice) ->
                    if (k > 0) Stepper("From level", l, (rows[k - 1].first + 1)..(rows.getOrNull(k + 1)?.first?.minus(1) ?: 20), { v -> setRows(rows.mapIndexed { m, x -> if (m == k) v to x.second else x }) })
                    TextInput(if (k == 0) "Dice" else "Dice from level $l", dice, { v -> setRows(rows.mapIndexed { m, x -> if (m == k) x.first to v else x }) }, hint = "2d6")
                }
                val last = rows.lastOrNull()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (maxOf(last?.first ?: 0, level) < 20) SmallButton("More dice at a higher level", { setRows(rows + (maxOf(last?.first ?: 0, level) + 1 to (last?.second ?: "1d6"))) }, color = Ink)
                    if (rows.size > 1) SmallButton("Remove last", { setRows(rows.dropLast(1)) }, color = Muted)
                }
                SelectField("Add to it", r.add ?: "", listOf("", "pb", "level") + ABILITIES,
                    { when (it) { "" -> "Nothing"; "pb" -> "Proficiency Bonus"; "level" -> "Your level"; else -> "${ABILITY_NAME[it]} modifier" } }, { set(r.copy(add = it.ifEmpty { null })) }, Modifier.fillMaxWidth())
                Segmented(listOf(false to "Damage or other", true to "Healing"), r.heal) { set(r.copy(heal = it, type = "")) }
                if (!r.heal) SelectField("Damage type", r.type, listOf("") + DAMAGE_TYPES, { it.ifEmpty { "None" } }, { set(r.copy(type = it)) }, Modifier.fillMaxWidth())
                SmallButton("Remove this roll", { onChange(rolls.filterIndexed { j, _ -> j != i }) }, color = Danger)
            }
        }
    }
    OutlinedButton({ onChange(rolls + FeatureRoll("Roll ${rolls.size + 1}", mapOf(1 to "1d6"))) }, Modifier.fillMaxWidth()) { Text("Add another roll") }
}

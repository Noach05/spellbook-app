package app.spellbook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import app.spellbook.core.Character
import app.spellbook.core.ComponentCheck
import app.spellbook.core.Dice
import app.spellbook.core.Equipment
import app.spellbook.core.Item
import app.spellbook.core.ItemCharges
import app.spellbook.core.RESET_LONG
import app.spellbook.core.RESET_NONE
import app.spellbook.core.RESET_SHORT
import app.spellbook.core.SheetInfo
import app.spellbook.core.asItem
import app.spellbook.core.chargeRolls
import app.spellbook.core.chargesInfo
import app.spellbook.core.chargesLeft
import app.spellbook.core.chargesOf
import app.spellbook.core.fmtNum
import app.spellbook.core.isFocus
import app.spellbook.core.label
import app.spellbook.core.patchItem
import app.spellbook.core.pay
import app.spellbook.core.spendCharges
import app.spellbook.core.totalGp
import app.spellbook.core.worth
import java.util.UUID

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

/** Charges of an item with Use and Undo. Nothing for an item without any. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChargeRow(s: SheetInfo, i: Item, onSave: (Character) -> Unit) {
    val ch = s.rules.chargesOf(i) ?: return
    val left = s.rules.chargesLeft(i)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (ch.max <= 10) repeat(ch.max) { x -> Dot(x < left) }
        Text(" $left / ${ch.max} ${if (ch.max == 1) "use" else "charges"} ", style = MaterialTheme.typography.bodyMedium)
        SmallButton(if (left == 0) "Used up" else "Use", { onSave(s.char.spendCharges(s.rules, i.id)) }, enabled = left > 0)
        SmallButton("Undo", { onSave(s.char.spendCharges(s.rules, i.id, -1)) }, enabled = left < ch.max, color = Ink)
    }
    Text(ch.resetText, style = MaterialTheme.typography.labelSmall, color = Muted)
}

/** After a rest: items that regain a rolled number of charges. */
@Composable
fun ChargeRolls(s: SheetInfo, rest: String, onSave: (Character) -> Unit) {
    val roller = LocalRoller.current
    // What was open when the dialog came up; an item that has been rolled for keeps its result on screen
    val items = remember { s.char.chargeRolls(s.rules, rest).map { (i, d) -> Triple(i.id, i.name, d) } }
    var done by remember { mutableStateOf(mapOf<String, Int>()) }
    for ((id, name, dice) in items) Panel {
        var own by remember(id) { mutableStateOf("") }
        Text(name, fontWeight = FontWeight.SemiBold)
        fun give(n: Int) { onSave(s.char.spendCharges(s.rules, id, -n)); done = done + (id to n) }
        val n = done[id]
        if (n != null) MutedText("$n regained: ${s.char.inventory.find { it.id == id }?.let(s.rules::chargesLeft) ?: 0} left now.")
        else {
            MutedText("Regains $dice charges.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallButton("Roll $dice", { val r = Dice.roll(name, Dice.parse(dice)); roller.show(r); give(maxOf(0, r.total)) })
                NumberField("My roll", own, { own = it.take(3) }, Modifier.width(110.dp))
                SmallButton("Add", { give(own.toInt()) }, enabled = (own.toIntOrNull() ?: -1) >= 0, color = Ink)
            }
        }
    }
}

/** Details of a carried item: what it does, its charges, its worth and whether it is a spellcasting focus. */
@Composable
fun ItemDialog(s: SheetInfo, item: Item, onSave: (Character) -> Unit, onDismiss: () -> Unit) {
    val ref = s.rules.item(item)
    val known = s.rules.chargesOf(item)
    var max by remember { mutableStateOf(known?.max?.toString() ?: "") }
    var reset by remember { mutableStateOf(known?.reset ?: RESET_LONG) }
    var regain by remember { mutableStateOf(known?.regain ?: "") }
    var worth by remember { mutableStateOf(s.rules.worth(item)?.let(::fmtNum) ?: "") }
    var focus by remember { mutableStateOf(s.rules.isFocus(item)) }
    var editing by remember { mutableStateOf(false) }
    val badDice = regain.isNotBlank() && !Regex("\\d+|\\d*d\\d+(\\s*[+-]\\s*\\d+)?").matches(regain.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val gives = ref?.effectLines() ?: emptyList()
                if (gives.isNotEmpty()) {
                    Text("Counted by the app: ${gives.joinToString(" · ")}", fontWeight = FontWeight.SemiBold)
                    if (!item.equipped) Text("Not equipped: this doesn't count now.", color = Warn, style = MaterialTheme.typography.bodySmall)
                    else if (ref?.attunement == true && !item.attuned) Text("Not attuned: this doesn't count now.", color = Warn, style = MaterialTheme.typography.bodySmall)
                }
                ref?.text?.replace("**", "")?.ifBlank { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (!editing) {
                    ChargeRow(s, item, onSave)
                    SmallButton("Change charges, worth or focus", { editing = true }, color = Ink)
                } else {
                    Section("Charges")
                    MutedText("Leave the number empty for an item without charges.")
                    NumberField("Charges or uses", max, { max = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth())
                    if ((max.toIntOrNull() ?: 0) > 0) {
                        Segmented(listOf(RESET_LONG to "Long rest (dawn)", RESET_SHORT to "Short rest", RESET_NONE to "Never"), reset) { reset = it }
                        if (reset != RESET_NONE) {
                            androidx.compose.material3.OutlinedTextField(regain, { regain = it.take(12) }, label = { Text("Comes back (empty = all)") },
                                placeholder = { Text("1d6+1") }, singleLine = true, isError = badDice, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Section("Worth and use")
                    NumberField("Worth of one (gp)", worth, { worth = it.filter { c -> c.isDigit() || c == '.' } }, Modifier.fillMaxWidth(), decimal = true)
                    MutedText("Used to see if it will do as a spell component with a price.")
                    Row(Modifier.fillMaxWidth().clickable { focus = !focus }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Works as a spellcasting focus", Modifier.weight(1f))
                        Switch(focus, { focus = it })
                    }
                }
            }
        },
        dismissButton = { if (editing) TextButton({ editing = false }) { Text("Cancel") } },
        confirmButton = {
            if (!editing) Button(onDismiss) { Text("Close") }
            else Button({
                val n = max.toIntOrNull() ?: 0
                val typed = ItemCharges(n, reset, regain.trim().ifEmpty { null }.takeIf { reset != RESET_NONE })
                val own = ref?.chargesInfo()
                onSave(s.char.patchItem(item.id) { i -> i.copy(
                    // The same as the rules: keep following those
                    charges = if (n == 0 && own == null || typed == own) null else typed,
                    chargesUsed = i.chargesUsed.coerceIn(0, n),
                    value = worth.toDoubleOrNull()?.takeIf { it != ref?.costGp },
                    focus = focus && !s.rules.isFocus(i.copy(focus = false)),
                ) })
                onDismiss()
            }, enabled = !badDice) { Text("Save") }
        },
    )
}

/** Components of the spell about to be cast: what is used, and ways to get what is missing. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComponentsPanel(s: SheetInfo, check: ComponentCheck, targets: Int, onTargets: (Int) -> Unit, picked: Map<Int, String>, onPick: (Int, String?) -> Unit, onSave: (Character) -> Unit) = Panel {
    val c = s.char
    Text("Material components", fontWeight = FontWeight.SemiBold)
    if (check.priced.isEmpty()) {
        if (check.focus != null) MutedText("Uses your ${check.focus}.")
        else {
            Text("You need a Component Pouch or a spellcasting focus in your inventory.", color = Danger, style = MaterialTheme.typography.bodyMedium)
            val pouch = s.rules.item("Component Pouch")
            val price = pouch?.costGp ?: 25.0
            fun add(ch: Character) = onSave(ch.copy(inventory = ch.inventory + Item(UUID.randomUUID().toString(), "Component Pouch", weight = pouch?.weight ?: 2.0)))
            Gap(4)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val paid = pay(c.currency, Math.round(price * 100).toInt())
                SmallButton("Buy a pouch for ${fmtNum(price)} gp", { add(c.copy(currency = paid!!)) }, enabled = paid != null)
                SmallButton("I already have one", { add(c) }, color = Ink)
            }
            MutedText("Something else that is a focus? Open it on the Items tab and switch on \"Works as a spellcasting focus\".")
        }
    }
    if (check.priced.any { it.material.perTarget }) SelectField("Number of targets", targets, (1..12).toList(), { "$it" }, onTargets, Modifier.fillMaxWidth())
    check.priced.forEachIndexed { index, (m, use) ->
        Gap(4)
        if (use != null) {
            val names = use.entries.joinToString { (id, n) -> (if (n > 1) "$n × " else "") + (c.inventory.find { it.id == id }?.name ?: "?") }
            Text(names, style = MaterialTheme.typography.bodyMedium)
            if (m.consumed) Text("Used up by casting this spell.", color = Warn, style = MaterialTheme.typography.bodySmall)
            else MutedText("You keep it.")
            if (picked[index] != null) SmallButton("Choose again", { onPick(index, null) }, color = Ink)
        } else {
            Text("Missing: ${m.label}${if (m.perTarget && targets > 1) " for each target" else ""}", color = Danger, style = MaterialTheme.typography.bodyMedium)
            val total = m.totalGp(targets)
            val paid = pay(c.currency, Math.round(total * 100).toInt())
            fun add(ch: Character) = onSave(ch.copy(inventory = ch.inventory + m.asItem(UUID.randomUUID().toString(), targets)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallButton("Buy for ${fmtNum(total)} gp", { add(c.copy(currency = paid!!)) }, enabled = paid != null)
                SmallButton("I already have it", { add(c) }, color = Ink)
            }
            val others = c.inventory.filter { i -> (s.rules.worth(i) ?: Double.MAX_VALUE) >= m.gp && !i.equipped }
            if (!m.sum && others.isNotEmpty()) SelectField("Or use something else", null as Item?, others, { it.name }, { onPick(index, it.id) }, Modifier.fillMaxWidth())
        }
    }
    if (!check.ok) MutedText("Your DM doesn't use this rule? Turn off \"Material components\" in Settings.")
}

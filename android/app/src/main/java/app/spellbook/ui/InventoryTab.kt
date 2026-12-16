package app.spellbook.ui

import app.spellbook.core.effectLines
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import app.spellbook.core.Character
import app.spellbook.core.Coin
import app.spellbook.core.Equipment
import app.spellbook.core.MAX_ATTUNED
import app.spellbook.core.SheetInfo
import app.spellbook.core.attune
import app.spellbook.core.equip
import app.spellbook.core.Wallet
import app.spellbook.core.addItem
import app.spellbook.core.carryCapacityLb
import app.spellbook.core.coinWeightLb
import app.spellbook.core.consolidate
import app.spellbook.core.convert
import app.spellbook.core.fmtGp
import app.spellbook.core.fmtNum
import app.spellbook.core.gain
import app.spellbook.core.patchItem
import app.spellbook.core.pay
import app.spellbook.core.removeItem
import app.spellbook.core.shownWallet
import app.spellbook.core.totalCp
import app.spellbook.core.totalWeightLb
import java.util.Locale
import java.util.UUID
import androidx.compose.foundation.clickable

private enum class CoinDialog(val title: String) { GAIN("Gain coins"), PAY("Pay"), CONVERT("Convert coins") }

/** Items tab: currency (gain, pay with change, convert, tidy), carried items with weight, equipping and attunement. */
@Composable
fun InventoryTab(s: SheetInfo, onSave: (Character) -> Unit) {
    val char = s.char
    val premade = s.rules.items
    var warnEquip by remember { mutableStateOf<Pair<app.spellbook.core.Item, Equipment>?>(null) }
    val wallet = char.currency
    val items = char.inventory
    var dlg by remember { mutableStateOf<CoinDialog?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    items.find { it.id == open }?.let { ItemDialog(s, it, onSave) { open = null } }
    val cap = carryCapacityLb(s.ability("str"))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section("Currency", fmtGp(totalCp(wallet)))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in Coin.entries) Surface(Modifier.weight(1f), shape = RoundedCornerShape(8.dp), color = Paper, border = BorderStroke(1.dp, Line)) {
                Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(k.key.uppercase(), style = MaterialTheme.typography.labelSmall, color = Muted)
                    Text("${wallet[k]}", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in CoinDialog.entries) OutlinedButton({ dlg = d }, Modifier.weight(1f), contentPadding = ButtonDefaults.TextButtonContentPadding) {
                Text(d.name.lowercase().replaceFirstChar { it.uppercase() })
            }
            OutlinedButton({ onSave(char.copy(currency = consolidate(wallet))) }, Modifier.weight(1f),
                contentPadding = ButtonDefaults.TextButtonContentPadding,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink)) { Text("Tidy") }
        }
        MutedText("Pay spends small coins first and gives change. Tidy converts everything into the fewest coins (no electrum).")

        AttunedItems(s, onSave)

        Section("Inventory", "${String.format(Locale.US, "%.1f", char.totalWeightLb())} / $cap lb")
        MutedText(if (items.isEmpty()) "Nothing carried yet." else "Tap an item for its details and charges.")
        for (i in items) Panel {
            val ref = s.rules.item(i)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(i.equipped, { on ->
                    // Warn before equipping a weapon or armour you aren't trained with
                    if (on && ref != null && !s.proficientWith(ref)) warnEquip = i to ref
                    else onSave(char.equip(s, i.id, on))
                })
                Column(Modifier.weight(1f).clickable { open = i.id }) {
                    Text(i.name, fontFamily = Heading, fontWeight = FontWeight.Bold)
                    val info = listOfNotNull(ref?.category, ref?.damage, ref?.ac?.let { "AC $it" }, ref?.properties?.takeIf { it.isNotBlank() },
                        if (i.weight > 0) "${fmtNum(i.weight)} lb each" else null, i.value?.let { "worth ${fmtNum(it)} gp" })
                    if (info.isNotEmpty()) Text(info.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = Muted)
                    ChargeRow(s, i, onSave)
                    if (ref != null && !s.proficientWith(ref)) Text("Not proficient", style = MaterialTheme.typography.labelSmall, color = Danger)
                    if (ref?.attunement == true) Row(verticalAlignment = Alignment.CenterVertically) {
                        val full = s.attunedCount >= MAX_ATTUNED && !i.attuned
                        SmallButton(if (i.attuned) "Attuned · end" else if (full) "Attune (3 already)" else "Attune", {
                            char.attune(i.id, !i.attuned)?.let(onSave)
                        }, enabled = !full, color = if (i.attuned) Red else Ink)
                        if (!i.attuned && ref.effectLines().isNotEmpty()) Text("  bonus only when attuned", style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }
                SmallButton("−", { onSave(char.patchItem(i.id) { it.copy(qty = maxOf(1, it.qty - 1)) }) })
                Text("${i.qty}", Modifier.width(28.dp), textAlign = TextAlign.Center)
                SmallButton("+", { onSave(char.patchItem(i.id) { it.copy(qty = it.qty + 1) }) })
                TextButton({ onSave(char.removeItem(i.id)) }) { Text("×", color = Danger) }
            }
        }
        Button({ addOpen = true }, Modifier.fillMaxWidth()) { Text("Add item") }
        MutedText("Tick the box for equipped items (armour sets your AC; magic item bonuses count when equipped and attuned). Weight includes ${String.format(Locale.US, "%.1f", coinWeightLb(wallet))} lb of coins. Capacity is 15 × Strength.")
    }

    dlg?.let { d -> CoinDialogView(d, char, { dlg = null }) { onSave(char.copy(currency = it)); dlg = null } }
    warnEquip?.let { (i, e) ->
        val armour = e.armorType != null
        AlertDialog(
            onDismissRequest = { warnEquip = null },
            title = { Text("Not proficient with ${e.name}") },
            text = {
                MutedText(
                    if (armour) "Without training in ${e.armorType} armour you have Disadvantage on every D20 Test that uses Strength or Dexterity, and you can't cast spells."
                    else "You don't add your Proficiency Bonus to attack rolls with this weapon (${e.weaponType} weapon)."
                )
            },
            dismissButton = { TextButton({ warnEquip = null }) { Text("Cancel") } },
            confirmButton = { Button({ onSave(char.equip(s, i.id, true)); warnEquip = null }) { Text("Equip anyway") } },
        )
    }
    if (addOpen) AddItemDialog(premade, wallet, { addOpen = false }) { name, qty, wt, paid ->
        val c = char.addItem(UUID.randomUUID().toString(), name, qty, wt)
        onSave(if (paid != null) c.copy(currency = paid) else c)
        addOpen = false
    }
}

@Composable
private fun CoinDialogView(d: CoinDialog, char: Character, onDismiss: () -> Unit, onApply: (app.spellbook.core.Wallet) -> Unit) {
    val wallet = char.currency
    var amt by remember { mutableStateOf("") }
    var coin by remember { mutableStateOf(Coin.GP) }
    var to by remember { mutableStateOf(Coin.SP) }
    val n = maxOf(0, amt.toIntOrNull() ?: 0)
    val next = when (d) {
        CoinDialog.GAIN -> gain(wallet, n, coin)
        CoinDialog.PAY -> pay(wallet, n * coin.cp)
        CoinDialog.CONVERT -> convert(wallet, coin, to, n)
    }
    val coinText: (Coin) -> String = { "${it.label} (${it.key})" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(d.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(if (d == CoinDialog.CONVERT) "How many coins to convert" else "Amount", amt, { amt = it }, Modifier.fillMaxWidth())
                SelectField(if (d == CoinDialog.CONVERT) "From" else "Coin", coin, Coin.entries, coinText, { coin = it }, Modifier.fillMaxWidth())
                if (d == CoinDialog.CONVERT) SelectField("To", to, Coin.entries, coinText, { to = it }, Modifier.fillMaxWidth())
                if (n > 0) {
                    if (next != null) MutedText("You will have: ${shownWallet(next)}")
                    else Text(
                        if (d == CoinDialog.CONVERT) "Not possible: you need enough coins, and the result must be at least one whole coin." else "Not enough money.",
                        color = Danger, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button({ next?.let(onApply) }, enabled = next != null && n > 0) { Text("Confirm") } },
    )
}

@Composable
/** Search the premade PHB items (fills name and weight, can pay the price) or type a custom item. */
private fun AddItemDialog(premade: List<Equipment>, wallet: Wallet, onDismiss: () -> Unit, onAdd: (String, Int, Double, Wallet?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var wt by remember { mutableStateOf("") }
    var payIt by remember { mutableStateOf(false) }
    val picked = premade.find { it.name.equals(name.trim(), ignoreCase = true) }
    val n = maxOf(1, qty.toIntOrNull() ?: 1)
    val priceCp = picked?.costGp?.let { Math.round(it * 100 * n).toInt() }
    val afterPay = priceCp?.let { pay(wallet, it) }
    val matches = if (name.isBlank() || picked != null) emptyList()
        else premade.filter { it.name.contains(name.trim(), ignoreCase = true) }.take(8)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add item") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it; payIt = false }, label = { Text("Name (type to search the PHB list)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                for (e in matches) Panel(onClick = { name = e.name; wt = fmtNum(e.weight) }) {
                    Text(e.name, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(e.category, e.cost.ifBlank { null }, e.damage, e.ac?.let { "AC $it" }, "${fmtNum(e.weight)} lb", if (e.attunement) "attunement" else null).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall, color = Muted)
                }
                if (name.isNotBlank() && premade.isNotEmpty() && matches.isEmpty() && picked == null) MutedText("No premade item with that name: it will be added as a custom item.")
                picked?.let { e ->
                    Text(listOfNotNull(e.category, e.damage, e.ac?.let { "AC $it" }, e.properties?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                    if (e.text.isNotBlank()) Text(e.text, style = MaterialTheme.typography.bodySmall, maxLines = 6)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Quantity", qty, { qty = it }, Modifier.weight(1f))
                    NumberField("Weight each (lb)", wt, { wt = it }, Modifier.weight(1f), decimal = true)
                }
                if (priceCp != null && priceCp > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(payIt && afterPay != null, { payIt = it }, enabled = afterPay != null)
                    Text(if (afterPay != null) "Pay ${fmtGp(priceCp)} from your purse" else "Costs ${fmtGp(priceCp)}: not enough money",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button({ onAdd(name.trim(), n, wt.toDoubleOrNull() ?: 0.0, if (payIt) afterPay else null) }, enabled = name.isNotBlank()) { Text("Add") }
        },
    )
}

package app.spellbook.ui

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

private enum class CoinDialog(val title: String) { GAIN("Gain coins"), PAY("Pay"), CONVERT("Convert coins") }

/** Items tab: currency (gain, pay with change, convert, tidy) and carried items with weight. */
@Composable
fun InventoryTab(char: Character, onSave: (Character) -> Unit) {
    val wallet = char.currency
    val items = char.inventory
    var dlg by remember { mutableStateOf<CoinDialog?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    val cap = carryCapacityLb(char.ability("str"))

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
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Tidy") }
        }
        MutedText("Pay spends small coins first and gives change. Tidy converts everything into the fewest coins (no electrum).")

        Section("Inventory", "${String.format(Locale.US, "%.1f", char.totalWeightLb())} / $cap lb")
        if (items.isEmpty()) MutedText("Nothing carried yet.")
        for (i in items) Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(i.equipped, { on -> onSave(char.patchItem(i.id) { it.copy(equipped = on) }) })
                Column(Modifier.weight(1f)) {
                    Text(i.name)
                    if (i.weight > 0) Text("${fmtNum(i.weight)} lb each", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
                SmallButton("−", { onSave(char.patchItem(i.id) { it.copy(qty = maxOf(1, it.qty - 1)) }) })
                Text("${i.qty}", Modifier.width(28.dp), textAlign = TextAlign.Center)
                SmallButton("+", { onSave(char.patchItem(i.id) { it.copy(qty = it.qty + 1) }) })
                TextButton({ onSave(char.removeItem(i.id)) }) { Text("×", color = Danger) }
            }
        }
        Button({ addOpen = true }, Modifier.fillMaxWidth()) { Text("Add item") }
        MutedText("Tick the box for equipped items. Weight includes ${String.format(Locale.US, "%.1f", coinWeightLb(wallet))} lb of coins. Capacity is 15 × Strength.")
    }

    dlg?.let { d -> CoinDialogView(d, char, { dlg = null }) { onSave(char.copy(currency = it)); dlg = null } }
    if (addOpen) AddItemDialog({ addOpen = false }) { name, qty, wt -> onSave(char.addItem(UUID.randomUUID().toString(), name, qty, wt)); addOpen = false }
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
private fun AddItemDialog(onDismiss: () -> Unit, onAdd: (String, Int, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var wt by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Quantity", qty, { qty = it }, Modifier.weight(1f))
                    NumberField("Weight each (lb)", wt, { wt = it }, Modifier.weight(1f), decimal = true)
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button({ onAdd(name, maxOf(1, qty.toIntOrNull() ?: 1), wt.toDoubleOrNull() ?: 0.0) }, enabled = name.isNotBlank()) { Text("Add") }
        },
    )
}

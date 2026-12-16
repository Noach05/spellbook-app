package app.spellbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.Character
import app.spellbook.core.Economy
import app.spellbook.core.Item
import app.spellbook.core.MAX_ATTUNED
import app.spellbook.core.SheetFeature
import app.spellbook.core.SheetInfo
import app.spellbook.core.Spell
import app.spellbook.core.attune
import app.spellbook.core.baseName
import app.spellbook.core.hitDiceLeft
import app.spellbook.core.restoreUse
import app.spellbook.core.featureEconomy
import app.spellbook.core.spendUse
import app.spellbook.core.useAction
import app.spellbook.core.useBonus

/** The feature has uses to track or dice to roll. */
val SheetFeature.hasControls: Boolean get() = limit != null || pool != null || rolls.isNotEmpty() || save != null || drawback != null

/**
 * Uses and dice of a feature, on the Abilities and Battle tabs. Channel Divinity options share one pool of uses.
 * [showUses] false leaves out the counter and Undo, for a list that shows them once above it.
 * [onUse] replaces the Use button's action (Battle tab: also marks the action; Divine Intervention: pick a spell).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeatureControls(s: SheetInfo, f: SheetFeature, onSave: (Character) -> Unit, available: Boolean = true, showUses: Boolean = true, onUse: (() -> Unit)? = null) {
    val roller = LocalRoller.current
    val limited = f.limit != null || f.pool != null
    val left = s.usesLeft(f)
    var rolledOne by remember { mutableStateOf(false) }
    Gap(4)
    if (limited && showUses && (f.max > 1 || f.pool != null)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(f.max) { x -> Dot(x < left) } }
            Text("  $left / ${f.max}${f.pool?.let { " $it" } ?: ""}", style = MaterialTheme.typography.bodyMedium)
        }
        Gap(4)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (limited) {
            val label = if (left <= 0) "Used up" else if (f.hitDie) "Use a Hit Die (${s.hitDiceLeft} left)" else if (f.action == "divineIntervention") "Choose a spell" else "Use"
            SmallButton(label, onUse ?: { onSave(s.char.spendUse(f)) }, enabled = s.canUse(f) && available)
            if (showUses) SmallButton("Undo", { onSave(s.char.spendUse(f, -1)) }, enabled = left < f.max, color = Ink)
            // Keeper of Souls: a high slot brings a use back
            if (f.restoreSlot > 0 && left < f.max) for (l in f.restoreSlot..s.slots.size) if (s.left(l - 1) > 0)
                SmallButton("Back for a level $l slot", { onSave(s.char.restoreUse(s, f, l)) }, color = Ink)
        } else if (onUse != null) SmallButton("Use", onUse, enabled = available)
        for (r in f.rolls) {
            val always = r.heal && s.ownFeatures.any { it.maxHealing == "always" }
            val d = s.rollExpr(r)
            if (!s.rollReady(r)) continue // not gained yet (Sear Undead before level 5)
            val title = "${f.baseName}: ${r.label}${if (r.type.isNotEmpty()) " (${r.type})" else ""}"
            val shown = if (always) d.maximised() else d
            SmallButton("${r.label} $shown", { roller.damage(title, shown) }, color = Ink)
            if (r.heal && !always && s.maxHealAtZero && f.pool != null)
                SmallButton("${r.label} at 0 HP: ${d.maximised()}", { roller.damage(title, d.maximised()) }, color = Ink)
        }
    }
    if (f.drawback != null) {
        SmallButton(f.drawback!!.trigger ?: "I rolled a natural 1", { rolledOne = true }, color = Ink)
        if (rolledOne) AlertDialog(
            onDismissRequest = { rolledOne = false },
            title = { Text(if (f.drawback!!.trigger == null) "Natural 1" else f.name) },
            text = { DrawbackSave(s, f, onSave) },
            confirmButton = { Button({ rolledOne = false }) { Text("Close") } },
        )
    }
    f.save?.let { MutedText("${ABILITY_NAME[it.ability]} save, DC ${s.featureDc(it)}.") }
    val saves = f.rolls.filter { s.rollReady(it) }.mapNotNull { it.save }.distinct()
    for (k in saves) MutedText("${ABILITY_NAME[k]} save, DC ${s.saveDc}.")
    if (f.limit != null) MutedText(
        if (f.shortRestRegain > 0) "A short rest gives ${f.shortRestRegain} back, a long rest all."
        else "Resets on a ${f.limit} rest${if (f.limit == "short") " or long rest" else ""}.",
    )
}

/**
 * What a shared feature (Channel Divinity) can be spent on: every option this character has, with its text, use and dice.
 * [inBattle] also marks the action or Bonus Action the option takes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PoolDialog(s: SheetInfo, pool: SheetFeature, inBattle: Boolean, onSave: (Character) -> Unit, onDismiss: () -> Unit) {
    val left = s.usesLeft(pool)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pool.name) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(pool.max) { x -> Dot(x < left) }
                    Text("  $left / ${pool.max} uses left", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    SmallButton("Undo", { onSave(s.char.spendUse(pool, -1)) }, enabled = left < pool.max, color = Ink)
                }
                for (o in s.poolOptions(pool)) Panel {
                    val economy = featureEconomy(o.text)
                    Text(o.name, fontFamily = Heading, fontWeight = FontWeight.Bold)
                    Text(o.src, style = MaterialTheme.typography.labelSmall, color = Muted)
                    o.text?.let { Text(it.replace("**", ""), style = MaterialTheme.typography.bodySmall, color = Muted) }
                    if (inBattle && (economy == Economy.ACTION && !s.canAction || economy == Economy.BONUS && !s.canBonus))
                        Text("Your ${if (economy == Economy.ACTION) "action" else "Bonus Action"} is already used this turn.", color = Warn, style = MaterialTheme.typography.bodySmall)
                    FeatureControls(s, o, onSave, showUses = false) {
                        val c = s.char.spendUse(o)
                        // A Reaction is left to the player: Guided Strike only takes one when it helps somebody else
                        onSave(if (!inBattle) c else when (economy) {
                            Economy.ACTION -> if (s.canAction) c.useAction() else c
                            Economy.BONUS -> c.useBonus()
                            else -> c
                        })
                    }
                }
            }
        },
        confirmButton = { Button(onDismiss) { Text("Close") } },
    )
}

/** Divine Intervention: any spell of your class up to level 5 that isn't cast as a Reaction. */
@Composable
fun InterventionDialog(s: SheetInfo, onDismiss: () -> Unit, onPick: (Spell) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Divine Intervention") },
    text = {
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            MutedText("Pick a spell to see it and cast it without a slot.")
            FilteredSpellPicker(s.interventionSpells, emptyList(), { n -> s.spell(n)?.let(onPick) })
        }
    },
    confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
)

/** The three attunement slots and what is in them. Tap an empty one to attune, a filled one for details. */
@Composable
fun AttunedItems(s: SheetInfo, onSave: (Character) -> Unit) {
    val c = s.char
    val attuned = c.inventory.filter { it.attuned }
    var picking by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Item?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Section("Attuned items", "${attuned.size} / $MAX_ATTUNED")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (j in 0 until MAX_ATTUNED) {
                val i = attuned.getOrNull(j)
                val ref = i?.let { s.rules.item(it) }
                FramedBox(Modifier.weight(1f).height(116.dp), strong = i != null, onClick = { if (i == null) picking = true else open = i },
                    padding = 10.dp, horizontalAlignment = Alignment.CenterHorizontally) {
                    Dot(i != null)
                    Text(i?.name ?: "Empty", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                        color = if (i == null) Muted else Ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (i != null && !i.equipped) Text("not equipped", style = MaterialTheme.typography.labelSmall, color = Warn)
                    else ref?.rarity?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1) }
                }
            }
        }
    }
    open?.let { i ->
        val ref = s.rules.item(i)
        val gives = if (ref == null) emptyList() else listOfNotNull(
            if (ref.acBonus != 0) "+${ref.acBonus} AC" else null,
            if (ref.saveBonus != 0) "+${ref.saveBonus} saves" else null,
            if (ref.resist.isNotEmpty()) "resist ${ref.resist.joinToString()}" else null,
            if (ref.immune.isNotEmpty()) "immune ${ref.immune.joinToString()}" else null,
            if (ref.vulnerable.isNotEmpty()) "vulnerable ${ref.vulnerable.joinToString()}" else null,
        )
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(i.name) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!i.equipped) Text("Not equipped: its bonuses don't count now.", color = Warn, style = MaterialTheme.typography.bodySmall)
                    if (gives.isNotEmpty()) Text("Counted by the app: ${gives.joinToString(" · ")}", fontWeight = FontWeight.SemiBold)
                    MutedText(ref?.text?.replace("**", "")?.ifBlank { null } ?: "No description in the rules data.")
                }
            },
            dismissButton = { TextButton({ c.attune(i.id, false)?.let(onSave); open = null }) { Text("End attunement", color = Danger) } },
            confirmButton = { Button({ open = null }) { Text("Close") } },
        )
    }
    if (picking) {
        fun needs(i: Item) = s.rules.item(i)?.attunement == true
        val free = c.inventory.filter { !it.attuned }.sortedByDescending(::needs)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Attune to an item") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MutedText(if (free.isEmpty()) "Nothing else in your inventory. Add the item first." else "Takes a short rest with the item. Items marked * need attunement.")
                    for (i in free) ChoiceButton(false, i.name + (if (needs(i)) " *" else ""), { c.attune(i.id, true)?.let(onSave); picking = false })
                }
            },
            confirmButton = { TextButton({ picking = false }) { Text("Cancel") } },
        )
    }
}

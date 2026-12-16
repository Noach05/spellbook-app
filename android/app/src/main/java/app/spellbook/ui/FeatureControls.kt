package app.spellbook.ui

import androidx.compose.foundation.layout.Box
import app.spellbook.core.toggle
import app.spellbook.core.usePoolOption
import app.spellbook.core.useFeature
import app.spellbook.core.unit
import app.spellbook.core.slotToPoints
import app.spellbook.core.slotCosts
import app.spellbook.core.setPicks
import app.spellbook.core.restoreWithPool
import app.spellbook.core.restorePool
import app.spellbook.core.pointsToSlot
import app.spellbook.core.limited
import app.spellbook.core.heal
import app.spellbook.core.gainTempHp
import app.spellbook.core.endEffect
import app.spellbook.core.doesSomething
import app.spellbook.core.costText
import app.spellbook.core.Dice
import app.spellbook.core.effectLines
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
import app.spellbook.core.SheetFeature
import app.spellbook.core.SheetInfo
import app.spellbook.core.Spell
import app.spellbook.core.attune
import app.spellbook.core.baseName
import app.spellbook.core.hitDiceLeft
import app.spellbook.core.restoreUse
import app.spellbook.core.featureEconomy
import app.spellbook.core.spendUse

/** The feature opens a dialog instead of being used right away: Channel Divinity, Font of Magic. */
fun SheetInfo.opensPool(f: SheetFeature): Boolean = f.action == "fontOfMagic" || poolOptions(f).isNotEmpty()

/** How much is left: dots, or only the number when there are many. */
@Composable
fun UsesLeft(left: Int, max: Int, unit: String? = null) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (max <= 8) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(maxOf(left, max)) { x -> Dot(x < left) } }; Text("  ") }
    Text("$left / $max${unit?.let { " $it" } ?: ""}", style = MaterialTheme.typography.bodyMedium)
}

/**
 * Uses and dice of a feature, on the Abilities and Battle tabs. Channel Divinity options share one pool of uses.
 * [showUses] false leaves out the counter and Undo, for a list that shows them once above it.
 * [onUse] replaces the Use button's action (Battle tab: also marks the action; Divine Intervention: pick a spell).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeatureControls(s: SheetInfo, f: SheetFeature, onSave: (Character) -> Unit, available: Boolean = true, showUses: Boolean = true, onUse: (() -> Unit)? = null) {
    val roller = LocalRoller.current
    val left = s.usesLeft(f)
    var rolledOne by remember { mutableStateOf(false) }
    var healing by remember { mutableStateOf(false) }
    val effect = f.effect?.let(s.rules::effect)
    Gap(4)
    if (f.limited && showUses && (f.max > 1 || f.pool != null)) {
        UsesLeft(left, f.max, f.unit)
        Gap(4)
    }
    f.costText?.let { MutedText("Costs $it.") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (f.limited || f.doesSomething) {
            val label = if (f.limited && left <= 0) "Used up" else if (f.hitDie) "Use a Hit Die (${s.hitDiceLeft} left)" else if (f.action == "divineIntervention") "Choose a spell" else "Use"
            SmallButton(label, if (f.action == "healPool") ({ healing = true }) else onUse ?: { onSave(s.char.useFeature(s, f)) }, enabled = s.canUse(f) && available)
            if (f.limited && showUses && f.action != "healPool") SmallButton("Undo", { onSave(s.char.spendUse(f, -1)) }, enabled = left < f.max, color = Ink)
            s.restorePool(f)?.let { p ->
                SmallButton("Back for ${f.restoreCost} × ${p.baseName}", { onSave(s.char.restoreWithPool(s, f)) }, enabled = left < f.max && s.usesLeft(p) >= f.restoreCost, color = Ink)
            }
            // Keeper of Souls: a high slot brings a use back
            if (f.restoreSlot > 0 && left < f.max) for (l in f.restoreSlot..s.slots.size) if (s.left(l - 1) > 0)
                SmallButton("Back for a level $l slot", { onSave(s.char.restoreUse(s, f, l)) }, color = Ink)
        } else if (onUse != null) SmallButton("Use", onUse, enabled = available)
        if (effect != null && s.hasEffect(effect.id)) SmallButton("End ${effect.name}", { onSave(s.char.endEffect(s.rules, effect.id)) }, color = Ink)
        for (r in f.rolls) {
            val always = r.heal && s.ownFeatures.any { it.maxHealing == "always" }
            val d = s.rollExpr(r)
            if (!s.rollReady(r)) continue // not gained yet (Sear Undead before level 5)
            val title = "${f.baseName}: ${r.label}${if (r.type.isNotEmpty()) " (${r.type})" else ""}"
            val shown = if (always) d.maximised() else d
            SmallButton("${r.label} $shown", { roller.damage(title, shown) }, color = Ink)
            // Healing and temporary HP can go straight to this character
            if (r.heal) SmallButton(if (r.temp) "Give it to me" else "Heal me", {
                val x = Dice.roll(title, shown)
                roller.show(x)
                onSave(if (r.temp) s.char.gainTempHp(x.total) else s.char.heal(x.total))
            }, color = Ink)
            if (r.heal && !always && s.maxHealAtZero && f.pool != null)
                SmallButton("${r.label} at 0 HP: ${d.maximised()}", { roller.damage(title, d.maximised()) }, color = Ink)
        }
    }
    if (effect != null && s.hasEffect(effect.id)) MutedText("${effect.name} is active.")
    if (healing) HealPoolDialog(s, f, { healing = false }) { onSave(it); healing = false }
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
    val saves = f.rolls.filter { s.rollReady(it) }.mapNotNull { it.save }.distinct() - listOfNotNull(f.save?.ability).toSet()
    val rollDc = f.save?.let(s::featureDc) ?: s.saveDc
    for (k in saves) MutedText("${ABILITY_NAME[k]} save, DC $rollDc.")
    if (f.limit != null) MutedText(
        if (f.shortRestRegain > 0) "A short rest gives ${f.shortRestRegain} back, a long rest all."
        else "Resets on a ${f.limit} rest${if (f.limit == "short") " or long rest" else ""}.",
    )
}

/** Lay on Hands: how many points, and for whom. */
@Composable
private fun HealPoolDialog(s: SheetInfo, f: SheetFeature, onDismiss: () -> Unit, onSave: (Character) -> Unit) {
    var text by remember { mutableStateOf("") }
    val left = s.usesLeft(f)
    val n = text.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(f.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$left / ${f.max} points left. You have ${s.char.hp.current} / ${s.char.hp.total} HP.")
                NumberField("Points to spend", text, { text = it.take(3) }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton("Heal me", { onSave(s.char.useFeature(s, f, n).heal(n)) }, enabled = n in 1..left)
                    SmallButton("For someone else", { onSave(s.char.useFeature(s, f, n)) }, enabled = n in 1..left)
                }
                if (left < f.max) SmallButton("Undo: give these points back", { onSave(s.char.useFeature(s, f, -n)) }, enabled = n in 1..f.max - left, color = Ink)
                MutedText("For ending a condition, spend its points with \"For someone else\". You can end your own conditions on the Effects tab.")
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** What you picked from a list (invocations, maneuvers, Weapon Mastery), with a way to change it. [openOnly]: only what is still to choose. */
@Composable
fun PickPanels(s: SheetInfo, onSave: (Character) -> Unit, openOnly: Boolean = false) {
    var type by remember { mutableStateOf<String?>(null) }
    for (g in s.pickGroups) if (!openOnly || g.open > 0) Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((if (openOnly) "Choose: " else "") + g.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text("${g.picked.size} / ${g.count}", style = MaterialTheme.typography.bodyMedium)
        }
        if (!openOnly) MutedText(g.picked.joinToString().ifEmpty { "Nothing picked yet." })
        Gap(4)
        SmallButton(if (g.open > 0) "Choose ${g.open} more" else "Change", { type = g.type }, color = if (g.open > 0) Red else Ink)
    }
    type?.let { t -> PicksDialog(s, t, { type = null }) { onSave(it); type = null } }
}

/** Pick again from the list of one [type]. */
@Composable
fun PicksDialog(s: SheetInfo, type: String, onDismiss: () -> Unit, onSave: (Character) -> Unit) {
    val g = s.pickGroups.find { it.type == type } ?: return
    var draft by remember(type) { mutableStateOf(g.picked) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${g.label} (${draft.size}/${g.count})") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MutedText(g.changeNote)
                for (o in g.options) ChoiceWithText(o.name in draft, o.name, o.text, o.book) { draft = toggle(draft, o.name, g.count) }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button({ onSave(s.char.setPicks(type, draft)) }) { Text("Save") } },
    )
}

/** Font of Magic: slots to Sorcery Points and back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontOfMagic(s: SheetInfo, f: SheetFeature, onSave: (Character) -> Unit) = Panel {
    val left = s.usesLeft(f)
    Text("Slots and points", fontWeight = FontWeight.SemiBold)
    MutedText("A slot becomes as many points as its level (no action). Making a slot takes a Bonus Action; it is gone after a long rest.")
    Gap(4)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (l in 1..s.slots.size) if (s.left(l - 1) > 0) SmallButton("Level $l slot: +$l ${if (l == 1) "point" else "points"}", { onSave(s.char.slotToPoints(s, f, l)) }, enabled = left < f.max, color = Ink)
        for ((l, cost) in s.slotCosts) SmallButton("$cost points: level $l slot", { onSave(s.char.pointsToSlot(s, f, l)) }, enabled = left >= cost)
    }
}

/**
 * What a shared feature (Channel Divinity, Focus Points) can be spent on: every option this character has, with its text, use and dice.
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
                    Box(Modifier.weight(1f)) { UsesLeft(left, pool.max, pool.unit ?: "uses") }
                    SmallButton("Undo", { onSave(s.char.spendUse(pool, -1)) }, enabled = left < pool.max, color = Ink)
                }
                if (pool.action == "fontOfMagic") FontOfMagic(s, pool, onSave)
                for (o in s.poolOptions(pool)) Panel {
                    val economy = featureEconomy(o.text)
                    TitleRow(o.name, o.book)
                    Text(o.src, style = MaterialTheme.typography.labelSmall, color = Muted)
                    o.text?.let { Text(it.replace("**", ""), style = MaterialTheme.typography.bodySmall, color = Muted) }
                    if (inBattle && (economy == Economy.ACTION && !s.canAction || economy == Economy.BONUS && !s.canBonus))
                        Text("Your ${if (economy == Economy.ACTION) "action" else "Bonus Action"} is already used this turn.", color = Warn, style = MaterialTheme.typography.bodySmall)
                    FeatureControls(s, o, onSave, showUses = false) {
                        onSave(if (inBattle) s.char.usePoolOption(s, o) else s.char.useFeature(s, o))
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
        Section("Attuned items", "${attuned.size} / ${s.maxAttuned}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (j in 0 until s.maxAttuned) {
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
        val gives = ref?.effectLines() ?: emptyList()
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(i.name) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!i.equipped) Text("Not equipped: its bonuses don't count now.", color = Warn, style = MaterialTheme.typography.bodySmall)
                    if (gives.isNotEmpty()) Text("Counted by the app: ${gives.joinToString(" · ")}", fontWeight = FontWeight.SemiBold)
                    c.inventory.find { it.id == i.id }?.let { ChargeRow(s, it, onSave) }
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
                    for (i in free) ChoiceButton(false, i.name + (if (needs(i)) " *" else ""), { c.attune(i.id, true, s.maxAttuned)?.let(onSave); picking = false })
                }
            },
            confirmButton = { TextButton({ picking = false }) { Text("Cancel") } },
        )
    }
}

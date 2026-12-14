package app.spellbook.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITIES
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.Character
import app.spellbook.core.Rules
import app.spellbook.core.SheetInfo
import app.spellbook.core.Spell
import app.spellbook.core.adjustHp
import app.spellbook.core.adjustSlot
import app.spellbook.core.canRecover
import app.spellbook.core.cast
import app.spellbook.core.castFree
import app.spellbook.core.rollPortent
import app.spellbook.core.shortRest
import app.spellbook.core.spendUse
import app.spellbook.core.setInspiration
import app.spellbook.core.setLineage
import app.spellbook.core.lineageTrait
import app.spellbook.core.usePortent
import app.spellbook.core.fmtNum
import app.spellbook.core.learn
import app.spellbook.core.levelName
import app.spellbook.core.longRest
import app.spellbook.core.mod
import app.spellbook.core.recover
import app.spellbook.core.recoveryTotal
import app.spellbook.core.signed
import app.spellbook.core.setPortent

@Composable
fun SheetScreen(rules: Rules, char: Character, onSave: (Character) -> Unit, onLevelUp: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val s = SheetInfo(rules, char)
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab, containerColor = Bg, contentColor = Red) {
            listOf("Stats", "Abilities", "Spells", "Items").forEachIndexed { j, t ->
                Tab(selected = tab == j, onClick = { tab = j }, text = { Text(t.uppercase(), style = MaterialTheme.typography.titleSmall) },
                    unselectedContentColor = Muted)
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> StatsTab(rules, s, onSave, onLevelUp)
                1 -> AbilitiesTab(s, onSave)
                2 -> SpellsTab(s, onSave)
                else -> InventoryTab(rules.items, char, onSave)
            }
        }
    }
}

@Composable
private fun StatsTab(rules: Rules, s: SheetInfo, onSave: (Character) -> Unit, onLevelUp: () -> Unit) {
    val c = s.char
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Hero: AC, HP, initiative
        Surface(color = Bar, shape = RoundedCornerShape(bottomStart = 60.dp, bottomEnd = 60.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(top = 16.dp, bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.SpaceAround) {
                for ((label, value) in listOf("Armour class" to "${s.armourClass}", "Hit points" to "${c.hp.current}/${c.hp.max}", "Initiative" to signed(s.initiative), "Speed" to "${s.speed} ft")) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = OnBar.copy(alpha = 0.7f), maxLines = 1)
                        Text(value, style = MaterialTheme.typography.headlineSmall, color = OnBar, maxLines = 1)
                    }
                }
            }
            Text("AC: ${s.armourSource} (equip armour on the Items tab)", style = MaterialTheme.typography.labelSmall, color = OnBar.copy(alpha = 0.6f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            OutlinedButton({ onSave(c.adjustHp(-1)) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("−1 HP") }
            OutlinedButton({ onSave(c.adjustHp(1)) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+1 HP") }
            OutlinedButton({ onSave(c.shortRest(s)) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Short rest") }
            OutlinedButton({ onSave(c.longRest(s)) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Long rest") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Heroic Inspiration", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            if (c.heroicInspiration) SmallButton("Have it · tap to use", { onSave(c.setInspiration(false)) })
            else SmallButton(if (s.inspirationOnLongRest) "None (back on long rest) · gain" else "None · gain", { onSave(c.setInspiration(true)) }, color = Muted)
        }
        // Ability tiles, 3 per row
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (row in ABILITIES.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (k in row) Surface(
                    Modifier.weight(1f), shape = CutCornerShape(10.dp), color = Paper, border = BorderStroke(1.5.dp, Gold),
                ) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(ABILITY_NAME.getValue(k).uppercase(), style = MaterialTheme.typography.labelSmall, fontFamily = Heading, color = Red, maxLines = 1)
                        Text(signed(mod(c.ability(k))), style = MaterialTheme.typography.headlineMedium)
                        Surface(shape = RoundedCornerShape(12.dp), color = Bar, border = BorderStroke(1.dp, Gold)) {
                            Text("${c.ability(k)}", Modifier.padding(horizontal = 10.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = OnBar)
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Section("Saving throws", "Proficiency +${s.pb}")
            for (k in ABILITIES) StatRow("${if (s.saveProficient(k)) "●" else "○"} ${ABILITY_NAME[k]}", null, signed(s.saveBonus(k)))
            Section("Skills")
            MutedText("○ none · ● proficient · ◉ expertise")
            for (sk in rules.skills) {
                val mark = when (s.skillRank(sk.name)) { 2 -> "◉"; 1 -> "●"; else -> "○" }
                StatRow("$mark ${sk.name}", sk.ability.uppercase(), signed(s.skillBonus(sk)))
            }
            Gap()
            if (s.canLevelUp) Button(onLevelUp, Modifier.fillMaxWidth()) { Text("Level up") }
            else MutedText("Maximum level (${s.cls.maxLevel}).")
        }
    }
}

@Composable
private fun StatRow(label: String, tag: String?, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        if (tag != null) Text("  $tag", style = MaterialTheme.typography.labelSmall, color = Muted)
        Box(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AbilitiesTab(s: SheetInfo, onSave: (Character) -> Unit) {
    var arc by remember { mutableStateOf<List<Int>?>(null) }
    var portentOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.needsLineage) s.race?.lineageTrait?.let { t ->
            Panel {
                Text("Choose your ${t.name}", fontWeight = FontWeight.SemiBold)
                MutedText("This character was made before lineages existed. Pick one to get its spells and traits.")
                Gap(4)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (l in t.lineage!!) SmallButton(l.name, { onSave(s.char.setLineage(l.id)) })
                }
            }
        }
        for (a in s.features) Panel {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(a.name, fontWeight = FontWeight.SemiBold)
                Text("  ${a.src}${a.uses?.let { " · $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            a.text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Muted) }
            if (a.action == "arcaneRecovery") {
                Gap(4)
                SmallButton(
                    if (s.arcaneRecoveryUsed) "Used (resets on long rest)" else "Use (after a short rest)",
                    { arc = s.slots.map { 0 } },
                    enabled = !s.arcaneRecoveryUsed && s.anySpent,
                )
            }
            if (a.limit != null) {
                Gap(4)
                val left = s.usesLeft(a)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (a.max > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(a.max) { x -> Dot(x < left) } }
                        Text("  $left / ${a.max}  ", style = MaterialTheme.typography.bodyMedium)
                    }
                    SmallButton(if (left > 0) "Use" else "Used up", { onSave(s.char.spendUse(a)) }, enabled = left > 0)
                    Box(Modifier.width(4.dp))
                    SmallButton("Undo", { onSave(s.char.spendUse(a, -1)) }, enabled = left < a.max, color = Ink)
                }
                MutedText("Resets on a ${a.limit} rest${if (a.limit == "short") " or long rest" else ""}.")
            }
            if (a.action == "portent") {
                Gap(4)
                if (s.char.portent.isEmpty()) {
                    MutedText("After a long rest, roll ${s.portentDice} d20s:")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallButton("Roll for me", { onSave(s.char.rollPortent(s.portentDice)) })
                        SmallButton("Enter my rolls", { portentOpen = true })
                    }
                } else {
                    MutedText("Foretold rolls. Tap one when you use it:")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.char.portent.forEachIndexed { j, v -> SmallButton("$v", { onSave(s.char.usePortent(j)) }) }
                    }
                }
            }
        }
    }
    if (portentOpen) PortentDialog(s.portentDice, { portentOpen = false }) { onSave(s.char.setPortent(it)); portentOpen = false }
    arc?.let { a -> ArcaneRecoveryDialog(s, a, { arc = it }, { arc = null }) { onSave(s.char.recover(s, a)); arc = null } }
}

@Composable
private fun ArcaneRecoveryDialog(s: SheetInfo, arc: List<Int>, onChange: (List<Int>) -> Unit, onDismiss: () -> Unit, onRecover: () -> Unit) {
    val total = recoveryTotal(arc)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arcane Recovery") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("Recover spent slots with combined level up to ${s.recoveryBudget} (none above 5th). Chosen: $total/${s.recoveryBudget}.")
                for (j in s.slots.indices) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Level ${j + 1}", Modifier.weight(1f))
                    Text("(${s.spent[j]} spent)  ", style = MaterialTheme.typography.labelSmall, color = Muted)
                    SmallButton("−", { onChange(arc.mapIndexed { x, n -> if (x == j) n - 1 else n }) }, enabled = arc[j] > 0)
                    Text("${arc[j]}", Modifier.width(28.dp), textAlign = TextAlign.Center)
                    SmallButton("+", { onChange(arc.mapIndexed { x, n -> if (x == j) n + 1 else n }) },
                        enabled = canRecover(arc, j, s.spent, s.recoveryBudget))
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button(onRecover, enabled = total > 0) { Text("Recover") } },
    )
}

@Composable
private fun SpellsTab(s: SheetInfo, onSave: (Character) -> Unit) {
    val c = s.char
    var cast by remember { mutableStateOf<Spell?>(null) }
    var prep by remember { mutableStateOf<List<String>?>(null) }
    var learnOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel {
            Text("SPELL SLOTS", style = MaterialTheme.typography.titleSmall)
            Gap(4)
            for ((j, n) in s.slots.withIndex()) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Level ${j + 1}", Modifier.width(58.dp), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(n) { x -> Dot(x < s.left(j)) } }
                Text("${s.left(j)} / $n  ", style = MaterialTheme.typography.bodyMedium)
                SmallButton("Use", { onSave(c.adjustSlot(s, j, 1)) }, enabled = s.left(j) > 0)
                Box(Modifier.width(4.dp))
                SmallButton("Undo", { onSave(c.adjustSlot(s, j, -1)) }, enabled = s.left(j) < n, color = Ink)
            }
            Gap(4)
            MutedText("Filled dot = slot available. Casting uses a slot automatically. Long rest restores all.")
            MutedText("Save DC ${s.saveDc} · Attack ${signed(s.spellAttack)}")
        }
        val full = c.prepared.size == s.preparedLimit
        val prepLabel = "Prepared spells ${c.prepared.size}/${s.preparedLimit}"
        if (full) OutlinedButton({ prep = c.prepared }, Modifier.fillMaxWidth()) { Text(prepLabel) }
        else Button({ prep = c.prepared }, Modifier.fillMaxWidth()) { Text(prepLabel) }
        if (s.cls.spellbook) OutlinedButton({ learnOpen = true }, Modifier.fillMaxWidth()) { Text("Learn spell from scroll or book") }
        for (l in s.known.map { it.level }.distinct().sorted()) {
            Section(levelName(l), if (l > 0 && l <= s.slots.size) "${s.left(l - 1)} / ${s.slots[l - 1]} slots" else null)
            for (sp in s.known.filter { it.level == l }) SpellRow(sp, s.freeCasts[sp.name]?.label) { cast = sp }
        }
        if (s.ritualOnly.isNotEmpty()) {
            Section("Rituals", "from spellbook")
            MutedText("Not prepared, but you can cast these as rituals (+10 minutes, no slot).")
            for (sp in s.ritualOnly) SpellRow(sp, null) { cast = sp }
        }
    }
    cast?.let { sp -> CastDialog(s, sp, ritualOnly = sp in s.ritualOnly, onDismiss = { cast = null }, onFree = { onSave(c.castFree(s, sp)); cast = null }) { lvl, ritual -> onSave(c.cast(s, sp, lvl, ritual)); cast = null } }
    prep?.let { draft -> PrepareDialog(s, draft, { prep = it }, { prep = null }) { onSave(c.copy(prepared = draft)); prep = null } }
    if (learnOpen) LearnDialog(s, { learnOpen = false }) { onSave(c.learn(it)); learnOpen = false }
}

@Composable
/** Name on its own line, casting time and range under it (long casting times like "1 minute unless cast as a ritual" used to squeeze the name). */
private fun SpellRow(sp: Spell, free: String?, onClick: () -> Unit) = Panel(onClick = onClick) {
    Text(sp.name, fontFamily = Heading, fontWeight = FontWeight.Bold)
    Text("${sp.time} · ${sp.range}", style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 2)
    Gap(4)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Tag(sp.school)
        if (sp.concentration) Tag("Conc.")
        if (sp.ritual) Tag("Ritual")
        if (free != null) Tag(free, Red, outlined = true)
        if (sp.expanded) Tag("Expanded", Warn, outlined = true)
    }
}

@Composable
private fun CastDialog(s: SheetInfo, sp: Spell, ritualOnly: Boolean, onDismiss: () -> Unit, onFree: () -> Unit, onCast: (Int, Boolean) -> Unit) {
    val levels = s.castLevels(sp)
    var lvl by remember(sp) { mutableStateOf(s.defaultCastLevel(sp)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(sp.name)
                Text("${if (sp.level > 0) "Level ${sp.level}" else "Cantrip"} ${sp.school}${if (sp.ritual) " (ritual)" else ""}",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText(listOf(sp.time, sp.range, sp.duration).joinToString(" · ") + (if (sp.components.isNotBlank()) " · ${sp.components}" else ""))
                Text(plainText(sp.text), style = MaterialTheme.typography.bodyMedium)
                if (sp.higher.isNotBlank()) Text("Higher levels: ${plainText(sp.higher)}", style = MaterialTheme.typography.bodyMedium)
                if (ritualOnly) MutedText("Not prepared: you can only cast it as a ritual.")
                else if (sp.level > 0) {
                    if (levels.isEmpty()) Text("No slots left of level ${sp.level} or higher.", color = Danger, style = MaterialTheme.typography.bodySmall)
                    else SelectField("Slot level", lvl.takeIf { it in levels }, levels, { "Level $it (${s.left(it - 1)} left)" }, { lvl = it }, Modifier.fillMaxWidth())
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onDismiss) { Text("Cancel") }
                if (sp.ritual && !ritualOnly) TextButton({ onCast(lvl, true) }) { Text("Cast as ritual") }
                if (!ritualOnly) s.freeCasts[sp.name]?.let { fc ->
                    TextButton(onFree, enabled = s.canCastFree(sp)) { Text(if (s.canCastFree(sp)) "Cast free (${fc.label})" else "Free cast used") }
                }
            }
        },
        confirmButton = {
            if (ritualOnly) Button({ onCast(sp.level, true) }) { Text("Cast as ritual") }
            else Button({ onCast(lvl, false) }, enabled = sp.level == 0 || lvl in levels) { Text("Cast") }
        },
    )
}

/** Type in Portent d20 results rolled at the table. */
@Composable
private fun PortentDialog(n: Int, onDismiss: () -> Unit, onSave: (List<Int>) -> Unit) {
    val rolls = remember { mutableStateListOf(*Array(n) { "" }) }
    val values = rolls.map { it.toIntOrNull() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Portent rolls") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("Roll $n d20 and type the results (1-20).")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (j in 0 until n) NumberField("d20 #${j + 1}", rolls[j], { rolls[j] = it.take(2) }, Modifier.weight(1f))
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button({ onSave(values.map { it!! }) }, enabled = values.all { it != null && it in 1..20 }) { Text("Save") } },
    )
}

/** Spell text from the markdown import: drop the ** bold markers, keep line breaks. */
private fun plainText(t: String) = t.replace("**", "").replace("  \n", "\n")

@Composable
private fun PrepareDialog(s: SheetInfo, draft: List<String>, onChange: (List<String>) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Prepare spells (${draft.size}/${s.preparedLimit})") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                for (sp in s.spellbookSpells) {
                    val on = sp.name in draft
                    val enabled = on || draft.size < s.preparedLimit
                    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(if (on) draft - sp.name else draft + sp.name) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, null, enabled = enabled)
                        Text("${sp.name} (L${sp.level})", color = if (enabled) Ink else Muted)
                    }
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button(onSave) { Text("Save") } },
    )
}

@Composable
private fun LearnDialog(s: SheetInfo, onDismiss: () -> Unit, onLearn: (String) -> Unit) {
    var pick by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Copy a spell into your spellbook")
                Text("Per spell level: 2 hours and 50 gp. Halved for schools covered by your subclass savant feature.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.learnable.isEmpty()) Text("No more spells at your slot levels in the current data.", style = MaterialTheme.typography.bodyMedium)
                SpellPicker(s.learnable, listOfNotNull(pick), { pick = it }) { sp ->
                    val cost = s.copyCost(sp)
                    "${fmtNum(cost.hours)} h · ${fmtNum(cost.gp)} gp"
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button({ pick?.let(onLearn) }, enabled = pick != null) { Text("Add to spellbook") } },
    )
}


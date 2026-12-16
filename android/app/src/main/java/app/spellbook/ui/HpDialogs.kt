package app.spellbook.ui

import app.spellbook.core.useSaver
import app.spellbook.core.savers
import app.spellbook.core.dead
import app.spellbook.core.baseName
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import app.spellbook.core.Character
import app.spellbook.core.DAMAGE_TYPES
import app.spellbook.core.DamagePart
import app.spellbook.core.DamageResult
import app.spellbook.core.Dice
import app.spellbook.core.RollResult
import app.spellbook.core.SheetInfo
import app.spellbook.core.endConcentration
import app.spellbook.core.gainTempHp
import app.spellbook.core.heal
import app.spellbook.core.setDefence
import app.spellbook.core.setHpBonus
import app.spellbook.core.setTempHp
import app.spellbook.core.repeatSaves
import app.spellbook.core.signed
import app.spellbook.core.takeDamage

enum class HpMode(val label: String) { DAMAGE("Damage"), HEAL("Heal"), TEMP("Temp HP"), MAX("Max HP bonus") }

/** HP bar with damage and healing buttons, on the Stats and Battle tabs. */
@Composable
fun HpPanel(s: SheetInfo, onSave: (Character) -> Unit, onOpen: (HpMode) -> Unit) = FramedBox(Modifier.fillMaxWidth(), strong = true) {
    val hp = s.char.hp
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Hit points", Modifier.weight(1f), fontFamily = Heading, fontWeight = FontWeight.Bold)
        Text("${hp.current} / ${hp.total}", fontWeight = FontWeight.Bold)
        if (hp.temp > 0) Text("  +${hp.temp} temp", color = Gold, fontWeight = FontWeight.SemiBold)
    }
    Gap(4)
    LinearProgressIndicator(progress = { if (hp.total == 0) 0f else hp.current.toFloat() / hp.total }, modifier = Modifier.fillMaxWidth(),
        color = if (hp.current * 2 <= hp.total) Danger else Red, trackColor = Line)
    Gap(8)
    if (hp.current == 0 && hp.total > 0) { DeathSaveControls(s, onSave); Gap(8) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onOpen(HpMode.DAMAGE) }, Modifier.weight(1f)) { Text("Take damage") }
        OutlinedButton({ onOpen(HpMode.HEAL) }, Modifier.weight(1f)) { Text("Heal / temp") }
    }
    if (s.defences.isNotEmpty()) {
        Gap(6)
        for ((type, d) in s.defences) MutedText("$type: ${d.label}")
    }
}

/** Enter damage (amount and type, several types per hit), healing, temporary HP or a maximum HP bonus. */
@Composable
fun HpDialog(s: SheetInfo, start: HpMode, onDismiss: () -> Unit, onDamage: (DamageResult) -> Unit, onKilled: () -> Unit, onSave: (Character) -> Unit) {
    val c = s.char
    var mode by remember { mutableStateOf(start) }
    val amounts = remember { mutableStateListOf("") }
    val types = remember { mutableStateListOf("") }
    var halved by remember { mutableStateOf(false) }
    var crit by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    val n = amount.toIntOrNull()
    val parts = amounts.indices.mapNotNull { j -> amounts[j].toIntOrNull()?.takeIf { it > 0 }?.let { DamagePart(it, types[j]) } }
    val result = if (parts.isEmpty()) null else s.takeDamage(parts, halved, crit)
    fun digits(t: String) = t.filter { it.isDigit() }.take(4)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hit points ${c.hp.current} / ${c.hp.total}") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in HpMode.entries.chunked(2)) Segmented(row.map { it to it.label }, mode) { mode = it; amount = "" }
                when (mode) {
                    HpMode.DAMAGE -> {
                        for (j in amounts.indices) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                NumberField("Damage", amounts[j], { amounts[j] = digits(it) }, Modifier.weight(0.8f))
                                SelectField("Type", types[j], listOf("") + DAMAGE_TYPES, { it.ifEmpty { "Unknown" } }, { types[j] = it }, Modifier.weight(1.2f))
                                if (amounts.size > 1) TextButton({ amounts.removeAt(j); types.removeAt(j) }) { Text("×", color = Danger) }
                            }
                            s.defence(types[j]).takeIf { !it.normal }?.let { Text(it.label, color = Gold, style = MaterialTheme.typography.bodySmall) }
                        }
                        SmallButton("Same hit, another type", { amounts.add(""); types.add("") }, color = Ink)
                        Row(Modifier.clickable { halved = !halved }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(halved, { halved = it })
                            Text("Halve it first (Sentinel at Death's Door, Uncanny Dodge)", style = MaterialTheme.typography.bodySmall)
                        }
                        if (c.hp.current == 0) Row(Modifier.clickable { crit = !crit }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(crit, { crit = it })
                            Text("Critical Hit: two failed death saves (any hit from within 5 ft while Unconscious)", style = MaterialTheme.typography.bodySmall)
                        }
                        if (result != null) {
                            for ((p, after) in result.parts) MutedText("${p.amount} ${p.type.ifEmpty { "damage" }} → $after")
                            Text(listOfNotNull(
                                if (result.ward > 0) "Arcane Ward −${result.ward}" else null,
                                if (result.temp > 0) "temp HP −${result.temp}" else null,
                                "HP ${c.hp.current} → ${result.character.hp.current}",
                            ).joinToString(" · "), fontWeight = FontWeight.SemiBold)
                            result.savedBy?.let { Text("$it keeps you at 1 HP and ends.", color = Gold, style = MaterialTheme.typography.bodySmall) }
                        }
                        if (!c.dead) TextButton(onKilled) { Text("Killed without damage (Power Word Kill)", color = Danger, style = MaterialTheme.typography.bodySmall) }
                    }
                    HpMode.HEAL -> NumberField("Hit points regained", amount, { amount = digits(it) }, Modifier.fillMaxWidth())
                    HpMode.TEMP -> {
                        NumberField("Temporary HP", amount, { amount = digits(it) }, Modifier.fillMaxWidth())
                        MutedText("They don't add up: you keep the higher of ${c.hp.temp} and the new amount. Gone after a long rest.")
                        if (c.hp.temp > 0) SmallButton("Remove temporary HP", { onSave(c.setTempHp(0)) }, color = Ink)
                    }
                    HpMode.MAX -> {
                        NumberField("Extra maximum HP (now ${c.hp.bonus})", amount, { amount = digits(it) }, Modifier.fillMaxWidth())
                        MutedText("For Aid and the like, until your next long rest. Current HP go up with it. Enter 0 when it ends.")
                    }
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            when (mode) {
                HpMode.DAMAGE -> Button({ result?.let(onDamage) }, enabled = result != null) { Text(if (result == null) "Take damage" else "Take ${result.total}") }
                HpMode.HEAL -> Button({ n?.let { onSave(c.heal(it)) } }, enabled = n != null && n > 0) { Text("Heal") }
                HpMode.TEMP -> Button({ n?.let { onSave(c.gainTempHp(it)) } }, enabled = n != null && n > 0) { Text("Gain") }
                HpMode.MAX -> Button({ n?.let { onSave(c.setHpBonus(it)) } }, enabled = n != null) { Text("Set") }
            }
        },
    )
}

/** Something to tell or ask after this damage: a concentration save, 0 HP, Death Ward. */
val DamageResult.needsAttention: Boolean get() = concentrationDc != null || dropped || deathSaveFailed || savedBy != null || repeatSaves.isNotEmpty()

/**
 * After taking damage (already saved on [s]): the concentration save, rolled by the app or at the table, and what
 * happens at 0 HP.
 */
@Composable
fun AftermathDialog(s: SheetInfo, r: DamageResult, onSave: (Character) -> Unit, onSaver: (DamageResult) -> Unit, onDismiss: () -> Unit) {
    val roller = LocalRoller.current
    val dc = r.concentrationDc
    val spell = s.char.concentration
    var roll by remember(r) { mutableStateOf<RollResult?>(null) }
    val total = roll?.total
    val kept = total != null && dc != null && total >= dc
    fun lose() { onSave(s.char.endConcentration(s.rules)); onDismiss() }
    AlertDialog(
        onDismissRequest = { if (dc == null) onDismiss() }, // a pending save has to be answered
        title = {
            Text(when {
                dc != null -> "Concentration save"
                r.dead -> "You died"
                r.dropped -> "Down at 0 HP"
                r.savedBy != null -> "${r.savedBy} saves you"
                r.deathSaveFailed -> "Hit at 0 HP"
                else -> "You took damage"
            })
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r.savedBy != null) Text("You have ${s.char.hp.current} HP instead of 0. ${r.savedBy} is used up.")
                for (f in r.savers) {
                    Text("You can use ${f.baseName} now to stay up.")
                    Button({ onSaver(r.useSaver(f)) }, Modifier.fillMaxWidth()) { Text("Use ${f.baseName}") }
                }
                if (r.dead) Text(if (r.deathSaveFailed) "That was your third failed death save, or more damage than your HP maximum: you die."
                    else "The damage left over was at least your HP maximum: you die.", color = Danger)
                else if (r.dropped) Text("You are Unconscious (switched on in Effects). Next turn on the Battle tab asks for a death save; you can also roll it under Hit points." +
                    if (r.concentrationLost) " Your concentration has ended." else "")
                if (r.deathSaveFailed && !r.dead) Text("Damage at 0 HP is a failed death save: you now have ${s.char.deathSaves.failures} of 3.", color = Danger)
                for (e in remember(r) { r.repeatSaves }) RepeatSaveRow(s, e, onSave)
                if (dc != null && spell != null) {
                    Text("Constitution save, DC $dc, to keep concentrating on $spell.")
                    if (total == null) {
                        val m = s.concentrationMod
                        Button({
                            val x = Dice.d20("Concentration: $spell", s.saveBonus("con"), m.dice, m.adv, m.dis)
                            roll = x
                            roller.show(x)
                        }, Modifier.fillMaxWidth()) { Text("Roll ${signed(s.saveBonus("con"))}${if (m.extra.isNotEmpty()) " ${m.extra}" else ""}") }
                        if (m.adv && !m.dis) MutedText("You have Advantage: roll two d20s and take the higher.")
                        MutedText("Or rolled at the table:")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallButton("Passed", onDismiss, color = Ink)
                            SmallButton("Failed", ::lose)
                        }
                    } else Text(if (kept) "$total: you keep concentrating." else "$total: you lose concentration on $spell.",
                        color = if (kept) Ink else Danger, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            if (dc == null || spell == null) Button(onDismiss) { Text("OK") }
            else if (total != null) Button({ if (kept) onDismiss() else lose() }) { Text("OK") }
        },
    )
}

/** Effects tab: defences against each damage type. Tap to set one by hand (Protection from Energy, a DM's ruling). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DefencesSection(s: SheetInfo, onSave: (Character) -> Unit) {
    val c = s.char
    Section("Damage defences")
    MutedText("Species, features, items and effects count by themselves. Tap a type to add one by hand: resist → immune → vulnerable → off.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in DAMAGE_TYPES) {
            val d = s.defence(t)
            val word = if (d.immune.isNotEmpty()) "immune"
                else listOfNotNull("resist".takeIf { d.resist.isNotEmpty() }, "vulnerable".takeIf { d.vulnerable.isNotEmpty() }).joinToString(" + ")
            SmallButton(if (word.isEmpty()) t else "$t: $word", {
                onSave(c.setDefence(t, when (c.defences[t]) { null -> "resist"; "resist" -> "immune"; "immune" -> "vulnerable"; else -> null }))
            }, color = when (word) { "" -> Muted; "vulnerable" -> Danger; else -> Gold })
        }
    }
    for ((t, d) in s.defences) MutedText("$t: ${d.label}")
}

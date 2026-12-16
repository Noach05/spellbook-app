package app.spellbook.ui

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
import app.spellbook.core.useFeature
import app.spellbook.core.setOption
import app.spellbook.core.promptOptions
import app.spellbook.core.promptFeature
import app.spellbook.core.Character
import app.spellbook.core.DeathSaveOutcome
import app.spellbook.core.Dice
import app.spellbook.core.SheetInfo
import app.spellbook.core.dead
import app.spellbook.core.deathSave
import app.spellbook.core.deathSaveMin
import app.spellbook.core.deathSaveMod
import app.spellbook.core.gainTempHp
import app.spellbook.core.heal
import app.spellbook.core.hitDiceLeft
import app.spellbook.core.hitDieHealing
import app.spellbook.core.mod
import app.spellbook.core.newCantrips
import app.spellbook.core.resetDeathSaves
import app.spellbook.core.restPrompts
import app.spellbook.core.restTempHp
import app.spellbook.core.setExpertise
import app.spellbook.core.signed
import app.spellbook.core.spendHitDie
import app.spellbook.core.stabilise
import app.spellbook.core.stable
import app.spellbook.core.swapCantrip
import app.spellbook.core.swapExpertiseOptions
import app.spellbook.core.undoHitDie

/** Short rest: spend Hit Dice, then everything that is used on or changed after a short rest. */
@Composable
fun ShortRestDialog(s: SheetInfo, onSave: (Character) -> Unit, onRecover: () -> Unit, onPrepareOne: () -> Unit, onDismiss: () -> Unit) =
    AlertDialog(
        onDismissRequest = {}, // only Done closes it, so a tap next to it doesn't skip the prompts
        title = { Text("Short rest") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MutedText("Features that recharge on a short rest are back.")
                HitDicePanel(s, onSave)
                ChargeRolls(s, "short", onSave)
                RestPrompts(s, "short", onSave, onRecover = onRecover, onPrepareOne = onPrepareOne)
            }
        },
        confirmButton = { Button(onDismiss) { Text("Done") } },
    )

@Composable
private fun HitDicePanel(s: SheetInfo, onSave: (Character) -> Unit) = Panel {
    val c = s.char
    val roller = LocalRoller.current
    val sides = s.cls.hitDie
    val con = mod(s.ability("con"))
    var own by remember { mutableStateOf("") }
    val typed = own.toIntOrNull()?.takeIf { it in 1..sides }
    val full = c.hp.current >= c.hp.total
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Hit Dice", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Text("${s.hitDiceLeft} / ${c.level} d$sides")
    }
    Text("HP ${c.hp.current} / ${c.hp.total}", fontWeight = FontWeight.Bold)
    MutedText("Each die gives d$sides ${signed(con)} (CON) HP, at least 1. Spend them one at a time.")
    Gap(4)
    if (full) MutedText("You are at full HP.")
    else if (s.hitDiceLeft == 0) MutedText("None left. They come back on a long rest.")
    else {
        SmallButton("Roll a Hit Die", {
            val r = Dice.roll("Hit Die: ${signed(con)} CON", Dice.parse("1d$sides"))
            roller.show(r.copy(flat = s.hitDieHealing(r.total) - r.total, expr = "1d$sides ${signed(con)}"))
            onSave(s.spendHitDie(r.total))
        })
        Gap(4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberField("My d$sides roll", own, { own = it.take(2) }, Modifier.width(130.dp))
            SmallButton(if (typed != null) "Add ${s.hitDieHealing(typed)} HP" else "Add", { onSave(s.spendHitDie(typed!!)); own = "" }, enabled = typed != null, color = Ink)
        }
    }
    if (c.hitDiceUsed > 0) SmallButton("Give one die back", { onSave(c.undoHitDie()) }, color = Muted)
}

/** One panel per `restPrompt` in the rules data that applies to this character. */
@Composable
fun RestPrompts(s: SheetInfo, rest: String, onSave: (Character) -> Unit, onRecover: () -> Unit = {}, onPrepareOne: () -> Unit = {}) {
    val roller = LocalRoller.current
    var used by remember { mutableStateOf(setOf<String>()) }
    var cantrip by remember { mutableStateOf(false) }
    var picks by remember { mutableStateOf<String?>(null) }
    for ((name, p) in s.restPrompts(rest)) Panel {
        Text(name, fontWeight = FontWeight.SemiBold)
        MutedText(p.text)
        Gap(4)
        when (p.action) {
            "arcaneRecovery" -> SmallButton("Recover spell slots", onRecover)
            "prepareOne" -> SmallButton("Swap a prepared spell", onPrepareOne)
            "cantrip" -> SmallButton("Swap a cantrip", { cantrip = true })
            "option" -> s.promptOptions(name)?.let { f ->
                val key = f.optionOf ?: f.name
                SelectField("Now", s.char.featureOptions[key], f.options!!.map { it.name }, { it }, { onSave(s.char.setOption(key, it)) }, Modifier.fillMaxWidth())
                if (f.optionRoll) SmallButton("Roll 1d${f.options!!.size}", {
                    val r = Dice.roll(name, Dice.parse("1d${f.options!!.size}"))
                    roller.show(r)
                    onSave(s.char.setOption(key, f.options!![r.total - 1].name))
                })
            }
            "use" -> s.promptFeature(name)?.let { f ->
                SmallButton(if (name in used) "Used" else "Use it", { onSave(s.char.useFeature(s, f)); used = used + name }, enabled = name !in used && s.canUse(f))
            }
            "expertise" -> SelectField("Expertise in", s.char.featureOptions[name], s.swapExpertiseOptions(name), { it },
                { onSave(s.char.setExpertise(name, it)) }, Modifier.fillMaxWidth())
        }
        p.action?.takeIf { it.startsWith("picks:") }?.let { a -> SmallButton("Change", { picks = a.removePrefix("picks:") }) }
        p.heal?.let { dice ->
            SmallButton("I ate it: $dice HP", {
                val r = Dice.roll(name, Dice.parse(dice))
                roller.show(r)
                onSave(s.char.heal(r.total))
                used = used + name
            }, enabled = name !in used && s.char.hitDiceUsed > 0)
        }
        if (p.tempHp.isNotEmpty()) {
            val n = s.restTempHp(p)
            SmallButton("Give me $n temporary HP", { onSave(s.char.gainTempHp(n)); used = used + name }, enabled = name !in used)
        }
    }
    picks?.let { t -> PicksDialog(s, t, { picks = null }) { onSave(it); picks = null } }
    if (cantrip) CantripDialog(s, { cantrip = false }) { onSave(it); cantrip = false }
}

@Composable
fun CantripDialog(s: SheetInfo, onDismiss: () -> Unit, note: String? = null, onSave: (Character) -> Unit) {
    var old by remember { mutableStateOf<String?>(null) }
    var new by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Swap a cantrip") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                note?.let { MutedText(it) }
                SelectField("Forget", old, s.char.cantrips, { it }, { old = it }, Modifier.fillMaxWidth())
                SelectField("Learn", new, s.newCantrips.map { it.name }, { it }, { new = it }, Modifier.fillMaxWidth())
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button({ onSave(s.char.swapCantrip(old!!, new!!)) }, enabled = old != null && new != null) { Text("Swap") } },
    )
}

// ---- Death saves ----

/** Death saves at 0 HP: marks, rolling in the app or typing the d20, and being stabilised. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeathSaveControls(s: SheetInfo, onSave: (Character) -> Unit, onOutcome: (DeathSaveOutcome) -> Unit = {}) {
    val c = s.char
    val ds = c.deathSaves
    val roller = LocalRoller.current
    val m = s.deathSaveMod
    val bonus = s.saveBonus("death")
    var own by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    var last by remember { mutableStateOf<DeathSaveOutcome?>(null) }
    fun save(d20: Int, plus: Int) {
        val (next, outcome) = s.deathSave(d20, plus)
        last = outcome
        own = ""; extra = ""
        onOutcome(outcome)
        onSave(next)
    }
    @Composable
    fun Marks(label: String, n: Int) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, Modifier.width(84.dp), style = MaterialTheme.typography.bodyMedium)
        repeat(3) { Dot(it < n) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            c.dead -> {
                Text("Dead", color = Danger, fontWeight = FontWeight.Bold)
                MutedText("Brought back by magic? Use Heal with the HP it gives.")
            }
            c.stable -> {
                Text("Stable at 0 HP", fontWeight = FontWeight.Bold)
                MutedText("Unconscious, but no more death saves unless you take damage. Without healing you regain 1 HP after 1d4 hours.")
                SmallButton("Regain 1 HP", { onSave(c.heal(1)) })
            }
            else -> {
                Text("Death saving throws", fontWeight = FontWeight.Bold)
                MutedText("One at the start of each of your turns. 10 or higher succeeds, 1 is two failures, 20 gives you 1 HP.")
                Marks("Successes", ds.successes)
                Marks("Failures", ds.failures)
                val mods = listOfNotNull(signed(bonus).takeIf { bonus != 0 }, m.extra.ifEmpty { null }).joinToString(" ")
                Button({
                    val r = Dice.d20("Death saving throw", bonus, m.dice, m.adv, m.dis)
                    roller.show(r)
                    save(r.d20!!, r.total - r.d20!!)
                }, Modifier.fillMaxWidth()) { Text(if (mods.isEmpty()) "Roll" else "Roll ($mods)") }
                if (s.deathSaveMin > 1) MutedText("A d20 of ${s.deathSaveMin - 1} or lower counts as ${s.deathSaveMin}.")
                val d = own.toIntOrNull()?.takeIf { it in 1..20 }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumberField("My d20", own, { own = it.take(2) }, Modifier.weight(1f))
                    // Bless dice rolled at the table; the fixed bonus is added by the app
                    if (m.dice.isNotEmpty()) NumberField(m.dice.joinToString(" "), extra, { extra = it.take(3) }, Modifier.weight(1f))
                    SmallButton("Enter", { save(d!!, bonus + (extra.toIntOrNull() ?: 0)) }, enabled = d != null, color = Ink)
                }
            }
        }
        last?.let { Text(it.label, fontWeight = FontWeight.SemiBold, color = if (it == DeathSaveOutcome.SUCCESS || it == DeathSaveOutcome.STABLE || it == DeathSaveOutcome.UP) Gold else Danger) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!c.dead && !c.stable) SmallButton("Someone stabilised me", { last = null; onSave(c.stabilise()) }, color = Ink)
            if (ds.successes > 0 || ds.failures > 0) SmallButton("Clear marks", { last = null; onSave(c.resetDeathSaves()) }, color = Muted)
        }
    }
}

/** Start of your turn at 0 HP: asks for the death save. */
@Composable
fun DeathSaveDialog(s: SheetInfo, onSave: (Character) -> Unit, onDismiss: () -> Unit) {
    var outcome by remember { mutableStateOf<DeathSaveOutcome?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your turn at 0 HP") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                val o = outcome
                if (o == null) DeathSaveControls(s, onSave) { outcome = it }
                else {
                    Text(o.label, fontWeight = FontWeight.Bold)
                    if (o != DeathSaveOutcome.UP) MutedText("Successes ${s.char.deathSaves.successes}, failures ${s.char.deathSaves.failures}.")
                }
            }
        },
        confirmButton = { Button(onDismiss) { Text(if (outcome == null) "Later" else "Done") } },
    )
}

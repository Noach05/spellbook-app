package app.spellbook.ui

import app.spellbook.core.gainableFeats
import app.spellbook.core.bookTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.Character
import app.spellbook.core.DARK_GIFT
import app.spellbook.core.Dice
import app.spellbook.core.Effect
import app.spellbook.core.Feat
import app.spellbook.core.Feature
import app.spellbook.core.INITIATIVE
import app.spellbook.core.RollResult
import app.spellbook.core.SheetFeature
import app.spellbook.core.SheetInfo
import app.spellbook.core.drawbackDc
import app.spellbook.core.addEffect
import app.spellbook.core.drawbackSpell
import app.spellbook.core.drawbacksAfter
import app.spellbook.core.endEffect
import app.spellbook.core.failDrawback
import app.spellbook.core.fullText
import app.spellbook.core.gainFeat
import app.spellbook.core.initiativeReroll
import app.spellbook.core.pickSpell
import app.spellbook.core.repeatSaves
import app.spellbook.core.setOption
import app.spellbook.core.toggle

/** Below a roll in the dice dialog: a drawback's save after a natural 1, or rerolling a low Initiative. */
@Composable
fun AfterRoll(s: SheetInfo, r: RollResult, onSave: (Character) -> Unit) {
    val roller = LocalRoller.current
    s.initiativeReroll(r)?.let { f ->
        SmallButton("${f.name}: reroll", { roller.d20("$INITIATIVE, rerolled", s.initiative, s.d20("initiative").copy(flat = 0)) })
    }
    for (f in s.drawbacksAfter(r)) DrawbackSave(s, f, onSave)
}

/** The save against a Dark Gift's drawback. Failing puts the effect on the sheet, or casts its spell. */
@Composable
fun DrawbackSave(s: SheetInfo, f: SheetFeature, onSave: (Character) -> Unit) {
    val d = f.drawback!!
    GiftSave(s, f.name, d.save, f.text, onFail = {
        val spell = s.drawbackSpell(f)
        onSave(s.failDrawback(f))
        when {
            spell != null -> "failed, you cast ${spell.name} without a slot."
            d.duration != null -> Dice.roll("", Dice.parse(d.duration!!.substringBefore(' '))).let { "failed for ${it.total} ${d.duration!!.substringAfter(' ')} (${d.duration!!.substringBefore(' ')}). The effect is on your sheet." }
            else -> "failed, the effect is on your sheet."
        }
    })
}

/** Save again against [e], which ends on a success. */
@Composable
fun RepeatSaveRow(s: SheetInfo, e: Effect, onSave: (Character) -> Unit) =
    GiftSave(s, e.name, e.repeatSave!!.save, "Save again to end it.", onPass = { onSave(s.char.endEffect(s.rules, e.id)); "saved, it ends." }) { "failed, it goes on." }

/** A save against DC 13 + proficiency bonus, rolled here or at the table. [onPass] and [onFail] return what to show. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GiftSave(s: SheetInfo, title: String, k: String, text: String?, onPass: () -> String = { "saved." }, onFail: () -> String) {
    var result by remember { mutableStateOf<String?>(null) }
    Panel {
        Text("$title: ${ABILITY_NAME[k]} save, DC ${s.drawbackDc}", color = Danger, fontWeight = FontWeight.Bold)
        text?.let { MutedText(it) }
        Gap(4)
        val done = result
        if (done != null) Text(done, fontWeight = FontWeight.SemiBold)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val m = s.d20("save", k)
            SmallButton("Roll the save", {
                if (m.autoFail) result = "Automatic: " + onFail()
                else {
                    val r = Dice.d20(title, s.saveBonus(k), m.dice, m.adv, m.dis)
                    result = "${r.expr} = ${r.total}: " + if (r.total >= s.drawbackDc) onPass() else onFail()
                }
            })
            SmallButton("I saved", { result = onPass().replaceFirstChar(Char::uppercase) }, color = Ink)
            SmallButton("I failed", { result = onFail().replaceFirstChar(Char::uppercase) }, color = Ink)
        }
    }
}

/** Before a short rest with Poisoned Roots: failing the save means the rest gives nothing. */
@Composable
fun RestSaveDialog(s: SheetInfo, f: Feature, onDismiss: () -> Unit, onRest: () -> Unit) {
    var passed by remember { mutableStateOf<Boolean?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(f.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GiftSave(s, "Short rest", f.restSave!!.save, f.text, onPass = { passed = true; "saved, the rest counts." }) { passed = false; "failed, this rest gives no benefits." }
                if (passed == null) OutlinedButton(onRest, Modifier.fillMaxWidth()) { Text("I'm outside that area") }
            }
        },
        dismissButton = { if (passed == null) TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { if (passed != null) Button(if (passed == true) onRest else onDismiss) { Text(if (passed == true) "Rest" else "OK") } },
    )
}

/** End of your turn: saves that can end an effect, then the next turn. */
@Composable
fun TurnEndDialog(s: SheetInfo, onSave: (Character) -> Unit, onDismiss: () -> Unit, onNext: () -> Unit) {
    val saves = remember { s.repeatSaves("turnEnd") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("End of your turn") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (e in saves) RepeatSaveRow(s, e, onSave) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button(onNext) { Text("Next turn") } },
    )
}

/** Picks that still have to be made: a Dark Gift's catalyst, or options and spells an imported character lacks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpenChoices(s: SheetInfo, onSave: (Character) -> Unit) {
    PickPanels(s, onSave, openOnly = true)
    for (f in s.openChoices) Panel {
        Text("Choose: ${f.name}", fontWeight = FontWeight.SemiBold)
        f.text?.let { MutedText(it) }
        for (o in f.options!!) ChoiceWithText(false, o.name, o.text ?: "") { onSave(s.char.setOption(f.name, o.name)) }
        if (f.optionRoll) SmallButton("Roll 1d${f.options!!.size}", { onSave(s.char.setOption(f.name, f.options!!.random().name)) })
    }
    for (p in s.openSpellPicks) Panel {
        Text("Choose: ${p.source}", fontWeight = FontWeight.SemiBold)
        SelectField(if (p.level == 0) "${p.count} cantrip${if (p.count > 1) "s" else ""}" else "${p.count} level ${p.level} spell${if (p.count > 1) "s" else ""}",
            null, p.options.map { it.name }, { it }, { onSave(s.char.pickSpell(p, it)) }, Modifier.fillMaxWidth())
    }
}

/** The table of an active effect (Shadow's Will): roll here, or read off your own roll. */
@Composable
fun EffectTablePanel(s: SheetInfo, e: Effect, onSave: (Character) -> Unit) {
    val t = e.table ?: return
    var roll by remember { mutableStateOf<Int?>(null) }
    Panel {
        Text("${e.name} (${t.dice})", color = Danger, fontWeight = FontWeight.Bold)
        MutedText("Roll, or tap the result you rolled.")
        var from = 1
        for (row in t.rows) {
            val label = if (from == row.max) "$from" else "$from–${row.max}"
            ChoiceWithText(roll?.let { t.row(it) } == row, label, row.text) {
                roll = row.max
                row.effect?.let(s.rules::effect)?.let { onSave(s.char.addEffect(it)) }
            }
            from = row.max + 1
        }
        SmallButton("Roll ${t.dice}", {
            val n = Dice.roll(e.name, Dice.parse(t.dice)).total
            roll = n
            t.row(n)?.effect?.let(s.rules::effect)?.let { onSave(s.char.addEffect(it)) }
        })
    }
}

/** A Dark Gift the DM bestows during the adventure, with the choices it asks for. */
@Composable
fun GiftDialog(s: SheetInfo, onDismiss: () -> Unit, onSave: (Character) -> Unit) {
    val gifts = s.gainableFeats
    val feats = gifts.any { it.category != DARK_GIFT }
    var gift by remember { mutableStateOf<Feat?>(null) }
    var skills by remember { mutableStateOf(listOf<String>()) }
    var expertise by remember { mutableStateOf<String?>(null) }
    val g = gift
    val skillChoice = g?.choice?.takeIf { it.type == "skills" }
    val skillOptions = (skillChoice?.options(s.rules.skillNames) ?: emptyList()).filter { it !in s.char.skills }
    val need = minOf(skillChoice?.count ?: 0, skillOptions.size)
    val expertiseOptions = s.rules.skillNames.filter { (it in s.char.skills || it in skills) && s.skillRank(it) < 2 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (feats) "Add a feat" else "Gain a Dark Gift") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText((if (feats) "The Origin feat of Lessons of the First Ones, or a" else "For a") + " gift your DM gives you during the adventure.")
                for (f in gifts) ChoiceWithText(g?.name == f.name, f.name, f.fullText, f.bookTag) { gift = f; skills = emptyList(); expertise = null }
                if (need > 0) {
                    Text("Choose $need skills: ${skills.size}/$need", fontWeight = FontWeight.SemiBold)
                    for (n in skillOptions) ChoiceButton(n in skills, n, {
                        skills = toggle(skills, n, need)
                        if (expertise !in s.char.skills + skills) expertise = null
                    })
                }
                if (g?.swapExpertise == true) SelectField("Expertise in", expertise, expertiseOptions, { it }, { expertise = it }, Modifier.fillMaxWidth())
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button({ onSave(s.char.gainFeat(g!!, skills, expertise)) },
                enabled = g != null && skills.size == need && (!g.swapExpertise || expertise != null)) { Text("Take it") }
        },
    )
}

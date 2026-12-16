package app.spellbook.ui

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
import app.spellbook.core.Feat
import app.spellbook.core.INITIATIVE
import app.spellbook.core.RollResult
import app.spellbook.core.SheetFeature
import app.spellbook.core.SheetInfo
import app.spellbook.core.drawbackDc
import app.spellbook.core.drawbackSave
import app.spellbook.core.drawbacksAfter
import app.spellbook.core.failDrawback
import app.spellbook.core.fullText
import app.spellbook.core.gainFeat
import app.spellbook.core.initiativeReroll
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

/** The save against a Dark Gift's drawback: rolled here, or at the table. Failing puts the effect on the sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DrawbackSave(s: SheetInfo, f: SheetFeature, onSave: (Character) -> Unit) {
    val k = f.drawback!!.save
    var result by remember { mutableStateOf<String?>(null) }
    Panel {
        Text("${f.name}: ${ABILITY_NAME[k]} save, DC ${s.drawbackDc}", color = Danger, fontWeight = FontWeight.Bold)
        f.text?.let { MutedText(it) }
        Gap(4)
        val done = result
        if (done != null) Text(done, fontWeight = FontWeight.SemiBold)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val m = s.d20("save", k)
            SmallButton("Roll the save", {
                if (m.autoFail) { result = "You fail automatically."; onSave(s.failDrawback(f)) }
                else {
                    val r = Dice.d20(f.name, s.saveBonus(k), m.dice, m.adv, m.dis)
                    result = "${r.expr} = ${r.total}: " + if (r.total >= s.drawbackDc) "saved." else "failed, the effect is on your sheet."
                    onSave(s.drawbackSave(f, r.total))
                }
            })
            SmallButton("I saved", { result = "Saved." }, color = Ink)
            SmallButton("I failed", { result = "Failed, the effect is on your sheet."; onSave(s.failDrawback(f)) }, color = Ink)
        }
    }
}

/** A Dark Gift the DM bestows during the adventure, with the choices it asks for. */
@Composable
fun GiftDialog(s: SheetInfo, onDismiss: () -> Unit, onSave: (Character) -> Unit) {
    val gifts = s.rules.feats.filter { it.category == DARK_GIFT && it.name !in s.char.feats }
    var gift by remember { mutableStateOf<Feat?>(null) }
    var skills by remember { mutableStateOf(listOf<String>()) }
    var expertise by remember { mutableStateOf<String?>(null) }
    val g = gift
    val skillOptions = s.rules.skillNames.filter { it !in s.char.skills }
    val need = minOf(g?.choice?.takeIf { it.type == "skills" }?.count ?: 0, skillOptions.size)
    val expertiseOptions = s.rules.skillNames.filter { (it in s.char.skills || it in skills) && s.skillRank(it) < 2 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gain a Dark Gift") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("For a gift your DM gives you during the adventure.")
                for (f in gifts) ChoiceWithText(g?.name == f.name, f.name, f.fullText) { gift = f; skills = emptyList(); expertise = null }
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

package app.spellbook.ui

import app.spellbook.core.bookTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.spellbook.core.Character
import app.spellbook.core.DRAWBACK
import app.spellbook.core.Effect
import app.spellbook.core.SheetInfo
import app.spellbook.core.addEffect
import app.spellbook.core.drawbacks
import app.spellbook.core.endConcentration
import app.spellbook.core.endEffect
import app.spellbook.core.endSpellEffects
import app.spellbook.core.setEffectLevel
import app.spellbook.core.signed

/**
 * Effects tab: every condition and spell effect can be switched on or off. The Stats and Battle tabs take the active
 * ones into account (AC, saves, speed, actions).
 */
@Composable
fun EffectsTab(s: SheetInfo, onSave: (Character) -> Unit) {
    val c = s.char
    val rules = s.rules
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section("Concentration")
        if (c.concentration == null) MutedText("Not concentrating. Casting a Concentration spell sets it; casting another one replaces it.")
        else Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.concentration ?: "", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                SmallButton("End concentration", { onSave(c.endConcentration(rules)) })
            }
            Text("Your concentration save: ${signed(s.saveBonus("con"))}${s.concentrationMod.extra.let { if (it.isEmpty()) "" else " $it" }}", style = MaterialTheme.typography.bodyMedium)
            MutedText("When you take damage: CON save, DC 10 or half the damage (max 30). Use Take damage on the Stats or Battle tab and the app asks for it. Incapacitated ends it.")
            if (s.incapacitated) Text("You are Incapacitated: concentration ends.", color = Danger, style = MaterialTheme.typography.bodySmall)
        }

        DefencesSection(s, onSave)

        val spellFx = rules.effects.filter { it.kind == "spell" }
        Section("Spell effects", "${spellFx.count { it.id in c.conditions }} active")
        Button({ onSave(c.endSpellEffects(rules)) }, Modifier.fillMaxWidth(), enabled = spellFx.any { it.id in c.conditions }) { Text("End all spell effects") }
        for (e in spellFx) EffectRow(s, e, onSave)

        Section("Conditions")
        for (e in rules.effects.filter { it.kind == "condition" }) EffectRow(s, e, onSave)

        // Drawbacks only for characters who have the Dark Gift
        val mine = s.drawbacks.mapNotNull { it.drawback?.effect } + c.conditions.keys
        val other = rules.effects.filter { it.kind != "spell" && it.kind != "condition" && (it.kind != DRAWBACK || it.id in mine) }
        if (other.isNotEmpty()) {
            Section("Other")
            for (e in other) EffectRow(s, e, onSave)
        }
    }
}

@Composable
private fun EffectRow(s: SheetInfo, e: Effect, onSave: (Character) -> Unit) {
    val c = s.char
    val on = e.id in c.conditions
    val implied = e.id in s.impliedOnly
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TitleRow(e.name, e.bookTag, if (on || implied) Red else Ink)
                if (implied) MutedText("Comes with " + s.effects.filter { e.id in it.implies }.joinToString { it.name })
                if (e.spell != null && c.concentration == e.spell) MutedText("Your concentration")
            }
            if (e.levels > 0) {
                val lvl = c.conditions[e.id] ?: 0
                SmallButton("−", { onSave(c.setEffectLevel(e, lvl - 1)) }, enabled = lvl > 0)
                Text("$lvl", Modifier.width(28.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                SmallButton("+", { onSave(c.setEffectLevel(e, lvl + 1)) }, enabled = lvl < e.levels)
                Box(Modifier.width(4.dp))
            } else Switch(
                on, { v -> onSave(if (v) c.addEffect(e) else c.endEffect(s.rules, e.id)) },
                colors = SwitchDefaults.colors(checkedTrackColor = Red),
            )
        }
        if (on || implied || e.levels > 0) Text(e.text, style = MaterialTheme.typography.bodySmall, color = Muted)
        if (on && e.table != null) EffectTablePanel(s, e, onSave)
        e.endsInto?.let { into -> if (on) MutedText("Ending it applies ${s.rules.effect(into)?.name ?: into}.") }
        if (on && e.turns != null) MutedText("Ends by itself: press Next turn on the Battle tab.")
    }
}

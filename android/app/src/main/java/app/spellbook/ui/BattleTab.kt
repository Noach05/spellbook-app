package app.spellbook.ui

import app.spellbook.core.useOption
import app.spellbook.core.use
import app.spellbook.core.hasControls
import app.spellbook.core.FeatureRoll
import app.spellbook.core.bookTag
import app.spellbook.core.spendHitDie
import app.spellbook.core.hitDiceLeft
import app.spellbook.core.dying
import app.spellbook.core.Dice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITIES
import app.spellbook.core.BattleOption
import app.spellbook.core.Character
import app.spellbook.core.Economy
import app.spellbook.core.SheetFeature
import app.spellbook.core.SheetInfo
import app.spellbook.core.battleOptions
import app.spellbook.core.dash
import app.spellbook.core.move
import app.spellbook.core.nextTurn
import app.spellbook.core.repeatSaves
import app.spellbook.core.signed
import app.spellbook.core.undoAction
import app.spellbook.core.useAction
import app.spellbook.core.useBonus
import app.spellbook.core.useReaction

/**
 * Battle tab: track movement, actions, Bonus Action and Reaction for this turn, with lists of what you can do.
 * Conditions change what is allowed (Haste: 2 actions and double speed; Slow: an action or a Bonus Action, no
 * Reactions; Incapacitated, e.g. Stunned: nothing but saving throws).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BattleTab(s: SheetInfo, onSave: (Character) -> Unit, onHp: (HpMode) -> Unit, onDeathSave: () -> Unit, onIntervene: (Economy) -> Unit, onCast: (CastRequest) -> Unit) {
    val c = s.char
    val t = c.turn
    var list by rememberSaveable { mutableStateOf(Economy.ACTION) }
    var turnEnd by remember { mutableStateOf(false) }
    var pool by remember { mutableStateOf<SheetFeature?>(null) }
    var extra by remember { mutableStateOf(mapOf<String, Boolean>()) } // extra damage the player switched on or off this turn
    val hits = s.hitRolls.filter { (_, r) -> extra[r.label] ?: (r.always || r.effect != null) }.map { it.second }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.incapacitated) Panel {
            val why = s.effects.filter { it.incapacitated || "incapacitated" in it.implies }.filter { it.id != "incapacitated" }.joinToString { it.name }
            Text("Incapacitated${if (why.isNotEmpty()) " ($why)" else ""}", color = Danger, fontWeight = FontWeight.Bold)
            MutedText("You can't take actions, Bonus Actions or Reactions. You can still make saving throws.")
        }

        HpPanel(s, onSave, onHp)
        for (e in s.effects) if (e.table != null) key(e.id) { EffectTablePanel(s, e, onSave) }

        Panel {
            Text("Saving throws", fontWeight = FontWeight.SemiBold)
            Gap(4)
            SaveButtons(s)
        }

        // Movement
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Movement", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("${t.moved} / ${s.movementMax} ft used", style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(
                progress = { if (s.movementMax == 0) 1f else t.moved.toFloat() / s.movementMax },
                modifier = Modifier.fillMaxWidth().height(8.dp).padding(vertical = 2.dp), color = Red, trackColor = Line,
            )
            Gap(4)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallButton("−5", { onSave(c.move(-5, s.movementMax)) }, enabled = t.moved > 0, color = Ink)
                SmallButton("+5", { onSave(c.move(5, s.movementMax)) }, enabled = s.movementLeft >= 5)
                SmallButton("+10", { onSave(c.move(10, s.movementMax)) }, enabled = s.movementLeft >= 10)
                SmallButton("+30", { onSave(c.move(30, s.movementMax)) }, enabled = s.movementLeft >= 30)
            }
            if (s.speed == 0) MutedText("Speed 0: " + s.effects.filter { it.speedZero }.joinToString { it.name })
            if (t.dashes > 0) MutedText("Dashed ${t.dashes}×: ${s.dashSpeed} ft of base movement added each time.")
        }

        // Action economy
        Panel {
            Text("This turn", fontWeight = FontWeight.SemiBold)
            Gap(4)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((j, label) in s.actionLabels.withIndex()) {
                    val used = t.actions > j
                    EconomyChip(label, used, enabled = used || (s.canAction && t.actions == j)) {
                        onSave(if (used) c.undoAction() else c.useAction())
                    }
                }
                EconomyChip("Bonus Action", t.bonus, enabled = t.bonus || s.canBonus) { onSave(c.useBonus(!t.bonus)) }
                EconomyChip("Reaction", t.reaction, enabled = t.reaction || s.canReaction) { onSave(c.useReaction(!t.reaction)) }
            }
            if (s.effects.any { it.extraAction }) MutedText("Haste action: only Attack (one attack), Dash, Disengage, Hide or Utilize.")
            if (s.effects.any { it.actionOrBonus }) MutedText("Slowed: an action or a Bonus Action this turn, not both; no Reactions; only one attack.")
            else if (s.noReactions && !s.incapacitated) MutedText("You can't take Reactions.")
            Gap(4)
            fun next() { extra = emptyMap(); onSave(c.nextTurn(s.rules)); if (c.dying) onDeathSave() }
            if (turnEnd) TurnEndDialog(s, onSave, { turnEnd = false }) { turnEnd = false; next() }
            Button({ if (s.repeatSaves("turnEnd").isNotEmpty()) turnEnd = true else next() }, Modifier.fillMaxWidth()) { Text("Next turn (reset)") }
            MutedText("Next turn resets movement and actions, and counts down effects like Shield, Dodge and Haste's lethargy.")
        }

        // Channel Divinity: one tap to everything it can be spent on
        for (f in s.features) {
            if (s.opensPool(f)) Panel(onClick = { pool = f }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(f.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    UsesLeft(s.usesLeft(f), f.max)
                }
                MutedText("Tap to use it for: ${(listOfNotNull("spell slots".takeIf { f.action == "fontOfMagic" }) + s.poolOptions(f).map { it.name }).joinToString()}.")
            }
        }
        pool?.let { PoolDialog(s, it, true, onSave) { pool = null } }

        Segmented(listOf(Economy.ACTION to "Actions", Economy.BONUS to "Bonus actions", Economy.REACTION to "Reactions"), list) { list = it }
        val available = when (list) { Economy.ACTION -> s.canAction; Economy.BONUS -> s.canBonus; Economy.REACTION -> s.canReaction }
        if (!available) MutedText(if (s.incapacitated) "Incapacitated: nothing to do but saving throws." else "Already used this turn (or not allowed).")
        if (list != Economy.REACTION && s.casts) MutedText("You can expend only one spell slot per turn to cast a spell (cantrips and free casts are fine).")
        if (list == Economy.ACTION && s.hitRolls.isNotEmpty()) Panel {
            Text("Extra damage on a hit", fontWeight = FontWeight.SemiBold)
            MutedText("What is on is added to the damage buttons of your weapons. Uses are counted at the feature itself. Next turn resets this.")
            Gap(4)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((_, r) in s.hitRolls) ChoiceButton(r in hits, { extra = extra + (r.label to (r !in hits)) }) {
                    Text("${r.label} ${s.rollExpr(r)}${if (r.type.isEmpty()) "" else " " + r.type.lowercase()}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        for (o in s.battleOptions(list)) OptionRow(s, o, available || o.anytime, hits, onSave, onIntervene, { pool = it }, onCast)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaveButtons(s: SheetInfo) {
    val roller = LocalRoller.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (k in ABILITIES) {
            val m = s.d20("save", k)
            SmallButton("${k.uppercase()} ${if (m.autoFail) "fails" else signed(s.saveBonus(k)) + (if (m.extra.isNotEmpty()) " ${m.extra}" else "")}",
                { roller.d20("${k.uppercase()} save", s.saveBonus(k), m) })
        }
    }
}

@Composable
private fun EconomyChip(label: String, used: Boolean, enabled: Boolean, onClick: () -> Unit) =
    ChoiceButton(!used && enabled, { if (enabled) onClick() }) {
        Text(
            (if (used) "✓ " else "") + label, style = MaterialTheme.typography.labelLarge,
            color = if (!enabled) Muted else if (used) Muted else Ink,
            textDecoration = if (used) TextDecoration.LineThrough else null,
        )
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionRow(s: SheetInfo, o: BattleOption, available: Boolean, hits: List<FeatureRoll>, onSave: (Character) -> Unit, onIntervene: (Economy) -> Unit, onPool: (SheetFeature) -> Unit, onCast: (CastRequest) -> Unit) {
    val c = s.char
    val roller = LocalRoller.current
    Panel {
        TitleRow(o.name, o.spell?.bookTag ?: o.weapon?.bookTag ?: o.feature?.book)
        if (o.detail.isNotEmpty()) Text(o.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
        // Features with uses or dice (Channel Divinity...): using one also marks the action
        val f = o.feature
        if (f != null && f.hasControls) FeatureControls(s, f, onSave, available) {
            if (f.action == "divineIntervention") onIntervene(o.economy)
            else if (s.opensPool(f)) onPool(f)
            else onSave(c.useOption(s, o))
        } else {
        o.weapon?.let(s::masteryOf)?.let { MutedText("${it.name}: ${it.text}") }
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                o.weapon != null -> {
                    val w = o.weapon!!
                    SmallButton("Attack ${signed(s.weaponAttack(w))}", {
                        roller.d20("${w.name} attack", s.weaponAttack(w), s.d20("weaponAttack"))
                        if (c.turn.actions == 0 && s.canAction) onSave(c.useAction())
                    }, enabled = available || c.turn.actions > 0 && !s.incapacitated)
                    for ((j, option) in s.weaponDice(w).withIndex()) {
                        val label = option.first
                        val d = s.hitDamage(w, j, hits)
                        SmallButton("Dmg ${d}", { roller.damage("${w.name}: ${label}", d) }, color = Ink)
                        SmallButton("Crit", { roller.damage("${w.name}: ${label}", d, crit = true) }, color = Ink)
                    }
                }
                o.spell != null -> SmallButton("Cast", { onCast(CastRequest(o.spell!!, o.economy)) }, enabled = available)
                o.special == "dash" -> SmallButton("Dash", { onSave(c.dash()) }, enabled = available)
                // Durable: a Hit Die as a Bonus Action, without CON
                f?.action == "speedyRecovery" -> SmallButton("Spend a Hit Die (${s.hitDiceLeft} left)", {
                    val r = Dice.roll("Speedy Recovery", Dice.parse("1d${s.cls.hitDie}"))
                    roller.show(r)
                    onSave(s.spendHitDie(r.total, addCon = false).use(o.economy))
                }, enabled = available && s.hitDiceLeft > 0 && c.hp.current in 1 until c.hp.total)
                else -> SmallButton("Use", { onSave(c.useOption(s, o)) }, enabled = available)
            }
        }
        }
    }
}

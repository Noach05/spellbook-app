package app.spellbook.ui

import app.spellbook.core.recoveryName
import app.spellbook.core.preparePrompt
import app.spellbook.core.prepareNote
import app.spellbook.core.hasControls
import app.spellbook.core.gainableFeats
import app.spellbook.core.bookTag
import app.spellbook.core.killOutright
import app.spellbook.core.hitDiceLeft
import app.spellbook.core.canRest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.spellbook.core.ABILITIES
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.Character
import app.spellbook.core.Dice
import app.spellbook.core.Economy
import app.spellbook.core.Rules
import app.spellbook.core.DamageResult
import app.spellbook.core.DARK_GIFT
import app.spellbook.core.INITIATIVE
import app.spellbook.core.SheetFeature
import app.spellbook.core.SheetInfo
import app.spellbook.core.restSaves
import app.spellbook.core.Spell
import app.spellbook.core.adjustSlot
import app.spellbook.core.afterCast
import app.spellbook.core.canRecover
import app.spellbook.core.cast
import app.spellbook.core.castFree
import app.spellbook.core.endConcentration
import app.spellbook.core.fmtNum
import app.spellbook.core.learn
import app.spellbook.core.learnAndPay
import app.spellbook.core.levelName
import app.spellbook.core.lineageTrait
import app.spellbook.core.longRest
import app.spellbook.core.mod
import app.spellbook.core.recover
import app.spellbook.core.recoveryTotal
import app.spellbook.core.roll
import app.spellbook.core.rollPortent
import app.spellbook.core.setInspiration
import app.spellbook.core.setLineage
import app.spellbook.core.setPortent
import app.spellbook.core.setWard
import app.spellbook.core.shortRest
import app.spellbook.core.signed
import app.spellbook.core.spendUse
import app.spellbook.core.totalCp
import app.spellbook.core.useAction
import app.spellbook.core.useBonus
import app.spellbook.core.usePortent
import app.spellbook.core.useReaction
import app.spellbook.core.wardCharge
import app.spellbook.core.wardSpendSlot
import app.spellbook.core.ComponentCheck
import app.spellbook.core.checkComponents
import app.spellbook.core.needsMaterial
import app.spellbook.core.useMaterials
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A spell being cast. From the Battle tab, [economy] is marked as used when it is cast. [intervention]: cast through
 * Divine Intervention, without a slot.
 */
data class CastRequest(val spell: Spell, val economy: Economy? = null, val intervention: Boolean = false)

@Composable
fun SheetScreen(rules: Rules, char: Character, onSave: (Character) -> Unit, onLevelUp: () -> Unit, components: Boolean, componentsTold: Boolean, onComponentsTold: () -> Unit) = WithDice({ r -> AfterRoll(SheetInfo(rules, char), r, onSave) }) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var casting by remember { mutableStateOf<CastRequest?>(null) }
    var restDone by remember { mutableStateOf(false) }
    var prep by remember { mutableStateOf<List<String>?>(null) }
    var prepOne by remember { mutableStateOf(false) } // Memorize Spell: swap a single prepared spell
    var shortRest by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf<List<Int>?>(null) }
    var deathSave by remember { mutableStateOf(false) }
    var killed by remember { mutableStateOf<String?>(null) } // what stopped an instant kill, "" for nothing
    // Divine Intervention's spell list is open; the request holds the part of the turn it uses, if any
    var intervene by remember { mutableStateOf(false) }
    var interveneEconomy by remember { mutableStateOf<Economy?>(null) }
    var hpMode by remember { mutableStateOf<HpMode?>(null) }
    var aftermath by remember { mutableStateOf<DamageResult?>(null) }
    var tellComponents by remember { mutableStateOf(false) }
    val roller = LocalRoller.current
    val fx = LocalFx.current
    val s = SheetInfo(rules, char)
    var restSave by remember { mutableStateOf(false) } // Poisoned Roots: a save before the rest counts
    fun startShortRest() { onSave(char.shortRest(s)); shortRest = true }
    if (restSave) s.restSaves("short").firstOrNull()?.let { f -> RestSaveDialog(s, f, { restSave = false }) { restSave = false; startShortRest() } }
    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Bg, contentColor = Red, edgePadding = 0.dp) {
            listOf("Stats", "Battle", "Effects", "Abilities", "Spells", "Items").forEachIndexed { j, t ->
                Tab(selected = tab == j, onClick = { tab = j }, text = { Text(t.uppercase(), style = MaterialTheme.typography.titleSmall) },
                    unselectedContentColor = Muted)
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> StatsTab(rules, s, onSave, onLevelUp, onShortRest = { if (s.restSaves("short").isEmpty()) startShortRest() else restSave = true }, onLongRest = { onSave(char.longRest(s)); restDone = true }, onEffects = { tab = 2 }, onHp = { hpMode = it })
                1 -> BattleTab(s, onSave, onHp = { hpMode = it }, onDeathSave = { deathSave = true }, onIntervene = { interveneEconomy = it; intervene = true }) { casting = it }
                2 -> EffectsTab(s, onSave)
                3 -> AbilitiesTab(s, onSave) { interveneEconomy = null; intervene = true }
                4 -> SpellsTab(s, onSave, onCast = { casting = CastRequest(it) }, onPrepare = { prep = char.prepared })
                else -> InventoryTab(s, onSave)
            }
        }
    }
    casting?.let { req ->
        val sp = req.spell
        CastDialog(s, sp, ritualOnly = !req.intervention && sp in s.ritualOnly, intervention = req.intervention, components = components, onSave = onSave, onDismiss = { casting = null }) { lvl, ritual, free, self, check ->
            var c = if (check != null) char.useMaterials(check) else char
            if (!componentsTold) tellComponents = true
            var recall: Int? = null
            if (!free && !ritual && sp.level > 0 && s.spellRecall && lvl in 1..4) {
                val r = Dice.roll("Boon of Spell Recall: a $lvl keeps the slot", Dice.parse("1d4"))
                roller.show(r)
                recall = r.total
            }
            val source = if (req.intervention) s.features.find { it.action == "divineIntervention" } else null
            c = if (source != null) c.spendUse(source) else if (free) c.castFree(s, sp) else c.cast(s, sp, lvl, ritual, recall)
            c = c.afterCast(rules, sp, self, lvl, concentrate = !(free && source == null && s.freeWithoutConcentration(sp)))
            fx.cast(sp.name, sp.school)
            c = when (req.economy) {
                Economy.ACTION -> c.useAction()
                Economy.BONUS -> c.useBonus()
                Economy.REACTION -> c.useReaction()
                null -> c
            }
            onSave(c)
            casting = null
        }
    }
    if (tellComponents) AlertDialog(
        onDismissRequest = {},
        title = { Text("Material components are ${if (components) "on" else "off"}") },
        text = {
            Text((if (components) "The app checks that you have what a spell needs: a Component Pouch or focus, and materials with a price in your inventory. A material the spell consumes is taken out when you cast."
                else "The app doesn't check whether you have the materials a spell needs, and doesn't use them up.") +
                " Not every DM plays with this rule: you can change it in Settings, on the character list.")
        },
        confirmButton = { Button({ tellComponents = false; onComponentsTold() }) { Text("Got it") } },
    )
    if (intervene) InterventionDialog(s, { intervene = false }) { sp ->
        casting = CastRequest(sp, interveneEconomy, intervention = true)
        intervene = false
    }
    hpMode?.let { m ->
        HpDialog(s, m, { hpMode = null }, onDamage = { r -> onSave(r.character); hpMode = null; aftermath = r.takeIf { it.needsAttention } },
            onKilled = { val (c, by) = s.killOutright(); onSave(c); hpMode = null; killed = by ?: "" }) { onSave(it); hpMode = null }
    }
    aftermath?.let { r -> AftermathDialog(s, r, onSave, onSaver = { onSave(it.character); aftermath = it }) { aftermath = null } }
    killed?.let { by ->
        AlertDialog({ killed = null }, title = { Text(if (by.isEmpty()) "You died" else "$by saves you") },
            text = { Text(if (by.isEmpty()) "Heal brings you back when someone revives you." else "The effect that would kill you does nothing, and $by ends.") },
            confirmButton = { Button({ killed = null }) { Text("OK") } })
    }
    if (deathSave) DeathSaveDialog(s, onSave) { deathSave = false }
    if (shortRest) ShortRestDialog(s, onSave, onRecover = { recovery = s.slots.map { 0 } }, onPrepareOne = { prepOne = true; prep = char.prepared }) { shortRest = false }
    recovery?.let { a -> ArcaneRecoveryDialog(s, a, { recovery = it }, { recovery = null }) { onSave(char.recover(s, a)); recovery = null } }
    if (restDone) LongRestDialog(s, onSave, onPrepare = { prepOne = s.cls.prepareWhen == "one"; prep = char.prepared }) { restDone = false }
    prep?.let { draft -> PrepareDialog(s, draft, prepOne, { prep = it }, { prep = null; prepOne = false }) { onSave(char.copy(prepared = draft)); prep = null; prepOne = false } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsTab(rules: Rules, s: SheetInfo, onSave: (Character) -> Unit, onLevelUp: () -> Unit, onShortRest: () -> Unit, onLongRest: () -> Unit, onEffects: () -> Unit, onHp: (HpMode) -> Unit) {
    val c = s.char
    val roller = LocalRoller.current
    var newName by remember { mutableStateOf<String?>(null) }
    newName?.let { n ->
        AlertDialog(
            onDismissRequest = { newName = null },
            title = { Text("Change the name") },
            text = { OutlinedTextField(n, { newName = it }, label = { Text("Character name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            dismissButton = { TextButton({ newName = null }) { Text("Cancel") } },
            confirmButton = { Button({ onSave(c.copy(name = n.trim())); newName = null }, enabled = n.isNotBlank()) { Text("Save") } },
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Surface(color = Bar, shape = RoundedCornerShape(bottomStart = 60.dp, bottomEnd = 60.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(top = 12.dp, bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Portrait, name and Level up at the top
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Portrait(c, onSave)
                    Column(Modifier.weight(1f).clickable(onClickLabel = "Change the name") { newName = c.name }.padding(horizontal = 12.dp)) {
                        Text(c.name, style = MaterialTheme.typography.titleLarge, fontFamily = Heading, color = OnBar, maxLines = 1)
                        Text(listOfNotNull(c.race, s.cls.name, s.subclass?.name, "level ${c.level}").joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium, color = OnBar.copy(alpha = 0.75f), maxLines = 2)
                        Text("Edit name", style = MaterialTheme.typography.labelSmall, color = Gold)
                    }
                    if (s.canLevelUp) Button(onLevelUp, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Level up") }
                }
                Gap(12)
                Row(horizontalArrangement = Arrangement.SpaceAround) {
                    val init = s.d20("initiative")
                    for ((label, value, onTap) in listOf(
                        Triple("Armour class", "${s.armourClass}", null),
                        Triple("Hit points", "${c.hp.current}/${c.hp.total}", null),
                        Triple("Initiative", signed(s.initiative) + if (init.extra.isNotEmpty()) "*" else "", { roller.d20(INITIATIVE, s.initiative, init.copy(flat = 0)) }),
                        Triple("Speed", "${s.speed} ft", null),
                    )) {
                        Column(Modifier.weight(1f).let { if (onTap != null) it.clickable { onTap() } else it }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = OnBar.copy(alpha = 0.7f), maxLines = 1)
                            Text(value, style = MaterialTheme.typography.headlineSmall, color = OnBar, maxLines = 1)
                        }
                    }
                }
                Text("AC: ${s.armourSource} · tap Initiative to roll", style = MaterialTheme.typography.labelSmall, color = OnBar.copy(alpha = 0.6f))
                c.concentration?.let { Text("Concentrating on $it", style = MaterialTheme.typography.labelMedium, color = Gold) }
            }
        }
        if (s.effects.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clickable { onEffects() },
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (e in s.effects) Tag(if (e.id == "exhaustion") "${e.name} ${s.exhaustion}" else e.name, if (e.kind == "condition") Danger else Red, outlined = true)
        }
        if (s.openChoices.isNotEmpty() || s.openSpellPicks.isNotEmpty() || s.pickGroups.any { it.open > 0 }) Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { OpenChoices(s, onSave) }
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { HpPanel(s, onSave, onHp) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onShortRest, Modifier.weight(1f), enabled = c.canRest) { Text("Short rest") }
            OutlinedButton(onLongRest, Modifier.weight(1f), enabled = c.canRest) { Text("Long rest") }
        }
        Box(Modifier.padding(horizontal = 16.dp)) {
            MutedText(if (c.canRest) "Hit Dice: ${s.hitDiceLeft} / ${c.level} d${s.cls.hitDie}" else "You need at least 1 HP to start a rest.")
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Heroic Inspiration", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            if (c.heroicInspiration) SmallButton("Have it · tap to use", { onSave(c.setInspiration(false)) })
            else SmallButton(if (s.inspirationOnLongRest) "None (back on long rest) · gain" else "None · gain", { onSave(c.setInspiration(true)) }, color = Muted)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (row in ABILITIES.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (k in row) AbilityTile(ABILITY_NAME.getValue(k), signed(mod(s.ability(k))), s.ability(k), Modifier.weight(1f)) {
                    roller.d20("${ABILITY_NAME[k]} check", mod(s.ability(k)) + s.d20("check", k).flat, s.d20("check", k))
                }
            }
        }
        if (s.attunedCount > 0) Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { AttunedItems(s, onSave) }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Section("Saving throws", "Proficiency +${s.pb}")
            MutedText("Tap a row to roll. Conditions and spell effects are included.")
            FramedBox(Modifier.fillMaxWidth(), strong = true) {
                for (k in ABILITIES) {
                    val m = s.d20("save", k)
                    StatRow(if (s.saveProficient(k)) 1 else 0, ABILITY_NAME.getValue(k), null, signed(s.saveBonus(k)), m.extra) {
                        roller.d20("${ABILITY_NAME[k]} save", s.saveBonus(k), m)
                    }
                }
            }
            Section("Skills")
            MutedText("Filled diamond: proficient. With a ring: expertise.")
            FramedBox(Modifier.fillMaxWidth(), strong = true) {
                for (sk in rules.skills) {
                    val m = s.skillCheck(sk)
                    StatRow(s.skillRank(sk.name), sk.name, sk.ability.uppercase(), signed(s.skillBonus(sk)), m.extra) { roller.d20(sk.name, s.skillBonus(sk), m) }
                }
            }
            if (!s.canLevelUp) MutedText("Maximum level (${s.cls.maxLevel}).")
        }
    }
}

@Composable
private fun StatRow(rank: Int, label: String, tag: String?, value: String, extra: String = "", onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable { onClick() } else it }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        ProfMark(rank)
        Text("  $label", style = MaterialTheme.typography.bodyMedium)
        if (tag != null) Text("  $tag", style = MaterialTheme.typography.labelSmall, color = Muted)
        Box(Modifier.weight(1f))
        if (extra.isNotEmpty()) Text("$extra  ", style = MaterialTheme.typography.labelSmall, color = Red)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AbilitiesTab(s: SheetInfo, onSave: (Character) -> Unit, onIntervene: () -> Unit) {
    var arc by remember { mutableStateOf<List<Int>?>(null) }
    var portentOpen by remember { mutableStateOf(false) }
    var gift by remember { mutableStateOf(false) }
    var pool by remember { mutableStateOf<SheetFeature?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.needsLineage) s.race?.lineageTrait?.let { t ->
            Panel {
                Text("Choose your ${t.name}", fontWeight = FontWeight.SemiBold)
                MutedText("Not chosen yet. Pick one to get its spells and traits.")
                Gap(4)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (l in t.lineage!!) SmallButton(l.name, { onSave(s.char.setLineage(l.id)) })
                }
            }
        }
        PickPanels(s, onSave)
        for (a in s.features) Panel(onClick = if (!s.opensPool(a)) null else { { pool = a } }) {
            TitleRow(a.name, a.book)
            Text("${a.src}${a.uses?.let { " · $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = Muted)
            a.text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Muted) }
            if (a.action == "arcaneRecovery") {
                Gap(4)
                SmallButton(
                    if (s.arcaneRecoveryUsed) "Used (resets on long rest)" else "Use (after a short rest)",
                    { arc = s.slots.map { 0 } },
                    enabled = !s.arcaneRecoveryUsed && s.anySpent,
                )
            }
            if (a.action == "arcaneWard") WardControls(s, onSave)
            val options = s.poolOptions(a)
            if (options.isNotEmpty()) MutedText("Tap to use it for: ${options.joinToString { it.name }}.")
            if (a.hasControls) FeatureControls(s, a, onSave, onUse = if (a.action == "divineIntervention") onIntervene else if (s.opensPool(a)) ({ pool = a }) else null)
            if (a.action == "portent") PortentControls(s, onSave) { portentOpen = true }
        }
        val gain = s.gainableFeats
        if (gain.isNotEmpty()) OutlinedButton({ gift = true }, Modifier.fillMaxWidth()) { Text(if (gain.any { it.category != DARK_GIFT }) "Add a feat" else "My DM gives me a Dark Gift") }
    }
    if (portentOpen) PortentDialog(s.portentDice, { portentOpen = false }) { onSave(s.char.setPortent(it)); portentOpen = false }
    pool?.let { PoolDialog(s, it, false, onSave) { pool = null } }
    if (gift) GiftDialog(s, { gift = false }) { onSave(it); gift = false }
    arc?.let { a -> ArcaneRecoveryDialog(s, a, { arc = it }, { arc = null }) { onSave(s.char.recover(s, a)); arc = null } }
}

@Composable
private fun PortentControls(s: SheetInfo, onSave: (Character) -> Unit, onEnter: () -> Unit) {
    Gap(4)
    if (s.char.portent.isEmpty()) {
        MutedText("After a long rest, roll ${s.portentDice} d20s:")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallButton("Roll for me", { onSave(s.char.rollPortent(s.portentDice)) })
            SmallButton("Enter my rolls", onEnter)
        }
    } else {
        MutedText("Foretold rolls. Tap one when you use it:")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            s.char.portent.forEachIndexed { j, v -> SmallButton("$v", { onSave(s.char.usePortent(j)) }) }
        }
    }
}

/** Arcane Ward: hit points, damage taken, recharge by spending a slot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WardControls(s: SheetInfo, onSave: (Character) -> Unit) {
    val c = s.char
    Gap(4)
    if (!s.wardCreated) {
        MutedText("No ward yet. Casting an Abjuration spell with a slot creates it (the app does this when you cast).")
        SmallButton("Create ward now (${s.wardMax} HP)", { onSave(c.wardCharge(s, 0)) })
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Ward ${s.wardHp} / ${s.wardMax} HP  ", fontWeight = FontWeight.SemiBold)
        SmallButton("−5", { onSave(c.setWard(s, s.wardHp - 5)) }, enabled = s.wardHp > 0)
        Box(Modifier.width(4.dp))
        SmallButton("−1", { onSave(c.setWard(s, s.wardHp - 1)) }, enabled = s.wardHp > 0)
        Box(Modifier.width(4.dp))
        SmallButton("+1", { onSave(c.setWard(s, s.wardHp + 1)) }, enabled = s.wardHp < s.wardMax, color = Ink)
    }
    MutedText("Bonus Action: spend a slot to restore 2 HP per slot level.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (j in s.slots.indices) if (s.left(j) > 0) SmallButton("Level ${j + 1} slot: +${2 * (j + 1)}", { onSave(c.wardSpendSlot(s, j + 1)) }, enabled = s.wardHp < s.wardMax)
    }
}

@Composable
private fun ArcaneRecoveryDialog(s: SheetInfo, arc: List<Int>, onChange: (List<Int>) -> Unit, onDismiss: () -> Unit, onRecover: () -> Unit) {
    val total = recoveryTotal(arc)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.recoveryName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("Recover spent slots with combined level up to ${s.recoveryBudget} (none above 5th). Chosen: $total/${s.recoveryBudget}.")
                for (j in s.slots.indices) if (s.slots[j] > 0) Row(verticalAlignment = Alignment.CenterVertically) {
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

/** After a long rest: what came back, and the things to redo now (Portent, prepared spells...). */
@Composable
private fun LongRestDialog(s: SheetInfo, onSave: (Character) -> Unit, onPrepare: () -> Unit, onDismiss: () -> Unit) {
    var portentOpen by remember { mutableStateOf(false) }
    val preparePrompt = remember { s.preparePrompt } // stays after preparing the last one
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Long rest finished") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MutedText("Hit points, Hit Dice, spell slots and feature uses are back. Spell effects and concentration ended." +
                    (if (s.exhaustion > 0) " Exhaustion is now level ${s.exhaustion}." else "") +
                    (if (s.inspirationOnLongRest) " You have Heroic Inspiration (Resourceful)." else ""))
                if (s.portentDice > 0) Panel {
                    Text("Portent", fontWeight = FontWeight.SemiBold)
                    if (s.char.portent.isEmpty()) {
                        MutedText("Roll ${s.portentDice} d20s for today's foretelling.")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SmallButton("Roll for me", { onSave(s.char.rollPortent(s.portentDice)) })
                            SmallButton("Enter my rolls", { portentOpen = true })
                        }
                    } else Text("Foretold: ${s.char.portent.joinToString(", ")}")
                }
                if (preparePrompt != null) Panel {
                    Text("Prepared spells (${s.char.prepared.size}/${s.preparedLimit})", fontWeight = FontWeight.SemiBold)
                    MutedText(preparePrompt)
                    SmallButton("Change prepared spells", onPrepare)
                }
                ChargeRolls(s, "long", onSave)
                RestPrompts(s, "long", onSave)
            }
        },
        confirmButton = { Button(onDismiss) { Text("Done") } },
    )
    if (portentOpen) PortentDialog(s.portentDice, { portentOpen = false }) { onSave(s.char.setPortent(it)); portentOpen = false }
}

@Composable
private fun SpellsTab(s: SheetInfo, onSave: (Character) -> Unit, onCast: (Spell) -> Unit, onPrepare: () -> Unit) {
    val c = s.char
    var learnOpen by remember { mutableStateOf(false) }
    var swapOpen by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val headings = remember { mutableMapOf<Int, Int>() } // where each spell level starts on the page
    val levels = s.known.map { it.level }.distinct().sorted()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.casts) Panel {
            Text("SPELL SLOTS", style = MaterialTheme.typography.titleSmall)
            Gap(4)
            for ((j, n) in s.slots.withIndex()) if (n > 0 || s.left(j) > 0) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                // The level and its dots together are the button to its spells
                val here = j + 1 in levels
                Row(
                    Modifier.weight(1f).clickable(enabled = here, onClickLabel = "Go to level ${j + 1} spells") { headings[j + 1]?.let { y -> scope.launch { scroll.animateScrollTo(y) } } }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Level ${j + 1}", Modifier.width(58.dp), style = MaterialTheme.typography.bodyMedium, color = if (here) Red else Ink, fontWeight = if (here) FontWeight.SemiBold else null)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(maxOf(n, s.left(j))) { x -> Dot(x < s.left(j)) } }
                }
                Text("${s.left(j)} / $n  ", style = MaterialTheme.typography.bodyMedium)
                SmallButton("Use", { onSave(c.adjustSlot(s, j, 1)) }, enabled = s.left(j) > 0)
                Box(Modifier.width(4.dp))
                SmallButton("Undo", { onSave(c.adjustSlot(s, j, -1)) }, enabled = s.left(j) < n, color = Ink)
            }
            Gap(4)
            MutedText("Tap a red level to go to its spells. Filled dot = slot available. Casting uses a slot automatically. A ${if (s.cls.pact) "short or long" else "long"} rest restores all.")
        }
        if (!s.casts) MutedText(if (s.known.isEmpty()) "A ${s.cls.name} has no spells of its own. Spells from a species, feat or ability show up here." else "Your class has no spell slots. These spells come from something else.")
        if (s.casts || s.known.isNotEmpty() || c.concentration != null) Column {
            if (s.casts || s.known.isNotEmpty()) MutedText("Save DC ${s.saveDc} · Attack ${signed(s.spellAttack)}")
            c.concentration?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Concentrating on $it  ", color = Red, fontWeight = FontWeight.SemiBold)
                    SmallButton("End", { onSave(c.endConcentration(s.rules)) })
                }
            }
        }
        val full = c.prepared.size == s.preparedLimit
        val prepLabel = "Prepared spells ${c.prepared.size}/${s.preparedLimit}"
        if (!s.casts) {} else if (full) OutlinedButton(onPrepare, Modifier.fillMaxWidth()) { Text(prepLabel) }
        else Button(onPrepare, Modifier.fillMaxWidth()) { Text(prepLabel) }
        if (s.casts && !s.cls.spellbook && c.cantrips.isNotEmpty()) OutlinedButton({ swapOpen = true }, Modifier.fillMaxWidth()) { Text("Swap a cantrip") }
        if (s.cls.spellbook) OutlinedButton({ learnOpen = true }, Modifier.fillMaxWidth()) { Text("Learn spell from scroll or book") }
        for (l in levels) {
            Box(Modifier.onGloballyPositioned { headings[l] = it.positionInParent().y.roundToInt() }) {
                Section(levelName(l), if (l > 0 && l <= s.slots.size && (s.slots[l - 1] > 0 || s.left(l - 1) > 0)) "${s.left(l - 1)} / ${s.slots[l - 1]} slots" else null)
            }
            for (sp in s.known.filter { it.level == l }) SpellRow(sp, s.rangeText(sp), s.freeCasts[sp.name]?.label) { onCast(sp) }
        }
        if (s.ritualOnly.isNotEmpty()) {
            Section("Rituals", "from spellbook")
            MutedText("Not prepared, but you can cast these as rituals (+10 minutes, no slot).")
            for (sp in s.ritualOnly.sortedWith(app.spellbook.core.BY_LEVEL_NAME)) SpellRow(sp, s.rangeText(sp), null) { onCast(sp) }
        }
    }
    if (swapOpen) CantripDialog(s, { swapOpen = false }, "When you gain a level you can change one cantrip.") { onSave(it); swapOpen = false }
    if (learnOpen) LearnDialog(s, { learnOpen = false }) { name, payGp ->
        onSave(if (payGp != null) c.learnAndPay(name, payGp) ?: c.learn(name) else c.learn(name))
        learnOpen = false
    }
}

/** Name on its own line, casting time and range under it (long casting times used to squeeze the name). */
@Composable
fun SpellRow(sp: Spell, range: String, free: String?, onClick: () -> Unit) = Panel(onClick = onClick) {
    TitleRow(sp.name, sp.bookTag)
    Text("${sp.time} · $range", style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 2)
    Gap(4)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Tag(sp.school)
        if (sp.concentration) Tag("Conc.")
        if (sp.ritual) Tag("Ritual")
        if (free != null) Tag(free, Red, outlined = true)
    }
}

/**
 * Cast a spell: slot level, ritual or free cast, rolls (attack, damage, healing) and whether its effect goes on you.
 * [onCast] gets (slot level, ritual, free, apply effect to me, components used). [components]: the player uses that rule.
 */
@Composable
private fun CastDialog(s: SheetInfo, sp: Spell, ritualOnly: Boolean, intervention: Boolean, components: Boolean, onSave: (Character) -> Unit, onDismiss: () -> Unit,
    onCast: (Int, Boolean, Boolean, Boolean, ComponentCheck?) -> Unit) {
    var targets by remember(sp) { mutableStateOf(1) }
    var picked by remember(sp) { mutableStateOf(mapOf<Int, String>()) }
    // Divine Intervention needs no Material components; nor does a feat's free casting like Second Skin
    val check = if (components && !intervention && sp.needsMaterial) s.checkComponents(sp, targets, picked) else null
    val have = check?.ok != false
    val freeNeedsNone = s.freeWithoutConcentration(sp)
    val levels = s.castLevels(sp)
    val roller = LocalRoller.current
    var lvl by remember(sp) { mutableStateOf(if (intervention) sp.level else s.defaultCastLevel(sp)) }
    var atZero by remember(sp) { mutableStateOf(false) }
    val effect = s.rules.effectOfSpell(sp.name)
    // Helpful effects default to "on me"; hostile ones (Bane, Slow) and Warding Bond don't
    var self by remember(sp) { mutableStateOf(effect?.self == true) }
    val roll = sp.roll()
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
                MutedText(listOf(sp.time, s.rangeText(sp), sp.duration).joinToString(" · ") + (if (sp.components.isNotBlank()) " · ${sp.components}" else ""))
                if (check != null) ComponentsPanel(s, check, targets, { targets = it }, picked, { j, id -> picked = if (id == null) picked - j else picked + (j to id) }, onSave)
                if (s.untrainedArmour.isNotEmpty()) Text("You can't cast spells while wearing armour you aren't trained with (${s.untrainedArmour.joinToString { it.name }}).",
                    color = Danger, style = MaterialTheme.typography.bodySmall)
                Text(plainText(sp.text), style = MaterialTheme.typography.bodyMedium)
                if (sp.higher.isNotBlank()) Text("Higher levels: ${plainText(sp.higher)}", style = MaterialTheme.typography.bodyMedium)
                if (intervention) MutedText("Divine Intervention: no slot and no Material components.")
                else if (ritualOnly) MutedText("Not prepared: you can only cast it as a ritual.")
                else if (sp.level > 0) {
                    if (levels.isEmpty()) Text("No slots left of level ${sp.level} or higher.", color = Danger, style = MaterialTheme.typography.bodySmall)
                    else SelectField("Slot level", lvl.takeIf { it in levels }, levels, { "Level $it (${s.left(it - 1)} left)" }, { lvl = it }, Modifier.fillMaxWidth())
                }
                if (roll?.healing == true && s.maxHealAtZero) Row(Modifier.clickable { atZero = !atZero }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(atZero, { atZero = it })
                    Text("Target is at 0 HP (maximum healing)", style = MaterialTheme.typography.bodyMedium)
                }
                if (roll != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val at = if (sp.level == 0) 0 else lvl
                    if (roll.attack) SmallButton("Attack ${signed(s.spellAttack)}", { roller.d20("${sp.name}: spell attack", s.spellAttack, s.d20("spellAttack").copy(flat = 0)) })
                    s.spellDamage(sp, at, targetAtZero = atZero, free = intervention)?.let { d ->
                        val word = if (roll.healing) "Heal" else "Damage"
                        SmallButton("$word $d", { roller.damage("${sp.name}: ${word.lowercase()}${if (roll.damageType.isNotEmpty()) " (${roll.damageType})" else ""}", d) })
                        if (roll.attack) SmallButton("Crit", { roller.damage("${sp.name}: damage", d, crit = true) })
                    }
                }
                roll?.save?.let { MutedText("Targets make a ${ABILITY_NAME[it]} save against DC ${s.saveDc}.") }
                if (sp.concentration && s.char.concentration != null && s.char.concentration != sp.name)
                    Text("Casting this ends your concentration on ${s.char.concentration}.", color = Warn, style = MaterialTheme.typography.bodySmall)
                if (effect != null) Row(Modifier.clickable { self = !self }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(self, { self = it })
                    Text("Apply ${effect.name} to me (Effects tab)", style = MaterialTheme.typography.bodyMedium)
                }
                if (s.spellRecall && sp.level > 0) MutedText("Boon of Spell Recall: a d4 is rolled for slots of level 1-4.")
            }
        },
        dismissButton = {
            Row {
                TextButton(onDismiss) { Text("Cancel") }
                if (sp.ritual && !ritualOnly && !intervention) TextButton({ onCast(lvl, true, false, self, check) }, enabled = have) { Text("Ritual") }
                if (!ritualOnly && !intervention) s.freeCasts[sp.name]?.let { fc ->
                    TextButton({ onCast(sp.level, false, true, self, check.takeIf { !freeNeedsNone }) }, enabled = s.canCastFree(sp) && (have || freeNeedsNone)) { Text(if (s.canCastFree(sp)) "Free (${fc.label})" else "Free used") }
                }
            }
        },
        confirmButton = {
            if (intervention) Button({ onCast(sp.level, false, true, self, null) }) { Text("Cast") }
            else if (ritualOnly) Button({ onCast(sp.level, true, false, self, check) }, enabled = have) { Text("Cast as ritual") }
            else Button({ onCast(lvl, false, false, self, check) }, enabled = (sp.level == 0 || lvl in levels) && have) { Text("Cast") }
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

/** Prepare spells from the spellbook, or from the class list for classes without one: sorted by level then name, with level filter chips. */
@Composable
private fun PrepareDialog(s: SheetInfo, draft: List<String>, onlyOne: Boolean, onChange: (List<String>) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Prepare spells (${draft.size}/${s.preparedLimit})") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                if (onlyOne) MutedText("Take at most one spell out and put another one in.") else s.prepareNote?.let { MutedText(it) }
                if (s.alwaysPrepared.isNotEmpty()) MutedText("Always prepared, not counted: ${s.alwaysPrepared.joinToString()}")
                FilteredSpellPicker(s.preparable, draft, { n ->
                    onChange(if (n in draft) draft - n else if (draft.size < s.preparedLimit) draft + n else draft)
                }, { "${it.school}${if (it.ritual) " · ritual" else ""}" }, startAll = true)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button(onSave, enabled = !onlyOne || (s.char.prepared - draft.toSet()).size <= 1) { Text("Save") } },
    )
}

/** Copy a spell into the spellbook, then ask whether to pay the gold for it. [onLearn] gets the gp to pay, or null. */
@Composable
private fun LearnDialog(s: SheetInfo, onDismiss: () -> Unit, onLearn: (String, Double?) -> Unit) {
    var pick by remember { mutableStateOf<String?>(null) }
    var askPay by remember { mutableStateOf(false) }
    val spell = s.learnable.find { it.name == pick }
    if (askPay && spell != null) {
        val cost = s.copyCost(spell)
        val canPay = totalCp(s.char.currency) >= Math.round(cost.gp * 100)
        AlertDialog(
            onDismissRequest = { askPay = false },
            title = { Text("Pay for ${spell.name}?") },
            text = {
                MutedText("Copying takes ${fmtNum(cost.hours)} hours and costs ${fmtNum(cost.gp)} gp in inks." +
                    if (canPay) " Take it from your purse?" else " You don't have enough coins; add it without paying?")
            },
            dismissButton = { TextButton({ onLearn(spell.name, null) }) { Text(if (canPay) "No, just add it" else "Add without paying") } },
            confirmButton = { Button({ onLearn(spell.name, cost.gp) }, enabled = canPay) { Text("Yes, pay ${fmtNum(cost.gp)} gp") } },
        )
        return
    }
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
                FilteredSpellPicker(s.learnable, listOfNotNull(pick), { pick = if (pick == it) null else it }, { sp ->
                    val cost = s.copyCost(sp)
                    "${fmtNum(cost.hours)} h · ${fmtNum(cost.gp)} gp"
                })
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { Button({ askPay = true }, enabled = pick != null) { Text("Add to spellbook") } },
    )
}

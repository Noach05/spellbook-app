package app.spellbook.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import app.spellbook.core.Book
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Switch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.spellbook.AppViewModel
import app.spellbook.Screen
import app.spellbook.Settings
import app.spellbook.StorageMode
import app.spellbook.ThemeMode
import app.spellbook.core.Character
import app.spellbook.core.Rules

@Composable
fun SpellbookApp(vm: AppViewModel) = WithMagic {
    val fx = LocalFx.current
    val rules = vm.rules
    val cur = vm.cur
    BackHandler(enabled = vm.screen != Screen.LIST) { if (vm.screen == Screen.HOMEBREW_EDIT) vm.closeDraft() else vm.goList() }
    val making = vm.screen == Screen.HOMEBREW || vm.screen == Screen.HOMEBREW_EDIT
    Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
        Header(vm, rules, cur)
        vm.error?.let { msg ->
            Row(Modifier.fillMaxWidth().background(ErrorBg).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { vm.error = null; if (rules == null) vm.load() }) { Text(if (rules == null) "Retry" else "OK") }
            }
        }
        // The open character uses something from a book that is off
        if (cur != null && !making && vm.screen != Screen.LIST && vm.screen != Screen.CREATE) vm.missing(cur).takeIf { it.isNotEmpty() }?.let { m ->
            Text("From books that are off: ${m.keys.take(4).joinToString()}${if (m.size > 4) " and ${m.size - 4} more" else ""} (${m.values.map { it.first() }.distinct().joinToString()}). " +
                "Some numbers can be wrong. Turn the books on in Settings if you own them.",
                Modifier.fillMaxWidth().background(ErrorBg).padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.weight(1f)) {
            when {
                rules == null && vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                rules == null -> ListScreen(vm, null)
                vm.screen == Screen.HOMEBREW_EDIT && vm.draft != null -> HomebrewEditor(vm, rules)
                making -> HomebrewScreen(vm, rules)
                vm.screen == Screen.LIST || cur == null && vm.screen != Screen.CREATE -> ListScreen(vm, rules)
                vm.screen == Screen.CREATE -> CreateScreen(rules) { c, lvl -> vm.startCreated(c, lvl) }
                vm.screen == Screen.LEVEL_UP -> key(cur!!.id, cur.level) { LevelUpScreen(rules, cur) { fx.levelUp(it.level); vm.finishLevel(it) } }
                else -> SheetScreen(rules, cur!!, onSave = vm::save, onLevelUp = vm::levelUp, components = vm.settings.components, componentsTold = vm.settings.componentsTold) {
                    vm.updateSettings(vm.settings.copy(componentsTold = true))
                }
            }
        }
    }
}

@Composable
private fun Header(vm: AppViewModel, rules: Rules?, cur: Character?) {
    val making = vm.screen == Screen.HOMEBREW || vm.screen == Screen.HOMEBREW_EDIT
    val home = rules != null && cur != null && !making && vm.screen != Screen.LIST && vm.screen != Screen.CREATE
    // The homebrew builder has its own Cancel and Save
    val canGoHome = rules != null && vm.screen != Screen.HOMEBREW_EDIT && (home || making || vm.screen == Screen.CREATE)
    Row(Modifier.fillMaxWidth().background(Bar).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
        Text(
            if (home) cur!!.name.ifBlank { "New character" } else if (vm.screen == Screen.CREATE) "New character" else if (making) "Homebrew" else "Spellbook",
            style = MaterialTheme.typography.titleLarge,
            color = OnBar,
        )
        val caption = if (home && rules != null && cur != null) {
            val cls = rules.classOf(cur)
            val sub = cur.subclass?.let { cls?.subclasses?.get(it)?.name ?: it }
            "${cur.race} ${cls?.name ?: cur.cls} ${cur.level}" + (sub?.let { " ($it)" } ?: "") + (cur.background?.let { " · $it" } ?: "")
        } else vm.draft?.takeIf { vm.screen == Screen.HOMEBREW_EDIT }?.let { d -> "${if (vm.homebrew.any { it.id == d.id }) "Edit" else "New"} ${d.kind.label}" + if (d.name.isBlank()) "" else ": ${d.name}" }
            ?: if (making) "Your own content" else "Characters"
        Text(caption, style = MaterialTheme.typography.bodySmall, color = OnBar.copy(alpha = 0.75f))
        }
        if (canGoHome) HomeButton { vm.goList() }
    }
    Box(Modifier.fillMaxWidth().height(2.dp).background(Gold))
}

/** Back to all characters: a house with the word under it, at the right of the bar. */
@Composable
private fun HomeButton(onClick: () -> Unit) = Column(
    Modifier.padding(start = 12.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Gold, RoundedCornerShape(10.dp))
        .clickable(onClickLabel = "All characters", role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 5.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        fun p(x: Float, y: Float) = Offset(x * w, y * w)
        val house = Path().apply {
            listOf(p(.5f, .08f), p(.98f, .52f), p(.84f, .52f), p(.84f, .94f), p(.6f, .94f), p(.6f, .64f), p(.4f, .64f), p(.4f, .94f), p(.16f, .94f), p(.16f, .52f), p(.02f, .52f))
                .forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            close()
        }
        drawPath(house, Gold)
    }
    Text("Home", style = MaterialTheme.typography.labelSmall, color = OnBar)
}

@Composable
fun ListScreen(vm: AppViewModel, rules: Rules?) {
    var del by remember { mutableStateOf<Character?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (rules != null) {
            if (vm.chars.isEmpty()) Text("No characters yet. Create your first one.")
            for (c in vm.chars.sortedBy { it.name.lowercase() }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { vm.open(c) }, enabled = rules.classOf(c) != null, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
                    ) { Text("${c.name} — ${c.race} ${rules.classOf(c)?.name ?: c.cls} ${c.level}") }
                    OutlinedButton(onClick = { del = c }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger)) { Text("Delete") }
                }
            }
            if (vm.chars.any { rules.classOf(it) == null }) MutedText("A greyed-out character has a class from a book that is off, or a homebrew class that isn't on this device.")
            if (rules.classes.isEmpty() || rules.races.isEmpty() || rules.backgrounds.isEmpty()) MutedText("Turn on the SRD or the Player's Handbook in Settings to make a character.")
            Button(onClick = vm::newCharacter, modifier = Modifier.fillMaxWidth(), enabled = rules.classes.isNotEmpty() && rules.races.isNotEmpty() && rules.backgrounds.isNotEmpty()) { Text("New character") }
            OutlinedButton(
                onClick = { vm.importError = null; importOpen = true }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
            ) { Text("Import from D&D Beyond") }
            OutlinedButton(
                onClick = vm::openHomebrew, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
            ) { Text("Homebrew") }
        }
        OutlinedButton(
            onClick = { settingsOpen = true }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
        ) { Text("Settings") }
        rules?.packs?.mapNotNull { it.attribution }?.forEach { MutedText(it) }
    }

    del?.let { c ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("Delete ${c.name}?") },
            text = { Text("This permanently removes the character and cannot be undone.") },
            dismissButton = { TextButton({ del = null }) { Text("Cancel") } },
            confirmButton = {
                Button({ vm.delete(c.id); del = null }, colors = ButtonDefaults.buttonColors(containerColor = Danger)) { Text("Delete") }
            },
        )
    }
    if (importOpen) ImportDialog(vm) { vm.imported = null; importOpen = false }
    if (settingsOpen) SettingsDialog(vm.settings, vm.allRules, onDismiss = { settingsOpen = false }) { vm.updateSettings(it); settingsOpen = false }
}

@Composable
private fun SettingsDialog(s: Settings, rules: Rules?, onDismiss: () -> Unit, onSave: (Settings) -> Unit) {
    var mode by remember { mutableStateOf(s.mode) }
    var url by remember { mutableStateOf(s.serverUrl) }
    var theme by remember { mutableStateOf(s.theme) }
    var books by remember { mutableStateOf(s.books) }
    var told by remember { mutableStateOf(s.ownershipTold) }
    var components by remember { mutableStateOf(s.components) }
    var ask by remember { mutableStateOf<Book?>(null) } // first book being switched on: ask about owning it
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Section("Appearance")
                Segmented(listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Parchment", ThemeMode.SYSTEM to "Like phone"), theme) { theme = it }

                Section("Table rules")
                Row(Modifier.fillMaxWidth().clickable { components = !components }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Material components", fontWeight = FontWeight.SemiBold)
                        Text("Casting needs a Component Pouch or focus, and materials with a price in your inventory. Consumed ones are used up.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(components, { components = it })
                }

                Section("Source books")
                MutedText("Choose which books the app uses. Something that is in two books shows when either is on.")
                for (b in rules?.books ?: emptyList()) {
                    val n = rules?.bookCounts?.get(b.name) ?: 0
                    val on = b.name in books
                    fun flip() { if (on) books = books - b.name else if (b.free || told) books = books + b.name else ask = b }
                    Row(Modifier.fillMaxWidth().clickable(enabled = n > 0 || on) { flip() }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(b.name, fontWeight = FontWeight.SemiBold, color = if (n > 0) Ink else Muted)
                            Text("${b.title} · ${if (n == 0) "nothing in the app yet" else "$n entries"}${if (b.free) " · free" else ""}",
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Switch(on, { flip() }, enabled = n > 0 || on)
                    }
                }

                Section("Storage")
                Segmented(listOf(StorageMode.LOCAL to "On this phone", StorageMode.SERVER to "Backend server"), mode) { mode = it }
                if (mode == StorageMode.LOCAL) MutedText("Characters are saved on the phone and rules are bundled in the app. Works offline.")
                else {
                    MutedText("Uses the Spring Boot backend like the PWA (rules and characters). Emulator: http://10.0.2.2:8080. Phone: http://<your PC's Wi-Fi IP>:8080 on the same network.")
                    OutlinedTextField(url, { url = it.trim() }, label = { Text("Server URL") }, singleLine = true)
                }
                MutedText("Characters are not copied between the two. Switching only changes where the app reads and saves.")
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button({ onSave(s.copy(mode = mode, serverUrl = url, theme = theme, books = books, ownershipTold = told, components = components)) }, enabled = mode == StorageMode.LOCAL || url.startsWith("http")) { Text("Save") }
        },
    )
    ask?.let { b ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("Do you own this book?") },
            text = { Text("You are turning on ${b.title}. Please don't turn on any book you do not own. This message is only shown once and counts for all the books in this list.") },
            dismissButton = { TextButton({ ask = null }) { Text("Cancel") } },
            confirmButton = { Button({ told = true; books = books + b.name; ask = null }) { Text("I own it") } },
        )
    }
}

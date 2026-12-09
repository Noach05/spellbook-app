package app.spellbook.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import app.spellbook.core.Character
import app.spellbook.core.Rules

@Composable
fun SpellbookApp(vm: AppViewModel) {
    val rules = vm.rules
    val cur = vm.cur
    BackHandler(enabled = vm.screen != Screen.LIST) { vm.goList() }
    Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
        Header(vm, rules, cur)
        vm.error?.let { msg ->
            Row(Modifier.fillMaxWidth().background(Color(0xFF3B1E1A)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { vm.error = null; if (rules == null) vm.load() }) { Text(if (rules == null) "Retry" else "OK") }
            }
        }
        Box(Modifier.weight(1f)) {
            when {
                rules == null && vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                rules == null -> ListScreen(vm, null)
                vm.screen == Screen.LIST || cur == null && vm.screen != Screen.CREATE -> ListScreen(vm, rules)
                vm.screen == Screen.CREATE -> CreateScreen(rules) { c, lvl -> vm.startCreated(c, lvl) }
                vm.screen == Screen.LEVEL_UP -> key(cur!!.id, cur.level) { LevelUpScreen(rules, cur) { vm.finishLevel(it) } }
                else -> SheetScreen(rules, cur!!, onSave = vm::save, onLevelUp = vm::levelUp)
            }
        }
    }
}

@Composable
private fun Header(vm: AppViewModel, rules: Rules?, cur: Character?) {
    val home = rules != null && cur != null && vm.screen != Screen.LIST && vm.screen != Screen.CREATE
    Column(
        Modifier.fillMaxWidth().background(Bar).clickable { vm.goList() }.padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            if (home) cur!!.name.ifBlank { "New character" } else if (vm.screen == Screen.CREATE) "New character" else "Spellbook",
            style = MaterialTheme.typography.titleLarge,
        )
        val caption = if (home && rules != null && cur != null) {
            val cls = rules.classOf(cur)
            val sub = cur.subclass?.let { cls?.subclasses?.get(it)?.name ?: it }
            "${cur.race} ${cls?.name ?: cur.cls} ${cur.level}" + (sub?.let { " ($it)" } ?: "") + (cur.background?.let { " · $it" } ?: "")
        } else "Characters"
        Text(caption, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    Box(Modifier.fillMaxWidth().height(3.dp).background(Red))
}

@Composable
fun ListScreen(vm: AppViewModel, rules: Rules?) {
    var del by remember { mutableStateOf<Character?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (rules != null) {
            if (vm.chars.isEmpty()) Text("No characters yet. Create your first one.")
            for (c in vm.chars.sortedBy { it.name.lowercase() }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { vm.open(c) }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    ) { Text("${c.name} — ${c.race} ${rules.classOf(c)?.name ?: c.cls} ${c.level}") }
                    OutlinedButton(onClick = { del = c }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger)) { Text("Delete") }
                }
            }
            Button(onClick = vm::newCharacter, modifier = Modifier.fillMaxWidth(), enabled = rules.classes.isNotEmpty()) { Text("New character") }
        }
        OutlinedButton(
            onClick = { settingsOpen = true }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        ) { Text(if (vm.settings.mode == StorageMode.LOCAL) "Storage: on this phone" else "Storage: backend ${vm.settings.serverUrl}") }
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
    if (settingsOpen) SettingsDialog(vm.settings, onDismiss = { settingsOpen = false }) { vm.updateSettings(it); settingsOpen = false }
}

@Composable
private fun SettingsDialog(s: Settings, onDismiss: () -> Unit, onSave: (Settings) -> Unit) {
    var mode by remember { mutableStateOf(s.mode) }
    var url by remember { mutableStateOf(s.serverUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Storage") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        confirmButton = { Button({ onSave(Settings(mode, url)) }, enabled = mode == StorageMode.LOCAL || url.startsWith("http")) { Text("Save") } },
    )
}

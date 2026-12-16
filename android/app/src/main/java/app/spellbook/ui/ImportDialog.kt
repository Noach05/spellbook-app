package app.spellbook.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.spellbook.AppViewModel
import app.spellbook.core.ABILITIES

/** Import from D&D Beyond: paste a link, then check what came in before it is saved. */
@Composable
fun ImportDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var link by remember { mutableStateOf("") }
    val got = vm.imported
    if (got == null) AlertDialog(
        onDismissRequest = { if (!vm.importing) onDismiss() },
        title = { Text("Import from D&D Beyond") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Open your character on D&D Beyond and copy its link. Its privacy has to be Public.")
                OutlinedTextField(link, { link = it; vm.importError = null }, label = { Text("Character link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                vm.importError?.let { Text(it, color = Danger) }
                if (vm.importing) CircularProgressIndicator()
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !vm.importing) { Text("Cancel") } },
        confirmButton = { Button({ vm.importDdb(link) }, enabled = link.isNotBlank() && !vm.importing) { Text("Import") } },
    ) else {
        val c = got.character
        val before = vm.importedBefore(c)
        val cls = vm.allRules?.classOf(c)
        val off = vm.missing(c)
        val picture = remember(vm.importedPicture) {
            vm.importedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() }
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(c.name) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (picture != null) Image(picture, "Portrait", Modifier.size(96.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    else if (got.portraitUrl != null) MutedText("The picture could not be downloaded. You can set one by tapping the portrait on the sheet.")
                    Text(listOfNotNull("${c.race} ${cls?.name ?: c.cls} ${c.level}", c.subclass?.let { cls?.subclasses?.get(it)?.name }, c.background).joinToString(" · "), fontWeight = FontWeight.SemiBold)
                    Text("${c.hp.current}/${c.hp.total} HP · " + ABILITIES.joinToString(" · ") { "${it.uppercase()} ${c.ability(it)}" })
                    if (c.feats.isNotEmpty()) Text("Feats: ${c.feats.joinToString()}")
                    Text("${c.cantrips.size} cantrips · " + (if (cls?.spellbook == true) "${c.spellbook.size} spells in the book · " else "") + "${c.prepared.size} prepared · ${c.inventory.size} items")
                    if (got.notes.isNotEmpty()) {
                        Section("Check these")
                        for (n in got.notes) Text("• $n")
                    }
                    if (off.isNotEmpty()) Text("From books that are off in Settings: ${off.entries.joinToString { (n, b) -> "$n (${b.first()})" }}. Turn them on if you own them, or the sheet leaves them out.", color = Warn)
                    MutedText("Compare the sheet with D&D Beyond once. Later changes on either side are not synchronised.")
                    if (before != null) Text("You imported this character before. Replacing it overwrites ${before.name} as it is in this app now.")
                }
            },
            dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
            confirmButton = {
                Column {
                    if (before != null) OutlinedButton({ vm.keepImported(c, before); onDismiss() }) { Text("Replace ${before.name}") }
                    Button({ vm.keepImported(c); onDismiss() }) { Text(if (before != null) "Add as new" else "Add character") }
                }
            },
        )
    }
}

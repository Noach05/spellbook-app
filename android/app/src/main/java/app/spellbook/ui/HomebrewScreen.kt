package app.spellbook.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.spellbook.AppViewModel
import app.spellbook.core.Homebrew
import app.spellbook.core.HomebrewKind
import app.spellbook.core.Incoming
import app.spellbook.core.IncomingItem
import app.spellbook.core.MAX_QR
import app.spellbook.core.Resolve
import app.spellbook.core.Rules
import app.spellbook.core.ShareException
import app.spellbook.core.allFeatures
import app.spellbook.core.belongingTo
import app.spellbook.core.compareIncoming
import app.spellbook.core.itemType
import app.spellbook.core.readShareCode
import app.spellbook.core.shareCode
import app.spellbook.core.usedBy
import app.spellbook.core.withNeeded
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File

/** Everything the player made, by kind, with a button to make each. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomebrewScreen(vm: AppViewModel, rules: Rules) {
    var share by remember { mutableStateOf<Homebrew?>(null) }
    var delete by remember { mutableStateOf<Homebrew?>(null) }
    var add by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MutedText("Make your own content. It works like the content of the books and is saved on this device.")
        Section("Make something new")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in HomebrewKind.entries) Button({ vm.newHomebrew(k) }) { Text(k.label.replaceFirstChar(Char::uppercase)) }
        }
        OutlinedButton({ add = true }, Modifier.fillMaxWidth()) { Text("Add something a friend shared") }
        for (k in HomebrewKind.entries) {
            val list = vm.homebrew.filter { it.kind == k }
            if (list.isEmpty()) continue
            Section(k.plural, "${list.size}")
            for (h in list) Panel(onClick = { vm.editHomebrew(h) }) {
                Text(h.name, fontFamily = Heading, fontWeight = FontWeight.Bold)
                MutedText(h.caption(rules))
                Gap(4)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton("Edit", { vm.editHomebrew(h) })
                    SmallButton("Share", { share = h }, color = Ink)
                    SmallButton("Make a copy", { vm.copyHomebrew(h) }, color = Ink)
                    SmallButton("Delete", { delete = h }, color = Danger)
                }
            }
        }
        if (vm.homebrew.isEmpty()) MutedText("Nothing yet. An item is the easiest to start with.")
    }
    share?.let { ShareDialog(it, vm.homebrew) { share = null } }
    if (add) AddSharedDialog(vm) { add = false }
    delete?.let { h ->
        val users = vm.chars.filter(h::usedBy).map { it.name }
        val needing = vm.homebrew.filter { it.id != h.id && h in withNeeded(it, vm.homebrew) }.map { it.name }
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text("Delete ${h.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This cannot be undone.")
                    if (users.isNotEmpty()) Text("Used by ${users.joinToString()}. " + (if (h.kind == HomebrewKind.CLASS) "Without this class those characters can't be opened." else "They lose what it does."), color = Danger)
                    if (needing.isNotEmpty()) Text("Also used in: ${needing.joinToString()}.", color = Warn)
                }
            },
            dismissButton = { TextButton({ delete = null }) { Text("Cancel") } },
            confirmButton = { Button({ vm.deleteHomebrew(h); delete = null }) { Text("Delete") } },
        )
    }
}

private fun Homebrew.caption(rules: Rules): String = when (kind) {
    HomebrewKind.SPELL -> spell!!.let { (if (it.level == 0) "Cantrip" else "Level ${it.level}") + " · ${it.school}" }
    HomebrewKind.ITEM -> item!!.let { listOfNotNull(it.itemType, it.rarity, if (it.attunement) "attunement" else null).joinToString(" · ") }
    HomebrewKind.FEAT -> if (feat!!.origin) "Origin feat" else "From level ${feat!!.minLevel}"
    HomebrewKind.BACKGROUND -> background!!.let { "${it.skills.joinToString()} · ${it.feat}" }
    HomebrewKind.SPECIES -> species!!.let { "${it.size} · Speed ${it.speed}" } + " · ${allFeatures.size} traits"
    HomebrewKind.CLASS -> "d${cls!!.hitDie} · ${allFeatures.size} abilities · ${rules.classes[ruleId]?.subclasses?.size ?: 0} subclasses"
    HomebrewKind.SUBCLASS -> (rules.classes[of]?.name ?: "Its class isn't in the app, or is in a book that is off") + " · ${allFeatures.size} abilities"
}

// ---- Sharing ----

@Composable
private fun ShareDialog(h: Homebrew, mine: List<Homebrew>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val family = remember(h) { belongingTo(h, mine) }
    var all by remember { mutableStateOf(family.isNotEmpty()) }
    var qr by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val list = remember(h, all) { (withNeeded(h, mine) + if (all) family.flatMap { withNeeded(it, mine) } else emptyList()).distinctBy { it.id } }
    val code = remember(list) { shareCode(list) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share ${h.name}") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (family.isNotEmpty()) SwitchRow("With its subclasses and spells", family.joinToString { it.name }, all) { all = it; copied = false; qr = false }
                if (list.size > 1) MutedText("Goes along: ${(list - h).joinToString { it.name }}")
                MutedText("The other person opens Homebrew, taps \"Add something a friend shared\" and pastes, opens or scans it.")
                if (code.length > 3000) MutedText("This code is long (${code.length} characters). Some chat apps cut it off: a file is safer.")
                Button({ clipboard.setText(AnnotatedString(code)); copied = true }, Modifier.fillMaxWidth()) { Text(if (copied) "Copied" else "Copy the code") }
                OutlinedButton({
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code)
                    runCatching { ctx.startActivity(Intent.createChooser(send, "Share ${h.name}")) }
                }, Modifier.fillMaxWidth()) { Text("Send the code") }
                OutlinedButton({ runCatching { ctx.startActivity(fileIntent(ctx, h, code)) } }, Modifier.fillMaxWidth()) { Text("Send as a file") }
                if (code.length <= MAX_QR) OutlinedButton({ qr = !qr }, Modifier.fillMaxWidth()) { Text(if (qr) "Hide the QR code" else "Show a QR code") }
                else MutedText("Too big for a QR code.")
                if (qr && code.length <= MAX_QR) {
                    val image = remember(code) { qrBitmap(code)?.asImageBitmap() }
                    if (image != null) Image(image, "QR code", Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White), filterQuality = FilterQuality.None)
                }
                MutedText("Only share what you made yourself. Text copied from a book belongs to its publisher.")
            }
        },
        confirmButton = { Button(onDismiss) { Text("Close") } },
    )
}

private fun fileIntent(ctx: android.content.Context, h: Homebrew, code: String): Intent {
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, h.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "homebrew" } + ".spellbook")
    file.writeText(code)
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    return Intent.createChooser(send, "Share ${h.name}")
}

private fun qrBitmap(text: String): Bitmap? = runCatching {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 4))
    // A few pixels per square, so it stays sharp when it is stretched
    val k = 6
    val w = m.width * k
    val px = IntArray(w * m.height * k) { i -> if (m.get((i % w) / k, (i / w) / k)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    Bitmap.createBitmap(px, w, m.height * k, Bitmap.Config.RGB_565)
}.getOrNull()

// ---- Adding what was shared ----

@Composable
private fun AddSharedDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val official = vm.officialRules ?: return
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<IncomingItem>?>(null) }
    var choices by remember { mutableStateOf(emptyMap<String, Resolve>()) }
    fun read(t: String) {
        error = null
        try { found = compareIncoming(readShareCode(t), official, vm.homebrew) } catch (e: ShareException) { error = e.message }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val t = runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { s ->
                val buf = ByteArray(2_100_000) // more than the longest code
                var n = 0
                while (n < buf.size) { val k = s.read(buf, n, buf.size - n); if (k < 0) break; n += k }
                String(buf, 0, n, Charsets.UTF_8)
            }
        }.getOrNull()
        if (t == null) error = "This file could not be opened." else read(t)
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let(::read) }
    val list = found
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (list == null) "Add something shared" else "Add this?") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (list == null) {
                    TextInput("Paste the code or the whole message", text, { text = it }, lines = 3)
                    OutlinedButton({ clipboard.getText()?.text?.let { text = it; read(it) } ?: run { error = "There is nothing to paste." } }, Modifier.fillMaxWidth()) { Text("Paste") }
                    OutlinedButton({ runCatching { file.launch(arrayOf("*/*")) } }, Modifier.fillMaxWidth()) { Text("Open a .spellbook file") }
                    OutlinedButton({
                        scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Point the camera at the QR code").setBeepEnabled(false).setOrientationLocked(false))
                    }, Modifier.fillMaxWidth()) { Text("Scan a QR code") }
                    error?.let { Text(it, color = Danger) }
                } else for (i in list) Panel {
                    Text(i.record.name, fontWeight = FontWeight.Bold)
                    MutedText(i.record.kind.label.replaceFirstChar(Char::uppercase))
                    when {
                        i.problem != null -> Text("Can't be added: ${i.problem}", color = Danger, style = MaterialTheme.typography.bodySmall)
                        i.state == Incoming.SAME -> MutedText("You already have this.")
                        i.state == Incoming.CHANGED -> Text("You have another version of this${i.old?.name?.takeIf { it != i.record.name }?.let { " ($it)" } ?: ""}.", color = Warn, style = MaterialTheme.typography.bodySmall)
                        i.state == Incoming.NAME_TAKEN -> Text("There is already something with this name. This one gets a number after it.", color = Warn, style = MaterialTheme.typography.bodySmall)
                    }
                    if (i.problem == null && i.choices.isNotEmpty()) {
                        Gap(4)
                        Segmented(i.choices.map { it to it.label }, choices[i.record.id] ?: Resolve.KEEP_BOTH) { choices = choices + (i.record.id to it) }
                    }
                }
            }
        },
        dismissButton = { TextButton({ if (list == null) onDismiss() else { found = null } }) { Text(if (list == null) "Cancel" else "Back") } },
        confirmButton = {
            if (list == null) Button({ read(text) }, enabled = text.isNotBlank()) { Text("Read the code") }
            else Button({ vm.addShared(list, choices); onDismiss() }, enabled = list.any { it.problem == null && it.state != Incoming.SAME }) { Text("Add") }
        },
    )
}

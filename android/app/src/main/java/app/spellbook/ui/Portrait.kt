package app.spellbook.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.spellbook.core.Character
import app.spellbook.core.setPortrait
import java.io.File
import java.io.InputStream

/** Portrait files live in the app's private storage, not in the character JSON (they are not synced to a server). */
private fun portraitDir(ctx: Context) = File(ctx.filesDir, "portraits").apply { mkdirs() }

/** Copies the picked image, scaled to at most 512 px, into app storage. Returns the file name, or null on failure. */
private fun savePortrait(ctx: Context, charId: String, uri: Uri): String? = savePortrait(ctx, charId) { ctx.contentResolver.openInputStream(uri) }

/** The same for a picture read from [open], which is called twice. */
fun savePortrait(ctx: Context, charId: String, open: () -> InputStream?): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
    val bmp = open()?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val name = "$charId-${System.currentTimeMillis()}.jpg"
    File(portraitDir(ctx), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    name
}.getOrNull()

private fun deletePortrait(ctx: Context, name: String?) {
    if (name != null) File(portraitDir(ctx), name).delete()
}

/** Round portrait; tap to pick a photo (or remove it). */
@Composable
fun Portrait(c: Character, onSave: (Character) -> Unit, size: Int = 64) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) savePortrait(ctx, c.id, uri)?.let { name ->
            deletePortrait(ctx, c.portrait)
            onSave(c.setPortrait(name))
        }
    }
    val image = remember(c.portrait) {
        c.portrait?.let { BitmapFactory.decodeFile(File(portraitDir(ctx), it).path)?.asImageBitmap() }
    }
    Box {
        Surface(
            Modifier.size(size.dp).clip(CircleShape).clickable {
                if (image == null) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else menu = true
            },
            shape = CircleShape, color = Paper, border = BorderStroke(2.dp, Gold),
        ) {
            if (image != null) Image(image, "Portrait", contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp))
            else Box(contentAlignment = Alignment.Center) {
                Text(c.name.take(1).uppercase().ifEmpty { "+" }, style = MaterialTheme.typography.headlineMedium, fontFamily = Heading, color = Red)
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("Change portrait") }, {
                menu = false
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            })
            DropdownMenuItem({ Text("Remove portrait") }, {
                menu = false
                deletePortrait(ctx, c.portrait)
                onSave(c.setPortrait(null))
            })
        }
    }
}

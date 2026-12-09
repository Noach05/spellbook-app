package app.spellbook.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.spellbook.core.Spell
import app.spellbook.core.levelName

/** Red condensed heading with a rule after it, and optional text on the right (the PWA's `Section`). */
@Composable
fun Section(title: String, right: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), style = MaterialTheme.typography.titleSmall, color = Red)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(1.dp).background(Divider))
        if (right != null) Text(right, style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(8.dp),
        color = Paper,
        border = BorderStroke(1.dp, Line),
    ) { Column(Modifier.padding(12.dp), content = content) }
}

/** Title + muted body, used for summary and feature cards. */
@Composable
fun InfoCard(title: String, body: String?, extra: String? = null) = Panel {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, fontWeight = FontWeight.SemiBold)
        if (extra != null) Text("  $extra", style = MaterialTheme.typography.labelSmall, color = Muted)
    }
    if (!body.isNullOrBlank()) Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted)
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = Muted)

/** Full-width button that is filled when selected (the PWA's contained/outlined toggle buttons). */
@Composable
fun ChoiceButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val pad = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    if (selected) Button(onClick, modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(8.dp), contentPadding = pad) { content() }
    else OutlinedButton(
        onClick, modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(8.dp), contentPadding = pad,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) { content() }
}

@Composable
fun ChoiceButton(selected: Boolean, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    ChoiceButton(selected, onClick, modifier) { Text(text) }

/** Button with a name and a caption underneath (feats). */
@Composable
fun ChoiceWithText(selected: Boolean, title: String, caption: String, onClick: () -> Unit) =
    ChoiceButton(selected, onClick) {
        Column(Modifier.fillMaxWidth()) {
            Text(title)
            Text(caption, style = MaterialTheme.typography.bodySmall)
        }
    }

/** Spell pick list grouped by level, like the PWA's `pick`. [caption] is shown on the right. */
@Composable
fun SpellPicker(spells: List<Spell>, selected: List<String>, onToggle: (String) -> Unit, caption: (Spell) -> String = { "${it.school} · ${it.range}" }) {
    for (l in spells.map { it.level }.distinct().sorted()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Section(levelName(l))
            for (s in spells.filter { it.level == l }) {
                ChoiceButton(s.name in selected, { onToggle(s.name) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(s.name, Modifier.weight(1f))
                        Text(caption(s), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun Tag(text: String, color: Color = Color.White, outlined: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (outlined) Color.Transparent else Color(0xFF3A3A3A),
        border = if (outlined) BorderStroke(1.dp, color) else null,
    ) { Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = color) }
}

/** Dropdown field (a read-only text field that opens a menu). */
@Composable
fun <T> SelectField(
    label: String,
    value: T?,
    options: List<T>,
    text: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = value?.let(text) ?: "",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            isError = isError,
            label = { Text(label) },
            trailingIcon = { Text("▾") },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable { open = true })
        DropdownMenu(open, { open = false }) {
            for (o in options) DropdownMenuItem(text = { Text(text(o)) }, onClick = { onSelect(o); open = false })
        }
    }
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = false) =
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.all { it.isDigit() || (decimal && it == '.') || it == '-' }) onChange(v) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )

/** Segmented choice (the PWA's ToggleButtonGroup). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((v, label) in options) ChoiceButton(v == value, { onChange(v) }, Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 2)
        }
    }
}

@Composable
fun SmallButton(text: String, onClick: () -> Unit, enabled: Boolean = true, color: Color = Red) =
    OutlinedButton(
        onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        shape = RoundedCornerShape(6.dp), modifier = Modifier.height(32.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text, style = MaterialTheme.typography.labelMedium) }

@Composable
fun Dot(filled: Boolean) = Box(
    Modifier.width(14.dp).height(14.dp)
        .border(2.dp, Red, RoundedCornerShape(50))
        .background(if (filled) Red else Color.Transparent, RoundedCornerShape(50)),
)

@Composable
fun Gap(h: Int = 8) = Spacer(Modifier.height(h.dp))

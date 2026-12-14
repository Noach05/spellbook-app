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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.spellbook.core.Spell
import app.spellbook.core.levelName

/** Red condensed heading with a rule after it, and optional text on the right (the PWA's `Section`). */
/** Section title in the style of a rulebook stat block: serif small caps in red over a tapering red rule. */
@Composable
fun Section(title: String, right: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title.uppercase(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Red)
            if (right != null) Text(right, style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        Rule()
    }
}

/** Tapering rule (thick on the left, fading out), as under headings in a printed rulebook. */
@Composable
fun Rule(color: Color = Red, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().padding(top = 3.dp).height(2.dp).background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.5f), Color.Transparent))))

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(4.dp),
        color = Paper,
        border = BorderStroke(1.dp, Line),
        shadowElevation = if (ThemeState.dark) 0.dp else 1.dp,
    ) { Column(Modifier.padding(12.dp), content = content) }
}

/** Title + muted body, used for summary and feature cards. */
@Composable
fun InfoCard(title: String, body: String?, extra: String? = null) = Panel {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, fontFamily = Heading, fontWeight = FontWeight.Bold)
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
    if (selected) Button(onClick, modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(4.dp), contentPadding = pad) { content() }
    else OutlinedButton(
        onClick, modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(4.dp), contentPadding = pad,
        border = BorderStroke(1.dp, Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink, containerColor = Paper),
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
            Text(title, fontFamily = Heading, fontWeight = FontWeight.Bold)
            // Long feat texts (imported PHB feats) are clamped so the list stays scannable
            Text(caption.replace("**", ""), style = MaterialTheme.typography.bodySmall, maxLines = if (selected) 30 else 3, overflow = TextOverflow.Ellipsis)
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
fun Tag(text: String, color: Color = Ink, outlined: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (outlined) Color.Transparent else TagBg,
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
        shape = RoundedCornerShape(4.dp), modifier = Modifier.height(32.dp),
        border = BorderStroke(1.dp, if (enabled) color.copy(alpha = 0.6f) else Line),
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

/** Level filter chips ("All", "Cantrips", "1" ... ) with counts. [level] null = all. */
@Composable
fun LevelChips(levels: List<Int>, counts: Map<Int, Int>, level: Int?, onLevel: (Int?) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ChoiceButton(level == null, { onLevel(null) }) { Text("All", style = MaterialTheme.typography.labelMedium) } }
        items(levels.size) { j ->
            val l = levels[j]
            ChoiceButton(level == l, { onLevel(l) }) {
                Text("${if (l == 0) "Cantrips" else "L$l"} (${counts[l] ?: 0})", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

/**
 * Spell picker for long lists (level-up at high levels, learning, preparing): level chips, a search box and the
 * current picks on top so they stay visible while filtering. Starts on the highest level, where the new spells are.
 */
@Composable
fun FilteredSpellPicker(
    spells: List<Spell>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    caption: (Spell) -> String = { "${it.school} · ${it.range}" },
    startAll: Boolean = false,
) {
    val levels = spells.map { it.level }.distinct().sorted()
    var level by remember(levels) { mutableStateOf(if (startAll || levels.size <= 1) null else levels.lastOrNull()) }
    var query by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (levels.size > 1) LevelChips(levels, spells.groupingBy { it.level }.eachCount(), level) { level = it }
        if (spells.size > 10) OutlinedTextField(query, { query = it }, label = { Text("Search name or school") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val picked = spells.filter { it.name in selected }
        if (picked.isNotEmpty()) MutedText("Picked: " + picked.joinToString(", ") { it.name })
        val shown = spells.filter { (level == null || it.level == level) && (query.isBlank() || it.name.contains(query, true) || it.school.contains(query, true)) }
        if (shown.isEmpty()) MutedText("No spells match.")
        SpellPicker(shown, selected, onToggle, caption)
    }
}

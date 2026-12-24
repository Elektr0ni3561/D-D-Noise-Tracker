package com.dnd.noisetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dnd.noisetracker.R
import com.dnd.noisetracker.domain.AppSettings
import com.dnd.noisetracker.domain.ScoringMode
import com.dnd.noisetracker.domain.Palette
import kotlin.math.roundToInt

@Composable
fun Toggle(label: Int, checked: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = set)
        .heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
fun NumberDialog(label: String, initial: Int, range: IntRange, close: () -> Unit, set: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in range }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(label) },
        text = {
            OutlinedTextField(text, {
                if (it.length <= 3 && it.all(Char::isDigit)) text = it
            }, singleLine = true, isError = value == null,
                label = { Text(stringResource(R.string.range, range.first, range.last)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        },
        confirmButton = {
            TextButton(onClick = { value?.let(set); close() }, enabled = value != null) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun NumberControl(id: Int, value: Int, range: IntRange, set: (Int) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val label = stringResource(id)
    val description = stringResource(R.string.edit, label, draft.roundToInt())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton({ editing = true }, Modifier.semantics { contentDescription = description }) {
            Text(draft.roundToInt().toString())
        }
    }
    Slider(draft, { draft = it }, Modifier.semantics { contentDescription = label },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        onValueChangeFinished = { set(draft.roundToInt()) })
    if (editing) NumberDialog(label, value, range, { editing = false }, set)
}

@Composable
fun SettingsControls(ui: UiState, preview: () -> Unit, update: (AppSettings) -> Unit) {
    val settings = ui.settings
    NumberControl(R.string.threshold, settings.threshold, 0..100) { update(settings.copy(threshold = it)) }
    NumberControl(R.string.seconds, settings.seconds, 1..60) { update(settings.copy(seconds = it)) }
    NumberControl(R.string.goal, settings.goal, 1..100) { update(settings.copy(goal = it)) }
    Text(stringResource(R.string.mode), color = MaterialTheme.colorScheme.primary)
    ScoringMode.entries.forEach { mode ->
        val selected = mode == settings.mode
        Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
            update(settings.copy(mode = mode))
        }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected, null)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(if (mode == ScoringMode.BURSTS) R.string.bursts else R.string.continuous))
        }
    }
    if (settings.mode == ScoringMode.BURSTS && settings.threshold == 0)
        Text(stringResource(R.string.zero_burst), color = MaterialTheme.colorScheme.error)
    HorizontalDivider()
    Toggle(R.string.hold_pause, settings.holdPause) { update(settings.copy(holdPause = it)) }
    Toggle(R.string.vibration, settings.vibration) { update(settings.copy(vibration = it)) }
    Toggle(R.string.sound, settings.sound) { update(settings.copy(sound = it)) }
    if (ui.active) Text(stringResource(R.string.preview_pause), style = MaterialTheme.typography.bodySmall)
    else TextButton(preview) { Text(stringResource(R.string.preview)) }
    if (ui.error == R.string.sound_error)
        Text(stringResource(R.string.sound_error), color = MaterialTheme.colorScheme.error)
    Toggle(R.string.awake, settings.keepAwake) { update(settings.copy(keepAwake = it)) }
    HorizontalDivider()
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.palette), Modifier.weight(1f))
            Swatch(settings.palette)
            Text("  ▾")
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 320.dp)) {
            Palette.entries.forEach { palette ->
                DropdownMenuItem(
                    text = { Swatch(palette) },
                    trailingIcon = { if (settings.palette == palette) Text("✓") },
                    onClick = {
                        expanded = false
                        update(settings.copy(palette = palette))
                    }
                )
            }
        }
    }
}

@Composable
private fun Swatch(palette: Palette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).background(palette.accent(), CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(when (palette) {
            Palette.GOLD -> R.string.gold
            Palette.ICE -> R.string.ice
            Palette.AMETHYST -> R.string.amethyst
            Palette.EMERALD -> R.string.emerald
            Palette.COPPER -> R.string.copper
            Palette.MOON -> R.string.moon
            Palette.ROSE -> R.string.rose
            Palette.TURQUOISE -> R.string.turquoise
            Palette.INDIGO -> R.string.indigo
            Palette.LIME -> R.string.lime
        }))
    }
}

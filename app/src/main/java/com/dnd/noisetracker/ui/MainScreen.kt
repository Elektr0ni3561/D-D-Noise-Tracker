package com.dnd.noisetracker.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnd.noisetracker.BuildConfig
import com.dnd.noisetracker.R
import com.dnd.noisetracker.domain.Phase
import kotlin.math.roundToInt

private val gold = Color(0xFFE9C486)
private val safe = Color(0xFF79D5A5)
private val danger = Color(0xFFFF766C)
private val track = Color(0xFF494441)
private val palette = darkColorScheme(
    primary = gold, onPrimary = Color(0xFF382408), secondary = Color(0xFFD7A574),
    background = Color(0xFF111215), surface = Color(0xFF1D1F23),
    surfaceContainer = Color(0xFF252629), error = danger, outline = Color(0xFF957952)
)

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Meters(ui: UiState) {
    val session = ui.session
    val goal = ui.settings.goal
    val event = session.phase == Phase.EVENT
    val threshold = ui.settings.threshold
    val color by animateColorAsState(if (ui.active && ui.level >= threshold) danger else safe)
    val amplitude by animateFloatAsState(ui.level / 100f, tween(115))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.noise), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.limit, threshold), color = gold)
        }
        Text(ui.level.toString(), fontSize = 58.sp, lineHeight = 64.sp, color = color)
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val top = Offset(0f, size.height / 4)
            drawRect(track, top, Size(size.width, size.height / 2))
            drawRect(color, top, Size(size.width * amplitude, size.height / 2))
            val x = size.width * threshold / 100
            drawLine(gold, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
        Text(stringResource(when {
            ui.simulation -> R.string.simulate
            ui.active -> R.string.mic_on
            session.phase == Phase.PAUSED -> R.string.paused
            else -> R.string.mic_off
        }), style = MaterialTheme.typography.bodyMedium)
    }
    Panel {
        Text(stringResource(R.string.danger), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.score, session.points, goal), color = if (event) danger else gold,
            fontSize = 38.sp, lineHeight = 44.sp)
        val columns = if (goal <= 12) goal else 10
        val rows = (goal + columns - 1) / columns
        Canvas(Modifier.fillMaxWidth().height((rows * 12).dp)) {
            val width = size.width / columns
            val height = size.height / rows
            repeat(goal) { i ->
                drawRect(if (i >= session.points) track else if (event) danger else gold,
                    Offset(width * (i % columns), height * (i / columns)),
                    Size(width - 3.dp.toPx(), height - 3.dp.toPx()))
            }
        }
        AnimatedVisibility(event, enter = fadeIn() + expandVertically()) {
            Text(stringResource(R.string.event), Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                color = danger, style = MaterialTheme.typography.headlineSmall)
        }
        if (!event) {
            Text(if (session.remainingMs > 0) stringResource(R.string.timer, session.remainingMs / 1000.0)
                else stringResource(R.string.ready))
            LinearProgressIndicator(progress = { 1f - session.remainingMs / (ui.settings.seconds * 1000f) },
                modifier = Modifier.fillMaxWidth(), trackColor = track)
        }
    }
}

@Composable
fun MainScreen(ui: UiState, model: MainViewModel, begin: (Boolean) -> Unit, permissions: () -> Unit) {
    MaterialTheme(colorScheme = palette) {
        Surface(Modifier.fillMaxSize(), color = palette.background) {
            if (!ui.ready) {
                Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Surface
            }
            val scroll = rememberScrollState()
            LaunchedEffect(ui.session.phase, ui.error) {
                if (ui.session.phase == Phase.EVENT || ui.error != null) scroll.animateScrollTo(0)
            }
            Column(Modifier.safeDrawingPadding().verticalScroll(scroll)
                .padding(16.dp).widthIn(max = 600.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.app_name), color = gold, fontFamily = FontFamily.Serif,
                    style = MaterialTheme.typography.headlineSmall)
                ui.error?.let {
                    Text(stringResource(it), color = danger)
                    if (it == R.string.permission_error)
                        TextButton(onClick = permissions) { Text(stringResource(R.string.permissions)) }
                }
                Meters(ui)
                val phase = ui.session.phase
                if (ui.calibrationMs != null) {
                    Text(stringResource(R.string.measuring, ui.calibrationMs / 1000.0), color = gold)
                    LinearProgressIndicator(progress = { 1 - ui.calibrationMs / 5000f }, Modifier.fillMaxWidth())
                    OutlinedButton(model::pause) { Text(stringResource(R.string.cancel)) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (phase != Phase.EVENT) {
                            Button({ if (ui.active) model.pause() else begin(false) },
                                Modifier.weight(1.4f).heightIn(min = 52.dp)) {
                                Text(stringResource(when (phase) {
                                    Phase.RUNNING -> R.string.pause
                                    Phase.PAUSED -> R.string.resume
                                    else -> R.string.start
                                }))
                            }
                        }
                        OutlinedButton(model::reset, Modifier.weight(1f).heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.reset))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton({ model.adjust(-1) }, Modifier.weight(1f), enabled = ui.session.points > 0) {
                            Text(stringResource(R.string.minus))
                        }
                        OutlinedButton({ model.adjust(1) }, Modifier.weight(1f), enabled = ui.session.points < ui.settings.goal) {
                            Text(stringResource(R.string.plus))
                        }
                    }
                    if (phase != Phase.EVENT)
                        TextButton({ begin(true) }) { Text(stringResource(R.string.calibrate)) }
                    ui.suggestion?.let { suggested ->
                        var edit by rememberSaveable { mutableStateOf(false) }
                        val apply: (Int) -> Unit = { model.configure(ui.settings.copy(threshold = it)) }
                        Panel {
                            Text(stringResource(R.string.suggestion, suggested))
                            Row {
                                TextButton({ apply(suggested) }) { Text(stringResource(R.string.apply)) }
                                TextButton({ edit = true }) { Text(stringResource(R.string.change)) }
                            }
                        }
                        if (edit) NumberDialog(stringResource(R.string.threshold), suggested, 0..100,
                            { edit = false }, apply)
                    }
                    if (BuildConfig.DEBUG) Panel {
                        Toggle(R.string.simulate, ui.simulation, model::simulation)
                        if (ui.simulation) {
                            val label = stringResource(R.string.sim_level)
                            Text("$label: ${ui.simulatedLevel}")
                            Slider(ui.simulatedLevel.toFloat(), { model.simulate(it.roundToInt()) },
                                Modifier.semantics { contentDescription = label }, valueRange = 0f..100f)
                        }
                    }
                    Panel { SettingsControls(ui.settings, model::configure) }
                }
            }
        }
    }
}

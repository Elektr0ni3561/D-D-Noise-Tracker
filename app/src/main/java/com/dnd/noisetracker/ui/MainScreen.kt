package com.dnd.noisetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnd.noisetracker.BuildConfig
import com.dnd.noisetracker.R
import com.dnd.noisetracker.domain.*
import kotlin.math.roundToInt

private val safe = Color(0xFF75D6A4)
private val danger = Color(0xFFFF6868)

internal fun Palette.accent() = when (this) {
    Palette.GOLD -> Color(0xFFEAC183)
    Palette.ICE -> Color(0xFF83D7FF)
    Palette.AMETHYST -> Color(0xFFCAA1FF)
    Palette.EMERALD -> Color(0xFF67D99D)
    Palette.COPPER -> Color(0xFFFF995D)
    Palette.MOON -> Color(0xFFE0E6F1)
    Palette.ROSE -> Color(0xFFFF99BC)
    Palette.TURQUOISE -> Color(0xFF53DFD2)
    Palette.INDIGO -> Color(0xFF94A2FF)
    Palette.LIME -> Color(0xFFC6E669)
}

@Composable
fun MainScreen(ui: UiState, model: MainViewModel, begin: (Boolean) -> Unit, permissions: () -> Unit) {
    val accent = ui.settings.palette.accent()
    val background = lerp(Color(0xFF09090D), accent, .035f)
    val scheme = darkColorScheme(primary = accent, onPrimary = background, background = background,
        surface = lerp(background, accent, .06f), secondary = accent, error = danger)
    var menu by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val phase = ui.session.phase
    LaunchedEffect(phase) {
        if (phase == Phase.EVENT) {
            menu = false
            confirm = false
        }
    }
    BackHandler(menu) { menu = false }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            lerp(background, accent, .065f), background, background
        ))).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            if (!ui.ready) CircularProgressIndicator()
            else if (menu) {
                Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.settings), Modifier.weight(1f), color = accent,
                            style = MaterialTheme.typography.headlineSmall)
                        TextButton({ menu = false }) { Text(stringResource(R.string.back)) }
                    }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ menu = false; begin(true) }, Modifier.fillMaxWidth(),
                            enabled = phase != Phase.EVENT) { Text(stringResource(R.string.calibrate)) }
                        SettingsControls(ui, model::playAlert, model::configure)
                        if (BuildConfig.DEBUG) {
                            HorizontalDivider()
                            Toggle(R.string.debug_mode, ui.settings.debugMode) {
                                model.configure(ui.settings.copy(debugMode = it))
                            }
                            if (ui.settings.debugMode)
                                Toggle(R.string.simulate, ui.simulation, model::simulation)
                        }
                    }
                }
            } else {
                Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val resetLabel = stringResource(R.string.reset)
                        IconButton({ confirm = true }, enabled = ui.calibrationMs == null) {
                            Text("↺", Modifier.clearAndSetSemantics {
                                contentDescription = resetLabel
                            }, color = accent, fontSize = 30.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(8.dp).background(if (ui.active) safe else accent, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(when {
                            ui.simulation -> R.string.sim_short
                            ui.active -> R.string.mic_on
                            phase == Phase.PAUSED -> R.string.pause
                            else -> R.string.mic_off
                        }), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.weight(1f))
                        val settingsLabel = stringResource(R.string.settings)
                        IconButton({ model.releaseHold(false); menu = true }, enabled = ui.calibrationMs == null) {
                            Canvas(Modifier.size(25.dp).semantics { contentDescription = settingsLabel }) {
                                repeat(3) { i ->
                                    val y = size.height * (.18f + i * .32f)
                                    drawLine(accent, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                                    drawCircle(accent, 3.5.dp.toPx(), Offset(size.width *
                                        if (i == 1) .7f else .3f, y))
                                }
                            }
                        }
                    }
                    val scroll = rememberScrollState()
                    LaunchedEffect(phase, ui.error) {
                        if (phase == Phase.EVENT && ui.error == null) scroll.animateScrollTo(scroll.maxValue)
                        else if (ui.error != null) scroll.animateScrollTo(0)
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly) {
                        Volume(ui)
                        ui.error?.let {
                            Text(stringResource(it), color = danger)
                            if (it == R.string.permission_error)
                                TextButton(permissions) { Text(stringResource(R.string.permissions)) }
                        }
                        Points(ui)
                        if (ui.calibrationMs != null) {
                            Text(stringResource(R.string.measuring, ui.calibrationMs / 1000.0), color = accent)
                            LinearProgressIndicator({ 1 - ui.calibrationMs / 5000f }, Modifier.fillMaxWidth())
                        } else {
                            if (BuildConfig.DEBUG && ui.simulation && phase != Phase.EVENT) {
                                val label = stringResource(R.string.sim_level)
                                Slider(ui.simulatedLevel.toFloat(), { model.simulate(it.roundToInt()) },
                                    Modifier.semantics { contentDescription = label }, valueRange = 0f..100f)
                            }
                            ui.suggestion?.let { suggested ->
                                var edit by rememberSaveable { mutableStateOf(false) }
                                val apply: (Int) -> Unit = { model.configure(ui.settings.copy(threshold = it)) }
                                Text(stringResource(R.string.suggestion, suggested))
                                Row {
                                    TextButton({ apply(suggested) }) { Text(stringResource(R.string.apply)) }
                                    TextButton({ edit = true }) { Text(stringResource(R.string.change)) }
                                }
                                if (edit) NumberDialog(stringResource(R.string.threshold), suggested, 0..100,
                                    { edit = false }, apply)
                            }
                        }
                    }
                    if (ui.calibrationMs != null) {
                        OutlinedButton(model::pause) { Text(stringResource(R.string.cancel)) }
                    } else SessionButtons(ui, model) { begin(false) }
                }
            }
        }
        }
        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.reset_question)) },
            confirmButton = { TextButton({ confirm = false; model.reset() }) { Text(stringResource(R.string.reset)) } },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun Volume(ui: UiState) {
    val accent = MaterialTheme.colorScheme.primary
    val threshold = ui.settings.threshold
    val color by animateColorAsState(if (ui.active && ui.level >= threshold) danger else safe)
    val volume by animateFloatAsState(ui.level / 100f, tween(115))
    val label = stringResource(R.string.noise)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ui.level.toString(), Modifier.semantics { contentDescription = label },
            fontSize = 80.sp, lineHeight = 88.sp, fontWeight = FontWeight.Bold,
            color = if (ui.active) color else accent)
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val step = size.width / 25
            val gap = step * .22f
            repeat(25) { i ->
                val origin = Offset(i * step + gap / 2, size.height * .15f)
                val bar = Size(step - gap, size.height * .7f)
                drawRoundRect(accent.copy(alpha = .14f), origin, bar, CornerRadius(gap))
                val fraction = (volume * 25 - i).coerceIn(0f, 1f)
                if (fraction > 0) drawRoundRect(color, origin, Size(bar.width * fraction, bar.height), CornerRadius(gap))
            }
            val x = size.width * threshold / 100
            drawLine(accent, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
        Text(stringResource(R.string.limit, threshold), color = accent)
    }
}

private fun DrawScope.skull(origin: Offset, unit: Float, color: Color, cutout: Color) {
    fun at(x: Float, y: Float) = origin + Offset(x * unit, y * unit)
    // A single silhouette keeps the opacity uniform on unearned points.
    val silhouette = Path().apply {
        moveTo(.5f, .05f)
        cubicTo(.19f, .05f, .07f, .22f, .07f, .45f)
        cubicTo(.07f, .62f, .14f, .69f, .25f, .73f)
        lineTo(.25f, .87f)
        quadraticTo(.25f, .94f, .32f, .94f)
        lineTo(.68f, .94f)
        quadraticTo(.75f, .94f, .75f, .87f)
        lineTo(.75f, .73f)
        cubicTo(.86f, .69f, .93f, .62f, .93f, .45f)
        cubicTo(.93f, .22f, .81f, .05f, .5f, .05f)
        close()
        transform(Matrix().apply { scale(unit, unit) })
        translate(origin)
    }
    drawPath(silhouette, color)
    for (x in listOf(.32f,.68f)) {
        rotate(if (x < .5f) 20f else -20f, at(x,.5f)) {
            drawOval(cutout, at(x - .13f,.4f), Size(unit * .26f, unit * .21f))
        }
    }
    drawCircle(cutout, unit * .058f, at(.5f,.69f))
    for (x in listOf(.415f,.585f)) drawLine(cutout, at(x,.82f), at(x,.97f), unit * .045f)
}

@Composable
private fun Points(ui: UiState) {
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background
    val goal = ui.settings.goal
    val score = ui.session.points
    val cols = minOf(goal, 10)
    val rows = (goal + cols - 1) / cols
    val countText = stringResource(R.string.score, score, goal)
    val label = "${stringResource(R.string.danger)}: $countText"
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().semantics { contentDescription = label }.height((rows * when {
            goal <= 6 -> 68
            goal <= 20 -> 40
            else -> 24
        }).dp)) {
            val step = minOf(size.width / cols, size.height / rows)
            repeat(goal) { i ->
                val count = minOf(cols, goal - i / cols * cols)
                val x = (size.width - count * step) / 2 + i % cols * step
                val tint = if (i >= goal - 2) danger else accent
                skull(Offset(x, i / cols * step), step, if (i < score) tint else tint.copy(alpha = .28f), background)
            }
        }
        if (BuildConfig.DEBUG && ui.settings.debugMode) Text(countText, Modifier.clearAndSetSemantics {},
            fontSize = 28.sp, lineHeight = 36.sp, color = if (score == goal) danger else accent)
        AnimatedVisibility(ui.session.phase == Phase.EVENT, enter = fadeIn() + expandVertically()) {
            Text(stringResource(R.string.event), Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                color = danger, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun SessionButtons(ui: UiState, model: MainViewModel, begin: () -> Unit) {
    val phase = ui.session.phase
    val remaining = ui.session.remainingMs
    val hold = ui.settings.holdPause && (phase == Phase.RUNNING || ui.holding)
    val label = stringResource(when {
        phase == Phase.EVENT -> R.string.reset
        hold -> R.string.hold_hint
        phase == Phase.RUNNING -> R.string.pause
        phase == Phase.PAUSED -> R.string.resume
        else -> R.string.start
    })
    val action: () -> Unit = when (phase) {
        Phase.EVENT -> model::reset
        Phase.RUNNING -> model::pause
        else -> begin
    }
    val accent = MaterialTheme.colorScheme.primary
    if (hold) Text(label, style = MaterialTheme.typography.labelMedium, color = accent)
    LinearProgressIndicator({ 1 - remaining / (ui.settings.seconds * 1000f) },
        Modifier.fillMaxWidth(.56f).padding(vertical = 10.dp), trackColor = accent.copy(alpha = .14f))
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val minus = stringResource(R.string.minus)
        val plus = stringResource(R.string.plus)
        OutlinedButton({ model.adjust(-1) }, Modifier.weight(1f).height(72.dp),
            enabled = ui.session.points > 0, shape = RoundedCornerShape(22.dp), contentPadding = PaddingValues(0.dp)) {
            Text("−", Modifier.clearAndSetSemantics { contentDescription = minus }, fontSize = 38.sp)
        }
        val gesture = if (hold) Modifier.pointerInput(model) {
            detectTapGestures(onPress = {
                model.hold()
                try {
                    model.releaseHold(tryAwaitRelease())
                } finally {
                    model.releaseHold(false)
                }
            })
        }.semantics { onClick { action(); true } } else Modifier.clickable(onClick = action)
        Box(Modifier.size(84.dp).background(if (ui.holding) safe else accent, CircleShape)
            .semantics { contentDescription = label; role = Role.Button }.then(gesture),
            contentAlignment = Alignment.Center) {
            Text(when (phase) {
                Phase.EVENT -> "↺"
                Phase.RUNNING -> "Ⅱ"
                else -> "▶"
            }, Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton({ model.adjust(1) }, Modifier.weight(1f).height(72.dp),
            enabled = ui.session.points < ui.settings.goal, shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(0.dp)) {
            Text("+", Modifier.clearAndSetSemantics { contentDescription = plus }, fontSize = 38.sp)
        }
    }
}

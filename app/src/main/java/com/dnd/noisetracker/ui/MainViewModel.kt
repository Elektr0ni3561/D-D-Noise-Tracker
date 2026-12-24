package com.dnd.noisetracker.ui

import android.app.Application
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dnd.noisetracker.BuildConfig
import com.dnd.noisetracker.R
import com.dnd.noisetracker.audio.NoiseMonitor
import com.dnd.noisetracker.audio.Signal
import com.dnd.noisetracker.data.SettingsRepository
import com.dnd.noisetracker.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.io.IOException

data class UiState(
    val ready: Boolean = false,
    val session: SessionState = SessionState(),
    val settings: AppSettings = AppSettings(),
    val level: Int = 0,
    val simulation: Boolean = false,
    val simulatedLevel: Int = 40,
    val holding: Boolean = false,
    val calibrationMs: Long? = null,
    val suggestion: Int? = null,
    val error: Int? = null
) {
    val active get() = session.phase == Phase.RUNNING || calibrationMs != null
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = NoiseEngine(SystemClock::elapsedRealtime)
    private val monitor = NoiseMonitor(app)
    private val repository = SettingsRepository(app)
    private val writes = Channel<AppSettings>(Channel.CONFLATED)
    private val mutable = MutableStateFlow(UiState())
    val state = mutable.asStateFlow()
    private var ui: UiState
        get() = mutable.value
        set(value) { mutable.value = value }
    private var input: Job? = null
    private var alert: Ringtone? = null
    private var stopAlertJob: Job? = null
    private var visible = false
    private var resumeAfterRotation = false
    private val samples = mutableListOf<Int>()
    private var calibrationStart: Long? = null

    init {
        viewModelScope.launch {
            try {
                engine.configure(repository.load())
            } catch (_: IOException) {
                ui = ui.copy(error = R.string.storage_error)
            }
            ui = ui.copy(ready = true, settings = engine.settings)
            for (value in writes) {
                try {
                    repository.save(value)
                } catch (_: IOException) {
                    ui = ui.copy(error = R.string.storage_error)
                }
            }
        }
    }

    fun show() {
        visible = true
        if (resumeAfterRotation) {
            resumeAfterRotation = false
            begin(false)
        }
    }

    fun hide(rotating: Boolean) {
        visible = false
        stopAlert()
        resumeAfterRotation = rotating && engine.phase == Phase.RUNNING
        pause()
    }

    fun begin(calibrate: Boolean) {
        if (!visible || !ui.ready || engine.phase == Phase.EVENT) return
        stopAlert()
        pause()
        ui = ui.copy(error = null, suggestion = null)
        if (calibrate) {
            ui = ui.copy(calibrationMs = 5000)
        } else {
            engine.start()
            publish()
        }
        // Store the job before simulation can emit its first (possibly winning) sample.
        input = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val levels = if (ui.simulation && BuildConfig.DEBUG) flow {
                while (true) {
                    emit(ui.simulatedLevel)
                    delay(75)
                }
            } else monitor.levels()
            levels.catch { cause ->
                fail(if (cause is SecurityException) R.string.permission_error else R.string.mic_error)
            }.collect { level ->
                ensureActive()
                if (visible && ui.active) process(level)
            }
        }
        input?.start()
    }

    private fun process(level: Int) {
        if (ui.calibrationMs != null) {
            val now = SystemClock.elapsedRealtime()
            val start = calibrationStart ?: now.also { calibrationStart = it }
            samples.add(level)
            val remaining = 5000L - (now - start)
            if (remaining <= 0) {
                val threshold = Signal.suggestedThreshold(samples)
                pause()
                ui = ui.copy(suggestion = threshold)
            } else ui = ui.copy(level = level, calibrationMs = remaining)
        } else {
            engine.sample(level)
            publish(level)
        }
    }

    private fun stopInput() {
        input?.cancel()
        input = null
        calibrationStart = null
        samples.clear()
        ui = ui.copy(level = 0, calibrationMs = null, holding = false)
    }

    fun hold() {
        if (engine.phase != Phase.RUNNING || !ui.settings.holdPause) return
        pause()
        ui = ui.copy(holding = true)
    }

    fun releaseHold(resume: Boolean) {
        if (!ui.holding) return
        ui = ui.copy(holding = false)
        if (resume && visible && engine.phase == Phase.PAUSED) begin(false)
    }

    fun pause() {
        stopInput()
        engine.pause()
        publish()
    }

    fun reset() {
        stopAlert()
        stopInput()
        engine.reset()
        ui = ui.copy(error = null, suggestion = null)
        publish()
    }

    fun fail(message: Int) {
        pause()
        ui = ui.copy(error = message)
    }

    fun adjust(delta: Int) {
        if (ui.calibrationMs != null || !ui.ready) return
        engine.adjust(delta)
        publish()
    }

    fun configure(value: AppSettings) {
        if (!ui.ready || ui.calibrationMs != null) return
        if (!value.debugMode && ui.simulation) simulation(false)
        engine.configure(value)
        writes.trySend(value)
        ui = ui.copy(suggestion = null)
        publish()
    }

    fun simulation(enabled: Boolean) {
        if (!BuildConfig.DEBUG || !ui.settings.debugMode) return
        pause()
        ui = ui.copy(simulation = enabled, error = null, suggestion = null)
    }

    fun simulate(level: Int) {
        if (BuildConfig.DEBUG) ui = ui.copy(simulatedLevel = level)
    }

    private fun publish(level: Int = ui.level) {
        val event = engine.phase == Phase.EVENT && ui.session.phase != Phase.EVENT
        if (engine.phase != Phase.EVENT && ui.session.phase == Phase.EVENT) stopAlert()
        if (event) {
            stopInput()
            ui = ui.copy(suggestion = null)
        }
        ui = ui.copy(session = engine.snapshot(), settings = engine.settings,
            level = if (event) 0 else level)
        if (event && visible) notifyEvent()
    }

    @Suppress("DEPRECATION")
    private fun notifyEvent() {
        val app = getApplication<Application>()
        if (ui.settings.vibration) runCatching {
            app.getSystemService(Vibrator::class.java)?.vibrate(
                VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
        if (ui.settings.sound) playAlert()
    }

    private fun stopAlert() {
        stopAlertJob?.cancel()
        runCatching { alert?.stop() }
        alert = null
    }

    fun playAlert() {
        if (!visible || ui.active) return
        stopAlert()
        if (ui.error == R.string.sound_error) ui = ui.copy(error = null)
        val app = getApplication<Application>()
        val audio = app.getSystemService(AudioManager::class.java)
        runCatching {
            check(audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
                audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) > 0)
            val type = RingtoneManager.TYPE_NOTIFICATION
            checkNotNull(RingtoneManager.getActualDefaultRingtoneUri(app, type))
            alert = checkNotNull(RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(type)))
            alert?.play()
            stopAlertJob = viewModelScope.launch {
                delay(1800)
                stopAlert()
            }
        }.onFailure {
            ui = ui.copy(error = R.string.sound_error)
        }
    }

    override fun onCleared() = stopAlert()
}

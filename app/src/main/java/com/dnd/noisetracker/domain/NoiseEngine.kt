package com.dnd.noisetracker.domain

enum class ScoringMode { CONTINUOUS, BURSTS }
enum class Phase { IDLE, RUNNING, PAUSED, EVENT }
enum class Palette { GOLD, ICE, AMETHYST, EMERALD, COPPER, MOON, ROSE, TURQUOISE, INDIGO, LIME }

data class AppSettings(
    val threshold: Int = 65,
    val seconds: Int = 3,
    val goal: Int = 5,
    val mode: ScoringMode = ScoringMode.CONTINUOUS,
    val vibration: Boolean = true,
    val sound: Boolean = false,
    val keepAwake: Boolean = true,
    val holdPause: Boolean = false,
    val palette: Palette = Palette.GOLD,
    val debugMode: Boolean = false
) {
    init {
        require(threshold in 0..100 && seconds in 1..60 && goal in 1..100)
    }
}

data class SessionState(
    val phase: Phase = Phase.IDLE,
    val points: Int = 0,
    val remainingMs: Long = 0
)

/** All calls are serialized by the ViewModel on the main dispatcher. */
class NoiseEngine(private val clock: () -> Long) {
    var settings = AppSettings()
        private set
    var phase = Phase.IDLE
        private set
    private var points = 0
    private var awardedAt: Long? = null
    private var pausedAt: Long? = null
    private var armed = true
    private var quietSince: Long? = null

    private fun remaining(now: Long): Long = awardedAt?.let {
        (settings.seconds * 1000L - (now - it)).coerceAtLeast(0)
    } ?: 0L

    fun snapshot() = SessionState(phase, points, remaining(pausedAt ?: clock()))

    fun start() {
        if (phase != Phase.IDLE && phase != Phase.PAUSED) return
        pausedAt?.let { paused ->
            val offset = clock() - paused
            awardedAt = awardedAt?.plus(offset)
        }
        pausedAt = null
        phase = Phase.RUNNING
    }

    fun pause() {
        if (phase != Phase.RUNNING) return
        pausedAt = clock()
        quietSince = null
        phase = Phase.PAUSED
    }

    fun reset() {
        points = 0
        phase = Phase.IDLE
        awardedAt = null
        pausedAt = null
        armed = true
        quietSince = null
    }

    fun configure(value: AppSettings) {
        if (settings.threshold != value.threshold || settings.mode != value.mode) {
            armed = true
            quietSince = null
        }
        settings = value
        adjust(0)
    }

    fun adjust(delta: Int) {
        points = (points + delta.coerceIn(-1, 1)).coerceIn(0, settings.goal)
        if (points == settings.goal) {
            phase = Phase.EVENT
            awardedAt = null
            pausedAt = null
        } else if (phase == Phase.EVENT) {
            phase = Phase.PAUSED
            pausedAt = clock()
            armed = true
            quietSince = null
        }
    }

    fun sample(level: Int) {
        if (phase != Phase.RUNNING) return
        val now = clock()
        if (settings.mode == ScoringMode.BURSTS) {
            if (level < settings.threshold && level <= (settings.threshold - 4).coerceAtLeast(0)) {
                val since = quietSince ?: now
                quietSince = since
                if (now - since >= 250) armed = true
            } else quietSince = null
            if (!armed || level < settings.threshold) return
            // A burst during cooldown is consumed, never deferred.
            armed = false
        }
        if (level >= settings.threshold && remaining(now) == 0L) {
            awardedAt = now
            adjust(1)
        }
    }
}

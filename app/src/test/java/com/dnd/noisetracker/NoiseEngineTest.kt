package com.dnd.noisetracker

import com.dnd.noisetracker.domain.*
import org.junit.Assert.assertEquals
import org.junit.Test

class NoiseEngineTest {
    private var time = 0L
    private val engine = NoiseEngine { time }.apply { start() }
    private fun read(at: Long, level: Int = 65): Int {
        time = at
        engine.sample(level)
        return engine.snapshot().points
    }
    private fun bursts() = engine.configure(AppSettings(mode = ScoringMode.BURSTS))

    @Test fun below() = assertEquals(0, read(0, 64))
    @Test fun equalImmediately() = assertEquals(1, read(0))
    @Test fun aboveImmediately() = assertEquals(1, read(0, 99))
    @Test fun cooldownBoundary() {
        read(0)
        read(100, 0)
        assertEquals(1, read(2999))
        assertEquals(1L, engine.snapshot().remainingMs)
        assertEquals(2, read(3000))
        assertEquals(2, read(3000))
    }
    @Test fun continuous() {
        for (n in 0..3) assertEquals(n + 1, read(n * 3000L))
    }
    @Test fun sustainedBurst() {
        bursts()
        read(0)
        assertEquals(1, read(9000))
    }
    @Test fun hysteresisAndDebounce() {
        bursts()
        read(0)
        read(3000, 64)
        read(3400, 64)
        assertEquals(1, read(3500))
        read(4000, 60)
        read(4249, 60)
        assertEquals(1, read(4250))
        read(4400, 61)
        read(4650, 61)
        assertEquals(2, read(4700))
    }
    @Test fun burstDuringCooldownIsConsumed() {
        bursts()
        read(0)
        read(100, 0)
        read(400, 0)
        assertEquals(1, read(500))
        assertEquals(1, read(4000))
    }
    @Test fun eventOnlyOnceWhileAtGoal() {
        engine.configure(AppSettings(goal = 1))
        var events = 0
        repeat(5) {
            val before = engine.phase
            assertEquals(1, read(it * 4000L))
            if (engine.phase == Phase.EVENT && before != engine.phase) events++
        }
        assertEquals(1, events)
        engine.adjust(-1)
        assertEquals(0, read(30000))
        assertEquals(Phase.PAUSED, engine.phase)
        engine.start()
        assertEquals(1, read(30001))
        assertEquals(Phase.EVENT, engine.phase)
        engine.reset()
        assertEquals(SessionState(), engine.snapshot())
        engine.start()
        assertEquals(1, read(30001))
    }

    @Test fun correctingManualScoreClearsEvent() {
        repeat(5) { engine.adjust(1) }
        engine.adjust(-1)
        assertEquals(SessionState(Phase.PAUSED, 4), engine.snapshot())
        engine.adjust(1)
        assertEquals(Phase.EVENT, engine.phase)
        engine.configure(AppSettings(goal = 6))
        assertEquals(SessionState(Phase.PAUSED, 5), engine.snapshot())
    }
    @Test fun resetClearsCooldown() {
        read(0)
        engine.reset()
        engine.start()
        assertEquals(1, read(10))
    }
    @Test fun pauseFreezesTime() {
        read(0)
        time = 1000
        engine.pause()
        assertEquals(1, read(9000))
        assertEquals(2000L, engine.snapshot().remainingMs)
        engine.start()
        assertEquals(1, read(10999))
        assertEquals(2, read(11000))
    }
    @Test fun manualBounds() {
        engine.adjust(-1)
        assertEquals(0, engine.snapshot().points)
        repeat(9) { engine.adjust(1) }
        assertEquals(5, engine.snapshot().points)
        assertEquals(Phase.EVENT, engine.phase)
    }
    @Test fun changesTakeEffect() {
        read(0)
        engine.configure(AppSettings(seconds = 1, threshold = 70))
        assertEquals(1, read(1000))
        assertEquals(2, read(1001, 70))
        engine.configure(AppSettings(goal = 1))
        assertEquals(SessionState(Phase.EVENT, 1), engine.snapshot())
    }

    @Test fun zeroThresholdAndHundredPoints() {
        engine.configure(AppSettings(threshold = 0, seconds = 60, goal = 100))
        repeat(100) { assertEquals(it + 1, read(it * 60000L, 0)) }
        assertEquals(Phase.EVENT, engine.phase)
    }

    @Test fun quietTimeDoesNotIncludePause() {
        bursts()
        read(0)
        read(3100, 0)
        engine.pause()
        time = 8000
        engine.start()
        read(8050, 0)
        assertEquals(1, read(8100))
    }

    @Test fun manualCorrectionDoesNotChangeCooldown() {
        read(0)
        time = 500
        engine.adjust(-1)
        assertEquals(2500L, engine.snapshot().remainingMs)
        assertEquals(0, read(1000))
        engine.adjust(1)
        assertEquals(2, read(3000))
    }
}

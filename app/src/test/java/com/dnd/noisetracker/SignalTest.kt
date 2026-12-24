package com.dnd.noisetracker

import com.dnd.noisetracker.audio.Signal
import org.junit.Assert.assertEquals
import org.junit.Test

class SignalTest {
    @Test fun silence() {
        assertEquals(0.0, Signal.rms(shortArrayOf()), 0.0)
        val db = Signal.dbfs(Signal.rms(ShortArray(4800)))
        assertEquals(-120.0, db, 0.001)
        assertEquals(0, Signal.level(db))
    }
    @Test fun fullScaleWithoutOverflow() {
        val rms = Signal.rms(ShortArray(48000) { Short.MIN_VALUE })
        assertEquals(32768.0, rms, 0.0)
        assertEquals(100, Signal.level(Signal.dbfs(rms)))
    }
    @Test fun partialWindow() {
        val rms = Signal.rms(shortArrayOf(16384, -16384, 0), 2)
        assertEquals(-6.0206, Signal.dbfs(rms), 0.001)
        assertEquals(65, Signal.level(-21.0))
    }
    @Test fun medianIgnoresOutlier() {
        assertEquals(37, Signal.suggestedThreshold(listOf(27, 25, 99)))
        assertEquals(100, Signal.suggestedThreshold(listOf(99, 93)))
    }
}

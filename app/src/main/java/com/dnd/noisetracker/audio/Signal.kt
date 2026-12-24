package com.dnd.noisetracker.audio

import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

object Signal {
    fun rms(samples: ShortArray, count: Int = samples.size): Double {
        require(count in 0..samples.size)
        if (count == 0) return 0.0
        var sum = 0.0
        for (i in 0 until count) {
            val value = samples[i].toDouble()
            sum += value * value
        }
        return sqrt(sum / count)
    }

    fun dbfs(rms: Double) = 20 * log10((rms / 32768.0).coerceIn(1e-6, 1.0))
    fun level(dbfs: Double) = ((dbfs + 60) * 100 / 60).coerceIn(0.0, 100.0).roundToInt()

    fun suggestedThreshold(levels: List<Int>): Int {
        require(levels.isNotEmpty())
        val sorted = levels.sorted()
        val middle = sorted.size / 2
        return ((sorted[middle] + sorted[(sorted.size - 1) / 2]) / 2 + 10).coerceIn(0, 100)
    }
}

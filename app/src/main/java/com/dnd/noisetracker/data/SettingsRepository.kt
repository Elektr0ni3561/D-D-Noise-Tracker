package com.dnd.noisetracker.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.dnd.noisetracker.domain.AppSettings
import com.dnd.noisetracker.domain.Palette
import com.dnd.noisetracker.domain.ScoringMode
import kotlinx.coroutines.flow.first

private val Context.preferences by preferencesDataStore("noise")

class SettingsRepository(context: Context) {
    private val store = context.preferences
    private val threshold = intPreferencesKey("threshold")
    private val seconds = intPreferencesKey("seconds")
    private val goal = intPreferencesKey("goal")
    private val bursts = booleanPreferencesKey("bursts")
    private val vibration = booleanPreferencesKey("vibration")
    private val sound = booleanPreferencesKey("sound")
    private val awake = booleanPreferencesKey("keepAwake")
    private val hold = booleanPreferencesKey("holdPause")
    private val palette = stringPreferencesKey("palette")
    private val debugMode = booleanPreferencesKey("debugMode")

    suspend fun load(): AppSettings {
        val p = store.data.first()
        val defaults = AppSettings()
        return AppSettings(
            (p[threshold] ?: defaults.threshold).coerceIn(0, 100),
            (p[seconds] ?: defaults.seconds).coerceIn(1, 60),
            (p[goal] ?: defaults.goal).coerceIn(1, 100),
            if (p[bursts] == true) ScoringMode.BURSTS else ScoringMode.CONTINUOUS,
            p[vibration] ?: defaults.vibration,
            p[sound] ?: defaults.sound,
            p[awake] ?: defaults.keepAwake,
            p[hold] ?: defaults.holdPause,
            Palette.entries.firstOrNull { it.name == p[palette] } ?: defaults.palette,
            p[debugMode] ?: defaults.debugMode
        )
    }

    suspend fun save(value: AppSettings) {
        store.edit {
            it[threshold] = value.threshold
            it[seconds] = value.seconds
            it[goal] = value.goal
            it[bursts] = value.mode == ScoringMode.BURSTS
            it[vibration] = value.vibration
            it[sound] = value.sound
            it[awake] = value.keepAwake
            it[hold] = value.holdPause
            it[palette] = value.palette.name
            it[debugMode] = value.debugMode
        }
    }
}

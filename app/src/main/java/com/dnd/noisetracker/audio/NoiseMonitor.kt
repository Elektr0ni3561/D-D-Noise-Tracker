package com.dnd.noisetracker.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NoiseMonitor(private val context: Context) {
    private companion object {
        // Covers even a new activity starting while the previous recorder is releasing.
        val microphone = Mutex()
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    private fun checkPermission() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            throw SecurityException()
    }

    @SuppressLint("MissingPermission") // Checked immediately before opening and on each window.
    private fun open(): AudioRecord {
        checkPermission()
        for (rate in intArrayOf(48000, 44100)) {
            val minimum = AudioRecord.getMinBufferSize(rate, CHANNEL, FORMAT)
            if (minimum <= 0) continue
            val record = try {
                AudioRecord(MediaRecorder.AudioSource.MIC, rate, CHANNEL, FORMAT, maxOf(minimum, rate / 2))
            } catch (_: IllegalArgumentException) {
                continue
            }
            if (record.state == AudioRecord.STATE_INITIALIZED) return record
            record.release()
        }
        error("PCM input unavailable")
    }

    fun levels(): Flow<Int> = flow {
        microphone.withLock {
            val record = open()
            try {
                val pcm = ShortArray(record.sampleRate * 75 / 1000)
                record.startRecording()
                check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                var filled = 0
                var last = SystemClock.elapsedRealtime()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = record.read(pcm, filled, pcm.size - filled, AudioRecord.READ_NON_BLOCKING)
                    check(count >= 0)
                    if (count == 0) {
                        check(SystemClock.elapsedRealtime() - last < 2000)
                        delay(12)
                        continue
                    }
                    filled += count
                    if (filled == pcm.size) {
                        checkPermission()
                        if (android.os.Build.VERSION.SDK_INT >= 29)
                            check(record.activeRecordingConfiguration?.isClientSilenced != true)
                        emit(Signal.level(Signal.dbfs(Signal.rms(pcm))))
                        filled = 0
                        last = SystemClock.elapsedRealtime()
                    }
                }
            } finally {
                try {
                    if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
                } finally {
                    record.release()
                }
            }
        }
    }.buffer(0).flowOn(Dispatchers.IO)
}

package com.dnd.noisetracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dnd.noisetracker.ui.MainScreen
import com.dnd.noisetracker.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            var calibration by rememberSaveable { mutableStateOf(false) }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                if (it) model.begin(calibration) else model.fail(R.string.permission_error)
            }
            DisposableEffect(state.active && state.settings.keepAwake) {
                window.decorView.keepScreenOn = state.active && state.settings.keepAwake
                onDispose { window.decorView.keepScreenOn = false }
            }
            MainScreen(state, model, begin = { calibrate ->
                if (state.simulation || permitted()) model.begin(calibrate)
                else {
                    calibration = calibrate
                    request.launch(Manifest.permission.RECORD_AUDIO)
                }
            }, permissions = {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
            })
        }
    }

    private fun permitted() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    override fun onStart() {
        super.onStart()
        model.show()
    }

    override fun onResume() {
        super.onResume()
        val state = model.state.value
        if (state.active && !state.simulation && !permitted()) model.fail(R.string.permission_error)
    }

    override fun onStop() {
        model.hide(isChangingConfigurations)
        super.onStop()
    }
}

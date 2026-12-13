package com.shrinkkk.pocketpunch

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.lifecycleScope
import com.shrinkkk.pocketpunch.adapters.AndroidBatteryGauge
import com.shrinkkk.pocketpunch.adapters.EngineAudioPort
import com.shrinkkk.pocketpunch.device.DeviceController
import com.shrinkkk.pocketpunch.device.DeviceUiState
import com.shrinkkk.pocketpunch.engine.AudioEngine
import com.shrinkkk.pocketpunch.kit.StarterKitLoader
import com.shrinkkk.pocketpunch.kit.toSounds
import com.shrinkkk.pocketpunch.persistence.Autosaver
import com.shrinkkk.pocketpunch.settings.AppSettings
import com.shrinkkk.pocketpunch.settings.SettingsSheet
import com.shrinkkk.pocketpunch.storage.ProjectStore
import com.shrinkkk.pocketpunch.ui.device.DeviceScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private val audioEngine: AudioEngine = AudioEngine()
    private var uiState: DeviceUiState by mutableStateOf(DeviceUiState())
    private var settings: AppSettings by mutableStateOf(AppSettings())
    private var showSettings: Boolean by mutableStateOf(false)
    // Explicit types: the controller's callback and the autosaver refer to each other.
    private val controller: DeviceController = DeviceController(
        audio = EngineAudioPort(audioEngine),
        battery = AndroidBatteryGauge(this),
        onChange = { state ->
            uiState = state
            autosaver.onChanged()
        },
    )
    private val store: ProjectStore by lazy { ProjectStore(File(filesDir, PROJECT_DIRECTORY)) }
    private val autosaver: Autosaver by lazy { Autosaver(store, lifecycleScope) { controller.snapshot() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // An instrument shouldn't go dark mid-pattern.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        uiState = controller.uiState
        setContent {
            // Follow the sequencer's playhead once per frame.
            LaunchedEffect(Unit) {
                while (true) withFrameNanos { controller.tick() }
            }
            Box {
                DeviceScreen(
                    state = uiState,
                    onKeyDown = controller::keyDown,
                    onKeyUp = controller::keyUp,
                    onKnobChange = controller::knobTurned,
                    onLcdLongPress = { showSettings = true },
                )
                if (showSettings) {
                    SettingsSheet(
                        settings = settings,
                        onChange = ::applySettings,
                        onClose = { showSettings = false },
                    )
                }
            }
        }
        lifecycleScope.launch { loadProject() }
    }

    private fun applySettings(changed: AppSettings) {
        settings = changed
        controller.setDrumLayering(changed.drumLayering)
    }

    // Audio runs only while the app is visible, like the device's screen being on.
    override fun onStart() {
        super.onStart()
        audioEngine.start()
    }

    override fun onStop() {
        autosaver.flush()
        audioEngine.stop()
        super.onStop()
    }

    override fun onDestroy() {
        audioEngine.close()
        super.onDestroy()
    }

    /** Loads the sounds, then puts back the last session if there is one, then starts autosaving. */
    private suspend fun loadProject() {
        val kit = withContext(Dispatchers.IO) { StarterKitLoader(assets).load() }
        val saved = withContext(Dispatchers.IO) { store.load() }
        kit.forEach { audioEngine.loadSample(it.index, it.audio.frames, it.audio.sampleRate) }
        val sounds = kit.toSounds()
        if (saved != null) controller.restore(saved.reconciledWith(sounds)) else controller.loadSounds(sounds)
        settings = settings.copy(drumLayering = controller.drumLayering)
        autosaver.start(controller.snapshot())
        Log.i(TAG, "Output latency estimate: ${audioEngine.outputLatencyMillis()} ms")
    }

    private companion object {
        const val TAG = "PocketPunch"
        const val PROJECT_DIRECTORY = "project"
    }
}

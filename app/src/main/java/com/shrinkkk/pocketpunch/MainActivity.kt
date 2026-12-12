package com.shrinkkk.pocketpunch

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.shrinkkk.pocketpunch.adapters.AndroidBatteryGauge
import com.shrinkkk.pocketpunch.adapters.EngineSoundOutput
import com.shrinkkk.pocketpunch.device.DeviceController
import com.shrinkkk.pocketpunch.device.DeviceUiState
import com.shrinkkk.pocketpunch.engine.AudioEngine
import com.shrinkkk.pocketpunch.kit.StarterKitLoader
import com.shrinkkk.pocketpunch.kit.toSounds
import com.shrinkkk.pocketpunch.ui.device.DeviceScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val audioEngine = AudioEngine()
    private var uiState by mutableStateOf(DeviceUiState())
    private val controller = DeviceController(
        output = EngineSoundOutput(audioEngine),
        battery = AndroidBatteryGauge(this),
        onChange = { uiState = it },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // An instrument shouldn't go dark mid-pattern.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        uiState = controller.uiState
        setContent {
            DeviceScreen(
                state = uiState,
                onKeyDown = controller::keyDown,
                onKeyUp = controller::keyUp,
                onKnobChange = controller::knobTurned,
            )
        }
        lifecycleScope.launch { loadStarterKit() }
    }

    // Audio runs only while the app is visible, like the device's screen being on.
    override fun onStart() {
        super.onStart()
        audioEngine.start()
    }

    override fun onStop() {
        audioEngine.stop()
        super.onStop()
    }

    override fun onDestroy() {
        audioEngine.close()
        super.onDestroy()
    }

    private suspend fun loadStarterKit() {
        val kit = withContext(Dispatchers.IO) { StarterKitLoader(assets).load() }
        kit.forEach { audioEngine.loadSample(it.index, it.audio.frames, it.audio.sampleRate) }
        controller.loadSounds(kit.toSounds())
        Log.i(TAG, "Output latency estimate: ${audioEngine.outputLatencyMillis()} ms")
    }

    private companion object {
        const val TAG = "PocketPunch"
    }
}

package com.shrinkkk.pocketpunch

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.shrinkkk.pocketpunch.engine.AudioEngine
import com.shrinkkk.pocketpunch.kit.StarterKitLoader
import com.shrinkkk.pocketpunch.playtest.PlayTestController
import com.shrinkkk.pocketpunch.ui.device.DeviceScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val audioEngine = AudioEngine()
    private val controller = PlayTestController(audioEngine)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // An instrument shouldn't go dark mid-pattern.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            DeviceScreen(
                state = controller.uiState,
                onKeyDown = controller::onKeyDown,
                onKeyUp = controller::onKeyUp,
                onKnobChange = controller::onKnobChange,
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
        controller.onKitLoaded(kit)
        Log.i(TAG, "Output latency estimate: ${audioEngine.outputLatencyMillis()} ms")
    }

    private companion object {
        const val TAG = "PocketPunch"
    }
}

package com.shrinkkk.pocketpunch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.shrinkkk.pocketpunch.engine.AudioEngine

class MainActivity : ComponentActivity() {
    private val audioEngine = AudioEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TestToneScreen(onTap = audioEngine::playTestTone)
        }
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
}

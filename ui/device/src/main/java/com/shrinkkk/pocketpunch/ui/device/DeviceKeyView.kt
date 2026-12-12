package com.shrinkkk.pocketpunch.ui.device

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.shrinkkk.pocketpunch.device.DeviceKey
import com.shrinkkk.pocketpunch.device.LedState

/**
 * One key: white ring, black button, LED above, label below. Reports press and
 * release separately so keys can be held in combinations.
 */
@Composable
internal fun DeviceKeyView(
    spec: KeySpec,
    led: LedState,
    blinkOn: () -> Boolean,
    onDown: (DeviceKey) -> Unit,
    onUp: (DeviceKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val currentOnDown by rememberUpdatedState(onDown)
    val currentOnUp by rememberUpdatedState(onUp)
    var pressed by remember { mutableStateOf(false) }

    Column(
        modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            // Fills its cell (a generous touch area); the key itself is drawn as a
            // circle sized to the cell's shorter side, so neighbours never overlap.
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(spec.key) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        currentOnDown(spec.key)
                        waitForUpOrCancellation()
                        pressed = false
                        currentOnUp(spec.key)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawKey(
                    ring = if (spec.accent) DeviceColors.Accent else DeviceColors.KeyRing,
                    pressed = pressed,
                    led = ledColor(led, blinkOn()),
                )
            }
        }
        BasicText(
            text = spec.label,
            style = TextStyle(
                color = if (spec.accent) DeviceColors.Accent else DeviceColors.Label,
                fontSize = LABEL_SIZE,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

private val LABEL_SIZE = 12.sp
private const val RING_RADIUS = 0.44f
private const val CAP_SIZE = 0.5f
private const val CAP_CORNER = 0.12f
private const val PRESSED_SCALE = 0.9f
private const val PLUNGER_RADIUS = 0.28f
private const val LED_RADIUS = 0.07f
private const val LED_OFFSET = 0.32f
private const val LED_DIM_ALPHA = 0.35f

private fun ledColor(state: LedState, blinkOn: Boolean): Color = when (state) {
    LedState.Off -> DeviceColors.LedOff
    LedState.Dim -> DeviceColors.Led.copy(alpha = LED_DIM_ALPHA)
    LedState.On -> DeviceColors.Led
    LedState.Blink -> if (blinkOn) DeviceColors.Led else DeviceColors.LedOff
}

private fun DrawScope.drawKey(ring: Color, pressed: Boolean, led: Color) {
    val unit = size.minDimension
    drawCircle(ring, radius = unit * RING_RADIUS, center = center)
    val cap = unit * CAP_SIZE * (if (pressed) PRESSED_SCALE else 1f)
    drawRoundRect(
        DeviceColors.KeyCap,
        topLeft = center - Offset(cap / 2, cap / 2),
        size = Size(cap, cap),
        cornerRadius = CornerRadius(cap * CAP_CORNER),
    )
    drawCircle(DeviceColors.KeyPlunger, radius = cap * PLUNGER_RADIUS, center = center)
    drawCircle(led, radius = unit * LED_RADIUS, center = Offset(center.x, center.y - unit * LED_OFFSET))
}

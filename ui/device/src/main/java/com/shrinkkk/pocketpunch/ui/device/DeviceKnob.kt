package com.shrinkkk.pocketpunch.ui.device

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * A knob turned by dragging up or right (increase) and down or left (decrease).
 * [value] is 0..1; 0.5 points straight up.
 */
@Composable
internal fun DeviceKnob(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    Canvas(
        modifier.pointerInput(Unit) {
            val range = DRAG_RANGE.toPx()
            var dragged = 0f
            detectDragGestures(onDragStart = { dragged = currentValue }) { change, amount ->
                change.consume()
                dragged = (dragged + (amount.x - amount.y) / range).coerceIn(0f, 1f)
                currentOnChange(dragged)
            }
        },
    ) {
        drawKnob(value)
    }
}

private val DRAG_RANGE = 180.dp
private const val SWEEP_DEGREES = 270f
private const val START_DEGREES = -135f
private const val BODY_SIZE = 0.9f
private const val CAP_RADIUS = 0.34f
private const val MARK_INNER = 0.12f
private const val MARK_WIDTH = 0.05f

private fun DrawScope.drawKnob(value: Float) {
    val unit = size.minDimension
    val body = unit * BODY_SIZE
    drawRoundRect(
        DeviceColors.KnobBody,
        topLeft = center - Offset(body / 2, body / 2),
        size = Size(body, body),
        cornerRadius = CornerRadius(body * 0.08f),
    )
    val capRadius = unit * CAP_RADIUS
    drawCircle(DeviceColors.KnobCap, radius = capRadius, center = center)

    val angle = Math.toRadians((START_DEGREES + SWEEP_DEGREES * value).toDouble())
    val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
    drawLine(
        DeviceColors.KnobMark,
        start = center + direction * (unit * MARK_INNER),
        end = center + direction * (capRadius * 0.92f),
        strokeWidth = unit * MARK_WIDTH,
        cap = StrokeCap.Round,
    )
}

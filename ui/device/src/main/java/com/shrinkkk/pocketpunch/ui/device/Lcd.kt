package com.shrinkkk.pocketpunch.ui.device

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.shrinkkk.pocketpunch.device.LcdBar
import com.shrinkkk.pocketpunch.device.LcdState
import com.shrinkkk.pocketpunch.device.PageIcon
import com.shrinkkk.pocketpunch.device.filledCells
import kotlin.math.sin

/** The device's LCD. Every size is a fraction of its height, so it scales cleanly. */
@Composable
fun Lcd(state: LcdState, modifier: Modifier = Modifier) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        drawRoundRect(DeviceColors.LcdBackground, cornerRadius = CornerRadius(size.height * CORNER))
        val pad = size.height * PADDING
        val readout = drawReadout(state.text, pad)
        drawStatusIcons(state, readout, pad)
        drawPageIcon(textMeasurer, state.pageIcon, readout, pad)
        state.tempoName?.let { drawSmallText(textMeasurer, it, Offset(pad, pad)) }
        drawMeters(state.pulse, pad)
        drawBar(state.bar, pad)
        state.stepMarker?.let { drawStepMarker(it, pad) }
    }
}

private const val CORNER = 0.05f
private const val PADDING = 0.08f
private const val SMALL_TEXT = 0.1f

private const val READOUT_HEIGHT = 0.32f
private const val DIGIT_ASPECT = 0.55f
private const val DIGIT_GAP = 0.3f
private const val SEGMENT_THICKNESS = 0.2f
private const val SEGMENT_GAP = 0.15f

private const val BAR_CELLS = 24
private const val BAR_START = 0.3f
private const val BAR_END = 0.7f
private const val BAR_HEIGHT = 0.07f
private const val BAR_CELL_FILL = 0.7f
private const val BAR_LIFT = 0.12f

private const val STEPS = 16
private const val STEP_START = 0.08f
private const val STEP_END = 0.92f
private const val STEP_HEIGHT = 0.06f
private const val STEP_WIDTH = 0.006f

private const val METER_COUNT = 5
private const val METER_LEFT = 0.1f
private const val METER_RIGHT = 0.42f
private const val METER_TOP = 0.28f
private const val METER_BOTTOM = 0.72f
private const val METER_IDLE = 0.12f

/** Draws the segment readout right-aligned at the top; returns its bounds. */
private fun DrawScope.drawReadout(text: String, pad: Float): Rect {
    val cell = Size(size.height * READOUT_HEIGHT * DIGIT_ASPECT, size.height * READOUT_HEIGHT)
    val gap = cell.width * DIGIT_GAP
    val cells = LcdState.READOUT_CELLS
    val width = cells * cell.width + (cells - 1) * gap
    val left = size.width - pad - width
    text.takeLast(cells).padStart(cells).forEachIndexed { i, char ->
        drawGlyph(char, Offset(left + i * (cell.width + gap), pad), cell)
    }
    return Rect(left, pad, left + width, pad + cell.height)
}

private fun DrawScope.drawGlyph(char: Char, topLeft: Offset, cell: Size) {
    val mask = SegmentGlyphs.maskFor(char)
    val t = cell.width * SEGMENT_THICKNESS
    val gap = t * SEGMENT_GAP
    val w = cell.width
    val h = cell.height
    val mid = h / 2
    val segments = listOf(
        SegmentGlyphs.A to Rect(t / 2 + gap, 0f, w - t / 2 - gap, t),
        SegmentGlyphs.B to Rect(w - t, t / 2 + gap, w, mid - gap),
        SegmentGlyphs.C to Rect(w - t, mid + gap, w, h - t / 2 - gap),
        SegmentGlyphs.D to Rect(t / 2 + gap, h - t, w - t / 2 - gap, h),
        SegmentGlyphs.E to Rect(0f, mid + gap, t, h - t / 2 - gap),
        SegmentGlyphs.F to Rect(0f, t / 2 + gap, t, mid - gap),
        SegmentGlyphs.G to Rect(t / 2 + gap, mid - t / 2, w - t / 2 - gap, mid + t / 2),
    )
    segments.forEach { (bit, rect) ->
        val lit = mask and bit != 0
        drawRect(
            color = DeviceColors.LcdInk,
            topLeft = topLeft + rect.topLeft,
            size = rect.size,
            alpha = if (lit) 1f else DeviceColors.LCD_GHOST_ALPHA,
        )
    }
}

/** Write square and play triangle, just left of the readout. */
private fun DrawScope.drawStatusIcons(state: LcdState, readout: Rect, pad: Float) {
    val icon = readout.height * 0.45f
    val centreY = readout.center.y
    val playLeft = readout.left - pad - icon
    if (state.playing) {
        val path = Path().apply {
            moveTo(playLeft, centreY - icon / 2)
            lineTo(playLeft + icon, centreY)
            lineTo(playLeft, centreY + icon / 2)
            close()
        }
        drawPath(path, DeviceColors.LcdInk)
    }
    if (state.writeMode) {
        val left = playLeft - pad / 2 - icon
        drawRect(DeviceColors.LcdInk, Offset(left, centreY - icon / 2), Size(icon, icon))
    }
}

private fun DrawScope.drawPageIcon(measurer: TextMeasurer, icon: PageIcon, readout: Rect, pad: Float) {
    val symbol = when (icon) {
        PageIcon.None -> return
        PageIcon.Exclamation -> "!"
        PageIcon.Question -> "?"
    }
    val radius = size.height * 0.07f
    val centre = Offset(readout.right - radius, readout.bottom + pad / 2 + radius)
    drawCircle(DeviceColors.LcdInk, radius, centre)
    val style = TextStyle(
        color = DeviceColors.LcdBackground,
        fontSize = (radius * 1.5f).toSp(),
        fontWeight = FontWeight.Bold,
    )
    val layout = measurer.measure(symbol, style)
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

private fun DrawScope.drawSmallText(measurer: TextMeasurer, text: String, topLeft: Offset) {
    val style = TextStyle(
        color = DeviceColors.LcdInk,
        fontSize = (size.height * SMALL_TEXT).toSp(),
        fontWeight = FontWeight.Bold,
    )
    drawText(measurer, text, topLeft, style)
}

/** Our own screen animation: five level meters that jump on every hit. */
private fun DrawScope.drawMeters(pulse: Int, pad: Float) {
    val left = size.width * METER_LEFT
    val slot = (size.width * METER_RIGHT - left) / METER_COUNT
    val top = size.height * METER_TOP
    val bottom = size.height * METER_BOTTOM
    repeat(METER_COUNT) { i ->
        val level = if (pulse == 0) METER_IDLE else METER_IDLE + (1 - METER_IDLE) * pseudoRandom(pulse, i)
        val barTop = bottom - (bottom - top) * level
        drawRoundRect(
            DeviceColors.LcdInk,
            topLeft = Offset(left + i * slot + slot * 0.2f, barTop),
            size = Size(slot * 0.6f, bottom - barTop),
            cornerRadius = CornerRadius(pad * 0.2f),
        )
    }
}

/** Stable value in 0..1 for a given hit and meter, so meters don't jitter between frames. */
private fun pseudoRandom(pulse: Int, index: Int): Float {
    val x = sin((pulse * 12.9898 + index * 78.233)) * 43758.5453
    return (x - kotlin.math.floor(x)).toFloat()
}

private fun DrawScope.drawBar(bar: LcdBar, pad: Float) {
    if (bar == LcdBar.Hidden) return
    val cells = bar.filledCells(BAR_CELLS)
    val left = size.width * BAR_START
    val step = (size.width * BAR_END - left) / BAR_CELLS
    val height = size.height * BAR_HEIGHT
    val top = size.height - pad - height - size.height * BAR_LIFT
    cells.forEachIndexed { i, lit ->
        drawRect(
            DeviceColors.LcdInk,
            topLeft = Offset(left + i * step, top),
            size = Size(step * BAR_CELL_FILL, height),
            alpha = if (lit) 1f else DeviceColors.LCD_GHOST_ALPHA,
        )
    }
}

private fun DrawScope.drawStepMarker(step: Int, pad: Float) {
    val left = size.width * STEP_START
    val spacing = (size.width * STEP_END - left) / (STEPS - 1)
    val bottom = size.height - pad
    val height = size.height * STEP_HEIGHT
    repeat(STEPS) { i ->
        val current = i == step
        val tick = if (current) height else height * 0.4f
        drawRect(
            DeviceColors.LcdInk,
            topLeft = Offset(left + i * spacing, bottom - tick),
            size = Size(size.width * STEP_WIDTH * (if (current) 2f else 1f), tick),
            alpha = if (current) 1f else 0.5f,
        )
    }
}

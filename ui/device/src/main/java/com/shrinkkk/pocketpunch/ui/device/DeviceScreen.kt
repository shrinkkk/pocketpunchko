package com.shrinkkk.pocketpunch.ui.device

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.shrinkkk.pocketpunch.device.DeviceKey
import com.shrinkkk.pocketpunch.device.DeviceUiState
import com.shrinkkk.pocketpunch.device.Knob
import com.shrinkkk.pocketpunch.device.LcdBar
import com.shrinkkk.pocketpunch.device.LcdState
import com.shrinkkk.pocketpunch.device.LedState
import com.shrinkkk.pocketpunch.device.NumberKey
import com.shrinkkk.pocketpunch.device.PageIcon

/**
 * The whole device: wordmark, LCD, knobs and the 23 keys. Draws [state] and
 * reports touches; it holds no behaviour of its own. A long press on the LCD
 * calls [onLcdLongPress] (the app opens its settings there).
 */
@Composable
fun DeviceScreen(
    state: DeviceUiState,
    onKeyDown: (DeviceKey) -> Unit,
    onKeyUp: (DeviceKey) -> Unit,
    onKnobChange: (Knob, Float) -> Unit,
    modifier: Modifier = Modifier,
    onLcdLongPress: () -> Unit = {},
) {
    val currentOnLcdLongPress by rememberUpdatedState(onLcdLongPress)
    val blinkPhase = rememberInfiniteTransition(label = "led blink").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(BLINK_PERIOD_MS, easing = LinearEasing)),
        label = "blink phase",
    )
    // Read only while drawing, so blinking redraws LEDs without recomposing the screen.
    val blinkOn = remember(blinkPhase) { { blinkPhase.value < 0.5f } }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(DeviceColors.Backdrop)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        // Width-limited on most phones; tall phones get a taller board, with the extra
        // height going to the key grid, rather than empty bands above and below.
        val boardWidth = min(maxWidth, maxHeight * WIDEST_ASPECT)
        val boardHeight = min(maxHeight * HEIGHT_USE, boardWidth / TALLEST_ASPECT)
        Column(
            Modifier
                .size(boardWidth, boardHeight)
                .clip(RoundedCornerShape(boardWidth * BOARD_CORNER))
                .background(DeviceColors.Board)
                .padding(boardWidth * BOARD_PADDING),
        ) {
            Wordmark(Modifier.fillMaxWidth().height(boardWidth * WORDMARK_HEIGHT))
            Lcd(
                state.lcd,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(LCD_ASPECT)
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { currentOnLcdLongPress() }) },
            )
            Spacer(Modifier.height(boardWidth * LCD_GAP))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                SectionLabels(Modifier.fillMaxHeight().width(boardWidth * LABEL_COLUMN))
                KeyGrid(state, blinkOn, onKeyDown, onKeyUp, onKnobChange, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private const val BLINK_PERIOD_MS = 500
private const val WIDEST_ASPECT = 0.6f
private const val TALLEST_ASPECT = 0.46f
private const val HEIGHT_USE = 0.97f
private const val BOARD_CORNER = 0.04f
private const val BOARD_PADDING = 0.04f
private const val WORDMARK_HEIGHT = 0.1f
private const val LCD_ASPECT = 2.4f
private const val LCD_GAP = 0.04f
private const val LABEL_COLUMN = 0.06f
private const val KNOB_SIZE = 0.85f
private val CELL_PADDING = 2.dp

@Composable
private fun Wordmark(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        BasicText(
            text = "PocketPunch",
            style = TextStyle(color = DeviceColors.Wordmark, fontSize = 22.sp, fontWeight = FontWeight.Black),
        )
    }
}

@Composable
private fun SectionLabels(modifier: Modifier) {
    Column(modifier) {
        Spacer(Modifier.weight(1f))
        SectionLabel("MELODIC", Modifier.weight(2f))
        SectionLabel("DRUM", Modifier.weight(2f))
    }
}

/** Vertical label with a bracket, like the printed MELODIC / DRUM markings. */
@Composable
private fun SectionLabel(text: String, modifier: Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val x = size.width * 0.9f
                val top = size.height * 0.1f
                val bottom = size.height * 0.9f
                val tick = size.width * 0.25f
                val stroke = 1.dp.toPx()
                drawLine(DeviceColors.Accent, Offset(x, top), Offset(x, bottom), stroke)
                drawLine(DeviceColors.Accent, Offset(x, top), Offset(x + tick, top), stroke)
                drawLine(DeviceColors.Accent, Offset(x, bottom), Offset(x + tick, bottom), stroke)
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = DeviceColors.Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.wrapContentSize(unbounded = true).rotate(-90f),
        )
    }
}

@Composable
private fun KeyGrid(
    state: DeviceUiState,
    blinkOn: () -> Boolean,
    onKeyDown: (DeviceKey) -> Unit,
    onKeyUp: (DeviceKey) -> Unit,
    onKnobChange: (Knob, Float) -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        DEVICE_GRID.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                row.forEach { cell ->
                    val cellModifier = Modifier.weight(1f).fillMaxHeight().padding(CELL_PADDING)
                    when (cell) {
                        is GridCell.Key -> DeviceKeyView(
                            spec = cell.spec,
                            led = state.ledFor(cell.spec.key),
                            blinkOn = blinkOn,
                            onDown = onKeyDown,
                            onUp = onKeyUp,
                            modifier = cellModifier,
                        )
                        is GridCell.Dial -> Box(cellModifier, contentAlignment = Alignment.Center) {
                            DeviceKnob(
                                value = state.knobValue(cell.knob),
                                onValueChange = { onKnobChange(cell.knob, it) },
                                modifier = Modifier.fillMaxWidth(KNOB_SIZE).aspectRatio(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun DeviceScreenPreview() {
    DeviceScreen(
        state = DeviceUiState(
            lcd = LcdState(
                text = "906",
                tempoName = "DISCO",
                playing = true,
                writeMode = true,
                pageIcon = PageIcon.Exclamation,
                bar = LcdBar.FromCentre(0.4f),
                stepMarker = 4,
                pulse = 3,
            ),
            leds = mapOf(NumberKey(9) to LedState.Blink, NumberKey(5) to LedState.On),
        ),
        onKeyDown = {},
        onKeyUp = {},
        onKnobChange = { _, _ -> },
    )
}

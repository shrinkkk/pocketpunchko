package com.shrinkkk.pocketpunch.ui.device

import com.shrinkkk.pocketpunch.device.DeviceKey
import com.shrinkkk.pocketpunch.device.FunctionKey
import com.shrinkkk.pocketpunch.device.Knob
import com.shrinkkk.pocketpunch.device.NumberKey

/** How one key looks: its printed label, and whether it has the orange accent. */
internal data class KeySpec(val key: DeviceKey, val label: String, val accent: Boolean = false)

internal sealed interface GridCell {
    data class Key(val spec: KeySpec) : GridCell

    data class Dial(val knob: Knob) : GridCell
}

/** The 5 x 5 grid under the LCD, row by row, as printed on the device. */
internal val DEVICE_GRID: List<List<GridCell>> = listOf(
    listOf(
        function(FunctionKey.Sound, "sound", accent = true),
        function(FunctionKey.Pattern, "pattern"),
        function(FunctionKey.Bpm, "bpm"),
        GridCell.Dial(Knob.A),
        GridCell.Dial(Knob.B),
    ),
    numberRow(first = 1) + function(FunctionKey.Record, "record", accent = true),
    numberRow(first = 5) + function(FunctionKey.Fx, "FX"),
    numberRow(first = 9) + function(FunctionKey.Play, "play"),
    numberRow(first = 13) + function(FunctionKey.Write, "write"),
)

private const val KEYS_PER_ROW = 4

private fun function(key: FunctionKey, label: String, accent: Boolean = false): GridCell =
    GridCell.Key(KeySpec(key, label, accent))

private fun numberRow(first: Int): List<GridCell> =
    (first until first + KEYS_PER_ROW).map { GridCell.Key(KeySpec(NumberKey(it), "$it")) }

package com.shrinkkk.pocketpunch.device

/** A physical key on the device. */
sealed interface DeviceKey

/** The seven named keys. */
enum class FunctionKey : DeviceKey { Sound, Pattern, Bpm, Record, Fx, Play, Write }

/** One of the 16 numbered keys. */
data class NumberKey(val number: Int) : DeviceKey {
    init {
        require(number in 1..COUNT) { "Key $number is outside 1..$COUNT" }
    }

    companion object {
        const val COUNT = 16
        val all: List<NumberKey> = (1..COUNT).map(::NumberKey)
    }
}

enum class Knob { A, B }

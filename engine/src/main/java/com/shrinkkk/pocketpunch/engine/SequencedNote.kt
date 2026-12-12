package com.shrinkkk.pocketpunch.engine

/** One note of a pattern, resolved to what the engine plays. [step] is 0..15, [slot] 0..15. */
data class SequencedNote(
    val step: Int,
    val slot: Int,
    val startFrame: Int,
    val lengthFrames: Int,
    val semitones: Float,
    val gain: Float,
    val filter: Float,
    val resonance: Float,
)

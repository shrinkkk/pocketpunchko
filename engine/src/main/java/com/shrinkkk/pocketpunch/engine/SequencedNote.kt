package com.shrinkkk.pocketpunch.engine

/**
 * One note of a pattern, resolved to what the engine plays. [step] is 0..15, [slot] 0..15.
 * [gateSteps] cuts the note after that many steps (0 lets it play out); [retrigger]
 * plays it that many times, evenly spread across its step.
 */
data class SequencedNote(
    val step: Int,
    val slot: Int,
    val startFrame: Int,
    val lengthFrames: Int,
    val semitones: Float,
    val gain: Float,
    val filter: Float,
    val resonance: Float,
    val gateSteps: Int = 0,
    val retrigger: Int = 1,
)

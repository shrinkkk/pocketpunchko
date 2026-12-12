package com.shrinkkk.pocketpunch.device

/** What knobs A and B control; FX cycles through these in order. */
enum class KnobPage(val code: String, val icon: PageIcon) {
    /** A pitch, B volume. */
    Tone("ton", PageIcon.Exclamation),

    /** A low-pass ↔ off ↔ high-pass, B resonance. */
    Filter("FLt", PageIcon.Question),

    /** A start, B length. */
    Trim("tri", PageIcon.None),
    ;

    fun next(): KnobPage = entries[(ordinal + 1) % entries.size]
}

/** Tempo presets, cycled by tapping bpm. */
enum class TempoPreset(val bpm: Int, val label: String) {
    HipHop(80, "HIP HOP"),
    Disco(120, "DISCO"),
    Tencho(140, "TENCHO"),
}

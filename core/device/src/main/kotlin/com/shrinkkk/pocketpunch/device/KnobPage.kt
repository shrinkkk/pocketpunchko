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

/**
 * How fast steps run against the tempo; tapping bpm cycles through these. Half
 * speed makes each step an eighth note, double speed a thirty-second.
 */
enum class PlaybackSpeed(val code: String, val label: String?, val factor: Float) {
    Normal("nor", null, 1f),
    Half("HALF", "HALF TIME", 0.5f),
    Double("dbL", "DOUBLE TIME", 2f),
    ;

    fun next(): PlaybackSpeed = entries[(ordinal + 1) % entries.size]
}

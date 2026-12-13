package com.shrinkkk.pocketpunch.model

/**
 * One sound placed on a step: which slot and key, plus the tone and filter
 * settings it was entered with. Trim is not stored; it always follows the sound.
 * [lengthSteps] cuts the note after that many steps (0 lets it play out);
 * [retrigger] plays it that many times within its step.
 */
data class Note(
    val slot: Int,
    val key: Int,
    val pitch: Float,
    val volume: Float,
    val filter: Float,
    val resonance: Float,
    val lengthSteps: Int = 0,
    val retrigger: Int = 1,
) {
    /** The sound's settings with this note's stored values on top. */
    fun applyTo(params: SoundParams): SoundParams =
        params.copy(pitch = pitch, volume = volume, filter = filter, resonance = resonance)

    companion object {
        /** A note playing [key] of [slot] with the sound's current settings. */
        fun of(slot: Int, key: Int, params: SoundParams) =
            Note(slot, key, params.pitch, params.volume, params.filter, params.resonance)
    }
}

/** What one step plays: one note per slot, at most [MAX_NOTES] in all. */
data class Step(val notes: List<Note> = emptyList()) {
    fun has(slot: Int): Boolean = notes.any { it.slot == slot }

    /** Adds [note], replacing any note from the same slot; past [MAX_NOTES] the oldest goes. */
    fun with(note: Note): Step = Step((notes.filter { it.slot != note.slot } + note).takeLast(MAX_NOTES))

    fun without(slot: Int): Step = Step(notes.filter { it.slot != slot })

    companion object {
        /** The device plays four sounds at once. */
        const val MAX_NOTES = 4
    }
}

/** A 16-step pattern. */
data class Pattern(val steps: List<Step> = List(STEPS) { Step() }) {
    init {
        require(steps.size == STEPS) { "A pattern has $STEPS steps" }
    }

    fun noteAt(step: Int, slot: Int): Note? = steps[step].notes.firstOrNull { it.slot == slot }

    /** Puts [note] on [step], replacing any note from the same slot. */
    fun place(step: Int, note: Note): Pattern = update(step) { it.with(note) }

    fun remove(step: Int, slot: Int): Pattern = update(step) { it.without(slot) }

    /** Changes [slot]'s note on [step]; does nothing if there isn't one. */
    fun editNote(step: Int, slot: Int, transform: (Note) -> Note): Pattern = update(step) { current ->
        Step(current.notes.map { if (it.slot == slot) transform(it) else it })
    }

    /** Indexes (0..15) of the steps that play [slot]. */
    fun stepsWith(slot: Int): Set<Int> = steps.indices.filterTo(HashSet()) { steps[it].has(slot) }

    private fun update(index: Int, transform: (Step) -> Step): Pattern =
        Pattern(steps.toMutableList().also { it[index] = transform(it[index]) })

    companion object {
        const val STEPS = 16
        const val COUNT = 16
    }
}

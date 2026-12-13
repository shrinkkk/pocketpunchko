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

/** Picks out notes; used to say which notes count as "the same sound". */
typealias NoteMatch = (Note) -> Boolean

/** Matches every note from [slot]. */
fun inSlot(slot: Int): NoteMatch = { it.slot == slot }

/** Matches only [slot]'s note played with [key] (one drum sound). */
fun sameSound(slot: Int, key: Int): NoteMatch = { it.slot == slot && it.key == key }

/** What one step plays: at most [MAX_NOTES] notes. */
data class Step(val notes: List<Note> = emptyList()) {
    fun has(match: NoteMatch): Boolean = notes.any(match)

    /** Adds [note], first removing the notes it [replaces]; past [MAX_NOTES] the oldest goes. */
    fun with(note: Note, replaces: NoteMatch = inSlot(note.slot)): Step =
        Step((notes.filterNot(replaces) + note).takeLast(MAX_NOTES))

    fun without(match: NoteMatch): Step = Step(notes.filterNot(match))

    companion object {
        /** Matches the engine's eight voices. */
        const val MAX_NOTES = 8
    }
}

/** A 16-step pattern. */
data class Pattern(val steps: List<Step> = List(STEPS) { Step() }) {
    init {
        require(steps.size == STEPS) { "A pattern has $STEPS steps" }
    }

    fun noteAt(step: Int, match: NoteMatch): Note? = steps[step].notes.firstOrNull(match)

    /** Puts [note] on [step], replacing the notes it [replaces] (by default, its slot's). */
    fun place(step: Int, note: Note, replaces: NoteMatch = inSlot(note.slot)): Pattern =
        update(step) { it.with(note, replaces) }

    fun remove(step: Int, match: NoteMatch): Pattern = update(step) { it.without(match) }

    /** Changes the notes on [step] that [match]. */
    fun editNotes(step: Int, match: NoteMatch, transform: (Note) -> Note): Pattern = update(step) { current ->
        Step(current.notes.map { if (match(it)) transform(it) else it })
    }

    /** Indexes (0..15) of the steps with a note that [match]es. */
    fun stepsWith(match: NoteMatch): Set<Int> = steps.indices.filterTo(HashSet()) { steps[it].has(match) }

    private fun update(index: Int, transform: (Step) -> Step): Pattern =
        Pattern(steps.toMutableList().also { it[index] = transform(it[index]) })

    companion object {
        const val STEPS = 16
        const val COUNT = 16
    }
}

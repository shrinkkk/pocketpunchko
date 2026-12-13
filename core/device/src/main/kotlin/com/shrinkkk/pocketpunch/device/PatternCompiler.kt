package com.shrinkkk.pocketpunch.device

import com.shrinkkk.pocketpunch.model.Pattern
import com.shrinkkk.pocketpunch.model.Sound

/** Resolves a pattern's notes against the current sounds into what the engine plays. */
internal object PatternCompiler {
    /** [chokeFor] gives the choke id for a slot and key. */
    fun compile(
        pattern: Pattern,
        sounds: Map<Int, Sound>,
        masterVolume: Int,
        chokeFor: (slot: Int, key: Int) -> Int,
    ): List<ScheduledNote> =
        pattern.steps.flatMapIndexed { index, step ->
            step.notes.mapNotNull { note ->
                val sound = sounds[note.slot] ?: return@mapNotNull null // slot emptied since entry
                val choke = chokeFor(note.slot, note.key)
                val playback = Playback.of(note.slot, note.key, sound, note.applyTo(sound.params), masterVolume, choke)
                ScheduledNote(index, note.slot, playback, note.lengthSteps, note.retrigger)
            }
        }
}

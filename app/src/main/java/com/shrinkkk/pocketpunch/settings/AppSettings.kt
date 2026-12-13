package com.shrinkkk.pocketpunch.settings

/** Choices that change how the app behaves compared with the original device. */
data class AppSettings(
    /** Drum slots play several of their sounds at once; off is the device's one-at-a-time. */
    val drumLayering: Boolean = true,
)

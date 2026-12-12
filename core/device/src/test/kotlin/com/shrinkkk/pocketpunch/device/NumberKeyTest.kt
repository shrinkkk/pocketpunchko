package com.shrinkkk.pocketpunch.device

import org.junit.Assert.assertEquals
import org.junit.Test

class NumberKeyTest {
    @Test
    fun allCoversOneToSixteen() = assertEquals((1..16).toList(), NumberKey.all.map { it.number })

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZero() {
        NumberKey(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSeventeen() {
        NumberKey(17)
    }
}

package com.kingzcheung.xime.lexicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongHashSetTest {

    @Test
    fun `distinguishes new and existing values`() {
        val set = LongHashSet(16)
        assertTrue(set.add(42L))
        assertFalse(set.add(42L))
        assertTrue(set.add(43L))
        assertEquals(2, set.size)

        assertTrue(set.contains(42L))
        assertFalse(set.contains(44L))
    }

    @Test
    fun `keeps working after growth`() {
        val set = LongHashSet(4)
        val count = 100_000
        for (value in 1..count) {
            assertTrue("value=$value", set.add(value.toLong() * 2654435761L))
        }
        assertEquals(count, set.size)
        for (value in 1..count) {
            assertFalse(set.add(value.toLong() * 2654435761L))
        }
        assertEquals(count, set.size)
    }

    @Test
    fun `maps zero to a usable slot`() {
        val set = LongHashSet()
        assertTrue(set.add(0L))
        assertFalse(set.add(0L))
        assertTrue(set.contains(0L))
        assertEquals(1, set.size)
    }
}

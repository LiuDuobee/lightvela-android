package com.duobee.lightvela

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionSpecTest {
    @Test
    fun staggerStepIs100msForShortLists() {
        assertEquals(100L, MotionSpec.staggerStep(3))
        assertEquals(100L, MotionSpec.staggerStep(4))
        assertEquals(200L, MotionSpec.staggerDelay(2, 3))
    }

    @Test
    fun staggerNeverExceeds500msTotal() {
        for (count in 1..20) {
            val total = MotionSpec.staggerDelay(count - 1, count) + MotionSpec.STAGGER_ITEM_MS
            assertTrue("count=$count total=$total", total <= MotionSpec.STAGGER_TOTAL_MS)
        }
    }

    @Test
    fun singleItemHasNoDelay() {
        assertEquals(0L, MotionSpec.staggerDelay(0, 1))
    }
}

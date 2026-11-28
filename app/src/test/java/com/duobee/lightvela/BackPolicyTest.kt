package com.duobee.lightvela

import com.duobee.lightvela.BackPolicy.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class BackPolicyTest {
    @Test
    fun goesBackWhenWebViewCanGoBack() {
        assertEquals(Action.GO_BACK, BackPolicy.decide(canGoBack = true, lastBackPressAtMs = 0, nowMs = 10_000))
        assertEquals(Action.GO_BACK, BackPolicy.decide(canGoBack = true, lastBackPressAtMs = 9_500, nowMs = 10_000))
    }

    @Test
    fun firstPressAtRootAsksForConfirmation() {
        assertEquals(Action.CONFIRM_EXIT, BackPolicy.decide(canGoBack = false, lastBackPressAtMs = 0, nowMs = 10_000))
    }

    @Test
    fun secondPressWithinWindowExits() {
        assertEquals(Action.EXIT, BackPolicy.decide(canGoBack = false, lastBackPressAtMs = 9_000, nowMs = 10_000))
        assertEquals(Action.EXIT, BackPolicy.decide(false, 8_000, 10_000))
    }

    @Test
    fun secondPressAfterWindowAsksAgain() {
        assertEquals(Action.CONFIRM_EXIT, BackPolicy.decide(canGoBack = false, lastBackPressAtMs = 7_000, nowMs = 10_000))
    }
}

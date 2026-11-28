package com.duobee.lightvela

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainFrameMethodsTest {
    @Test
    fun unknownUrlIsNotPost() {
        assertFalse(MainFrameMethods().isPost("https://lightvela.com/export"))
    }

    @Test
    fun postIsRemembered() {
        val m = MainFrameMethods()
        m.record("https://lightvela.com/export", "POST")
        assertTrue(m.isPost("https://lightvela.com/export"))
        assertFalse(m.isPost("https://lightvela.com/export?x=1"))
    }

    @Test
    fun methodIsCaseInsensitiveAndNullMeansGet() {
        val m = MainFrameMethods()
        m.record("https://a.qq.com/f", "post")
        assertTrue(m.isPost("https://a.qq.com/f"))
        m.record("https://a.qq.com/f", null)
        assertFalse(m.isPost("https://a.qq.com/f"))
    }

    @Test
    fun laterGetToSameUrlOverridesPost() {
        val m = MainFrameMethods()
        m.record("https://lightvela.com/export", "POST")
        m.record("https://lightvela.com/export", "GET")
        assertFalse(m.isPost("https://lightvela.com/export"))
    }

    @Test
    fun fragmentIsIgnored() {
        val m = MainFrameMethods()
        m.record("https://lightvela.com/export#top", "POST")
        assertTrue(m.isPost("https://lightvela.com/export"))
    }

    @Test
    fun oldestEntriesAreEvicted() {
        val m = MainFrameMethods(capacity = 2)
        m.record("https://lightvela.com/1", "POST")
        m.record("https://lightvela.com/2", "POST")
        m.record("https://lightvela.com/1", "POST")
        m.record("https://lightvela.com/3", "POST")
        assertTrue(m.isPost("https://lightvela.com/1"))
        assertFalse(m.isPost("https://lightvela.com/2"))
        assertTrue(m.isPost("https://lightvela.com/3"))
    }
}

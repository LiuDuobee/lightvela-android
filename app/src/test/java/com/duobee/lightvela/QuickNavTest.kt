package com.duobee.lightvela

import com.duobee.lightvela.QuickNav.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickNavTest {
    private val cn = "https://lightvela.com/"

    @Test
    fun keepsBotParam() {
        assertEquals(
            "https://lightvela.com/agents/skills/?bot=ins-abc123",
            QuickNav.build(Entry.SKILLS, "https://lightvela.com/agents/chat/?bot=ins-abc123", cn),
        )
    }

    @Test
    fun noBotParam() {
        assertEquals(
            "https://lightvela.com/agents/automations/",
            QuickNav.build(Entry.AUTOMATIONS, "https://lightvela.com/agents/chat/", cn),
        )
        assertEquals("https://lightvela.com/agents/chat/", QuickNav.build(Entry.CHAT, null, cn))
    }

    @Test
    fun otherQueryParamsAreDroppedButBotKept() {
        assertEquals(
            "https://lightvela.com/agents/persona/?bot=ins-x",
            QuickNav.build(Entry.PERSONA, "https://lightvela.com/agents/chat/?tab=2&bot=ins-x&q=a#msg", cn),
        )
        assertEquals(
            "https://lightvela.com/agents/channels/",
            QuickNav.build(Entry.CHANNELS, "https://lightvela.com/agents/chat/?tab=2&robot=ins-x", cn),
        )
        assertEquals(
            "https://lightvela.com/agents/connectors/",
            QuickNav.build(Entry.CONNECTORS, "https://lightvela.com/agents/chat/?bot=", cn),
        )
    }

    @Test
    fun followsCurrentSiteAndIgnoresForeignUrls() {
        assertEquals(
            "https://lightvela.ai/agents/chat/?bot=ins-y",
            QuickNav.build(Entry.CHAT, "https://lightvela.ai/agents/skills/?bot=ins-y", cn),
        )
        assertEquals(
            "https://lightvela.com/agents/chat/",
            QuickNav.build(Entry.CHAT, "https://evil.com/?bot=ins-z", cn),
        )
        assertEquals(
            "https://lightvela.com/agents/chat/",
            QuickNav.build(Entry.CHAT, "https://lightvela.com.evil.com/?bot=ins-z", cn),
        )
        assertNull(QuickNav.botOf("https://graph.qq.com/oauth?bot=ins-z"))
    }
}

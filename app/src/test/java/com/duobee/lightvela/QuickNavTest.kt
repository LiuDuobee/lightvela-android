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
    fun entryPathsMatchSite() {
        assertEquals(
            listOf("/agents/chat/", "/agents/automations/", "/agents/skills/", "/agents/channels/", "/agents/connectors/", "/agents/persona/"),
            Entry.entries.map { it.path },
        )
        assertEquals("https://lightvela.com/agents/automations/", QuickNav.build(Entry.AUTOMATIONS, null, cn))
    }

    @Test
    fun homeAlwaysUsesSelectedSite() {
        val intl = "https://lightvela.ai/"
        // 选国内站点，当前在国际页
        assertEquals("https://lightvela.com/agents/chat/", QuickNav.home(cn, true, "https://lightvela.ai/agents/skills/?bot=ins-y"))
        assertEquals("https://lightvela.com/", QuickNav.home(cn, false, "https://lightvela.ai/agents/skills/?bot=ins-y"))
        // 选国际站点，当前在国内页
        assertEquals("https://lightvela.ai/agents/chat/", QuickNav.home(intl, true, "https://lightvela.com/agents/skills/?bot=ins-x"))
        assertEquals("https://lightvela.ai/", QuickNav.home(intl, false, "https://lightvela.com/agents/chat/?bot=ins-x"))
        // 同站点沿用 bot；子域名页面也回到所选站点的主域
        assertEquals("https://lightvela.com/agents/chat/?bot=ins-x", QuickNav.home(cn, true, "https://lightvela.com/agents/skills/?bot=ins-x"))
        assertEquals("https://lightvela.com/agents/chat/?bot=ins-x", QuickNav.home(cn, true, "https://www.lightvela.com/agents/skills/?bot=ins-x"))
        assertEquals("https://lightvela.com/agents/chat/", QuickNav.home(cn, true, null))
        assertEquals("https://lightvela.com/agents/chat/", QuickNav.home(cn, true, "https://graph.qq.com/oauth?bot=ins-z"))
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

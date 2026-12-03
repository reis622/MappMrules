package com.notifyguard.app.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class RuleSorterTest {
    init { com.notifyguard.app.TestResources.install("tr") }

    data class App(val label: String, val pkg: String)

    @Test
    fun activeRulesFirstThenUnconfigured_bothAlphabetical() {
        val now = 1_000_000L
        val apps = listOf(App("Zoom", "z"), App("çiçek", "c"), App("Instagram", "i"), App("WhatsApp", "w"),
            App("Gmail", "g"), App("Trendyol", "t"), App("Ağaç", "a"))
        val rules = mapOf(
            "z" to AppRule("z", internetBlocked = true),
            "i" to AppRule("i", permanentMute = true),
            "t" to AppRule("t", muteUntilEpochMs = now + 60_000),
            "g" to AppRule("g", muteUntilEpochMs = now - 1), // süresi dolmuş -> kuralsız
            "w" to AppRule("w"), // tamamen varsayılan -> kuralsız
            "a" to AppRule("a", keywordWhitelist = listOf("anne")),
        )
        val sorted = RuleSorter.sort(apps, { it.label }, { rules[it.pkg] }, now)
        assertEquals(listOf("Ağaç", "Instagram", "Trendyol", "Zoom"), sorted.configured.map { it.label })
        assertEquals(listOf("çiçek", "Gmail", "WhatsApp"), sorted.unconfigured.map { it.label })
    }

    @Test
    fun alertModeAndFreezeCountAsActive() {
        val apps = listOf(App("B", "b"), App("A", "a"), App("C", "c"))
        val rules = mapOf("b" to AppRule("b", alertMode = AlertMode.VIBRATE), "c" to AppRule("c", freezeMode = FreezeMode.HIDDEN))
        val sorted = RuleSorter.sort(apps, { it.label }, { rules[it.pkg] }, 0)
        assertEquals(listOf("B", "C"), sorted.configured.map { it.label })
        assertEquals(listOf("A"), sorted.unconfigured.map { it.label })
    }
}

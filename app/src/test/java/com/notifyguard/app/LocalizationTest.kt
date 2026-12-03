package com.notifyguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {
    private val tr = TestResources.load("tr")
    private val en = TestResources.load("en")
    private val ph = Regex("%\\d+\\${"$"}s")

    @Test fun englishHasSameKeysAsTurkish() {
        assertEquals(tr.strings.keys.sorted(), en.strings.keys.sorted())
        assertEquals(tr.plurals.keys.sorted(), en.plurals.keys.sorted())
        assertTrue(tr.strings.size + tr.plurals.size >= 300)
    }

    @Test fun placeholdersMatchBetweenLanguages() {
        val bad = tr.strings.keys.filter { k ->
            ph.findAll(tr.strings.getValue(k)).map { it.value }.toSortedSet() != ph.findAll(en.strings.getValue(k)).map { it.value }.toSortedSet()
        } + tr.plurals.keys.filter { k ->
            ph.findAll(tr.plurals.getValue(k).getValue("other")).map { it.value }.toSortedSet() !=
                ph.findAll(en.plurals.getValue(k).getValue("other")).map { it.value }.toSortedSet()
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun englishIsActuallyTranslated() {
        val same = tr.strings.filter { (k, v) -> v.length > 12 && en.strings[k] == v && !v.startsWith("Shizuku:") && !v.startsWith("%1") }.keys
        assertEquals(emptyList<String>(), same.toList())
    }

    @Test fun englishPluralsAndTextResolve() {
        TestResources.install("en")
        try {
            assertEquals("3 apps uninstalled", com.notifyguard.app.logic.UninstallPlanner.summary(listOf("a", "b", "c"), emptyList()))
            assertEquals("1 app uninstalled", com.notifyguard.app.logic.UninstallPlanner.summary(listOf("a"), emptyList()))
            assertEquals("No apps were uninstalled", com.notifyguard.app.logic.UninstallPlanner.summary(emptyList(), emptyList()))
            assertEquals("Mon–Fri", com.notifyguard.app.logic.ProfileScheduleEvaluator.formatDays(com.notifyguard.app.logic.ProfileScheduleEvaluator.WEEKDAYS))
        } finally {
            TestResources.install("tr")
        }
    }
}

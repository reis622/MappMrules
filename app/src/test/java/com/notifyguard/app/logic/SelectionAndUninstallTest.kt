package com.notifyguard.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionAndUninstallTest {
    init { com.notifyguard.app.TestResources.install("tr") }

    private val self = "com.notifyguard.app"

    @Test fun selection_longPressToggleSelectAllAndClear() {
        var s = Selection().start("ig")
        assertTrue(s.active); assertEquals(1, s.count)
        s = s.toggle("tt").toggle("ig")
        assertEquals(setOf("tt"), s.selected)
        val visible = listOf("ig", "tt", "temu")
        s = s.toggleAll(visible)
        assertTrue(s.allSelected(visible))       // "Tümünü Seç"
        s = s.toggleAll(visible)
        assertEquals(0, s.count)                  // "Seçimi Temizle"
        assertTrue(s.active)
        assertFalse(s.exit().active)
    }

    @Test fun selection_retainDropsRemovedPackages() {
        val s = Selection(true, setOf("a", "b", "c")).retain(listOf("a", "c", "z"))
        assertEquals(setOf("a", "c"), s.selected)
    }

    @Test fun plan_withShizuku_silentlyRemovesUserAppsAndSkipsSystemAndProtected() {
        val c = listOf(
            UninstallCandidate("temu", "Temu", false),
            UninstallCandidate("tiktok", "TikTok", false),
            UninstallCandidate("com.android.settings", "Ayarlar", true),
            UninstallCandidate(self, "MappMrules", false),
            UninstallCandidate("moe.shizuku.privileged.api", "Shizuku", false),
            UninstallCandidate("temu", "Temu", false), // tekrar
        )
        val p = UninstallPlanner.plan(c, shizukuReady = true, selfPkg = self)
        assertEquals(listOf("temu", "tiktok"), p.silent.map { it.pkg })
        assertTrue(p.systemDialog.isEmpty())
        assertEquals(setOf("com.android.settings", self, "moe.shizuku.privileged.api"), p.skipped.map { it.pkg }.toSet())
        assertEquals(2, p.actionable)
    }

    @Test fun plan_withoutShizuku_queuesSystemUninstallScreens() {
        val c = listOf(UninstallCandidate("temu", "Temu", false), UninstallCandidate("ig", "Instagram", false))
        val p = UninstallPlanner.plan(c, shizukuReady = false, selfPkg = self)
        assertTrue(p.silent.isEmpty())
        assertEquals(listOf("temu", "ig"), p.systemDialog.map { it.pkg })
    }

    @Test fun confirmAndSummaryTexts_arePlainTurkish() {
        val p = UninstallPlanner.plan(listOf(UninstallCandidate("temu", "Temu", false), UninstallCandidate("s", "Ayarlar", true)), true, self)
        val t = UninstallPlanner.confirmText(p)
        assertTrue(t.contains("Temu kaldırılacak"))
        assertTrue(t.contains("Ayarlar telefonun çalışması için gerekli"))
        assertEquals("3 uygulama kaldırıldı", UninstallPlanner.summary(listOf("a", "b", "c"), emptyList()))
        assertEquals("2 kaldırıldı, 1 kaldırılamadı (X)", UninstallPlanner.summary(listOf("a", "b"), listOf("X")))
        assertEquals("Hiçbir uygulama kaldırılmadı", UninstallPlanner.summary(emptyList(), emptyList()))
    }

    @Test fun widgetSlots_maxEightWithOverflowBadge() {
        val five = (1..5).map { "p$it" }
        assertEquals(WidgetSlots.Layout(five, 0), WidgetSlots.compute(five))
        assertEquals(2, WidgetSlots.compute(five).rows)
        assertEquals(1, WidgetSlots.compute(five.take(4)).rows)
        val twelve = (1..12).map { "p$it" }
        val l = WidgetSlots.compute(twelve)
        assertEquals(7, l.icons.size)   // 7 ikon + "+5" kutusu = 8 kutu
        assertEquals(5, l.overflow)
        assertEquals(WidgetSlots.Layout((1..8).map { "p$it" }, 0), WidgetSlots.compute((1..8).map { "p$it" }))
    }
}

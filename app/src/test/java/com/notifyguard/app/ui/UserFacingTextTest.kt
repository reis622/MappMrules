package com.notifyguard.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kullanıcının ekranda gördüğü hiçbir metinde teknik kabuk komutu veya iç API adı geçmemeli.
 * - ui/ ve widget/ altındaki tüm Kotlin string sabitleri
 * - diğer paketlerde kullanıcıya dönen mesajlar (OpResult, ShizukuState etiketleri, bildirim metinleri)
 * - res/values/strings.xml ve widget düzeni
 */
class UserFacingTextTest {
    private val src = File("src/main/java/com/notifyguard/app")
    private val res = File("src/main/res")

    private val forbidden = listOf(
        "pm suspend", "pm unsuspend", "pm disable-user", "pm enable", "pm uninstall", "pm hide", "pm grant", "--user",
        "uid 2000", "uid <", "uid", "chain 3", "chain3", "zincir", "oem", "allow_assistant", "allow_listener",
        "addbinderreceivedlistener", "pass_through", "importance_low", "notificationassistantservice", "alertplayer",
        "inotificationmanager", "appops", "cmd ", "api 33", "rom ", "rulecache", "set-package-networking",
    )

    private val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")

    private fun literals(f: File): List<String> = f.readLines()
        .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("/*") || it.trimStart().startsWith("*") || it.trimStart().startsWith("import ") || it.trimStart().startsWith("package ") }
        .flatMap { line -> literal.findAll(line).map { it.groupValues[1] }.toList() }

    private fun bad(texts: List<String>, where: String): List<String> = texts.flatMap { t ->
        val l = t.lowercase()
        forbidden.filter { term -> Regex("(^|[^a-z_])" + Regex.escape(term)).containsMatchIn(l) }.map { "$where: \"$t\" ($it)" }
    }

    @Test fun uiAndWidgetStrings_haveNoTechnicalTerms() {
        val files = (File(src, "ui").walk() + File(src, "widget").walk()).filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("UI kaynakları bulunamadı", files.size >= 8)
        val problems = files.flatMap { f ->
            // Intent/Settings sabitleri ve paket adları kullanıcıya gösterilmez; yalnızca boşluk içeren veya Türkçe cümleleri denetle.
            bad(literals(f).filter { it.contains(' ') || it.any { c -> c in "çğıöşüÇĞİÖŞÜ" } }, f.name)
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test fun resources_haveNoTechnicalTerms() {
        val files = listOf("values", "values-en").map { File(res, "$it/strings.xml") } + File(res, "layout/widget_group.xml")
        val xmlTexts = files.flatMap { f -> Regex(">([^<]+)<|android:text=\"([^\"]+)\"").findAll(f.readText()).map { it.value }.toList() }
        assertTrue("Kaynak metinleri bulunamadı", xmlTexts.size >= 300)
        assertEquals(emptyList<String>(), bad(xmlTexts, "res"))
    }

    @Test fun noUserVisibleTurkishLiteralsLeftInSource() {
        val files = src.walk().filter { it.isFile && it.extension == "kt" && it.name != "ProfilesScreen.kt" }.toList() // ProfilesScreen matches both languages' default profile names
        val problems = files.flatMap { f ->
            literals(f).filter { t -> t.any { c -> c in "çğıöşüÇĞİÖŞÜ" } }.map { "${f.name}: \"$it\"" }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test fun recommendedBadge_isForcedToSingleLine() {
        val c = File(src, "ui/components/Components.kt").readText()
        val badge = c.substring(c.indexOf("if (badge != null)"))
        assertTrue(badge.substring(0, 400).contains("maxLines = 1"))
        assertTrue(badge.substring(0, 400).contains("softWrap = false"))
        assertTrue(File(src, "ui/screens/Sheets.kt").readText().contains("badge = Tx.t(R.string.recommended)"))
    }

    @Test fun manifest_declaresWidgetConfigureAndUninstall() {
        val m = File("src/main/AndroidManifest.xml").readText()
        assertTrue(m.contains(".widget.GroupWidgetProvider"))
        assertTrue(m.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(m.contains("@xml/group_widget_info"))
        assertTrue(m.contains("android.appwidget.action.APPWIDGET_CONFIGURE"))
        assertTrue(m.contains("android.permission.REQUEST_DELETE_PACKAGES"))
        assertTrue(m.contains("PACKAGE_FULLY_REMOVED"))
        val info = File(res, "xml/group_widget_info.xml").readText()
        assertTrue(info.contains("configuration_optional"))
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 2"))
        assertTrue(gradle.contains("versionName = \"0.2.0\""))
    }

    @Test fun bottomNavigation_hasFourTabsInOrder() {
        val a = File(src, "ui/MainActivity.kt").readText()
        val idx = listOf("R.string.tab_apps", "R.string.tab_groups", "R.string.tab_profiles", "R.string.tab_history").map { a.indexOf(it) }
        assertTrue(idx.all { it > 0 })
        assertEquals(idx.sorted(), idx)
    }
}

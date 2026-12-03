package com.notifyguard.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupLogicTest {
    init { com.notifyguard.app.TestResources.install("tr") }

    private val now = 1_000_000L
    private val social = AppGroup(1, "Sosyal Medya", listOf("ig", "x", "tt", "fb", "tg", "wa", "sc"))
    private val shop = AppGroup(2, "Alışveriş", listOf("trendyol", "hb", "temu"))

    @Test fun nameValidation_trimsAndRejectsEmptyLongAndDuplicates() {
        assertEquals(GroupLogic.NameCheck.Ok("Oyunlar"), GroupLogic.validateName("  Oyunlar  ", listOf(social)))
        assertTrue(GroupLogic.validateName("   ", emptyList()) is GroupLogic.NameCheck.Error)
        assertTrue(GroupLogic.validateName("x".repeat(GroupLogic.MAX_NAME + 1), emptyList()) is GroupLogic.NameCheck.Error)
        // Türkçe büyük/küçük harf duyarsız tekrar kontrolü
        assertTrue(GroupLogic.validateName("ALIŞVERİŞ", listOf(shop)) is GroupLogic.NameCheck.Error)
        // Aynı grubu yeniden adlandırırken kendi adı engel olmaz
        assertTrue(GroupLogic.validateName("Alışveriş", listOf(shop), editingId = 2) is GroupLogic.NameCheck.Ok)
    }

    @Test fun summary_reportsNormalPartialAndFull() {
        assertEquals("Normal", GroupLogic.summary(shop, emptyMap(), now))
        val rules = mapOf(
            "ig" to AppRule("ig", permanentMute = true),
            "x" to AppRule("x", permanentMute = true),
        )
        assertEquals("2 sessizde", GroupLogic.summary(social, rules, now))
        val frozen = shop.members.associateWith { AppRule(it, freezeMode = FreezeMode.SUSPENDED) }
        assertEquals("Donduruldu", GroupLogic.summary(shop, frozen, now))
        val snoozed = shop.members.associateWith { AppRule(it, muteUntilEpochMs = now + 10_000) }
        assertEquals("Süreli sessiz", GroupLogic.summary(shop, snoozed, now))
        assertEquals("Boş grup", GroupLogic.summary(AppGroup(3, "Boş", emptyList()), emptyMap(), now))
    }

    @Test fun ruleState_drivesGroupToggleButtons() {
        val allMuted = shop.members.associateWith { AppRule(it, permanentMute = true, internetBlocked = it != "temu") }
        val s = GroupLogic.ruleState(shop.members, allMuted, now)
        assertTrue(s.allMuted)
        assertFalse(s.allNetBlocked)
        assertEquals(2, s.netBlockedCount)
        assertFalse(GroupLogic.ruleState(emptyList(), emptyMap(), now).allMuted) // boş grup "aktif" görünmez
    }

    @Test fun preview_showsMaxIconsPlusOverflow() {
        assertEquals(listOf("ig", "x", "tt", "fb", "tg") to 2, GroupLogic.preview(social.members, 5))
        assertEquals(shop.members to 0, GroupLogic.preview(shop.members, 5))
    }

    @Test fun membershipLine_forDetailHeader() {
        assertEquals("Alışveriş grubunda", GroupLogic.membershipLine("temu", listOf(social, shop)))
        assertNull(GroupLogic.membershipLine("yok", listOf(social, shop)))
        val both = AppGroup(4, "Favori", listOf("temu"))
        assertEquals("2 grupta", GroupLogic.membershipLine("temu", listOf(shop, both)))
    }
}

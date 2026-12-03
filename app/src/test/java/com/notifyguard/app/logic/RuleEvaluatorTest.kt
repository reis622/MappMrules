package com.notifyguard.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEvaluatorTest {
    init { com.notifyguard.app.TestResources.install("tr") }

    private val now = 10_000_000L
    private val msg = NotifContent(title = "Annem", text = "Akşam yemeğe gel")

    private fun eval(rule: AppRule, content: NotifContent = msg, profile: String? = null) =
        RuleEvaluator.evaluate(EffectiveRule(rule, profile), content, now)

    @Test fun noRule_passesThrough() {
        assertEquals(Decision.Deliver(AlertMode.PASS_THROUGH), eval(AppRule("p")))
    }

    @Test fun frozenOrHidden_isMuted_evenWithWhitelist() {
        val d1 = eval(AppRule("p", freezeMode = FreezeMode.SUSPENDED, keywordWhitelist = listOf("annem")))
        val d2 = eval(AppRule("p", freezeMode = FreezeMode.HIDDEN))
        assertEquals(MuteReason.FROZEN, (d1 as Decision.Cancel).reason)
        assertEquals(MuteReason.FROZEN, (d2 as Decision.Cancel).reason)
        assertTrue(AppRule("p", freezeMode = FreezeMode.HIDDEN).isEffectivelyMuted(now))
    }

    @Test fun activeSnooze_mutes_expiredSnooze_passes() {
        val active = eval(AppRule("p", muteUntilEpochMs = now + 1))
        assertEquals(MuteReason.SNOOZE, (active as Decision.Cancel).reason)
        val expired = eval(AppRule("p", muteUntilEpochMs = now))
        assertEquals(Decision.Deliver(AlertMode.PASS_THROUGH), expired)
        assertTrue(!AppRule("p", muteUntilEpochMs = now - 5).isSnoozed(now))
    }

    @Test fun whitelistOverridesPermanentMuteAndSnooze_caseInsensitiveTurkish() {
        val d = eval(AppRule("p", permanentMute = true, muteUntilEpochMs = now + 1000, keywordWhitelist = listOf("ANNEM")))
        assertEquals(Decision.Deliver(AlertMode.PASS_THROUGH), d)
        // Türkçe İ/i dönüşümü
        val tr = eval(AppRule("p", permanentMute = true, keywordWhitelist = listOf("İŞ")), NotifContent(text = "yeni iş teklifi"))
        assertTrue(tr is Decision.Deliver)
    }

    @Test fun whitelistOverridesProfileMute() {
        val d = eval(AppRule("p", keywordWhitelist = listOf("akşam")), profile = "Uyku")
        assertTrue(d is Decision.Deliver)
    }

    @Test fun blacklistMutesMatchingOnly() {
        val rule = AppRule("p", keywordBlacklist = listOf("kampanya"))
        val muted = eval(rule, NotifContent(title = "Mağaza", bigText = "Büyük KAMPANYA başladı"))
        assertEquals(MuteReason.KEYWORD, (muted as Decision.Cancel).reason)
        assertTrue(eval(rule) is Decision.Deliver)
    }

    @Test fun profileMuteReasonCarriesName() {
        val d = eval(AppRule("p"), profile = "Çalışma") as Decision.Cancel
        assertEquals(MuteReason.PROFILE, d.reason)
        assertEquals("Profil: Çalışma", d.label)
    }

    @Test fun mergerAppliesProfileOnlyForListedPackages() {
        val p = Profile(1, "Uyku", true, false, 0, 0, 127, setOf("a"), true, AlertMode.SILENT, true, FreezeMode.NONE, true)
        val a = RuleMerger.merge("a", null, listOf(p))
        assertEquals("Uyku", a.profileMuteSource)
        assertEquals(AlertMode.SILENT, a.rule.alertMode)
        assertTrue(a.rule.internetBlocked)
        val b = RuleMerger.merge("b", null, listOf(p))
        assertEquals(null, b.profileMuteSource)
        assertEquals(AlertMode.PASS_THROUGH, b.rule.alertMode)
    }
}

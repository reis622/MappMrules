package com.notifyguard.app.logic

import com.notifyguard.app.R
import com.notifyguard.app.Tx

enum class MuteReason(@androidx.annotation.StringRes val labelRes: Int) {
    PERMANENT(R.string.reason_permanent),
    SNOOZE(R.string.reason_snooze),
    KEYWORD(R.string.reason_keyword),
    PROFILE(R.string.reason_profile),
    FROZEN(R.string.reason_frozen);
    val label: String get() = Tx.t(labelRes)
}

data class NotifContent(
    val title: String? = null,
    val text: String? = null,
    val subText: String? = null,
    val conversationTitle: String? = null,
    val bigText: String? = null,
) {
    fun fieldsLower(): List<String> =
        listOfNotNull(title, text, subText, conversationTitle, bigText).map { it.lowercase(TR) }
}

sealed class Decision {
    /** Bildirim geçer; alertMode yalnızca Shizuku kanal kontrolü yoksa yedek oynatıcı için kullanılır. */
    data class Deliver(val alertMode: AlertMode) : Decision()
    data class Cancel(val reason: MuteReason, val label: String) : Decision()
}

object RuleEvaluator {
    fun matches(keywords: List<String>, content: NotifContent): Boolean {
        if (keywords.isEmpty()) return false
        val fields = content.fieldsLower()
        return keywords.asSequence()
            .map { it.trim().lowercase(TR) }
            .filter { it.isNotEmpty() }
            .any { k -> fields.any { f -> f.contains(k) } }
    }

    fun evaluate(eff: EffectiveRule, content: NotifContent, now: Long): Decision {
        val r = eff.rule
        // Donmuş / gizli: beyaz liste dahil her şey kapanır (ek güvence).
        if (r.freezeMode != FreezeMode.NONE) return Decision.Cancel(MuteReason.FROZEN, MuteReason.FROZEN.label)
        if (matches(r.keywordWhitelist, content)) return Decision.Deliver(r.alertMode)
        if (r.permanentMute) return Decision.Cancel(MuteReason.PERMANENT, MuteReason.PERMANENT.label)
        if (r.isSnoozed(now)) return Decision.Cancel(MuteReason.SNOOZE, MuteReason.SNOOZE.label)
        eff.profileMuteSource?.let { return Decision.Cancel(MuteReason.PROFILE, Tx.t(R.string.reason_profile_named, it)) }
        if (matches(r.keywordBlacklist, content)) return Decision.Cancel(MuteReason.KEYWORD, MuteReason.KEYWORD.label)
        return Decision.Deliver(r.alertMode)
    }
}

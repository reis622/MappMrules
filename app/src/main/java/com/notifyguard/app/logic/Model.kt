package com.notifyguard.app.logic

import java.util.Locale

enum class AlertMode { PASS_THROUGH, SOUND, VIBRATE, SILENT }
enum class FreezeMode { NONE, SUSPENDED, HIDDEN }

val TR: Locale = Locale("tr", "TR")

/** Kullanıcının bir uygulamaya koyduğu temel (baseline) kural. Alanlar birbirinden bağımsızdır. */
data class AppRule(
    val packageName: String,
    val permanentMute: Boolean = false,
    val muteUntilEpochMs: Long? = null,
    val snoozeStartedAtMs: Long? = null,
    val alertMode: AlertMode = AlertMode.PASS_THROUGH,
    val freezeMode: FreezeMode = FreezeMode.NONE,
    val internetBlocked: Boolean = false,
    val keywordWhitelist: List<String> = emptyList(),
    val keywordBlacklist: List<String> = emptyList(),
) {
    fun isSnoozed(now: Long): Boolean = muteUntilEpochMs != null && muteUntilEpochMs > now

    /** Dondur/gizle ek güvencesi: donmuş veya gizli uygulamalar da susturulmuş sayılır. */
    fun isEffectivelyMuted(now: Long): Boolean =
        permanentMute || isSnoozed(now) || freezeMode != FreezeMode.NONE

    fun hasActiveRule(now: Long): Boolean =
        permanentMute || isSnoozed(now) || alertMode != AlertMode.PASS_THROUGH ||
            freezeMode != FreezeMode.NONE || internetBlocked ||
            keywordBlacklist.isNotEmpty() || keywordWhitelist.isNotEmpty()
}

/** Zamanlanmış profil (Çalışma / Uyku / Hafta Sonu ...). */
data class Profile(
    val id: Long,
    val name: String,
    val scheduleEnabled: Boolean,
    val manualActive: Boolean,
    val startMinute: Int,
    val endMinute: Int,
    /** bit 0 = Pazartesi ... bit 6 = Pazar */
    val daysMask: Int,
    val packages: Set<String>,
    val mute: Boolean,
    val alertMode: AlertMode,
    val internetBlock: Boolean,
    val freezeMode: FreezeMode,
    val digestOnEnd: Boolean,
)

/** Temel kural + o an etkin profillerin birleşimi. */
data class EffectiveRule(
    val rule: AppRule,
    /** Susturmayı sağlayan profil adı (yalnızca profil kaynaklıysa). */
    val profileMuteSource: String? = null,
)

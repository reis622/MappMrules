package com.notifyguard.app.logic

object RuleMerger {
    /** Temel kuralı etkin profillerle birleştirir. Profiller hiçbir zaman temel kuralı gevşetmez. */
    fun merge(packageName: String, base: AppRule?, activeProfiles: List<Profile>): EffectiveRule {
        var rule = base ?: AppRule(packageName)
        var muteSource: String? = null
        for (p in activeProfiles) {
            if (packageName !in p.packages) continue
            if (p.mute && !rule.permanentMute && muteSource == null) muteSource = p.name
            if (rule.alertMode == AlertMode.PASS_THROUGH && p.alertMode != AlertMode.PASS_THROUGH) {
                rule = rule.copy(alertMode = p.alertMode)
            }
            if (rule.freezeMode == FreezeMode.NONE && p.freezeMode != FreezeMode.NONE) {
                rule = rule.copy(freezeMode = p.freezeMode)
            }
            if (p.internetBlock) rule = rule.copy(internetBlocked = true)
        }
        return EffectiveRule(rule, muteSource)
    }
}

package com.notifyguard.app.service

import com.notifyguard.app.logic.AppRule
import com.notifyguard.app.logic.EffectiveRule
import com.notifyguard.app.logic.Profile
import com.notifyguard.app.logic.ProfileScheduleEvaluator
import com.notifyguard.app.logic.RuleMerger
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/** Bellek içi karar önbelleği. Bildirim yolunda disk I/O yapılmaz. */
object RuleCache {
    private val rules = ConcurrentHashMap<String, AppRule>()
    @Volatile private var profiles: List<Profile> = emptyList()
    @Volatile var activeProfiles: List<Profile> = emptyList()
        private set
    /** Shizuku ile kanalı başarıyla ayarlanmış paketler (yedek AlertPlayer gerekmez). */
    val channelControlled: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile var hydrated = false
        private set

    fun replaceAll(list: List<AppRule>) {
        rules.clear()
        list.forEach { rules[it.packageName] = it }
        hydrated = true
    }

    fun put(rule: AppRule) { rules[rule.packageName] = rule }
    fun get(pkg: String): AppRule? = rules[pkg]
    fun remove(pkg: String) { rules.remove(pkg); channelControlled.remove(pkg) }
    fun all(): Collection<AppRule> = rules.values

    fun setProfiles(list: List<Profile>) {
        profiles = list
        recomputeActive()
    }

    fun recomputeActive(now: LocalDateTime = LocalDateTime.now()): List<Profile> {
        activeProfiles = profiles.filter { ProfileScheduleEvaluator.isActive(it, now) }
        return activeProfiles
    }

    fun profiles(): List<Profile> = profiles

    fun effective(pkg: String): EffectiveRule = RuleMerger.merge(pkg, rules[pkg], activeProfiles)

    fun isRelevant(pkg: String): Boolean = rules.containsKey(pkg) || activeProfiles.any { pkg in it.packages }
}

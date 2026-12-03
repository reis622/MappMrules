package com.notifyguard.app.data

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import android.content.Context
import com.notifyguard.app.data.local.AppDatabase
import com.notifyguard.app.data.local.AppGroupEntity
import com.notifyguard.app.data.local.AppGroupMemberEntity
import com.notifyguard.app.data.local.AppRuleEntity
import com.notifyguard.app.data.local.MutedNotificationEntity
import com.notifyguard.app.data.local.ProfileEntity
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.AppGroup
import com.notifyguard.app.logic.AppRule
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.logic.Profile
import com.notifyguard.app.logic.ProfileScheduleEvaluator
import com.notifyguard.app.service.RuleCache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Room tek kaynak; her yazım RuleCache'i anında günceller (write-through). */
class Repository(context: Context) {
    val db = AppDatabase.get(context)
    private val writeLock = Mutex()

    val rules: Flow<Map<String, AppRule>> =
        db.rules().observeAll().map { list -> list.associate { it.packageName to it.toDomain() } }
    val profiles: Flow<List<Profile>> = db.profiles().observeAll().map { l -> l.map { it.toDomain() } }
    val history: Flow<List<MutedNotificationEntity>> = db.history().observeAll()
    val groups: Flow<List<AppGroup>> = combine(db.groups().observeGroups(), db.groups().observeMembers(), ::assemble)

    /** Grup değişince (ekle/sil/yeniden adlandır/üye) çağrılır; NotifyGuardApp ana ekran widget'ını yeniler. */
    @Volatile var onGroupsChanged: (() -> Unit)? = null
    private fun groupsChanged() { runCatching { onGroupsChanged?.invoke() } }

    suspend fun hydrateCache() {
        RuleCache.replaceAll(db.rules().getAll().map { it.toDomain() })
        RuleCache.setProfiles(db.profiles().getAll().map { it.toDomain() })
    }

    suspend fun getRule(pkg: String): AppRule = db.rules().get(pkg)?.toDomain() ?: AppRule(pkg)

    suspend fun updateRule(pkg: String, transform: (AppRule) -> AppRule): Pair<AppRule, AppRule> = writeLock.withLock {
        val old = getRule(pkg)
        val new = transform(old)
        if (new == AppRule(pkg)) db.rules().delete(pkg) else db.rules().upsert(AppRuleEntity.from(new))
        RuleCache.put(new)
        old to new
    }

    suspend fun putRule(rule: AppRule) = writeLock.withLock {
        if (rule == AppRule(rule.packageName)) db.rules().delete(rule.packageName)
        else db.rules().upsert(AppRuleEntity.from(rule))
        RuleCache.put(rule)
    }

    suspend fun allRules(): List<AppRule> = db.rules().getAll().map { it.toDomain() }
    suspend fun allProfiles(): List<Profile> = db.profiles().getAll().map { it.toDomain() }

    suspend fun saveProfile(p: Profile): Long {
        val id = db.profiles().upsert(ProfileEntity.from(p))
        RuleCache.setProfiles(allProfiles())
        return if (p.id == 0L) id else p.id
    }

    suspend fun deleteProfile(id: Long) {
        db.profiles().delete(id)
        RuleCache.setProfiles(allProfiles())
    }

    suspend fun seedProfilesIfEmpty() {
        if (db.profiles().count() > 0) return
        val seeds = listOf(
            Profile(0, Tx.t(R.string.profile_work), false, false, 9 * 60, 18 * 60, ProfileScheduleEvaluator.WEEKDAYS, emptySet(),
                true, AlertMode.PASS_THROUGH, false, FreezeMode.NONE, true),
            Profile(0, Tx.t(R.string.profile_sleep), false, false, 23 * 60, 7 * 60, ProfileScheduleEvaluator.ALL_DAYS, emptySet(),
                true, AlertMode.PASS_THROUGH, false, FreezeMode.NONE, true),
            Profile(0, Tx.t(R.string.profile_weekend), false, false, 0, 23 * 60 + 59, ProfileScheduleEvaluator.WEEKEND, emptySet(),
                true, AlertMode.PASS_THROUGH, false, FreezeMode.NONE, true),
        )
        seeds.forEach { db.profiles().upsert(ProfileEntity.from(it)) }
    }

    suspend fun recordMuted(e: MutedNotificationEntity) {
        db.history().insert(e)
        if ((e.postedAt / 1000) % 20 == 0L) prune()
    }

    suspend fun prune() {
        db.history().deleteOlderThan(System.currentTimeMillis() - 7L * 24 * 3600 * 1000)
        db.history().trimTo(1000)
    }

    suspend fun clearHistory() = db.history().clear()

    // ---------- v0.2: Gruplar ----------

    private fun assemble(gs: List<AppGroupEntity>, ms: List<AppGroupMemberEntity>): List<AppGroup> {
        val byGroup = ms.groupBy { it.groupId }
        return gs.map { g -> AppGroup(g.id, g.name, byGroup[g.id].orEmpty().map { it.packageName }, g.sortOrder) }
    }

    suspend fun allGroups(): List<AppGroup> = assemble(db.groups().getGroups(), db.groups().getMembers())
    suspend fun group(id: Long): AppGroup? = allGroups().firstOrNull { it.id == id }

    suspend fun createGroup(name: String, members: List<String> = emptyList()): Long = writeLock.withLock {
        val id = db.groups().insertGroup(AppGroupEntity(name = name.trim(), sortOrder = db.groups().nextSortOrder()))
        if (members.isNotEmpty()) db.groups().addMembers(stamp(id, members))
        id
    }.also { groupsChanged() }

    suspend fun renameGroup(id: Long, name: String) {
        writeLock.withLock { db.groups().rename(id, name.trim()) }
        groupsChanged()
    }

    suspend fun deleteGroup(id: Long) {
        writeLock.withLock {
            db.groups().removeMembers(id, db.groups().membersOf(id))
            db.groups().deleteGroup(id)
        }
        groupsChanged()
    }

    suspend fun addToGroup(id: Long, pkgs: Collection<String>) {
        if (pkgs.isEmpty()) return
        writeLock.withLock { db.groups().addMembers(stamp(id, pkgs.toList())) }
        groupsChanged()
    }

    suspend fun removeFromGroup(id: Long, pkgs: Collection<String>) {
        if (pkgs.isEmpty()) return
        writeLock.withLock { db.groups().removeMembers(id, pkgs.toList()) }
        groupsChanged()
    }

    /** Uygulama seçiciden gelen son listeyi uygular (eklenenler sona, çıkarılanlar silinir). */
    suspend fun setGroupMembers(id: Long, pkgs: Collection<String>) {
        writeLock.withLock {
            val current = db.groups().membersOf(id).toSet()
            val target = pkgs.toSet()
            val removed = (current - target).toList()
            if (removed.isNotEmpty()) db.groups().removeMembers(id, removed)
            val added = pkgs.filter { it !in current }
            if (added.isNotEmpty()) db.groups().addMembers(stamp(id, added))
        }
        groupsChanged()
    }

    private fun stamp(id: Long, pkgs: List<String>): List<AppGroupMemberEntity> {
        val base = System.currentTimeMillis()
        return pkgs.distinct().mapIndexed { i, p -> AppGroupMemberEntity(id, p, base + i) }
    }

    /** Uygulama cihazdan kaldırıldığında kural, kanal yedeği ve grup üyelikleri temizlenir. */
    suspend fun onPackageRemoved(pkg: String) {
        writeLock.withLock {
            db.rules().delete(pkg)
            db.backups().deleteForPackage(pkg)
            db.groups().removePackageEverywhere(pkg)
            RuleCache.remove(pkg)
        }
        groupsChanged()
    }
}

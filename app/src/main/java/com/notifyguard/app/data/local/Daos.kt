package com.notifyguard.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM app_rules") fun observeAll(): Flow<List<AppRuleEntity>>
    @Query("SELECT * FROM app_rules") suspend fun getAll(): List<AppRuleEntity>
    @Query("SELECT * FROM app_rules WHERE packageName = :pkg") suspend fun get(pkg: String): AppRuleEntity?
    @Upsert suspend fun upsert(e: AppRuleEntity)
    @Query("DELETE FROM app_rules WHERE packageName = :pkg") suspend fun delete(pkg: String)
}

@Dao
interface ChannelBackupDao {
    @Query("SELECT * FROM channel_backups WHERE packageName = :pkg") suspend fun forPackage(pkg: String): List<ChannelBackupEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIfAbsent(list: List<ChannelBackupEntity>)
    @Query("DELETE FROM channel_backups WHERE packageName = :pkg") suspend fun deleteForPackage(pkg: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM muted_notifications ORDER BY postedAt DESC LIMIT 1000")
    fun observeAll(): Flow<List<MutedNotificationEntity>>
    @Insert suspend fun insert(e: MutedNotificationEntity): Long
    @Query("SELECT COUNT(*) FROM muted_notifications WHERE packageName = :pkg AND postedAt >= :since")
    suspend fun countSince(pkg: String, since: Long): Int
    @Query("SELECT COUNT(*) FROM muted_notifications WHERE reason = :reason AND postedAt >= :since")
    suspend fun countReasonSince(reason: String, since: Long): Int
    @Query("SELECT packageName, COUNT(*) AS cnt FROM muted_notifications WHERE postedAt >= :since GROUP BY packageName")
    fun observeCountsSince(since: Long): Flow<List<PkgCount>>
    @Query("DELETE FROM muted_notifications WHERE postedAt < :before") suspend fun deleteOlderThan(before: Long)
    @Query("DELETE FROM muted_notifications WHERE id NOT IN (SELECT id FROM muted_notifications ORDER BY postedAt DESC LIMIT :keep)")
    suspend fun trimTo(keep: Int)
    @Query("DELETE FROM muted_notifications") suspend fun clear()
}

data class PkgCount(val packageName: String, val cnt: Int)

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY id") fun observeAll(): Flow<List<ProfileEntity>>
    @Query("SELECT * FROM profiles ORDER BY id") suspend fun getAll(): List<ProfileEntity>
    @Query("SELECT COUNT(*) FROM profiles") suspend fun count(): Int
    @Upsert suspend fun upsert(e: ProfileEntity): Long
    @Query("DELETE FROM profiles WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM app_groups ORDER BY sortOrder, id") fun observeGroups(): Flow<List<AppGroupEntity>>
    @Query("SELECT * FROM app_groups ORDER BY sortOrder, id") suspend fun getGroups(): List<AppGroupEntity>
    @Query("SELECT * FROM app_groups WHERE id = :id") suspend fun getGroup(id: Long): AppGroupEntity?
    @Query("SELECT * FROM app_group_members ORDER BY addedAt, packageName") fun observeMembers(): Flow<List<AppGroupMemberEntity>>
    @Query("SELECT * FROM app_group_members ORDER BY addedAt, packageName") suspend fun getMembers(): List<AppGroupMemberEntity>
    @Query("SELECT packageName FROM app_group_members WHERE groupId = :groupId ORDER BY addedAt, packageName")
    suspend fun membersOf(groupId: Long): List<String>
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM app_groups") suspend fun nextSortOrder(): Int
    @Insert suspend fun insertGroup(g: AppGroupEntity): Long
    @Query("UPDATE app_groups SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM app_groups WHERE id = :id") suspend fun deleteGroup(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addMembers(list: List<AppGroupMemberEntity>)
    @Query("DELETE FROM app_group_members WHERE groupId = :groupId AND packageName IN (:pkgs)")
    suspend fun removeMembers(groupId: Long, pkgs: List<String>)
    @Query("DELETE FROM app_group_members WHERE packageName = :pkg") suspend fun removePackageEverywhere(pkg: String)
}

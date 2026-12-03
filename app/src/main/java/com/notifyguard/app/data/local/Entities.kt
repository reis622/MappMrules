package com.notifyguard.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.AppRule
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.logic.Profile

private fun String.toList(): List<String> = split('\n').map { it.trim() }.filter { it.isNotEmpty() }
private fun List<String>.join(): String = joinToString("\n")

@Entity(tableName = "app_rules")
data class AppRuleEntity(
    @PrimaryKey val packageName: String,
    val permanentMute: Boolean = false,
    val muteUntilEpochMs: Long? = null,
    val snoozeStartedAtMs: Long? = null,
    val alertMode: String = AlertMode.PASS_THROUGH.name,
    val freezeMode: String = FreezeMode.NONE.name,
    val internetBlocked: Boolean = false,
    val keywordWhitelist: String = "",
    val keywordBlacklist: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun toDomain() = AppRule(
        packageName, permanentMute, muteUntilEpochMs, snoozeStartedAtMs,
        runCatching { AlertMode.valueOf(alertMode) }.getOrDefault(AlertMode.PASS_THROUGH),
        runCatching { FreezeMode.valueOf(freezeMode) }.getOrDefault(FreezeMode.NONE),
        internetBlocked, keywordWhitelist.toList(), keywordBlacklist.toList(),
    )

    companion object {
        fun from(r: AppRule) = AppRuleEntity(
            r.packageName, r.permanentMute, r.muteUntilEpochMs, r.snoozeStartedAtMs, r.alertMode.name,
            r.freezeMode.name, r.internetBlocked, r.keywordWhitelist.join(), r.keywordBlacklist.join(),
        )
    }
}

@Entity(tableName = "channel_backups", primaryKeys = ["packageName", "channelId"])
data class ChannelBackupEntity(
    val packageName: String,
    val channelId: String,
    val importance: Int,
    val soundUri: String?,
    val vibrationEnabled: Boolean,
    val vibrationPattern: String?,
)

@Entity(tableName = "muted_notifications", indices = [Index("postedAt"), Index("packageName")])
data class MutedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val text: String?,
    val postedAt: Long,
    val reason: String,
    val reasonType: String,
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val scheduleEnabled: Boolean,
    val manualActive: Boolean = false,
    val startMinute: Int,
    val endMinute: Int,
    val daysMask: Int,
    val packages: String = "",
    val mute: Boolean = true,
    val alertMode: String = AlertMode.PASS_THROUGH.name,
    val internetBlock: Boolean = false,
    val freezeMode: String = FreezeMode.NONE.name,
    val digestOnEnd: Boolean = true,
) {
    fun toDomain() = Profile(
        id, name, scheduleEnabled, manualActive, startMinute, endMinute, daysMask, packages.toList().toSet(), mute,
        runCatching { AlertMode.valueOf(alertMode) }.getOrDefault(AlertMode.PASS_THROUGH), internetBlock,
        runCatching { FreezeMode.valueOf(freezeMode) }.getOrDefault(FreezeMode.NONE), digestOnEnd,
    )

    companion object {
        fun from(p: Profile) = ProfileEntity(
            p.id, p.name, p.scheduleEnabled, p.manualActive, p.startMinute, p.endMinute, p.daysMask,
            p.packages.sorted().join(), p.mute, p.alertMode.name, p.internetBlock, p.freezeMode.name, p.digestOnEnd,
        )
    }
}

/** v0.2: Kullanıcı tanımlı uygulama grubu (Sosyal Medya, Alışveriş ...). */
@Entity(tableName = "app_groups")
data class AppGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

/** v0.2: Grup ↔ uygulama ilişkisi. Grup silinince üyelikler de silinir (CASCADE). */
@Entity(
    tableName = "app_group_members",
    primaryKeys = ["groupId", "packageName"],
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = AppGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = androidx.room.ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("packageName")],
)
data class AppGroupMemberEntity(
    val groupId: Long,
    val packageName: String,
    val addedAt: Long = System.currentTimeMillis(),
)

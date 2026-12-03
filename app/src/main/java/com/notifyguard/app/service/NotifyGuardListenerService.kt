package com.notifyguard.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.notifyguard.app.NotifyGuardApp
import com.notifyguard.app.data.local.MutedNotificationEntity
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.Decision
import com.notifyguard.app.logic.NotifContent
import com.notifyguard.app.logic.RuleEvaluator
import kotlinx.coroutines.launch

class NotifyGuardListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        // Bağlanırken zaten bekleyen bildirimleri de değerlendir.
        runCatching { activeNotifications?.forEach { handle(it) } }
    }

    override fun onListenerDisconnected() {
        connected = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (!RuleCache.isRelevant(pkg)) return // PASS_THROUGH: dokunma
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return
        val content = extract(n)
        val now = System.currentTimeMillis()
        when (val d = RuleEvaluator.evaluate(RuleCache.effective(pkg), content, now)) {
            is Decision.Cancel -> {
                if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
                runCatching { cancelNotification(sbn.key) }
                if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return // özet kayıtları geçmişi kirletmesin
                val app = application as NotifyGuardApp
                app.scope.launch {
                    app.repo.recordMuted(
                        MutedNotificationEntity(
                            packageName = pkg, appLabel = app.labelOf(pkg),
                            title = content.title ?: content.conversationTitle, text = content.text ?: content.bigText,
                            postedAt = now, reason = d.label, reasonType = d.reason.name,
                        ),
                    )
                }
            }
            is Decision.Deliver -> {
                if (d.alertMode != AlertMode.PASS_THROUGH && pkg !in RuleCache.channelControlled &&
                    n.flags and Notification.FLAG_ONLY_ALERT_ONCE == 0 && sbn.postTime >= now - 5_000
                ) {
                    AlertPlayer.play(this, d.alertMode)
                }
            }
        }
    }

    companion object {
        @Volatile var connected = false

        fun extract(n: Notification): NotifContent {
            val e = n.extras
            fun s(key: String) = e?.getCharSequence(key)?.toString()
            return NotifContent(
                title = s(Notification.EXTRA_TITLE),
                text = s(Notification.EXTRA_TEXT),
                subText = s(Notification.EXTRA_SUB_TEXT),
                conversationTitle = s(Notification.EXTRA_CONVERSATION_TITLE),
                bigText = s(Notification.EXTRA_BIG_TEXT),
            )
        }

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, NotifyGuardListenerService::class.java)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}

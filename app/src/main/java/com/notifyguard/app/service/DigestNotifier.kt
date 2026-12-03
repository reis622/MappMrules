package com.notifyguard.app.service

import com.notifyguard.app.Tx

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.notifyguard.app.R
import com.notifyguard.app.ui.MainActivity

object DigestNotifier {
    const val CHANNEL = "digest"
    private const val GROUP = "notify_guard_digest"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, Tx.t(R.string.digest_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = Tx.t(R.string.digest_channel_desc)
            },
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, key: String, title: String, text: String) {
        if (!canPost(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_HISTORY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(context, key.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_guard)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setGroup(GROUP)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val summary = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_guard)
            .setContentTitle("MappMrules")
            .setContentText(Tx.t(R.string.digest_channel))
            .setGroup(GROUP).setGroupSummary(true).setAutoCancel(true).setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(key.hashCode(), n)
            NotificationManagerCompat.from(context).notify(GROUP.hashCode(), summary)
        } catch (_: SecurityException) { }
    }
}

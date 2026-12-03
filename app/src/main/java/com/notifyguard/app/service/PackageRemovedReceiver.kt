package com.notifyguard.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notifyguard.app.NotifyGuardApp
import com.notifyguard.app.widget.GroupWidgetProvider
import kotlinx.coroutines.launch

/** Bir uygulama tamamen kaldırıldığında kuralını, kanal yedeğini ve grup üyeliklerini temizler; widget yenilenir. */
class PackageRemovedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_FULLY_REMOVED) return
        val pkg = intent.data?.schemeSpecificPart ?: return
        val app = context.applicationContext as NotifyGuardApp
        val pending = goAsync()
        app.scope.launch {
            try {
                GroupWidgetProvider.invalidateIcon(pkg)
                app.enforcer.forget(pkg)
                app.repo.onPackageRemoved(pkg)
            } finally { pending.finish() }
        }
    }
}

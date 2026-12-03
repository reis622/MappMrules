package com.notifyguard.app.widget

import com.notifyguard.app.Tx

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import com.notifyguard.app.NotifyGuardApp
import com.notifyguard.app.R
import com.notifyguard.app.logic.AppGroup
import com.notifyguard.app.logic.WidgetSlots
import com.notifyguard.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ana ekran grup klasörü widget'ı (RemoteViews). Uygulamada grup eklenince/silinince/adı değişince veya
 * üyeleri değişince [updateAll] çağrılır; widget kendiliğinden yenilenir.
 * İkonlar 96×96 px'e küçültülür ve en fazla 8 kutu kullanılır (taşarsa son kutu +N) — böylece
 * RemoteViews paketi küçük kalır (TransactionTooLargeException riski yok).
 */
class GroupWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        async(context) { ids -> appWidgetIds.forEach { render(context, manager, it, ids) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        async(context) { render(context, manager, appWidgetId, it) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val e = prefs(context).edit()
        appWidgetIds.forEach { e.remove(key(it)) }
        e.apply()
    }

    private fun async(context: Context, block: suspend (List<AppGroup>) -> Unit) {
        val pending = goAsync()
        scope.launch {
            try { block(loadGroups(context)) } catch (t: Throwable) { Log.w(TAG, "update", t) } finally { pending.finish() }
        }
    }

    companion object {
        private const val TAG = "NG-Widget"
        private const val PREFS = "group_widgets"
        const val ICON_PX = 96
        const val MAX_SLOTS = 8
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val lock = Mutex()
        private val iconCache = LruCache<String, Bitmap>(48)

        private val SLOT = intArrayOf(R.id.widget_slot0, R.id.widget_slot1, R.id.widget_slot2, R.id.widget_slot3,
            R.id.widget_slot4, R.id.widget_slot5, R.id.widget_slot6, R.id.widget_slot7)
        private val ICON = intArrayOf(R.id.widget_icon0, R.id.widget_icon1, R.id.widget_icon2, R.id.widget_icon3,
            R.id.widget_icon4, R.id.widget_icon5, R.id.widget_icon6, R.id.widget_icon7)

        private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        private fun key(id: Int) = "group_$id"

        fun setGroupFor(context: Context, appWidgetId: Int, groupId: Long) {
            prefs(context).edit().putLong(key(appWidgetId), groupId).apply()
        }

        fun groupFor(context: Context, appWidgetId: Int): Long? =
            prefs(context).getLong(key(appWidgetId), -1L).takeIf { it >= 0 }

        private suspend fun loadGroups(context: Context): List<AppGroup> =
            (context.applicationContext as NotifyGuardApp).repo.allGroups()

        /** Seçili grup silinmişse veya hiç seçilmemişse ilk grup gösterilir. */
        fun resolve(groups: List<AppGroup>, chosen: Long?): AppGroup? =
            groups.firstOrNull { it.id == chosen } ?: groups.firstOrNull()

        /** Tüm widget'ları yeniler (grup değişikliklerinde Repository tarafından tetiklenir). */
        suspend fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(context, GroupWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val groups = loadGroups(context)
            ids.forEach { render(context, mgr, it, groups) }
        }

        fun requestUpdate(context: Context) {
            scope.launch { runCatching { updateAll(context.applicationContext) }.onFailure { Log.w(TAG, "updateAll", it) } }
        }

        suspend fun render(context: Context, mgr: AppWidgetManager, appWidgetId: Int, groups: List<AppGroup>) = lock.withLock {
            val pm = context.packageManager
            val rv = RemoteViews(context.packageName, R.layout.widget_group)
            val group = resolve(groups, groupFor(context, appWidgetId))
            val existing = group?.members?.filter { isInstalled(pm, it) }.orEmpty()

            rv.setOnClickPendingIntent(R.id.widget_header, openAppIntent(context, appWidgetId, group?.id))
            rv.setOnClickPendingIntent(R.id.widget_empty, openAppIntent(context, appWidgetId, group?.id))
            SLOT.forEach { rv.setViewVisibility(it, View.INVISIBLE) }
            rv.setViewVisibility(R.id.widget_more7, View.GONE)
            rv.setViewVisibility(R.id.widget_icon7, View.VISIBLE)

            if (group == null) {
                rv.setTextViewText(R.id.widget_title, context.getString(R.string.widget_default_title))
                rv.setTextViewText(R.id.widget_subtitle, Tx.t(R.string.no_groups_yet))
                rv.setTextViewText(R.id.widget_empty, context.getString(R.string.widget_empty_no_groups))
                rv.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                rv.setViewVisibility(R.id.widget_row1, View.GONE)
                rv.setViewVisibility(R.id.widget_row2, View.GONE)
            } else {
                rv.setTextViewText(R.id.widget_title, group.name)
                rv.setTextViewText(R.id.widget_subtitle, Tx.p(R.plurals.widget_subtitle_n, existing.size, existing.size))
                if (existing.isEmpty()) {
                    rv.setTextViewText(R.id.widget_empty, context.getString(R.string.widget_empty_group))
                    rv.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    rv.setViewVisibility(R.id.widget_row1, View.GONE)
                    rv.setViewVisibility(R.id.widget_row2, View.GONE)
                } else {
                    rv.setViewVisibility(R.id.widget_empty, View.GONE)
                    val layout = WidgetSlots.compute(existing, MAX_SLOTS)
                    rv.setViewVisibility(R.id.widget_row1, View.VISIBLE)
                    rv.setViewVisibility(R.id.widget_row2, if (layout.rows == 2) View.VISIBLE else View.GONE)
                    layout.icons.forEachIndexed { i, pkg ->
                        rv.setViewVisibility(SLOT[i], View.VISIBLE)
                        icon(context, pkg)?.let { rv.setImageViewBitmap(ICON[i], it) }
                            ?: rv.setImageViewResource(ICON[i], R.drawable.ic_stat_guard)
                        rv.setContentDescription(SLOT[i], labelOf(pm, pkg))
                        rv.setOnClickPendingIntent(SLOT[i], launchIntent(context, appWidgetId, i, pkg, group.id))
                    }
                    if (layout.overflow > 0) {
                        val i = MAX_SLOTS - 1
                        rv.setViewVisibility(SLOT[i], View.VISIBLE)
                        rv.setViewVisibility(R.id.widget_icon7, View.GONE)
                        rv.setViewVisibility(R.id.widget_more7, View.VISIBLE)
                        rv.setTextViewText(R.id.widget_more7, "+${layout.overflow}")
                        rv.setContentDescription(SLOT[i], Tx.p(R.plurals.widget_more_n, layout.overflow, layout.overflow))
                        rv.setOnClickPendingIntent(SLOT[i], openAppIntent(context, appWidgetId, group.id))
                    }
                }
            }
            mgr.updateAppWidget(appWidgetId, rv)
        }

        private fun isInstalled(pm: PackageManager, pkg: String) = try {
            pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS); true
        } catch (_: Exception) { false }

        private fun labelOf(pm: PackageManager, pkg: String) = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)).toString()
        }.getOrDefault(pkg)

        /** Uygulama ikonu 96×96 px'e ölçeklenir (RemoteViews boyutu için). */
        private fun icon(context: Context, pkg: String): Bitmap? {
            iconCache.get(pkg)?.let { return it }
            return runCatching {
                val pm = context.packageManager
                pm.getApplicationIcon(pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS))
                    .toBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
            }.getOrNull()?.also { iconCache.put(pkg, it) }
        }

        fun invalidateIcon(pkg: String) { iconCache.remove(pkg) }

        private fun launchIntent(context: Context, widgetId: Int, slot: Int, pkg: String, groupId: Long): PendingIntent {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                ?: return openAppIntent(context, widgetId, groupId, slot + 1)
            return PendingIntent.getActivity(context, widgetId * 16 + slot + 1, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** Widget başlığı: MappMrules'te ilgili grup klasörünü açar. */
        fun openAppIntent(context: Context, widgetId: Int, groupId: Long?, salt: Int = 0): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_GROUP)
                .setData(Uri.parse("notifyguard://group/${groupId ?: -1}?w=$widgetId&s=$salt"))
                .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_GROUPS)
                .putExtra(MainActivity.EXTRA_GROUP_ID, groupId ?: -1L)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(context, widgetId * 16 + 15 - (salt % 15), i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

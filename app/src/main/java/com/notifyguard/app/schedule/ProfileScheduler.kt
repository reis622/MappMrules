package com.notifyguard.app.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.notifyguard.app.NotifyGuardApp
import com.notifyguard.app.logic.ProfileScheduleEvaluator
import com.notifyguard.app.service.DigestNotifier
import com.notifyguard.app.service.RuleCache
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * Profil zamanlarını ve süreli sessiz bitişlerini değerlendirir; geçişlerde Shizuku kurallarını
 * eşitler, toplu özet bildirimi gönderir ve bir sonraki alarmı kurar.
 */
object ProfileScheduler {
    private val lock = Mutex()

    suspend fun tick(context: Context) = lock.withLock {
        val app = context.applicationContext as NotifyGuardApp
        val repo = app.repo
        if (!RuleCache.hydrated) repo.hydrateCache()
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences("scheduler", Context.MODE_PRIVATE)

        // 1) Süresi dolan süreli sessizler -> temizle + toplu özet
        for (rule in repo.allRules()) {
            val until = rule.muteUntilEpochMs ?: continue
            if (until > now) continue
            val since = rule.snoozeStartedAtMs ?: (until - 3600_000)
            val count = repo.db.history().countSince(rule.packageName, since)
            repo.putRule(rule.copy(muteUntilEpochMs = null, snoozeStartedAtMs = null))
            DigestNotifier.post(context, "snooze:${rule.packageName}",
                "MappMrules — Süreli sessiz bitti: ${app.labelOf(rule.packageName)} ($count susturulan bildirim)",
                if (count > 0) "Geçmiş sekmesinden susturulan bildirimleri görebilirsiniz." else "Bu sürede susturulan bildirim olmadı.")
        }

        // 2) Profil geçişleri
        val before = prefs.getStringSet("active", emptySet())!!.toSet()
        val profiles = repo.allProfiles()
        RuleCache.setProfiles(profiles)
        val activeNow = RuleCache.activeProfiles.map { it.id.toString() }.toSet()
        val edit = prefs.edit()
        for (id in activeNow - before) edit.putLong("start:$id", now)
        for (id in before - activeNow) {
            val p = profiles.firstOrNull { it.id.toString() == id }
            val start = prefs.getLong("start:$id", now)
            edit.remove("start:$id")
            if (p != null && p.digestOnEnd) {
                val count = repo.db.history().countReasonSince("Profil: ${p.name}", start)
                DigestNotifier.post(context, "profile:$id", "MappMrules — Profil bitti: ${p.name} ($count susturulan bildirim)",
                    "Temel kurallar geri yüklendi. Ayrıntılar Geçmiş sekmesinde.")
            }
        }
        edit.putStringSet("active", activeNow).apply()
        if (activeNow != before) app.enforcer.syncAll()

        scheduleNext(context)
    }

    fun scheduleNext(context: Context) {
        val now = System.currentTimeMillis()
        val candidates = mutableListOf<Long>()
        RuleCache.all().mapNotNullTo(candidates) { r -> r.muteUntilEpochMs?.takeIf { it > now } }
        RuleCache.profiles().mapNotNullTo(candidates) { ProfileScheduleEvaluator.nextTransitionEpochMs(it, now) }
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(context, 1, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val next = candidates.minOrNull()
        if (next == null) { am.cancel(pi); return }
        val at = next + 1_000
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun ensurePeriodic(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("ng-safety",
            ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SafetyWorker>(15, TimeUnit.MINUTES).build())
    }

    fun tickAsync(context: Context) {
        val app = context.applicationContext as NotifyGuardApp
        app.scope.launch { tick(app) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as NotifyGuardApp
        app.scope.launch {
            try { ProfileScheduler.tick(app) } finally { pending.finish() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Uygulama nesnesi açılışta önbelleği doldurur; burada zamanlayıcıyı yeniden kur.
        ProfileScheduler.tickAsync(context)
        ProfileScheduler.ensurePeriodic(context)
    }
}

class SafetyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        ProfileScheduler.tick(applicationContext)
        return Result.success()
    }
}

package com.notifyguard.app

import android.app.Application
import android.content.pm.PackageManager
import com.notifyguard.app.data.Repository
import com.notifyguard.app.schedule.ProfileScheduler
import com.notifyguard.app.service.DigestNotifier
import com.notifyguard.app.shizuku.Enforcer
import com.notifyguard.app.shizuku.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class NotifyGuardApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var repo: Repository
        private set
    lateinit var enforcer: Enforcer
        private set
    private val labels = ConcurrentHashMap<String, String>()

    override fun onCreate() {
        super.onCreate()
        Tx.init(this)
        repo = Repository(this)
        // Grup değişiklikleri ana ekran widget'ına otomatik yansısın.
        repo.onGroupsChanged = { com.notifyguard.app.widget.GroupWidgetProvider.requestUpdate(this) }
        enforcer = Enforcer(this, repo)
        DigestNotifier.ensureChannel(this)
        scope.launch {
            repo.seedProfilesIfEmpty()
            repo.hydrateCache()
            repo.prune()
            ProfileScheduler.tick(this@NotifyGuardApp)
        }
        ProfileScheduler.ensurePeriodic(this)
        // Shizuku bağlandığında / yetki verildiğinde zincir-3 dahil tüm kuralları yeniden uygula.
        ShizukuBridge.init(this) {
            scope.launch {
                if (!com.notifyguard.app.service.RuleCache.hydrated) repo.hydrateCache()
                enforcer.autoGrantPermissions()
                enforcer.syncAll(forceNet = true)
            }
        }
    }

    fun labelOf(pkg: String): String = labels.getOrPut(pkg) {
        try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)).toString()
        } catch (_: Exception) { pkg }
    }
}

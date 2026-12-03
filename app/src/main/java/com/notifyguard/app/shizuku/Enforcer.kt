package com.notifyguard.app.shizuku

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import android.content.Context
import android.content.pm.PackageManager
import com.notifyguard.app.data.Repository
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.service.RuleCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Etkin kuralı (temel + profiller) sistemle eşitler: dondur/gizle, internet zinciri 3 ve kanal sesi.
 * Uygulanan durum SharedPreferences'ta tutulur; böylece yalnızca MappMrules'un yaptığı değişiklikler geri alınır.
 */
class Enforcer(private val context: Context, private val repo: Repository) {
    private val prefs = context.getSharedPreferences("enforcer", Context.MODE_PRIVATE)
    private val lock = Mutex()

    data class SyncReport(val freeze: OpResult? = null, val net: OpResult? = null, val alert: OpResult? = null) {
        val errors: List<String> get() = listOfNotNull(freeze, net, alert).filter { !it.ok }.map { it.message }
    }

    fun uidOf(pkg: String): Int = try {
        context.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_UNINSTALLED_PACKAGES).uid
    } catch (_: Exception) { -1 }

    private fun labelOf(pkg: String): String = runCatching {
        context.packageManager.getApplicationLabel(
            context.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)).toString()
    }.getOrDefault(pkg)

    private fun appliedFreeze(pkg: String) =
        runCatching { FreezeMode.valueOf(prefs.getString("frz:$pkg", "NONE")!!) }.getOrDefault(FreezeMode.NONE)
    private fun appliedAlert(pkg: String) =
        runCatching { AlertMode.valueOf(prefs.getString("alr:$pkg", "PASS_THROUGH")!!) }.getOrDefault(AlertMode.PASS_THROUGH)
    private fun appliedNet(pkg: String) = prefs.getBoolean("net:$pkg", false)

    suspend fun syncPackage(pkg: String, forceNet: Boolean = false): SyncReport = lock.withLock { syncLocked(pkg, forceNet) }

    private suspend fun syncLocked(pkg: String, forceNet: Boolean): SyncReport {
        val desired = RuleCache.effective(pkg).rule
        val ready = ShizukuBridge.isReady
        val uid = uidOf(pkg)
        var freezeRes: OpResult? = null
        var netRes: OpResult? = null
        var alertRes: OpResult? = null

        // 1) Dondur / Gizle
        val curFreeze = appliedFreeze(pkg)
        if (desired.freezeMode != curFreeze) {
            if (!ready) freezeRes = OpResult(false, Tx.t(R.string.need_shizuku_freeze))
            else {
                var ok = true
                when (curFreeze) {
                    FreezeMode.SUSPENDED -> ok = PackageController.unsuspendPkg(pkg).also { freezeRes = it }.ok
                    FreezeMode.HIDDEN -> ok = PackageController.unhidePkg(pkg).also { freezeRes = it }.ok
                    FreezeMode.NONE -> Unit
                }
                if (ok) {
                    when (desired.freezeMode) {
                        FreezeMode.SUSPENDED -> freezeRes = PackageController.suspendPkg(pkg)
                        FreezeMode.HIDDEN -> freezeRes = PackageController.hidePkg(pkg)
                        FreezeMode.NONE -> Unit
                    }
                    val now = if (freezeRes?.ok != false) desired.freezeMode else FreezeMode.NONE
                    prefs.edit().putString("frz:$pkg", now.name).apply()
                }
            }
        }

        // 2) İnternet (zincir 3 yeniden başlatmada silinir; forceNet ile yeniden uygulanır)
        val curNet = appliedNet(pkg)
        if (desired.internetBlocked && (forceNet || !curNet)) {
            netRes = if (!ready) OpResult(false, Tx.t(R.string.need_shizuku_net))
            else NetworkController.setBlocked(pkg, uid, true)
            if (netRes.ok) prefs.edit().putBoolean("net:$pkg", true).apply()
        } else if (!desired.internetBlocked && curNet) {
            netRes = if (!ready) OpResult(false, Tx.t(R.string.need_shizuku_net_remove))
            else NetworkController.setBlocked(pkg, uid, false)
            if (netRes.ok) prefs.edit().remove("net:$pkg").apply()
        }

        // 3) Bildirim şekli (kanal)
        val curAlert = appliedAlert(pkg)
        if (desired.alertMode != curAlert || (desired.alertMode != AlertMode.PASS_THROUGH && pkg !in RuleCache.channelControlled)) {
            if (!ready) {
                RuleCache.channelControlled.remove(pkg)
                if (desired.alertMode != AlertMode.PASS_THROUGH)
                    alertRes = OpResult(false, Tx.t(R.string.shizuku_not_ready_fallback))
            } else {
                if (curAlert != AlertMode.PASS_THROUGH && desired.alertMode != curAlert) {
                    alertRes = ShizukuChannelController.restore(pkg, uid, repo.db.backups())
                }
                if (desired.alertMode != AlertMode.PASS_THROUGH) {
                    alertRes = ShizukuChannelController.apply(pkg, uid, desired.alertMode, repo.db.backups())
                    if (alertRes.ok) RuleCache.channelControlled.add(pkg) else RuleCache.channelControlled.remove(pkg)
                    prefs.edit().putString("alr:$pkg", if (alertRes.ok) desired.alertMode.name else "PASS_THROUGH").apply()
                } else {
                    RuleCache.channelControlled.remove(pkg)
                    if (alertRes?.ok != false) prefs.edit().remove("alr:$pkg").apply()
                }
            }
        }
        return SyncReport(freezeRes, netRes, alertRes)
    }

    private fun appliedPackages(): Set<String> =
        prefs.all.keys.mapNotNull { it.substringAfter(':', "").ifEmpty { null } }.toSet()

    /** Tüm kuralları senkronize eder (açılış, Shizuku bağlanması, profil geçişi). */
    suspend fun syncAll(forceNet: Boolean = false): List<String> = lock.withLock {
        val pkgs = RuleCache.all().map { it.packageName }.toMutableSet()
        RuleCache.profiles().forEach { pkgs += it.packages }
        pkgs += appliedPackages()
        val errors = mutableListOf<String>()
        for (p in pkgs) {
            if (uidOf(p) == -1) { forget(p); continue } // kaldırılmış paket
            val r = syncLocked(p, forceNet)
            errors += r.errors.map { "${labelOf(p)}: $it" }
        }
        errors
    }

    /** Shizuku ile izinleri otomatik verir (Kullanım erişimi, bildirim dinleyici, POST_NOTIFICATIONS). */
    suspend fun autoGrantPermissions(): List<String> {
        if (!ShizukuBridge.isReady) return listOf(Tx.t(R.string.shizuku_not_ready))
        val me = context.packageName
        val out = mutableListOf<String>()
        val cmds = buildList {
            add("cmd appops set $me GET_USAGE_STATS allow")
            add("cmd notification allow_listener $me/${com.notifyguard.app.service.NotifyGuardListenerService::class.java.name}")
            if (android.os.Build.VERSION.SDK_INT >= 33) add("pm grant $me android.permission.POST_NOTIFICATIONS")
        }
        val names = listOf(Tx.t(R.string.perm_usage), Tx.t(R.string.perm_notif_access), Tx.t(R.string.perm_notif_post))
        cmds.forEachIndexed { i, c ->
            val r = ShizukuBridge.exec(c)
            if (!r.ok) {
                android.util.Log.w("NG-Enforcer", "grant failed: ${r.out.take(200)}")
                out += Tx.t(R.string.grant_failed_named, names.getOrElse(i) { Tx.t(R.string.a_permission) })
            }
        }
        return out
    }

    /** Uygulama kaldırıldığında MappMrules'un uyguladığı durum kayıtlarını siler. */
    fun forget(pkg: String) {
        prefs.edit().remove("frz:$pkg").remove("alr:$pkg").remove("net:$pkg").apply()
    }
}

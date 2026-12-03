package com.notifyguard.app.ui

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notifyguard.app.NotifyGuardApp
import com.notifyguard.app.data.local.MutedNotificationEntity
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.AppGroup
import com.notifyguard.app.logic.GroupLogic
import com.notifyguard.app.logic.Selection
import com.notifyguard.app.logic.UninstallCandidate
import com.notifyguard.app.logic.UninstallPlan
import com.notifyguard.app.logic.UninstallPlanner
import com.notifyguard.app.logic.AppRule
import com.notifyguard.app.logic.EffectiveRule
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.logic.Profile
import com.notifyguard.app.logic.RuleMerger
import com.notifyguard.app.logic.RuleSorter
import com.notifyguard.app.logic.TR
import com.notifyguard.app.schedule.ProfileScheduler
import com.notifyguard.app.service.DigestNotifier
import com.notifyguard.app.service.NotifyGuardListenerService
import com.notifyguard.app.service.RuleCache
import com.notifyguard.app.shizuku.NetworkController
import com.notifyguard.app.shizuku.PackageController
import com.notifyguard.app.shizuku.ShizukuBridge
import com.notifyguard.app.shizuku.ShizukuState
import com.notifyguard.app.stats.NetworkStatsHelper
import com.notifyguard.app.stats.Usage
import com.notifyguard.app.stats.UsageSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class AppItem(val pkg: String, val label: String, val uid: Int, val isSystem: Boolean, val launchable: Boolean, val enabled: Boolean)

enum class FilterTab(val label: String) {
    ALL("Tümü"), MUTED("Sessizde"), SNOOZED("Süreli Sessiz"), NET("İnternet Kesili"), HIDDEN("Gizli")
}

enum class Timeframe(val label: String) { WEEKLY("Haftalık"), MONTHLY("Aylık") }

data class Row(val app: AppItem, val rule: AppRule, val effective: EffectiveRule, val usage: Usage?, val mutedToday: Int)

data class AppsUi(
    val configured: List<Row> = emptyList(),
    val unconfigured: List<Row> = emptyList(),
    val totalUsage: Usage? = null,
    val loading: Boolean = true,
) { val count get() = configured.size + unconfigured.size }

data class Perms(val listener: Boolean = true, val postNotif: Boolean = true, val usage: Boolean = true) {
    val allOk get() = listener && postNotif && usage
}

sealed class UiEvent {
    data class Message(val text: String) : UiEvent()
    data object OpenShizuku : UiEvent()
    /** Shizuku yokken Android'in standart kaldırma ekranını aç. */
    data class LaunchUninstall(val pkg: String) : UiEvent()
}

data class UninstallProgress(val done: Int, val total: Int, val current: String)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NotifyGuardApp
    private val repo = app.repo

    val query = MutableStateFlow("")
    val filter = MutableStateFlow(FilterTab.ALL)
    val timeframe = MutableStateFlow(Timeframe.WEEKLY)
    val showSystem = MutableStateFlow(false)
    val perms = MutableStateFlow(Perms())
    val shizuku: StateFlow<ShizukuState> = ShizukuBridge.state
    private val apps = MutableStateFlow<List<AppItem>?>(null)
    val usage = MutableStateFlow(UsageSnapshot())
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events

    private val ticker = flow { while (true) { emit(System.currentTimeMillis()); delay(30_000) } }

    val rules = repo.rules.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val profiles = repo.profiles.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val history = repo.history.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val todayCounts = repo.db.history()
        .observeCountsSince(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Süzgeçten bağımsız tüm satırlar (grup klasörü ve widget/grup ekranları da bunu kullanır). */
    private data class Base(val rows: List<Row>, val total: Usage?, val now: Long, val loading: Boolean)

    private val base: StateFlow<Base> = combine(apps, rules, usage, timeframe,
        combine(todayCounts, ticker, profiles) { c, n, p -> Triple(c, n, p) }) { list, rules, snap, tf, extra ->
        val (counts, now, _) = extra
        if (list == null) return@combine Base(emptyList(), null, now, true)
        val countMap = counts.associate { it.packageName to it.cnt }
        val active = RuleCache.activeProfiles
        val usageMap = if (tf == Timeframe.WEEKLY) snap.weekly else snap.monthly
        val rows = list.map { a ->
            val r = rules[a.pkg] ?: AppRule(a.pkg)
            Row(a, r, RuleMerger.merge(a.pkg, r, active), if (snap.available) usageMap[a.uid] ?: Usage() else null, countMap[a.pkg] ?: 0)
        }
        val total = if (snap.available) (if (tf == Timeframe.WEEKLY) snap.weeklyTotal() else snap.monthlyTotal()) else null
        Base(rows, total, now, false)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Base(emptyList(), null, System.currentTimeMillis(), true))

    val rowsByPkg: StateFlow<Map<String, Row>> = base.map { b -> b.rows.associateBy { it.app.pkg } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val ui: StateFlow<AppsUi> = combine(base, query, filter, showSystem) { b, qRaw, f, sys ->
        if (b.loading) return@combine AppsUi(loading = true)
        val q = qRaw.trim().lowercase(TR)
        val now = b.now
        val rows = b.rows.asSequence()
            .filter { row -> sys || row.rule.hasActiveRule(now) || rules.value.containsKey(row.app.pkg) || !row.app.isSystem || row.app.launchable }
            .filter { row -> q.isEmpty() || row.app.label.lowercase(TR).contains(q) || row.app.pkg.lowercase(TR).contains(q) }
            .filter { row ->
                val r = row.rule
                when (f) {
                    FilterTab.ALL -> true
                    FilterTab.MUTED -> r.permanentMute
                    FilterTab.SNOOZED -> r.isSnoozed(now)
                    FilterTab.NET -> r.internetBlocked
                    FilterTab.HIDDEN -> r.freezeMode == FreezeMode.HIDDEN
                }
            }.toList()
        val sorted = RuleSorter.sort(rows, { it.app.label }, { it.rule }, now)
        AppsUi(sorted.configured, sorted.unconfigured, b.total, false)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppsUi())

    // ---------- v0.2: gruplar, çoklu seçim, kaldırma ----------

    val groups: StateFlow<List<AppGroup>> = repo.groups.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Ana listedeki çoklu seçim. */
    val selection = MutableStateFlow(Selection())
    /** Widget veya bildirimden gelen "şu grubu aç" isteği. */
    val openGroupId = MutableStateFlow<Long?>(null)
    val uninstallProgress = MutableStateFlow<UninstallProgress?>(null)

    init {
        refreshApps()
    }

    fun refreshApps() = viewModelScope.launch {
        val loaded = withContext(Dispatchers.IO) { loadApps() }
        apps.value = loaded
        refreshUsage()
    }

    fun refreshUsage() = viewModelScope.launch {
        usage.value = withContext(Dispatchers.IO) { NetworkStatsHelper.snapshot(app) }
    }

    private fun loadApps(): List<AppItem> {
        val pm = app.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchable = pm.queryIntentActivities(launcher, PackageManager.MATCH_DISABLED_COMPONENTS)
            .map { it.activityInfo.packageName }.toSet()
        return pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
            .filter { it.packageName != app.packageName }
            .map { ai ->
                val system = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0 && ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0
                AppItem(ai.packageName, pm.getApplicationLabel(ai).toString(), ai.uid, system, ai.packageName in launchable, ai.enabled)
            }
    }

    fun refreshPerms() {
        perms.value = Perms(
            listener = NotifyGuardListenerService.isEnabled(app),
            postNotif = DigestNotifier.canPost(app),
            usage = NetworkStatsHelper.hasUsageAccess(app),
        )
        ShizukuBridge.refresh()
    }

    private fun msg(t: String) { _events.tryEmit(UiEvent.Message(t)) }

    private fun requireShizuku(what: String): Boolean {
        if (ShizukuBridge.isReady) return true
        msg("$what için Shizuku gerekli")
        _events.tryEmit(UiEvent.OpenShizuku)
        return false
    }

    fun togglePermanent(pkg: String) = viewModelScope.launch {
        val (_, n) = repo.updateRule(pkg) { it.copy(permanentMute = !it.permanentMute) }
        msg(if (n.permanentMute) "Kalıcı olarak susturuldu" else "Kalıcı susturma kaldırıldı")
    }

    fun snooze(pkg: String, durationMs: Long) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        repo.updateRule(pkg) { it.copy(muteUntilEpochMs = now + durationMs, snoozeStartedAtMs = it.snoozeStartedAtMs?.takeIf { _ -> it.isSnoozed(now) } ?: now) }
        ProfileScheduler.scheduleNext(app)
        msg("Süreli sessiz: ${formatRemaining(durationMs)}")
    }

    fun clearSnooze(pkg: String) = viewModelScope.launch {
        repo.updateRule(pkg) { it.copy(muteUntilEpochMs = null, snoozeStartedAtMs = null) }
        ProfileScheduler.scheduleNext(app)
        msg("Süreli sessiz kaldırıldı")
    }

    fun setAlert(pkg: String, mode: AlertMode) = viewModelScope.launch {
        repo.updateRule(pkg) { it.copy(alertMode = mode) }
        val r = app.enforcer.syncPackage(pkg)
        val a = r.alert
        msg(when {
            a == null -> if (mode == AlertMode.PASS_THROUGH) "Sistem varsayılanına dönüldü" else "Bildirim şekli ayarlandı"
            a.ok -> a.message
            else -> if (mode == AlertMode.PASS_THROUGH) a.message else "Bildirim şekli ayarlandı. ${a.message}"
        })
    }

    fun setFreeze(pkg: String, mode: FreezeMode) = viewModelScope.launch {
        if (!requireShizuku("Dondur / Gizle")) return@launch
        val (old, _) = repo.updateRule(pkg) { it.copy(freezeMode = mode) }
        val r = app.enforcer.syncPackage(pkg)
        val f = r.freeze
        if (f != null && !f.ok) { repo.putRule(old); msg(f.message) }
        else msg(when (mode) { FreezeMode.SUSPENDED -> "Donduruldu"; FreezeMode.HIDDEN -> "Gizlendi"; FreezeMode.NONE -> "Normal hale getirildi" })
        refreshApps()
    }

    fun toggleInternet(pkg: String, uid: Int) = viewModelScope.launch {
        val current = rules.value[pkg]?.internetBlocked == true
        if (!current && !NetworkController.supported) { msg("İnternet kesme Android 13 ve üzeri sürümlerde kullanılabilir"); return@launch }
        if (!current && uid % 100_000 < 10_000) { msg("Sistem uygulamalarında internet kesilemez"); return@launch }
        if (!requireShizuku("İnternet kesme")) return@launch
        val (old, n) = repo.updateRule(pkg) { it.copy(internetBlocked = !current) }
        val net = app.enforcer.syncPackage(pkg).net
        if (net != null && !net.ok) { repo.putRule(old); msg(net.message) }
        else msg(if (n.internetBlocked) "İnternet kesildi (Wi-Fi + mobil)" else "İnternet açıldı")
    }

    fun addKeyword(pkg: String, white: Boolean, word: String) = viewModelScope.launch {
        val w = word.trim()
        if (w.isEmpty()) return@launch
        repo.updateRule(pkg) {
            if (white) it.copy(keywordWhitelist = (it.keywordWhitelist + w).distinct())
            else it.copy(keywordBlacklist = (it.keywordBlacklist + w).distinct())
        }
    }

    fun removeKeyword(pkg: String, white: Boolean, word: String) = viewModelScope.launch {
        repo.updateRule(pkg) {
            if (white) it.copy(keywordWhitelist = it.keywordWhitelist - word) else it.copy(keywordBlacklist = it.keywordBlacklist - word)
        }
    }

    fun requestShizuku() {
        if (!ShizukuBridge.requestPermission()) msg("Shizuku çalışmıyor veya izin reddedildi; Shizuku uygulamasını açın")
    }

    fun syncNow() = viewModelScope.launch {
        if (!requireShizuku("Senkronizasyon")) return@launch
        val grantErr = app.enforcer.autoGrantPermissions()
        val errs = app.enforcer.syncAll(forceNet = true)
        refreshPerms(); refreshUsage()
        msg(if (errs.isEmpty() && grantErr.isEmpty()) "Kurallar senkronize edildi" else "Senkronize edildi, ${errs.size + grantErr.size} uyarı: ${(grantErr + errs).first()}")
    }

    fun grantUsageViaShizuku() = viewModelScope.launch {
        if (!requireShizuku("Kullanım erişimi")) return@launch
        val e = app.enforcer.autoGrantPermissions()
        refreshPerms(); refreshUsage()
        msg(if (e.isEmpty()) "İzinler Shizuku ile verildi" else e.first())
    }

    // ---------- Çoklu seçim ----------
    fun startSelection(first: String? = null) { selection.value = selection.value.start(first) }
    fun toggleSelected(pkg: String) { selection.value = selection.value.toggle(pkg) }
    fun toggleSelectAll(visible: List<String>) { selection.value = selection.value.toggleAll(visible) }
    fun exitSelection() { selection.value = Selection() }

    // ---------- Uygulama açma ----------
    fun launchApp(pkg: String) {
        val pm = app.packageManager
        val i = pm.getLaunchIntentForPackage(pkg)
        if (i == null) {
            val hidden = rules.value[pkg]?.freezeMode == FreezeMode.HIDDEN || rowsByPkg.value[pkg]?.app?.enabled == false
            msg(if (hidden) "Bu uygulama gizli; açmak için önce normal hale getirin" else "Bu uygulamanın açılabilecek bir ekranı yok")
            return
        }
        runCatching { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { msg("Uygulama açılamadı") }
    }

    fun openAppInfo(pkg: String) {
        runCatching {
            app.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { msg("Uygulama ayarları açılamadı") }
    }

    // ---------- Gruplar ----------
    fun validateGroupName(name: String, editingId: Long? = null) = GroupLogic.validateName(name, groups.value, editingId)

    fun createGroup(name: String, members: Collection<String> = emptyList(), onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        when (val c = validateGroupName(name)) {
            is GroupLogic.NameCheck.Error -> msg(c.message)
            is GroupLogic.NameCheck.Ok -> {
                val id = repo.createGroup(c.name, members.toList())
                msg(if (members.isEmpty()) "\"${c.name}\" grubu oluşturuldu" else "\"${c.name}\" grubu ${members.size} uygulamayla oluşturuldu")
                onCreated(id)
            }
        }
    }

    fun renameGroup(id: Long, name: String) = viewModelScope.launch {
        when (val c = validateGroupName(name, id)) {
            is GroupLogic.NameCheck.Error -> msg(c.message)
            is GroupLogic.NameCheck.Ok -> { repo.renameGroup(id, c.name); msg("Grup adı güncellendi") }
        }
    }

    fun deleteGroup(id: Long) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        repo.deleteGroup(id)
        if (openGroupId.value == id) openGroupId.value = null
        msg("\"${g.name}\" grubu silindi (uygulamalar ve kuralları olduğu gibi kaldı)")
    }

    fun addToGroup(id: Long, pkgs: Collection<String>) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        val added = pkgs.filter { it !in g.members }
        repo.addToGroup(id, added)
        msg(if (added.isEmpty()) "Seçilen uygulamalar zaten \"${g.name}\" grubunda" else "${added.size} uygulama \"${g.name}\" grubuna eklendi")
    }

    fun removeFromGroup(id: Long, pkgs: Collection<String>) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        repo.removeFromGroup(id, pkgs)
        msg("${pkgs.size} uygulama \"${g.name}\" grubundan çıkarıldı")
    }

    fun toggleMembership(id: Long, pkg: String) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        if (pkg in g.members) { repo.removeFromGroup(id, listOf(pkg)); msg("\"${g.name}\" grubundan çıkarıldı") }
        else { repo.addToGroup(id, listOf(pkg)); msg("\"${g.name}\" grubuna eklendi") }
    }

    fun setGroupMembers(id: Long, pkgs: Collection<String>) = viewModelScope.launch {
        repo.setGroupMembers(id, pkgs)
        msg("Grup güncellendi: ${pkgs.size} uygulama")
    }

    /** Cihazda hâlâ yüklü olan grup üyeleri. */
    fun installedMembers(g: AppGroup): List<String> {
        val m = rowsByPkg.value
        return if (m.isEmpty()) g.members else g.members.filter { it in m }
    }

    fun groupState(g: AppGroup) = GroupLogic.ruleState(installedMembers(g), rules.value, System.currentTimeMillis())

    fun toggleGroupMute(id: Long) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        val members = installedMembers(g)
        if (members.isEmpty()) { msg("Grupta uygulama yok"); return@launch }
        val target = !groupState(g).allMuted
        members.forEach { pkg -> repo.updateRule(pkg) { it.copy(permanentMute = target) } }
        msg(if (target) "${g.name}: ${members.size} uygulama susturuldu" else "${g.name}: susturma kaldırıldı")
    }

    fun toggleGroupInternet(id: Long) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        val members = installedMembers(g)
        if (members.isEmpty()) { msg("Grupta uygulama yok"); return@launch }
        val target = !groupState(g).allNetBlocked
        if (target && !NetworkController.supported) { msg("İnternet kesme Android 13 ve üzeri sürümlerde kullanılabilir"); return@launch }
        if (!requireShizuku("İnternet kesme")) return@launch
        val rowMap = rowsByPkg.value
        val (eligible, system) = members.partition { (rowMap[it]?.app?.uid ?: app.enforcer.uidOf(it)) % 100_000 >= 10_000 }
        val targets = if (target) eligible.filter { rules.value[it]?.internetBlocked != true } else members.filter { rules.value[it]?.internetBlocked == true }
        var ok = 0; var fail = 0
        for (pkg in targets) {
            val (old, _) = repo.updateRule(pkg) { it.copy(internetBlocked = target) }
            val net = app.enforcer.syncPackage(pkg).net
            if (net != null && !net.ok) { repo.putRule(old); fail++ } else ok++
        }
        val skipped = if (target) system.size else 0
        msg(buildString {
            append(if (target) "${g.name}: $ok uygulamanın interneti kesildi" else "${g.name}: $ok uygulamanın interneti açıldı")
            if (fail > 0) append(", $fail uygulamada yapılamadı")
            if (skipped > 0) append(", $skipped sistem uygulaması atlandı")
        })
    }

    fun toggleGroupFreeze(id: Long) = viewModelScope.launch {
        val g = groups.value.firstOrNull { it.id == id } ?: return@launch
        val members = installedMembers(g)
        if (members.isEmpty()) { msg("Grupta uygulama yok"); return@launch }
        if (!requireShizuku("Dondurma")) return@launch
        val freeze = !groupState(g).allFrozen
        val protectedSet = UninstallPlanner.protectedPackages(app.packageName)
        val targets = if (freeze) members.filter { it !in protectedSet && (rules.value[it]?.freezeMode ?: FreezeMode.NONE) == FreezeMode.NONE }
        else members.filter { (rules.value[it]?.freezeMode ?: FreezeMode.NONE) != FreezeMode.NONE }
        var ok = 0; var fail = 0
        for (pkg in targets) {
            val mode = if (freeze) FreezeMode.SUSPENDED else FreezeMode.NONE
            val (old, _) = repo.updateRule(pkg) { it.copy(freezeMode = mode) }
            val f = app.enforcer.syncPackage(pkg).freeze
            if (f != null && !f.ok) { repo.putRule(old); fail++ } else ok++
        }
        msg(buildString {
            append(if (freeze) "${g.name}: $ok uygulama donduruldu" else "${g.name}: $ok uygulama normal hale getirildi")
            if (fail > 0) append(", $fail uygulamada yapılamadı")
        })
        refreshApps()
    }

    // ---------- Kaldırma ----------
    private val systemQueue = ArrayDeque<UninstallCandidate>()
    private var currentSystem: UninstallCandidate? = null
    private val sysRemoved = mutableListOf<String>()
    private val sysKept = mutableListOf<String>()
    private var sysSkipped = 0

    fun planUninstall(pkgs: Collection<String>): UninstallPlan {
        val map = rowsByPkg.value
        val c = pkgs.mapNotNull { map[it]?.app }.map { UninstallCandidate(it.pkg, it.label, it.isSystem) }
        return UninstallPlanner.plan(c, ShizukuBridge.isReady, app.packageName)
    }

    fun executeUninstall(plan: UninstallPlan) = viewModelScope.launch {
        exitSelection()
        var dialogQueue = plan.systemDialog
        if (plan.silent.isNotEmpty()) {
            if (!ShizukuBridge.isReady) {
                dialogQueue = plan.silent + plan.systemDialog // Shizuku bu arada kapandıysa sistem ekranına düş
            } else {
                val removed = mutableListOf<String>(); val failed = mutableListOf<String>()
                plan.silent.forEachIndexed { i, c ->
                    uninstallProgress.value = UninstallProgress(i, plan.silent.size, c.label)
                    val r = PackageController.uninstall(c.pkg)
                    if (r.ok) {
                        removed += c.label
                        app.enforcer.forget(c.pkg)
                        repo.onPackageRemoved(c.pkg)
                    } else failed += c.label
                }
                uninstallProgress.value = null
                msg(UninstallPlanner.summary(removed, failed, plan.skipped.size))
                refreshApps()
            }
        }
        if (dialogQueue.isNotEmpty()) {
            systemQueue.clear(); sysRemoved.clear(); sysKept.clear()
            sysSkipped = if (plan.silent.isEmpty() || dialogQueue.size > plan.systemDialog.size) plan.skipped.size else 0
            systemQueue.addAll(dialogQueue)
            launchNextSystem()
        } else if (plan.silent.isEmpty()) {
            msg(UninstallPlanner.summary(emptyList(), emptyList(), plan.skipped.size))
        }
    }

    private fun launchNextSystem() {
        val c = systemQueue.removeFirstOrNull()
        currentSystem = c
        if (c == null) {
            if (sysRemoved.isNotEmpty() || sysKept.isNotEmpty()) msg(buildString {
                append("${sysRemoved.size} uygulama kaldırıldı")
                if (sysKept.isNotEmpty()) append(", ${sysKept.size} uygulama yerinde bırakıldı")
                if (sysSkipped > 0) append(", $sysSkipped atlandı")
            })
            refreshApps()
            return
        }
        _events.tryEmit(UiEvent.LaunchUninstall(c.pkg))
    }

    private fun isInstalled(pkg: String) = try {
        app.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS); true
    } catch (_: Exception) { false }

    /** Sistem kaldırma ekranı kapandığında çağrılır; sıradaki uygulamaya geçer. */
    fun onSystemUninstallClosed() = viewModelScope.launch {
        val c = currentSystem ?: return@launch
        delay(300) // paket yöneticisinin güncellenmesi için kısa bekleme
        if (!withContext(Dispatchers.IO) { isInstalled(c.pkg) }) {
            sysRemoved += c.label
            app.enforcer.forget(c.pkg)
            repo.onPackageRemoved(c.pkg)
        } else sysKept += c.label
        launchNextSystem()
    }

    // Profiller
    fun saveProfile(p: Profile) = viewModelScope.launch {
        repo.saveProfile(p)
        ProfileScheduler.tick(app)
    }

    fun deleteProfile(id: Long) = viewModelScope.launch {
        repo.deleteProfile(id)
        ProfileScheduler.tick(app)
    }

    fun clearHistory() = viewModelScope.launch { repo.clearHistory(); msg("Geçmiş temizlendi") }

    fun labelOf(pkg: String) = app.labelOf(pkg)
    fun allApps(): List<AppItem> = apps.value.orEmpty()
    fun historyFor(pkg: String): List<MutedNotificationEntity> = history.value.filter { it.packageName == pkg }

    companion object {
        fun formatRemaining(ms: Long): String {
            val totalMin = (ms / 60_000).coerceAtLeast(1)
            val d = totalMin / (24 * 60); val h = (totalMin % (24 * 60)) / 60; val m = totalMin % 60
            return buildList {
                if (d > 0) add("$d gün"); if (h > 0) add("$h sa"); if (d == 0L && m > 0) add("$m dk")
            }.joinToString(" ")
        }
    }
}

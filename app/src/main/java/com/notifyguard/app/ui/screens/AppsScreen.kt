package com.notifyguard.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.logic.TR
import com.notifyguard.app.shizuku.ShizukuState
import com.notifyguard.app.stats.NetworkStatsHelper.format
import com.notifyguard.app.ui.FilterTab
import com.notifyguard.app.ui.MainViewModel
import com.notifyguard.app.ui.Row as AppRow
import com.notifyguard.app.ui.Timeframe
import com.notifyguard.app.ui.components.AppIcon
import com.notifyguard.app.ui.components.BarButton
import com.notifyguard.app.ui.components.SelectBox
import com.notifyguard.app.ui.components.ButtonGap
import com.notifyguard.app.ui.components.LegendIcon
import com.notifyguard.app.ui.components.NgCard
import com.notifyguard.app.ui.components.NgChip
import com.notifyguard.app.ui.components.RuleIconButton
import com.notifyguard.app.ui.components.SectionDivider
import com.notifyguard.app.ui.components.StatusPill
import com.notifyguard.app.ui.theme.Ng

private const val LIST_PAD = 12
private const val CARD_PAD = 10

fun alertIcon(m: AlertMode): ImageVector = when (m) {
    AlertMode.VIBRATE -> Icons.Outlined.Vibration
    AlertMode.SILENT -> Icons.Outlined.VolumeOff
    else -> Icons.Outlined.VolumeUp
}

fun shizukuColor(s: ShizukuState) = when (s) {
    ShizukuState.READY -> Ng.Ok
    ShizukuState.WAITING_PERMISSION -> Ng.Warn
    else -> Ng.Danger
}

enum class SheetKind { SNOOZE, ALERT, FREEZE, DETAIL, FILTER }

@Composable
fun AppsScreen(vm: MainViewModel, onOpenShizuku: () -> Unit, onRequestPostNotif: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val tf by vm.timeframe.collectAsStateWithLifecycle()
    val perms by vm.perms.collectAsStateWithLifecycle()
    val shizuku by vm.shizuku.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<SheetKind?>(null) }
    var sheetPkg by rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val allRows = ui.configured + ui.unconfigured
    val selected = allRows.firstOrNull { it.app.pkg == sheetPkg }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val visiblePkgs = allRows.map { it.app.pkg }
    var confirmUninstall by remember { mutableStateOf(false) }
    var pickGroup by remember { mutableStateOf(false) }
    // Kaldırılan / süzgeçle gizlenen paketler seçimde kalmasın.
    LaunchedEffect(visiblePkgs) { if (selection.active) vm.selection.value = selection.retain(visiblePkgs) }
    BackHandler(enabled = selection.active) { vm.exitSelection() }

    fun open(kind: SheetKind, pkg: String?) { sheetPkg = pkg; sheet = kind }

    Column(Modifier.fillMaxSize()) {
        // Üst yüzey
        Column(Modifier.fillMaxWidth().background(Ng.Top).statusBarsPadding()) {
            if (selection.active) {
                SelectionBar(
                count = selection.count,
                allSelected = selection.allSelected(visiblePkgs),
                onClose = vm::exitSelection,
                onToggleAll = { vm.toggleSelectAll(visiblePkgs) },
                onAddToGroup = { pickGroup = true },
                onRemove = { confirmUninstall = true },
                )
            } else Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = Ng.Secondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Uygulama adı ile ara", color = Ng.Muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicTextField(query, { vm.query.value = it }, singleLine = true, cursorBrush = SolidColor(Ng.ActiveIcon),
                        textStyle = TextStyle(color = Ng.Text, fontSize = 15.sp), modifier = Modifier.fillMaxWidth())
                }
                if (query.isNotEmpty()) IconButton({ vm.query.value = "" }) { Icon(Icons.Outlined.Close, "Temizle", tint = Ng.Secondary) }
                IconButton({ vm.startSelection() }) { Icon(Icons.Outlined.Checklist, "Çoklu seçim", tint = Ng.Text) }
                IconButton({ vm.refreshApps() }) { Icon(Icons.Outlined.Refresh, "Yenile", tint = Ng.Text) }
                IconButton({ open(SheetKind.FILTER, null) }) { Icon(Icons.Outlined.FilterList, "Süzgeç / sıralama", tint = Ng.Text) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Ng.Border)
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(FilterTab.entries) { f ->
                    NgChip(f.label, f == filter, { vm.filter.value = f }, leading = if (f == filter) Icons.Outlined.Check else null)
                }
            }
            // Özet + Shizuku rozeti
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = (LIST_PAD + CARD_PAD + 1).dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${ui.count} uygulama gösteriliyor", fontSize = 12.sp, color = Ng.Secondary)
                    Text(ui.totalUsage?.let { "Wi-Fi: ${format(it.wifi)} • Mobil: ${format(it.mobile)}" }
                        ?: "Veri kullanımı için izin gerekli", fontSize = 11.sp, color = Ng.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                StatusPill("Shizuku: ${if (shizuku == ShizukuState.READY) "Hazır" else shizuku.label}", shizukuColor(shizuku), onOpenShizuku)
            }
            // Zaman aralığı + 5'li gösterge (satır düğmeleriyle aynı ızgara)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = (LIST_PAD + CARD_PAD + 1).dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Timeframe.entries.forEach { t ->
                        Text(t.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = if (t == tf) Ng.Text else Ng.Muted,
                            modifier = Modifier.padding(end = 4.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (t == tf) Ng.Accent else Ng.Card)
                                .border(1.dp, if (t == tf) Ng.Accent else Ng.Border, RoundedCornerShape(8.dp))
                                .clickable { vm.timeframe.value = t }.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGap)) {
                    LegendIcon(Icons.Outlined.NotificationsOff, "Kalıcı sustur")
                    LegendIcon(Icons.Outlined.Schedule, "Süreli sessiz")
                    LegendIcon(Icons.Outlined.VolumeUp, "Bildirim şekli")
                    LegendIcon(Icons.Outlined.AcUnit, "Dondur / gizle")
                    LegendIcon(Icons.Outlined.WifiOff, "İnternet kes")
                }
            }
        }

        val listState = rememberLazyListState()
        val configuredKeys = ui.configured.map { it.app.pkg }
        // Yeni kural konan uygulama üste taşınınca görünür kalsın.
        LaunchedEffect(configuredKeys) { if (listState.firstVisibleItemIndex < 4) listState.animateScrollToItem(0) }
        LazyColumn(state = listState, contentPadding = PaddingValues(LIST_PAD.dp), verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (!perms.listener) item("b1") {
                Banner("Bildirim erişimi kapalı", "Susturma, filtre ve geçmiş için MappMrules'a bildirim erişimi verin.", "İzin ver") {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            if (!perms.postNotif) item("b2") {
                Banner("Bildirim izni yok", "Toplu özet bildirimleri için Android 13+ bildirim izni gerekir.", "İzin ver", onRequestPostNotif)
            }
            if (!perms.usage) item("b3") {
                Banner("Veri kullanımı izni yok", "Wi-Fi / mobil veri tüketimini göstermek için Kullanım erişimi gerekir.",
                    if (shizuku == ShizukuState.READY) "Shizuku ile ver" else "Ayarları aç") {
                    if (shizuku == ShizukuState.READY) vm.grantUsageViaShizuku()
                    else ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            if (ui.loading) item("loading") {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Ng.ActiveIcon) }
            }
            val card: @Composable (AppRow) -> Unit = { row ->
                val pkg = row.app.pkg
                AppRowCard(row, vm, ::open, selecting = selection.active, selected = pkg in selection.selected,
                    onClick = { if (selection.active) vm.toggleSelected(pkg) else open(SheetKind.DETAIL, pkg) },
                    onLongClick = { if (selection.active) vm.toggleSelected(pkg) else vm.startSelection(pkg) })
            }
            items(ui.configured, key = { "c" + it.app.pkg }) { row -> card(row) }
            if (ui.configured.isNotEmpty() && ui.unconfigured.isNotEmpty()) item("div") { SectionDivider("Sistem ayarı") }
            items(ui.unconfigured, key = { "u" + it.app.pkg }) { row -> card(row) }
            if (!ui.loading && ui.count == 0) item("empty") {
                Text("Eşleşen uygulama yok", color = Ng.Muted, modifier = Modifier.fillMaxWidth().padding(32.dp), fontSize = 13.sp)
            }
        }
        if (selection.active) SelectionNote(shizuku == ShizukuState.READY)
    }

    if (confirmUninstall) UninstallConfirmDialog(vm, selection.selected, onDismiss = { confirmUninstall = false }, onStarted = { confirmUninstall = false })
    if (pickGroup) GroupPickerSheet(vm, selection.count, onDismiss = { pickGroup = false },
        onPick = { id -> vm.addToGroup(id, selection.selected); pickGroup = false; vm.exitSelection() },
        onCreate = { name -> vm.createGroup(name, selection.selected); pickGroup = false; vm.exitSelection() })

    if (sheet == SheetKind.FILTER) FilterSheet(vm, shizuku, perms, { sheet = null }, onOpenShizuku = { sheet = null; onOpenShizuku() }, onRequestPostNotif)
    else RuleSheetHost(vm, sheet, selected, shizuku, usage, onClose = { sheet = null }, onOpenShizuku = onOpenShizuku)
}

/** Satırdaki 5 ikonun ve detayın alt sayfaları (ana liste ve grup klasörü ortak kullanır). */
@Composable
fun RuleSheetHost(vm: MainViewModel, sheet: SheetKind?, selected: AppRow?, shizuku: ShizukuState, usage: com.notifyguard.app.stats.UsageSnapshot,
                  onClose: () -> Unit, onOpenShizuku: () -> Unit) {
    if (selected == null) return
    val label = selected.app.label
    when (sheet) {
        SheetKind.SNOOZE -> SnoozeSheet(label, selected.rule, onClose,
            onPick = { vm.snooze(selected.app.pkg, it); onClose() }, onClear = { vm.clearSnooze(selected.app.pkg); onClose() })
        SheetKind.ALERT -> AlertModeSheet(label, selected.rule.alertMode, shizuku == ShizukuState.READY, onClose) {
            vm.setAlert(selected.app.pkg, it); onClose()
        }
        SheetKind.FREEZE -> FreezeSheet(label, selected.rule.freezeMode, shizuku == ShizukuState.READY, onClose,
            onOpenShizuku = { onClose(); onOpenShizuku() }) { vm.setFreeze(selected.app.pkg, it); onClose() }
        SheetKind.DETAIL -> AppDetailSheet(selected, vm, usage, onClose)
        else -> Unit
    }
}

/** Çoklu seçim üst çubuğu: X · N uygulama seçildi · Tümünü Seç · Gruba Ekle · Kaldır (N). */
@Composable
fun SelectionBar(count: Int, allSelected: Boolean, onClose: () -> Unit, onToggleAll: () -> Unit, onAddToGroup: () -> Unit,
                 onRemove: () -> Unit, removeLabel: String = "Kaldır", extra: (@Composable () -> Unit)? = null, countSuffix: String = "uygulama seçildi") {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClose) { Icon(Icons.Outlined.Close, "Seçimden çık", tint = Ng.Text) }
        Text("$count $countSuffix", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BarButton(if (allSelected) "Seçimi Temizle" else "Tümünü Seç", onToggleAll)
            extra?.invoke()
            BarButton("Gruba Ekle", onAddToGroup, enabled = count > 0)
            BarButton("$removeLabel ($count)", onRemove, danger = true, enabled = count > 0, leading = Icons.Outlined.DeleteOutline)
        }
    }
}

@Composable
fun SelectionNote(shizukuReady: Boolean) {
    Row(Modifier.fillMaxWidth().background(Ng.Top).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ng.Card).border(1.dp, Ng.Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = Ng.ActiveIcon)
            Spacer(Modifier.width(8.dp))
            Text("Shizuku ile tek onay sonrası uygulamalar arka arkaya kaldırılır." +
                if (shizukuReady) "" else " Shizuku hazır değilse Android'in kaldırma ekranı sırayla açılır.",
                fontSize = 11.sp, color = Ng.Secondary)
        }
    }
}

@Composable
private fun Banner(title: String, text: String, action: String, onAction: () -> Unit) {
    NgCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Ng.Warn, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text)
                Text(text, fontSize = 11.sp, color = Ng.Secondary)
            }
            TextButton(onAction) { Text(action, color = Ng.ActiveIcon, fontSize = 13.sp) }
        }
    }
}

fun statusLine(row: AppRow, now: Long): Pair<String, Boolean> {
    val r = row.rule
    val parts = mutableListOf<String>()
    var warn = false
    if (r.permanentMute) parts += "Kalıcı sessiz"
    if (r.isSnoozed(now)) { parts += "${MainViewModel.formatRemaining(r.muteUntilEpochMs!! - now)} kaldı"; warn = parts.size == 1 }
    when (r.alertMode) {
        AlertMode.SOUND -> parts += "Sesli"
        AlertMode.VIBRATE -> parts += "Sadece titreşim"
        AlertMode.SILENT -> parts += "Sessiz"
        else -> Unit
    }
    when (r.freezeMode) {
        FreezeMode.SUSPENDED -> parts += "Donduruldu"
        FreezeMode.HIDDEN -> parts += "Gizli"
        else -> Unit
    }
    if (r.internetBlocked) parts += "İnternet kesili"
    val kw = r.keywordWhitelist.size + r.keywordBlacklist.size
    if (kw > 0) parts += "Filtre: $kw"
    row.effective.profileMuteSource?.let { parts += "Profil: $it" }
    return (if (parts.isEmpty()) "Normal (Sistem)" else parts.joinToString(" • ")) to warn
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRowCard(row: AppRow, vm: MainViewModel, open: (SheetKind, String?) -> Unit,
               selecting: Boolean = false, selected: Boolean = false,
               onClick: () -> Unit = { open(SheetKind.DETAIL, row.app.pkg) }, onLongClick: (() -> Unit)? = null) {
    val r = row.rule
    val now = System.currentTimeMillis()
    val (status, warn) = statusLine(row, now)
    val active = r.hasActiveRule(now) || row.effective.profileMuteSource != null
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(if (selected) Ng.ActiveFill else Ng.Card)
        .border(1.dp, if (selected) Ng.ActiveBorder else Ng.Border, shape).padding(CARD_PAD.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
                verticalAlignment = Alignment.CenterVertically) {
                if (selecting) { SelectBox(selected); Spacer(Modifier.width(8.dp)) }
                AppIcon(row.app.pkg)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(row.app.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(status, fontSize = 12.sp, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = when { warn -> Ng.Warn; active -> Ng.ActiveIcon; else -> Ng.Secondary })
                    val u = row.usage
                    val usageText = if (u != null) "Wi-Fi: ${format(u.wifi)} • Mobil: ${format(u.mobile)}" else "Veri: izin gerekli"
                    Text(usageText + if (row.mutedToday > 0) " • ${row.mutedToday} susturuldu" else "",
                        fontSize = 11.sp, color = Ng.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGap)) {
                RuleIconButton(Icons.Outlined.NotificationsOff, "Kalıcı sustur", r.permanentMute, { vm.togglePermanent(row.app.pkg) })
                RuleIconButton(Icons.Outlined.Schedule, "Süreli sessiz", r.isSnoozed(now), { open(SheetKind.SNOOZE, row.app.pkg) })
                RuleIconButton(alertIcon(r.alertMode), "Bildirim şekli", r.alertMode != AlertMode.PASS_THROUGH, { open(SheetKind.ALERT, row.app.pkg) })
                RuleIconButton(if (r.freezeMode == FreezeMode.HIDDEN) Icons.Outlined.VisibilityOff else Icons.Outlined.AcUnit,
                    "Dondur / gizle", r.freezeMode != FreezeMode.NONE, { open(SheetKind.FREEZE, row.app.pkg) })
                RuleIconButton(Icons.Outlined.WifiOff, "İnternet kes", r.internetBlocked, { vm.toggleInternet(row.app.pkg, row.app.uid) })
            }
        }
    }
}

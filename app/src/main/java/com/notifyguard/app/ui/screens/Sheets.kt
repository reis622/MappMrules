package com.notifyguard.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.AppRule
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.logic.GroupLogic
import com.notifyguard.app.logic.UninstallPlanner
import com.notifyguard.app.shizuku.NetworkController
import com.notifyguard.app.shizuku.ShizukuBridge
import com.notifyguard.app.shizuku.ShizukuState
import com.notifyguard.app.stats.NetworkStatsHelper.format
import com.notifyguard.app.stats.Usage
import com.notifyguard.app.stats.UsageSnapshot
import com.notifyguard.app.ui.MainViewModel
import com.notifyguard.app.ui.Perms
import com.notifyguard.app.ui.UninstallProgress
import com.notifyguard.app.ui.components.AppIcon
import com.notifyguard.app.ui.components.DangerWideButton
import com.notifyguard.app.ui.components.IconStrip
import com.notifyguard.app.ui.components.NgChip
import com.notifyguard.app.ui.components.SectionLabel
import com.notifyguard.app.ui.components.SelectBox
import com.notifyguard.app.ui.Row as AppRow
import com.notifyguard.app.ui.components.NoteBox
import com.notifyguard.app.ui.components.OptionRow
import com.notifyguard.app.ui.components.SheetHeader
import com.notifyguard.app.ui.components.StatusPill
import com.notifyguard.app.ui.theme.Ng

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NgSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ng.Sheet, scrimColor = Ng.Bg.copy(alpha = 0.6f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(36.dp, 4.dp).clip(CircleShape).background(Ng.Border)) }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) { content() }
    }
}

private const val MIN = 60_000L
private const val HOUR = 60 * MIN
private const val DAY = 24 * HOUR

@Composable
fun SnoozeSheet(app: String, rule: AppRule, onDismiss: () -> Unit, onPick: (Long) -> Unit, onClear: () -> Unit) {
    val now = System.currentTimeMillis()
    val presets = listOf("15 dakika" to 15 * MIN, "1 saat" to HOUR, "4 saat" to 4 * HOUR, "8 saat" to 8 * HOUR, "1 hafta (7 gün)" to 7 * DAY)
    var days by remember { mutableIntStateOf(1) }
    var hours by remember { mutableIntStateOf(0) }
    var customSelected by remember { mutableStateOf(false) }
    NgSheet(onDismiss) {
        SheetHeader(app, "Süreli Sessize Al", "Bu sürenin sonunda bildirimler otomatik olarak yeniden gelir ve toplu özet gösterilir.")
        presets.forEach { (label, ms) -> OptionRow(Icons.Outlined.Schedule, label, null, false, { onPick(ms) }) }
        OptionRow(Icons.Outlined.CalendarMonth, "Özel süre",
            if (rule.isSnoozed(now)) "Şu an seçili — ${MainViewModel.formatRemaining(rule.muteUntilEpochMs!! - now)} kaldı" else "Gün ve saat girin",
            customSelected, { customSelected = !customSelected })
        if (customSelected) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Stepper("Gün", days, 0..365) { days = it }
                Spacer(Modifier.width(14.dp))
                Stepper("Saat", hours, 0..23) { hours = it }
                Spacer(Modifier.weight(1f))
                Button({ val ms = days * DAY + hours * HOUR; if (ms > 0) onPick(ms) }, enabled = days + hours > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Uygula") }
            }
        }
        if (rule.muteUntilEpochMs != null) {
            OptionRow(Icons.Outlined.DoNotDisturbOn, "Süreyi Kaldır", "Süreli sessizi şimdi bitir", false, onClear, trailing = {})
        }
    }
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, color = Ng.Secondary)
        Spacer(Modifier.width(6.dp))
        StepBtn(Icons.Outlined.Remove) { onChange((value - 1).coerceIn(range)) }
        BasicTextField(value.toString(), { t -> t.filter(Char::isDigit).take(3).toIntOrNull()?.let { onChange(it.coerceIn(range)) } ?: onChange(range.first) },
            singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), cursorBrush = SolidColor(Ng.ActiveIcon),
            modifier = Modifier.width(38.dp))
        StepBtn(Icons.Outlined.Add) { onChange((value + 1).coerceIn(range)) }
    }
}

@Composable
private fun StepBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(Ng.Button).border(1.dp, Ng.Border, RoundedCornerShape(7.dp))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(14.dp), tint = Ng.Text) }
}

@Composable
fun AlertModeSheet(app: String, current: AlertMode, shizukuReady: Boolean, onDismiss: () -> Unit, onPick: (AlertMode) -> Unit) {
    NgSheet(onDismiss) {
        SheetHeader(app, "Bildirim Şekli Seç", "Seçilen şekil uygulamanın bildirim kanallarına uygulanır.")
        OptionRow(Icons.Outlined.VolumeUp, "Sesli", "Varsayılan bildirim sesi, titreşim yok", current == AlertMode.SOUND, { onPick(AlertMode.SOUND) })
        OptionRow(Icons.Outlined.Vibration, "Titreşimli", "Yalnızca titreşim deseni", current == AlertMode.VIBRATE, { onPick(AlertMode.VIBRATE) })
        OptionRow(Icons.Outlined.VolumeOff, "Sessiz", "Görünür, ses ve titreşim yok", current == AlertMode.SILENT, { onPick(AlertMode.SILENT) })
        OptionRow(Icons.Outlined.GpsFixed, "Sistem Varsayılanı (Dokunma)", "Telefonun kendi ayarı geçerli olur, hiçbir şey değiştirilmez",
            current == AlertMode.PASS_THROUGH, { onPick(AlertMode.PASS_THROUGH) })
        NoteBox(if (shizukuReady)
            "Seçtiğin şekil doğrudan uygulamanın bildirim ayarına işlenir, böylece sistem sesi araya girmez. Önceki ayarlar saklanır; \"Sistem Varsayılanı\" seçince geri gelir. Telefon izin vermezse MappMrules sesi kendisi çalar."
        else "Shizuku hazır olmadığı için sesi veya titreşimi MappMrules kendisi çalar. Bu durumda uygulamanın kendi bildirim sesi de duyulabilir.")
    }
}

@Composable
fun FreezeSheet(app: String, current: FreezeMode, shizukuReady: Boolean, onDismiss: () -> Unit, onOpenShizuku: () -> Unit, onPick: (FreezeMode) -> Unit) {
    NgSheet(onDismiss) {
        SheetHeader(app, "Dondur veya Gizle", "Shizuku ile uygulanır. Uygulamanın verileri silinmez; bu sırada bildirimleri de susturulur.")
        OptionRow(Icons.Outlined.AcUnit, "Dondur", "Simgesi grileşir, açılmaz ve bildirim gönderemez. Verileri korunur, tek dokunuşla geri alınır",
            current == FreezeMode.SUSPENDED, { onPick(FreezeMode.SUSPENDED) }, badge = "Önerilen")
        OptionRow(Icons.Outlined.VisibilityOff, "Gizle", "Ana ekrandan ve uygulama listesinden kalkar, verileri korunur",
            current == FreezeMode.HIDDEN, { onPick(FreezeMode.HIDDEN) })
        OptionRow(Icons.Outlined.LockOpen, "Normal Hale Getir", "Dondurmayı veya gizlemeyi kaldır", current == FreezeMode.NONE, { onPick(FreezeMode.NONE) })
        if (!shizukuReady) {
            Button(onOpenShizuku, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Shizuku Kurulum Rehberi") }
        }
        NoteBox("Not: Bazı telefon markaları dondurmaya veya gizlemeye izin vermeyebilir. Böyle olursa ayar kaydedilmez ve sade bir uyarı gösterilir. Bu işlem uygulamayı silmez.")
    }
}

@Composable
fun ShizukuGuideSheet(state: ShizukuState, onDismiss: () -> Unit, onRequest: () -> Unit, onSync: () -> Unit) {
    val ctx = LocalContext.current
    NgSheet(onDismiss) {
        SheetHeader(null, "Shizuku Kurulum Rehberi", "Dondurma, gizleme, internet kesme, hızlı kaldırma ve kesin bildirim şekli için gerekir. Telefonu rootlamak gerekmez.")
        Box(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) { StatusPill("Shizuku: ${state.label}", shizukuColor(state)) }
        Spacer(Modifier.height(8.dp))
        GuideStep(1, "Shizuku'yu yükleyin", "Play Store'dan veya Shizuku'nun resmi sayfasından indirin.", state != ShizukuState.NOT_INSTALLED)
        GuideStep(2, "Shizuku'yu başlatın", "Shizuku uygulamasını açın ve oradaki adımları izleyerek başlatın (genellikle Kablosuz hata ayıklama ile eşleştirme).",
            state == ShizukuState.WAITING_PERMISSION || state == ShizukuState.READY)
        GuideStep(3, "Bu uygulamaya yetki verin", "Aşağıdaki düğmeye dokunun ve Shizuku'nun sorduğu izni onaylayın. Böylece dondurma, gizleme, internet kesme ve hızlı kaldırma çalışır.", state == ShizukuState.READY)
        Spacer(Modifier.height(8.dp))
        if (state == ShizukuState.NOT_INSTALLED) {
            Button({ runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp), colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Shizuku'yu İndir") }
        } else if (state == ShizukuState.NOT_RUNNING) {
            Button({ ctx.packageManager.getLaunchIntentForPackage(ShizukuBridge.SHIZUKU_PKG)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp), colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Shizuku'yu Aç") }
        }
        Button(onRequest, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), enabled = state == ShizukuState.WAITING_PERMISSION,
            colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) {
            Icon(Icons.Outlined.Shield, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Shizuku Yetkisi İste")
        }
        OutlinedButton(onSync, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), enabled = state == ShizukuState.READY) {
            Text("Kuralları Şimdi Senkronize Et", color = if (state == ShizukuState.READY) Ng.ActiveIcon else Ng.Muted)
        }
        NoteBox("Telefon yeniden başladığında internet kesme ayarları sistem tarafından sıfırlanır. Shizuku yeniden çalıştığında MappMrules kayıtlı ayarları kendiliğinden tekrar uygular. " +
            if (NetworkController.supported) "" else "Bu cihaz Android 13 altında olduğu için internet kesme kullanılamaz.")
    }
}

@Composable
private fun GuideStep(n: Int, title: String, text: String, done: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Ng.Card)
        .border(1.dp, if (done) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(10.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).border(1.dp, if (done) Ng.ActiveIcon else Ng.Muted, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (done) "✓" else "$n", fontSize = 12.sp, color = if (done) Ng.ActiveIcon else Ng.Text, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(12.dp))
        Column { Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text); Text(text, fontSize = 11.sp, color = Ng.Secondary) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDetailSheet(row: AppRow, vm: MainViewModel, usage: UsageSnapshot, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val rules by vm.rules.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val rule = rules[row.app.pkg] ?: row.rule
    val now = System.currentTimeMillis()
    var confirmUninstall by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    val memberOf = groups.filter { row.app.pkg in it.members }
    NgSheet(onDismiss) {
        // Başlık: ikon + ad + "Alışveriş grubunda · Süreli sessiz"
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(row.app.pkg, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(row.app.label, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val status = statusLine(row.copy(rule = rule), now).first
                val membership = GroupLogic.membershipLine(row.app.pkg, groups)
                Text(listOfNotNull(membership, status).joinToString(" · "), fontSize = 12.sp, color = Ng.Secondary, maxLines = 2)
            }
            if (row.app.launchable) TextButton({ vm.launchApp(row.app.pkg) }) { Text("Aç", color = Ng.ActiveIcon) }
        }
        SectionLabel("VERİ KULLANIMI")
        if (!usage.available) NoteBox("Kullanım erişimi verilmedi; Wi-Fi / mobil veri gösterilemiyor.")
        else Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UsageCard("Haftalık (7 gün)", usage.weekly[row.app.uid] ?: Usage(), Modifier.weight(1f))
            UsageCard("Aylık (30 gün)", usage.monthly[row.app.uid] ?: Usage(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        SectionLabel("GRUPLAR")
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            groups.forEach { g ->
                val inGroup = g in memberOf
                NgChip(g.name, inGroup, { vm.toggleMembership(g.id, row.app.pkg) }, leading = if (inGroup) Icons.Outlined.Check else null)
            }
            Row(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Ng.ActiveBorder, RoundedCornerShape(16.dp))
                .clickable { newGroup = true }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, null, Modifier.size(14.dp), tint = Ng.ActiveIcon); Spacer(Modifier.width(4.dp))
                Text("Gruba Ekle", fontSize = 13.sp, color = Ng.ActiveIcon, maxLines = 1)
            }
        }
        if (groups.isEmpty()) Text("Henüz grup yok. \"Gruba Ekle\" ile yeni grup oluşturup bu uygulamayı içine koyabilirsin.",
            fontSize = 11.sp, color = Ng.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        Spacer(Modifier.height(8.dp))
        SectionLabel("ANAHTAR KELİME VE KİŞİ FİLTRESİ")
        KeywordEditor("İstisna (Beyaz Liste)", "Eşleşen bildirimler sessizdeyken de geçer (donmuş/gizli hariç)", rule.keywordWhitelist,
            { vm.addKeyword(row.app.pkg, true, it) }, { vm.removeKeyword(row.app.pkg, true, it) })
        KeywordEditor("Sustur (Kara Liste)", "Başlık, gönderen veya metinde geçerse susturulur", rule.keywordBlacklist,
            { vm.addKeyword(row.app.pkg, false, it) }, { vm.removeKeyword(row.app.pkg, false, it) })
        val recent = vm.historyFor(row.app.pkg).take(3)
        if (recent.isNotEmpty()) {
            SectionLabel("SON SUSTURULANLAR")
            recent.forEach { Text("• ${it.title ?: "(başlıksız)"} — ${it.reason}", fontSize = 12.sp, color = Ng.Secondary, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        DangerWideButton(Icons.Outlined.DeleteOutline, "Uygulamayı Kaldır", "Hızlı kaldırma · Shizuku yoksa sistem kaldırma ekranı") { confirmUninstall = true }
        OutlinedButton({
            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, row.app.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(i) }
        }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Icon(Icons.Outlined.NotificationsNone, null, Modifier.size(16.dp), tint = Ng.ActiveIcon); Spacer(Modifier.width(6.dp))
            Text("Bildirim Ayarları", color = Ng.ActiveIcon)
        }
        TextButton({ vm.openAppInfo(row.app.pkg) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Uygulama bilgisi (Android ayarları)", color = Ng.Secondary, fontSize = 13.sp)
        }
    }
    if (confirmUninstall) UninstallConfirmDialog(vm, listOf(row.app.pkg), onDismiss = { confirmUninstall = false }, onStarted = { confirmUninstall = false; onDismiss() })
    if (newGroup) GroupNameDialog("Yeni grup", "", "Oluştur", vm, null, onDismiss = { newGroup = false }) { name ->
        vm.createGroup(name, listOf(row.app.pkg)); newGroup = false
    }
}

/** Tek onaylı kaldırma diyaloğu: sistem uygulamalarını güvenlik için atlar, planı sade Türkçe anlatır. */
@Composable
fun UninstallConfirmDialog(vm: MainViewModel, pkgs: Collection<String>, onDismiss: () -> Unit, onStarted: () -> Unit) {
    val plan = remember(pkgs) { vm.planUninstall(pkgs) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Ng.Sheet,
        title = { Text(if (plan.actionable <= 1) "Uygulama kaldırılsın mı?" else "${plan.actionable} uygulama kaldırılsın mı?", color = Ng.Text) },
        text = { Text(UninstallPlanner.confirmText(plan), color = Ng.Secondary, fontSize = 13.sp) },
        confirmButton = {
            if (!plan.isEmpty) TextButton({ vm.executeUninstall(plan); onStarted() }) {
                Text(if (plan.actionable <= 1) "Kaldır" else "Kaldır (${plan.actionable})", color = Ng.Danger, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(if (plan.isEmpty) "Tamam" else "Vazgeç", color = Ng.Secondary) } })
}

/** Shizuku ile arka arkaya kaldırma sırasında ilerleme. */
@Composable
fun UninstallProgressDialog(p: UninstallProgress) {
    AlertDialog(onDismissRequest = {}, containerColor = Ng.Sheet,
        title = { Text("Uygulamalar kaldırılıyor", color = Ng.Text) },
        text = {
            Column {
                Text("${p.done + 1} / ${p.total} · ${p.current}", color = Ng.Secondary, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { (p.done + 0.5f) / p.total.coerceAtLeast(1) }, Modifier.fillMaxWidth(),
                    color = Ng.ActiveIcon, trackColor = Ng.Border)
            }
        },
        confirmButton = {})
}

/** Grup adı girme (oluştur / yeniden adlandır). Hata sade Türkçe gösterilir. */
@Composable
fun GroupNameDialog(title: String, initial: String, confirm: String, vm: MainViewModel, editingId: Long?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val check = vm.validateGroupName(name, editingId)
    val error = (check as? GroupLogic.NameCheck.Error)?.message?.takeIf { name.isNotEmpty() }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Ng.Sheet,
        title = { Text(title, color = Ng.Text) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(Ng.Bg)
                    .border(1.dp, if (error != null) Ng.Danger else Ng.Border, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Text("Örn. Sosyal Medya, Alışveriş", fontSize = 14.sp, color = Ng.Muted)
                    BasicTextField(name, { if (it.length <= GroupLogic.MAX_NAME + 4) name = it }, singleLine = true,
                        textStyle = TextStyle(color = Ng.Text, fontSize = 14.sp), cursorBrush = SolidColor(Ng.ActiveIcon),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (check is GroupLogic.NameCheck.Ok) onConfirm(check.name) }),
                        modifier = Modifier.fillMaxWidth())
                }
                if (error != null) Text(error, color = Ng.Danger, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = {
            TextButton({ (check as? GroupLogic.NameCheck.Ok)?.let { onConfirm(it.name) } }, enabled = check is GroupLogic.NameCheck.Ok) {
                Text(confirm, color = if (check is GroupLogic.NameCheck.Ok) Ng.ActiveIcon else Ng.Muted)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Vazgeç", color = Ng.Secondary) } })
}

/** Seçili uygulamaları bir gruba ekleme (çoklu seçim → "Gruba Ekle"). */
@Composable
fun GroupPickerSheet(vm: MainViewModel, count: Int, onDismiss: () -> Unit, onPick: (Long) -> Unit, onCreate: (String) -> Unit) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    NgSheet(onDismiss) {
        SheetHeader(null, "Gruba Ekle", "$count uygulama seçilen gruba eklenecek")
        groups.forEach { g ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Ng.Card)
                .border(1.dp, Ng.Border, RoundedCornerShape(10.dp)).clickable { onPick(g.id) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Folder, null, Modifier.size(20.dp), tint = Ng.ActiveIcon)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, maxLines = 1)
                    Text("${g.size} uygulama", fontSize = 11.sp, color = Ng.Secondary)
                }
                IconStrip(g.members, 3, 20.dp)
            }
        }
        OutlinedButton({ creating = true }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = Ng.ActiveIcon); Spacer(Modifier.width(6.dp))
            Text("Yeni Grup Oluştur", color = Ng.ActiveIcon)
        }
    }
    if (creating) GroupNameDialog("Yeni grup", "", "Oluştur ve ekle", vm, null, onDismiss = { creating = false }) { creating = false; onCreate(it) }
}

/** Gruba uygulama ekleme / çıkarma: aranabilir liste, mevcut üyeler işaretli gelir. */
@Composable
fun AppPickerSheet(vm: MainViewModel, title: String, initial: Collection<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val rows by vm.rowsByPkg.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(initial.toList()) }
    var q by remember { mutableStateOf("") }
    val collator = remember { java.text.Collator.getInstance(com.notifyguard.app.logic.TR).apply { strength = java.text.Collator.PRIMARY } }
    val all = remember(rows) {
        rows.values.filter { it.app.launchable || !it.app.isSystem || it.app.pkg in initial }.sortedWith { a, b -> collator.compare(a.app.label, b.app.label) }
    }
    val ql = q.trim().lowercase(com.notifyguard.app.logic.TR)
    val visible = all.filter { ql.isEmpty() || it.app.label.lowercase(com.notifyguard.app.logic.TR).contains(ql) }
    NgSheet(onDismiss) {
        SheetHeader(null, title, "${chosen.size} uygulama seçili · dokunarak ekle veya çıkar")
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(40.dp).clip(RoundedCornerShape(8.dp)).background(Ng.Bg)
            .border(1.dp, Ng.Border, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (q.isEmpty()) Text("Uygulama ara", fontSize = 13.sp, color = Ng.Muted)
            BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 13.sp),
                cursorBrush = SolidColor(Ng.ActiveIcon), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(6.dp))
        visible.take(250).forEach { r ->
            val on = r.app.pkg in chosen
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).clip(RoundedCornerShape(8.dp))
                .background(if (on) Ng.ActiveFill else Ng.Sheet)
                .clickable { chosen = if (on) chosen - r.app.pkg else chosen + r.app.pkg }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SelectBox(on); Spacer(Modifier.width(10.dp)); AppIcon(r.app.pkg, 30.dp); Spacer(Modifier.width(10.dp))
                Text(r.app.label, fontSize = 14.sp, color = Ng.Text, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
        Button({ onSave(chosen) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Kaydet (${chosen.size})") }
    }
}

@Composable
private fun UsageCard(title: String, u: Usage, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(Ng.Card).border(1.dp, Ng.Border, RoundedCornerShape(10.dp)).padding(12.dp)) {
        Text(title, fontSize = 11.sp, color = Ng.Secondary)
        Spacer(Modifier.height(4.dp))
        Text("Wi-Fi: ${format(u.wifi)}", fontSize = 13.sp, color = Ng.Text, fontWeight = FontWeight.SemiBold)
        Text("Mobil: ${format(u.mobile)}", fontSize = 13.sp, color = Ng.Text, fontWeight = FontWeight.SemiBold)
        Text("Toplam: ${format(u.total)}", fontSize = 11.sp, color = Ng.Muted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordEditor(title: String, hint: String, words: List<String>, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Ng.Card)
        .border(1.dp, Ng.Border, RoundedCornerShape(10.dp)).padding(12.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text)
        Text(hint, fontSize = 11.sp, color = Ng.Secondary)
        if (words.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            words.forEach { w ->
                Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Ng.ActiveFill).border(1.dp, Ng.ActiveBorder, RoundedCornerShape(14.dp))
                    .clickable { onRemove(w) }.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(w, fontSize = 12.sp, color = Ng.ActiveIcon); Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.Close, "Kaldır", Modifier.size(13.dp), tint = Ng.ActiveIcon)
                }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(8.dp)).background(Ng.Bg).border(1.dp, Ng.Border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (input.isEmpty()) Text("Kelime veya kişi adı", fontSize = 13.sp, color = Ng.Muted)
                BasicTextField(input, { input = it }, singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(Ng.ActiveIcon), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAdd(input); input = "" }), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            Button({ onAdd(input); input = "" }, enabled = input.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Ekle") }
        }
    }
}

@Composable
fun FilterSheet(vm: MainViewModel, shizuku: ShizukuState, perms: Perms, onDismiss: () -> Unit, onOpenShizuku: () -> Unit, onRequestPostNotif: () -> Unit) {
    val ctx = LocalContext.current
    val showSystem by vm.showSystem.collectAsStateWithLifecycle()
    NgSheet(onDismiss) {
        SheetHeader(null, "Süzgeç ve İzinler", "Kurallı uygulamalar her zaman üstte (A→Z), kuralsızlar altta (A→Z).")
        SettingRow("Sistem uygulamalarını göster", "Başlatıcısı olmayan sistem paketlerini de listele") {
            Switch(showSystem, { vm.showSystem.value = it }, colors = SwitchDefaults.colors(checkedTrackColor = Ng.Accent))
        }
        Text("İZİNLER", fontSize = 10.sp, letterSpacing = 1.2.sp, color = Ng.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        PermRow("Bildirim erişimi", perms.listener) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        PermRow("Bildirim gönderme (özet)", perms.postNotif, onRequestPostNotif)
        PermRow("Kullanım erişimi (veri)", perms.usage) {
            if (shizuku == ShizukuState.READY) vm.grantUsageViaShizuku()
            else ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        PermRow("Shizuku: ${shizuku.label}", shizuku == ShizukuState.READY, onOpenShizuku)
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Ng.Card)
        .border(1.dp, Ng.Border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontSize = 14.sp, color = Ng.Text, fontWeight = FontWeight.SemiBold); Text(subtitle, fontSize = 11.sp, color = Ng.Secondary) }
        trailing()
    }
}

@Composable
private fun PermRow(title: String, ok: Boolean, onFix: () -> Unit) {
    SettingRow(title, if (ok) "Verildi" else "Eksik — dokunarak düzeltin") {
        if (ok) StatusPill("Tamam", Ng.Ok)
        else Text("Düzelt", color = Ng.ActiveIcon, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onFix).padding(8.dp))
    }
}

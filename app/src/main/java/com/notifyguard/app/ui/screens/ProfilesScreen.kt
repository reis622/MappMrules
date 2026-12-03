package com.notifyguard.app.ui.screens

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifyguard.app.logic.AlertMode
import com.notifyguard.app.logic.FreezeMode
import com.notifyguard.app.logic.Profile
import com.notifyguard.app.logic.ProfileScheduleEvaluator
import com.notifyguard.app.logic.TR
import com.notifyguard.app.service.RuleCache
import com.notifyguard.app.ui.MainViewModel
import com.notifyguard.app.ui.components.AppIcon
import com.notifyguard.app.ui.components.NgCard
import com.notifyguard.app.ui.components.NgChip
import com.notifyguard.app.ui.components.SheetHeader
import com.notifyguard.app.ui.components.StatusPill
import com.notifyguard.app.ui.theme.Ng

@Composable
fun ScreenHeader(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().background(Ng.Top).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text)
                Text(subtitle, fontSize = 12.sp, color = Ng.Secondary)
            }
            action?.invoke()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ng.Border))
    }
}

private fun profileIcon(name: String) = when {
    listOf("uyku", "sleep").any { name.contains(it, true) } -> Icons.Outlined.Bedtime
    listOf("çalışma", "work").any { name.contains(it, true) } -> Icons.Outlined.Work
    listOf("hafta", "week").any { name.contains(it, true) } -> Icons.Outlined.Weekend
    else -> Icons.Outlined.EventNote
}

private fun ruleSummary(p: Profile): String = buildList {
    if (p.mute) add(Tx.t(R.string.mute))
    when (p.alertMode) { AlertMode.SOUND -> add(Tx.t(R.string.alert_sound)); AlertMode.VIBRATE -> add(Tx.t(R.string.pf_vibrate)); AlertMode.SILENT -> add(Tx.t(R.string.alert_silent)); else -> Unit }
    if (p.internetBlock) add(Tx.t(R.string.cut_internet_btn))
    when (p.freezeMode) { FreezeMode.SUSPENDED -> add(Tx.t(R.string.freeze)); FreezeMode.HIDDEN -> add(Tx.t(R.string.pf_hide)); else -> Unit }
}.ifEmpty { listOf(Tx.t(R.string.pf_no_rules)) }.joinToString(" • ")

@Composable
fun ProfilesScreen(vm: MainViewModel) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Profile?>(null) }
    val activeIds = RuleCache.activeProfiles.map { it.id }.toSet()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(Tx.t(R.string.tab_profiles), Tx.t(R.string.profiles_subtitle)) {
            Button({ editing = Profile(0, Tx.t(R.string.new_profile), true, false, 22 * 60, 7 * 60, ProfileScheduleEvaluator.ALL_DAYS, emptySet(),
                true, AlertMode.PASS_THROUGH, false, FreezeMode.NONE, true) },
                colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent), contentPadding = PaddingValues(horizontal = 12.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(Tx.t(R.string.new_profile), fontSize = 13.sp)
            }
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(profiles, key = { it.id }) { p ->
                val active = p.id in activeIds
                NgCard(Modifier.clickable { editing = p }) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(if (active) Ng.ActiveFill else Ng.Button)
                                .border(1.dp, if (active) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Icon(profileIcon(p.name), null, Modifier.size(18.dp), tint = if (active) Ng.ActiveIcon else Ng.Secondary)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text)
                                    if (active) { Spacer(Modifier.width(6.dp)); StatusPill(Tx.t(R.string.pf_active), Ng.Ok) }
                                }
                                Text(Tx.t(R.string.pf_time_line, ProfileScheduleEvaluator.formatMinute(p.startMinute), ProfileScheduleEvaluator.formatMinute(p.endMinute), ProfileScheduleEvaluator.formatDays(p.daysMask)),
                                    fontSize = 12.sp, color = Ng.Secondary)
                                Text(Tx.p(R.plurals.pf_apps_line, p.packages.size, p.packages.size, ruleSummary(p)), fontSize = 11.sp, color = Ng.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Tx.t(R.string.pf_automatic), fontSize = 12.sp, color = Ng.Secondary)
                            Spacer(Modifier.width(6.dp))
                            Switch(p.scheduleEnabled, { vm.saveProfile(p.copy(scheduleEnabled = it)) }, colors = SwitchDefaults.colors(checkedTrackColor = Ng.Accent))
                            Spacer(Modifier.weight(1f))
                            Text(Tx.t(R.string.pf_active_now), fontSize = 12.sp, color = Ng.Secondary)
                            Spacer(Modifier.width(6.dp))
                            Switch(p.manualActive, { vm.saveProfile(p.copy(manualActive = it)) }, colors = SwitchDefaults.colors(checkedTrackColor = Ng.Accent))
                        }
                    }
                }
            }
            item {
                Text(Tx.t(R.string.pf_note),
                    fontSize = 11.sp, color = Ng.Muted, modifier = Modifier.padding(8.dp))
            }
        }
    }
    editing?.let { p ->
        ProfileEditorSheet(p, vm, onDismiss = { editing = null }, onSave = { vm.saveProfile(it); editing = null },
            onDelete = if (p.id != 0L) ({ vm.deleteProfile(p.id); editing = null }) else null)
    }
}

@Composable
private fun ProfileEditorSheet(initial: Profile, vm: MainViewModel, onDismiss: () -> Unit, onSave: (Profile) -> Unit, onDelete: (() -> Unit)?) {
    var p by remember(initial.id) { mutableStateOf(initial) }
    var appQuery by remember { mutableStateOf("") }
    NgSheet(onDismiss) {
        SheetHeader(null, if (initial.id == 0L) Tx.t(R.string.new_profile) else Tx.t(R.string.pf_edit), Tx.t(R.string.pf_edit_sub))
        LabeledField(Tx.t(R.string.name)) {
            BasicTextField(p.name, { p = p.copy(name = it.take(30)) }, singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 15.sp),
                cursorBrush = SolidColor(Ng.ActiveIcon), modifier = Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tx.t(R.string.start), fontSize = 12.sp, color = Ng.Secondary, modifier = Modifier.width(70.dp))
            Stepper(Tx.t(R.string.hour_short), p.startMinute / 60, 0..23) { p = p.copy(startMinute = it * 60 + p.startMinute % 60) }
            Spacer(Modifier.width(8.dp))
            Stepper(Tx.t(R.string.minute_short), p.startMinute % 60, 0..59) { p = p.copy(startMinute = (p.startMinute / 60) * 60 + it) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tx.t(R.string.end), fontSize = 12.sp, color = Ng.Secondary, modifier = Modifier.width(70.dp))
            Stepper(Tx.t(R.string.hour_short), p.endMinute / 60, 0..23) { p = p.copy(endMinute = it * 60 + p.endMinute % 60) }
            Spacer(Modifier.width(8.dp))
            Stepper(Tx.t(R.string.minute_short), p.endMinute % 60, 0..59) { p = p.copy(endMinute = (p.endMinute / 60) * 60 + it) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ProfileScheduleEvaluator.DAY_SHORT.forEachIndexed { i, d ->
                val on = p.daysMask and (1 shl i) != 0
                Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Ng.Accent else Ng.Card)
                    .border(1.dp, if (on) Ng.Accent else Ng.Border, RoundedCornerShape(8.dp)).clickable { p = p.copy(daysMask = p.daysMask xor (1 shl i)) },
                    contentAlignment = Alignment.Center) { Text(d, fontSize = 12.sp, color = if (on) Ng.Text else Ng.Secondary) }
            }
        }
        Text(Tx.t(R.string.rules_caps), fontSize = 10.sp, letterSpacing = 1.2.sp, color = Ng.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        ToggleLine(Tx.t(R.string.pf_mute_notifs), p.mute) { p = p.copy(mute = it) }
        ChipLine(Tx.t(R.string.notif_style), listOf(AlertMode.PASS_THROUGH to Tx.t(R.string.pf_style_dont_touch), AlertMode.SOUND to Tx.t(R.string.alert_sound), AlertMode.VIBRATE to Tx.t(R.string.pf_vibrate), AlertMode.SILENT to Tx.t(R.string.alert_silent)), p.alertMode) { p = p.copy(alertMode = it) }
        ToggleLine(Tx.t(R.string.pf_cut_net_long), p.internetBlock) { p = p.copy(internetBlock = it) }
        ChipLine(Tx.t(R.string.freeze_or_hide_title), listOf(FreezeMode.NONE to Tx.t(R.string.pf_none), FreezeMode.SUSPENDED to Tx.t(R.string.freeze), FreezeMode.HIDDEN to Tx.t(R.string.pf_hide)), p.freezeMode) { p = p.copy(freezeMode = it) }
        ToggleLine(Tx.t(R.string.pf_digest_on_end), p.digestOnEnd) { p = p.copy(digestOnEnd = it) }
        ToggleLine(Tx.t(R.string.pf_auto_by_schedule), p.scheduleEnabled) { p = p.copy(scheduleEnabled = it) }

        Text(Tx.t(R.string.pf_apps_caps, p.packages.size), fontSize = 10.sp, letterSpacing = 1.2.sp, color = Ng.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        LabeledField(Tx.t(R.string.search)) {
            BasicTextField(appQuery, { appQuery = it }, singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 14.sp),
                cursorBrush = SolidColor(Ng.ActiveIcon), modifier = Modifier.fillMaxWidth())
        }
        val q = appQuery.trim().lowercase(TR)
        val apps = vm.allApps().filter { !it.isSystem || it.launchable || it.pkg in p.packages }
            .filter { q.isEmpty() || it.label.lowercase(TR).contains(q) || it.pkg.contains(q) }
            .sortedWith(compareByDescending<com.notifyguard.app.ui.AppItem> { it.pkg in p.packages }.thenBy { it.label.lowercase(TR) })
            .take(60)
        apps.forEach { a ->
            val on = a.pkg in p.packages
            Row(Modifier.fillMaxWidth().clickable { p = p.copy(packages = if (on) p.packages - a.pkg else p.packages + a.pkg) }
                .padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a.pkg, 28.dp); Spacer(Modifier.width(10.dp))
                Text(a.label, fontSize = 14.sp, color = Ng.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Ng.Accent else Ng.Button)
                    .border(1.dp, if (on) Ng.Accent else Ng.Border, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = Ng.Text)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onDelete != null) OutlinedButton(onDelete, Modifier.weight(1f)) { Text(Tx.t(R.string.delete), color = Ng.Danger) }
            Button({ onSave(p) }, Modifier.weight(1f), enabled = p.name.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text(Tx.t(R.string.save)) }
        }
    }
}

@Composable
private fun LabeledField(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(40.dp).clip(RoundedCornerShape(8.dp)).background(Ng.Bg)
        .border(1.dp, Ng.Border, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = Ng.Muted, modifier = Modifier.width(44.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun ToggleLine(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, color = Ng.Text, modifier = Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Ng.Accent))
    }
}

@Composable
private fun <T> ChipLine(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        Text(title, fontSize = 14.sp, color = Ng.Text)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (v, l) -> NgChip(l, v == selected, { onPick(v) }) }
        }
    }
}

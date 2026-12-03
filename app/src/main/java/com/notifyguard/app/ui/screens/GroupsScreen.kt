package com.notifyguard.app.ui.screens

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifyguard.app.logic.AppGroup
import com.notifyguard.app.logic.GroupLogic
import com.notifyguard.app.logic.Selection
import com.notifyguard.app.logic.TR
import com.notifyguard.app.ui.MainViewModel
import com.notifyguard.app.ui.components.ActionTile
import com.notifyguard.app.ui.components.BarButton
import com.notifyguard.app.ui.components.IconStrip
import com.notifyguard.app.ui.theme.Ng

/** Gruplar sekmesi: grup listesi; bir gruba girilince Grup Klasörü ekranı açılır. */
@Composable
fun GroupsScreen(vm: MainViewModel, onOpenShizuku: () -> Unit) {
    val openId by vm.openGroupId.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val open = groups.firstOrNull { it.id == openId }
    if (open != null) {
        BackHandler { vm.openGroupId.value = null }
        GroupFolderScreen(vm, open, onBack = { vm.openGroupId.value = null }, onOpenShizuku = onOpenShizuku)
    } else GroupListScreen(vm, groups)
}

@Composable
private fun GroupListScreen(vm: MainViewModel, groups: List<AppGroup>) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    vm.rowsByPkg.collectAsStateWithLifecycle().value // kaldırılan uygulamalar için yeniden çiz
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<AppGroup?>(null) }
    var deleting by remember { mutableStateOf<AppGroup?>(null) }
    var picking by remember { mutableStateOf<AppGroup?>(null) }
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(Tx.t(R.string.tab_groups), Tx.t(R.string.groups_subtitle)) {
            Button({ creating = true }, colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(Tx.t(R.string.new_short), fontSize = 13.sp)
            }
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            if (groups.isEmpty()) item("empty") {
                Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(40.dp), tint = Ng.Muted)
                    Spacer(Modifier.height(8.dp))
                    Text(Tx.t(R.string.no_groups_yet), color = Ng.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(Tx.t(R.string.no_groups_hint),
                        color = Ng.Secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            items(groups, key = { it.id }) { g ->
                GroupCard(vm, g, GroupLogic.summary(g.copy(members = vm.installedMembers(g)), rules, now),
                    onOpen = { vm.openGroupId.value = g.id }, onRename = { renaming = g }, onDelete = { deleting = g }, onAddApps = { picking = g })
            }
            item("new") {
                Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Ng.Border, RoundedCornerShape(12.dp)).clickable { creating = true },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = Ng.ActiveIcon); Spacer(Modifier.width(6.dp))
                    Text(Tx.t(R.string.create_group_title), color = Ng.Text, fontSize = 14.sp)
                }
            }
        }
    }
    if (creating) GroupNameDialog(Tx.t(R.string.new_group), "", Tx.t(R.string.create), vm, null, onDismiss = { creating = false }) { name ->
        creating = false
        vm.createGroup(name) { id -> picking = AppGroup(id, name, emptyList()) }
    }
    renaming?.let { g ->
        GroupNameDialog(Tx.t(R.string.rename_group), g.name, Tx.t(R.string.save), vm, g.id, onDismiss = { renaming = null }) { vm.renameGroup(g.id, it); renaming = null }
    }
    deleting?.let { g ->
        AlertDialog(onDismissRequest = { deleting = null }, containerColor = Ng.Sheet,
            title = { Text(Tx.t(R.string.delete_group_q, g.name), color = Ng.Text) },
            text = { Text(Tx.t(R.string.delete_group_hint), color = Ng.Secondary) },
            confirmButton = { TextButton({ vm.deleteGroup(g.id); deleting = null }) { Text(Tx.t(R.string.delete), color = Ng.Danger) } },
            dismissButton = { TextButton({ deleting = null }) { Text(Tx.t(R.string.cancel), color = Ng.Secondary) } })
    }
    picking?.let { g ->
        val current = vm.groups.value.firstOrNull { it.id == g.id } ?: g
        AppPickerSheet(vm, Tx.t(R.string.group_add_apps_title, current.name), current.members, onDismiss = { picking = null }) { vm.setGroupMembers(g.id, it); picking = null }
    }
}

@Composable
private fun GroupCard(vm: MainViewModel, g: AppGroup, summary: String, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onAddApps: () -> Unit) {
    val state = vm.groupState(g)
    val members = vm.installedMembers(g)
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ng.Card).border(1.dp, Ng.Border, RoundedCornerShape(12.dp))
        .clickable(onClick = onOpen).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(g.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Tx.p(R.plurals.group_apps_summary, members.size, members.size, summary), fontSize = 12.sp, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (summary == Tx.t(R.string.normal) || summary == Tx.t(R.string.group_empty)) Ng.Secondary else Ng.Warn)
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, Tx.t(R.string.group_options), tint = Ng.Secondary) }
                DropdownMenu(menu, { menu = false }, containerColor = Ng.Sheet) {
                    DropdownMenuItem({ Text(Tx.t(R.string.rename), color = Ng.Text) }, { menu = false; onRename() }, leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = Ng.Secondary) })
                    DropdownMenuItem({ Text(Tx.t(R.string.add_remove_apps), color = Ng.Text) }, { menu = false; onAddApps() }, leadingIcon = { Icon(Icons.Outlined.Tune, null, tint = Ng.Secondary) })
                    DropdownMenuItem({ Text(Tx.t(R.string.delete_group), color = Ng.Danger) }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = Ng.Danger) })
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (members.isEmpty()) Text(Tx.t(R.string.group_no_apps), fontSize = 12.sp, color = Ng.Muted)
        else IconStrip(members, 6, 26.dp)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(end = 8.dp)) {
            ActionTile(Icons.Outlined.FolderOpen, Tx.t(R.string.open), false, onOpen, Modifier.weight(1f))
            ActionTile(Icons.Outlined.NotificationsOff, Tx.t(R.string.mute), state.allMuted, { vm.toggleGroupMute(g.id) }, Modifier.weight(1f))
            ActionTile(Icons.Outlined.WifiOff, Tx.t(R.string.cut_internet_caps), state.allNetBlocked, { vm.toggleGroupInternet(g.id) }, Modifier.weight(1f))
            ActionTile(Icons.Outlined.AcUnit, Tx.t(R.string.freeze), state.allFrozen, { vm.toggleGroupFreeze(g.id) }, Modifier.weight(1f))
            ActionTile(Icons.Outlined.Add, Tx.t(R.string.plus_app), false, onAddApps, Modifier.weight(1f))
        }
    }
}

/** Grup klasörü (önizleme 4): başlık, Seç ve Kaldır, arama, 3 grup kuralı düğmesi, gruptaki uygulamalar. */
@Composable
private fun GroupFolderScreen(vm: MainViewModel, g: AppGroup, onBack: () -> Unit, onOpenShizuku: () -> Unit) {
    val rowsMap by vm.rowsByPkg.collectAsStateWithLifecycle()
    vm.rules.collectAsStateWithLifecycle().value
    val shizuku by vm.shizuku.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    var q by remember(g.id) { mutableStateOf("") }
    var selection by remember(g.id) { mutableStateOf(Selection()) }
    var picking by remember { mutableStateOf(false) }
    var uninstallTargets by remember { mutableStateOf<Set<String>?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    var pickGroup by remember { mutableStateOf(false) }
    var menuPkg by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<SheetKind?>(null) }
    var sheetPkg by remember { mutableStateOf<String?>(null) }
    val ql = q.trim().lowercase(TR)
    val rows = g.members.mapNotNull { rowsMap[it] }
        .filter { ql.isEmpty() || it.app.label.lowercase(TR).contains(ql) }
    val visible = rows.map { it.app.pkg }
    val state = vm.groupState(g)
    LaunchedEffect(visible) { if (selection.active) selection = selection.retain(visible) }
    BackHandler(enabled = selection.active) { selection = selection.exit() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Ng.Top).statusBarsPadding()) {
            if (selection.active) {
                SelectionBar(selection.count, selection.allSelected(visible), onClose = { selection = selection.exit() },
                    onToggleAll = { selection = selection.toggleAll(visible) }, onAddToGroup = { pickGroup = true },
                    onRemove = { uninstallTargets = selection.selected }, countSuffix = Tx.t(R.string.selected_suffix),
                    extra = { BarButton(Tx.t(R.string.remove_from_group), { confirmRemove = true }, enabled = selection.count > 0) })
            } else Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, Tx.t(R.string.back), tint = Ng.Text) }
                Column(Modifier.weight(1f)) {
                    Text(g.name, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Tx.p(R.plurals.apps_count, rows.size, rows.size), fontSize = 12.sp, color = Ng.Secondary)
                }
                BarButton(Tx.t(R.string.select_and_remove), { selection = selection.start() }, danger = true, leading = Icons.Outlined.DeleteOutline)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(Ng.Card).border(1.dp, Ng.Border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = Ng.Secondary)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (q.isEmpty()) Text(Tx.t(R.string.search_in_group), fontSize = 13.sp, color = Ng.Muted)
                        BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 13.sp),
                            cursorBrush = SolidColor(Ng.ActiveIcon), modifier = Modifier.fillMaxWidth())
                    }
                    if (q.isNotEmpty()) Icon(Icons.Outlined.Close, Tx.t(R.string.clear), Modifier.size(18.dp).clickable { q = "" }, tint = Ng.Secondary)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Ng.ActiveFill).border(1.dp, Ng.ActiveBorder, RoundedCornerShape(10.dp))
                    .clickable { picking = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, Tx.t(R.string.add_apps_to_group), tint = Ng.ActiveIcon)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigRule(Icons.Outlined.NotificationsOff, if (state.allMuted) Tx.t(R.string.group_unmute_all) else Tx.t(R.string.group_mute_all), state.allMuted, Modifier.weight(1f)) { vm.toggleGroupMute(g.id) }
                BigRule(Icons.Outlined.WifiOff, if (state.allNetBlocked) Tx.t(R.string.group_restore_net) else Tx.t(R.string.group_cut_net_all), state.allNetBlocked, Modifier.weight(1f)) { vm.toggleGroupInternet(g.id) }
                BigRule(Icons.Outlined.AcUnit, if (state.allFrozen) Tx.t(R.string.group_unfreeze_all) else Tx.t(R.string.group_freeze_all), state.allFrozen, Modifier.weight(1f)) { vm.toggleGroupFreeze(g.id) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ng.Border))
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (!selection.active) item("hint") {
                Text(Tx.t(R.string.group_tap_hint), fontSize = 11.sp, color = Ng.Muted, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
            }
            items(rows, key = { it.app.pkg }) { row ->
                val pkg = row.app.pkg
                Box {
                    AppRowCard(row, vm, { k, p -> sheet = k; sheetPkg = p }, selecting = selection.active, selected = pkg in selection.selected,
                        onClick = { if (selection.active) selection = selection.toggle(pkg) else vm.launchApp(pkg) },
                        onLongClick = { if (selection.active) selection = selection.toggle(pkg) else menuPkg = pkg })
                    DropdownMenu(menuPkg == pkg, { menuPkg = null }, containerColor = Ng.Sheet) {
                        MenuItem(Icons.Outlined.OpenInNew, Tx.t(R.string.open_app)) { menuPkg = null; vm.launchApp(pkg) }
                        MenuItem(Icons.Outlined.Tune, Tx.t(R.string.details_rules)) { menuPkg = null; sheet = SheetKind.DETAIL; sheetPkg = pkg }
                        MenuItem(Icons.Outlined.Info, Tx.t(R.string.open_app_settings)) { menuPkg = null; vm.openAppInfo(pkg) }
                        MenuItem(Icons.Outlined.Checklist, Tx.t(R.string.select_multiple)) { menuPkg = null; selection = selection.start(pkg) }
                        MenuItem(Icons.Outlined.RemoveCircleOutline, Tx.t(R.string.remove_from_group_one)) { menuPkg = null; vm.removeFromGroup(g.id, listOf(pkg)) }
                        MenuItem(Icons.Outlined.DeleteOutline, Tx.t(R.string.uninstall_from_device), danger = true) { menuPkg = null; uninstallTargets = setOf(pkg) }
                    }
                }
            }
            if (rows.isEmpty()) item("empty") {
                Text(if (g.members.isEmpty()) Tx.t(R.string.group_empty_now) else Tx.t(R.string.no_match_dot), color = Ng.Muted, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 4.dp))
            }
            item("add") {
                Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Ng.Border, RoundedCornerShape(12.dp))
                    .clickable { picking = true }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = Ng.ActiveIcon); Spacer(Modifier.width(6.dp))
                    Text(Tx.t(R.string.add_apps), color = Ng.Text, fontSize = 14.sp)
                }
            }
        }
        if (selection.active) SelectionNote(shizuku == com.notifyguard.app.shizuku.ShizukuState.READY)
    }

    if (picking) AppPickerSheet(vm, Tx.t(R.string.group_add_remove_title, g.name), g.members, onDismiss = { picking = false }) { vm.setGroupMembers(g.id, it); picking = false }
    uninstallTargets?.let { targets ->
        UninstallConfirmDialog(vm, targets, onDismiss = { uninstallTargets = null },
            onStarted = { uninstallTargets = null; selection = selection.exit() })
    }
    if (confirmRemove) AlertDialog(onDismissRequest = { confirmRemove = false }, containerColor = Ng.Sheet,
        title = { Text(Tx.p(R.plurals.remove_n_from_group_q, selection.count, selection.count), color = Ng.Text) },
        text = { Text(Tx.t(R.string.remove_n_from_group_hint, g.name), color = Ng.Secondary) },
        confirmButton = { TextButton({ vm.removeFromGroup(g.id, selection.selected); confirmRemove = false; selection = selection.exit() }) { Text(Tx.t(R.string.remove_from_group), color = Ng.ActiveIcon) } },
        dismissButton = { TextButton({ confirmRemove = false }) { Text(Tx.t(R.string.cancel), color = Ng.Secondary) } })
    if (pickGroup) GroupPickerSheet(vm, selection.count, onDismiss = { pickGroup = false },
        onPick = { id -> vm.addToGroup(id, selection.selected); pickGroup = false; selection = selection.exit() },
        onCreate = { name -> vm.createGroup(name, selection.selected); pickGroup = false; selection = selection.exit() })
    RuleSheetHost(vm, sheet, rowsMap[sheetPkg], shizuku, usage, onClose = { sheet = null }, onOpenShizuku = onOpenShizuku)
}

@Composable
private fun BigRule(icon: ImageVector, label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    ActionTile(icon, label, active, onClick, modifier, big = true)
}

@Composable
private fun MenuItem(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem({ Text(text, color = if (danger) Ng.Danger else Ng.Text) }, onClick,
        leadingIcon = { Icon(icon, null, tint = if (danger) Ng.Danger else Ng.Secondary) })
}

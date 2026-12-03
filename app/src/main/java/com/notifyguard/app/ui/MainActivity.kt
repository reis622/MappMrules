package com.notifyguard.app.ui

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifyguard.app.ui.screens.AppsScreen
import com.notifyguard.app.ui.screens.GroupsScreen
import com.notifyguard.app.ui.screens.UninstallProgressDialog
import com.notifyguard.app.ui.screens.HistoryScreen
import com.notifyguard.app.ui.screens.ProfilesScreen
import com.notifyguard.app.ui.screens.ShizukuGuideSheet
import com.notifyguard.app.ui.theme.Ng
import com.notifyguard.app.ui.theme.NotifyGuardTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val tab = mutableIntStateOf(TAB_APPS)
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshPerms() }
    /** Shizuku yokken Android'in kaldırma ekranı; kapanınca sıradaki uygulamaya geçilir. */
    private val uninstallLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.onSystemUninstallClosed() }

    private fun launchSystemUninstall(pkg: String) {
        @Suppress("DEPRECATION")
        val i = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)).putExtra(Intent.EXTRA_RETURN_RESULT, true)
        try { uninstallLauncher.launch(i) } catch (_: Exception) { vm.onSystemUninstallClosed() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Ng.Top.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Ng.Top.toArgb()),
        )
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent { NotifyGuardTheme { Root() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPerms()
        vm.refreshUsage()
    }

    private fun handleIntent(i: Intent?) {
        when (i?.getIntExtra(EXTRA_TAB, -1)) {
            TAB_HISTORY -> tab.intValue = TAB_HISTORY
            TAB_GROUPS -> {
                tab.intValue = TAB_GROUPS
                val gid = i.getLongExtra(EXTRA_GROUP_ID, -1L)
                vm.openGroupId.value = gid.takeIf { it >= 0 }
            }
        }
    }

    fun requestPostNotifications() {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Composable
    private fun Root() {
        val snackbar = remember { SnackbarHostState() }
        var showShizuku by remember { mutableStateOf(false) }
        val perms by vm.perms.collectAsStateWithLifecycle()
        val shizuku by vm.shizuku.collectAsStateWithLifecycle()
        LaunchedEffect(tab.intValue) { if (tab.intValue != TAB_APPS) vm.exitSelection() }
        LaunchedEffect(Unit) {
            vm.events.collect { e ->
                when (e) {
                    is UiEvent.Message -> { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(e.text) }
                    UiEvent.OpenShizuku -> showShizuku = true
                    is UiEvent.LaunchUninstall -> launchSystemUninstall(e.pkg)
                }
            }
        }
        Scaffold(
            containerColor = Ng.Bg,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    HorizontalDivider(color = Ng.Border, thickness = 1.dp)
                    NavigationBar(containerColor = Ng.Top, tonalElevation = 0.dp) {
                        val colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Ng.ActiveIcon, selectedTextColor = Ng.Text, indicatorColor = Ng.ActiveFill,
                            unselectedIconColor = Ng.Muted, unselectedTextColor = Ng.Muted,
                        )
                        NavigationBarItem(tab.intValue == TAB_APPS, { tab.intValue = TAB_APPS }, {
                            BadgedBox(badge = { if (!perms.allOk) Badge(containerColor = Ng.Warn) }) { Icon(Icons.Outlined.Apps, null) }
                        }, label = { Text(Tx.t(R.string.tab_apps)) }, colors = colors)
                        NavigationBarItem(tab.intValue == TAB_GROUPS, { tab.intValue = TAB_GROUPS },
                            { Icon(Icons.Outlined.Folder, null) }, label = { Text(Tx.t(R.string.tab_groups)) }, colors = colors)
                        NavigationBarItem(tab.intValue == TAB_PROFILES, { tab.intValue = TAB_PROFILES },
                            { Icon(Icons.Outlined.EventNote, null) }, label = { Text(Tx.t(R.string.tab_profiles)) }, colors = colors)
                        NavigationBarItem(tab.intValue == TAB_HISTORY, { tab.intValue = TAB_HISTORY },
                            { Icon(Icons.Outlined.History, null) }, label = { Text(Tx.t(R.string.tab_history)) }, colors = colors)
                    }
                }
            },
        ) { pad ->
            Box(Modifier.fillMaxSize().background(Ng.Bg).padding(bottom = pad.calculateBottomPadding())) {
                when (tab.intValue) {
                    TAB_APPS -> AppsScreen(vm, onOpenShizuku = { showShizuku = true }, onRequestPostNotif = ::requestPostNotifications)
                    TAB_GROUPS -> GroupsScreen(vm, onOpenShizuku = { showShizuku = true })
                    TAB_PROFILES -> ProfilesScreen(vm)
                    else -> HistoryScreen(vm)
                }
            }
        }
        val progress by vm.uninstallProgress.collectAsStateWithLifecycle()
        progress?.let { UninstallProgressDialog(it) }
        if (showShizuku) ShizukuGuideSheet(shizuku, onDismiss = { showShizuku = false },
            onRequest = vm::requestShizuku, onSync = { vm.syncNow() })
    }

    companion object {
        const val EXTRA_TAB = "open_tab"
        const val TAB_APPS = 0
        const val TAB_PROFILES = 1
        const val TAB_HISTORY = 2
        const val TAB_GROUPS = 3
        const val EXTRA_GROUP_ID = "open_group_id"
        const val ACTION_OPEN_GROUP = "com.notifyguard.app.OPEN_GROUP"
    }
}


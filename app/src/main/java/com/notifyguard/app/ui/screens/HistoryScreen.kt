package com.notifyguard.app.ui.screens

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.notifyguard.app.logic.MuteReason
import com.notifyguard.app.logic.TR
import com.notifyguard.app.ui.MainViewModel
import com.notifyguard.app.ui.components.AppIcon
import com.notifyguard.app.ui.components.NgCard
import com.notifyguard.app.ui.theme.Ng
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dateFmt = DateTimeFormatter.ofPattern("d MMM HH:mm", java.util.Locale.getDefault())

private fun badge(type: String): String = when (runCatching { MuteReason.valueOf(type) }.getOrNull()) {
    MuteReason.SNOOZE -> Tx.t(R.string.filter_snoozed)
    MuteReason.PERMANENT -> Tx.t(R.string.badge_permanent)
    MuteReason.KEYWORD -> Tx.t(R.string.badge_keyword)
    MuteReason.PROFILE -> Tx.t(R.string.reason_profile)
    MuteReason.FROZEN -> Tx.t(R.string.reason_frozen)
    null -> type
}

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val all by vm.history.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val query = q.trim().lowercase(TR)
    val list = if (query.isEmpty()) all else all.filter {
        listOfNotNull(it.appLabel, it.title, it.text, it.reason).any { s -> s.lowercase(TR).contains(query) }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(Tx.t(R.string.tab_history), Tx.p(R.plurals.history_subtitle, all.size, all.size)) {
            TextButton({ confirm = true }, enabled = all.isNotEmpty()) { Text(Tx.t(R.string.clear_history_btn), color = if (all.isNotEmpty()) Ng.Danger else Ng.Muted, fontSize = 13.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp).height(42.dp).clip(RoundedCornerShape(10.dp)).background(Ng.Card)
            .border(1.dp, Ng.Border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = Ng.Secondary)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (q.isEmpty()) Text(Tx.t(R.string.search_history), fontSize = 14.sp, color = Ng.Muted)
                BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Ng.Text, fontSize = 14.sp),
                    cursorBrush = SolidColor(Ng.ActiveIcon), modifier = Modifier.fillMaxWidth())
            }
        }
        if (list.isEmpty()) {
            Text(if (all.isEmpty()) Tx.t(R.string.history_empty) else Tx.t(R.string.history_no_match), color = Ng.Muted, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(32.dp))
        }
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list, key = { it.id }) { e ->
                val t = Instant.ofEpochMilli(e.postedAt).atZone(zone)
                NgCard(padding = 10.dp) {
                    Row(verticalAlignment = Alignment.Top) {
                        AppIcon(e.packageName, 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(e.appLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (t.toLocalDate() == today) t.format(timeFmt) else t.format(dateFmt), fontSize = 11.sp, color = Ng.Muted)
                            }
                            if (!e.title.isNullOrBlank()) Text(e.title, fontSize = 13.sp, color = Ng.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!e.text.isNullOrBlank()) Text(e.text, fontSize = 12.sp, color = Ng.Secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(if (e.reasonType == MuteReason.PROFILE.name) e.reason else badge(e.reasonType), fontSize = 10.sp, color = Ng.ActiveIcon,
                                modifier = Modifier.padding(top = 4.dp).border(1.dp, Ng.ActiveBorder, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
                        }
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, containerColor = Ng.Sheet,
        title = { Text(Tx.t(R.string.clear_history_q), color = Ng.Text) },
        text = { Text(Tx.t(R.string.clear_history_hint), color = Ng.Secondary) },
        confirmButton = { TextButton({ vm.clearHistory(); confirm = false }) { Text(Tx.t(R.string.clear), color = Ng.Danger) } },
        dismissButton = { TextButton({ confirm = false }) { Text(Tx.t(R.string.cancel), color = Ng.Secondary) } })
}

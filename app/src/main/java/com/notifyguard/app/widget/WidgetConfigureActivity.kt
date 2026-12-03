package com.notifyguard.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.notifyguard.app.NotifyGuardApp
import com.notifyguard.app.ui.MainActivity
import com.notifyguard.app.ui.components.AppIcon
import com.notifyguard.app.ui.theme.Ng
import com.notifyguard.app.ui.theme.NotifyGuardTheme
import kotlinx.coroutines.launch

/** Widget eklenirken veya yeniden yapılandırılırken hangi grubun gösterileceğini seçtirir (isteğe bağlı). */
class WidgetConfigureActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, resultData())
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val repo = (application as NotifyGuardApp).repo
        val current = GroupWidgetProvider.groupFor(this, widgetId)
        setContent {
            NotifyGuardTheme {
                val groups by repo.groups.collectAsState(initial = null)
                Column(Modifier.fillMaxSize().background(Ng.Bg).safeDrawingPadding().padding(16.dp)) {
                    Text("Widget için grup seç", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text)
                    Text("Seçtiğin grubun uygulamaları ana ekranda görünür. Gruptaki değişiklikler widget'a otomatik yansır.",
                        fontSize = 12.sp, color = Ng.Secondary, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    val list = groups
                    if (list != null && list.isEmpty()) {
                        Text("Henüz grup yok. Widget şimdilik boş görünür; MappMrules'te grup oluşturduğunda ilk grup otomatik gösterilir.",
                            fontSize = 13.sp, color = Ng.Secondary)
                        Spacer(Modifier.height(16.dp))
                        Button({ finishWith(null) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Ng.Accent)) { Text("Widget'ı ekle") }
                        OutlinedButton({
                            finishWith(null)
                            startActivity(Intent(this@WidgetConfigureActivity, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_GROUPS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }, Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("MappMrules'te grup oluştur", color = Ng.ActiveIcon) }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list.orEmpty(), key = { it.id }) { g ->
                            val selected = g.id == current || (current == null && g == list?.firstOrNull())
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (selected) Ng.ActiveFill else Ng.Card)
                                .border(1.dp, if (selected) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(12.dp))
                                .clickable { finishWith(g.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text)
                                    Text("${g.size} uygulama", fontSize = 12.sp, color = Ng.Secondary)
                                }
                                g.members.take(4).forEach { AppIcon(it, 26.dp); Spacer(Modifier.width(4.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun resultData() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun finishWith(groupId: Long?) {
        if (groupId != null) GroupWidgetProvider.setGroupFor(this, widgetId, groupId)
        lifecycleScope.launch {
            val groups = (application as NotifyGuardApp).repo.allGroups()
            GroupWidgetProvider.render(this@WidgetConfigureActivity, AppWidgetManager.getInstance(this@WidgetConfigureActivity), widgetId, groups)
            setResult(RESULT_OK, resultData())
            finish()
        }
    }
}

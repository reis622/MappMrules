package com.notifyguard.app.ui.components

import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.notifyguard.app.ui.theme.Ng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val ButtonSize = 32.dp
val ButtonGap = 4.dp

/** 32×32, 8 dp köşe, 1 dp sınır — beş satır düğmesinin ortak kalıbı. */
@Composable
fun RuleIconButton(icon: ImageVector, desc: String, active: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        Modifier.size(ButtonSize).clip(RoundedCornerShape(8.dp))
            .background(if (active) Ng.ActiveFill else Ng.Button)
            .border(1.dp, if (active) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, Modifier.size(17.dp),
            tint = when { !enabled -> Ng.Muted.copy(alpha = 0.5f); active -> Ng.ActiveIcon; else -> Ng.Secondary })
    }
}

/** Üstteki beşli gösterge: satır düğmeleriyle aynı ızgara. */
@Composable
fun LegendIcon(icon: ImageVector, desc: String) {
    Box(Modifier.size(ButtonSize), contentAlignment = Alignment.Center) {
        Icon(icon, desc, Modifier.size(16.dp), tint = Ng.Muted)
    }
}

@Composable
fun NgChip(text: String, selected: Boolean, onClick: () -> Unit, leading: ImageVector? = null) {
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) Ng.Accent else Ng.Card)
            .border(1.dp, if (selected) Ng.Accent else Ng.Border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(14.dp), tint = Color.White); Spacer(Modifier.width(4.dp)) }
        Text(text, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else Ng.Text, maxLines = 1)
    }
}

@Composable
fun StatusPill(text: String, color: Color, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text, maxLines = 1)
    }
}

@Composable
fun NgCard(modifier: Modifier = Modifier, padding: Dp = 12.dp, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ng.Card)
            .border(BorderStroke(1.dp, Ng.Border), RoundedCornerShape(12.dp)).padding(padding),
    ) { content() }
}

@Composable
fun SectionDivider(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = Ng.Border)
        Text(text.uppercase(), Modifier.padding(horizontal = 10.dp), fontSize = 10.sp, letterSpacing = 1.2.sp, color = Ng.Muted)
        HorizontalDivider(Modifier.weight(1f), color = Ng.Border)
    }
}

private val iconCache = LruCache<String, ImageBitmap>(200)

@Composable
fun AppIcon(pkg: String, size: Dp = 40.dp) {
    val ctx = LocalContext.current
    val bmp by produceState(iconCache.get(pkg), pkg) {
        value = value ?: run {
            withContext(Dispatchers.IO) {
                runCatching {
                    ctx.packageManager.getApplicationIcon(
                        ctx.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS),
                    ).toBitmap(128, 128).asImageBitmap()
                }.getOrNull()?.also { iconCache.put(pkg, it) }
            }
        }
    }
    val b = bmp
    if (b != null) Image(b, null, Modifier.size(size).clip(RoundedCornerShape(10.dp)))
    else Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Ng.Border))
}

@Composable
fun SheetHeader(app: String?, title: String, subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
        if (app != null) Text(app, fontSize = 12.sp, color = Ng.ActiveIcon, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
        if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = Ng.Secondary, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun OptionRow(icon: ImageVector, title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit,
              badge: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) Ng.ActiveFill else Ng.Card)
            .border(1.dp, if (selected) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Ng.Button)
            .border(1.dp, if (selected) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(16.dp), tint = if (selected) Ng.ActiveIcon else Ng.Secondary)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Başlık esner (gerekirse kısalır); rozet her zaman tek satırda tam görünür.
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text,
                    modifier = Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (badge != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(badge, fontSize = 10.sp, color = Ng.ActiveIcon, maxLines = 1, softWrap = false,
                        modifier = Modifier.border(1.dp, Ng.ActiveBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp))
                }
            }
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = Ng.Secondary)
        }
        if (trailing != null) trailing()
        else Box(Modifier.size(18.dp).clip(CircleShape).border(1.5.dp, if (selected) Ng.ActiveIcon else Ng.Muted, CircleShape),
            contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(9.dp).clip(CircleShape).background(Ng.ActiveIcon))
        }
    }
}

@Composable
fun NoteBox(text: String) {
    Text(text, fontSize = 11.sp, color = Ng.Secondary, lineHeight = 15.sp, modifier = Modifier
        .padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(Ng.Bg).border(1.dp, Ng.Border, RoundedCornerShape(10.dp)).padding(12.dp))
}

/** Küçük metin düğmesi (üst seçim çubuğu: Tümünü Seç, Gruba Ekle ...). [danger] kırmızı vurgu. */
@Composable
fun BarButton(text: String, onClick: () -> Unit, danger: Boolean = false, enabled: Boolean = true, leading: ImageVector? = null) {
    val fg = when { !enabled -> Ng.Muted; danger -> Ng.Danger; else -> Ng.Text }
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(8.dp))
            .background(if (danger && enabled) Ng.DangerFill else Ng.Card)
            .border(1.dp, if (danger && enabled) Ng.DangerBorder else Ng.Border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(14.dp), tint = fg); Spacer(Modifier.width(4.dp)) }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, softWrap = false)
    }
}

/** Kare onay kutusu (çoklu seçim). */
@Composable
fun SelectBox(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(20.dp).clip(RoundedCornerShape(5.dp))
            .background(if (checked) Ng.Accent else Ng.Bg)
            .border(1.5.dp, if (checked) Ng.Accent else Ng.Muted, RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Text("✓", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

/** Kırmızı vurgulu geniş düğme (Uygulamayı Kaldır). */
@Composable
fun DangerWideButton(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
            .background(Ng.DangerFill).border(1.dp, Ng.DangerBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp), tint = Ng.Danger)
            Spacer(Modifier.width(6.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ng.Danger, maxLines = 1)
        }
        if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = Ng.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Grup kartı / klasörü hızlı eylem kutusu (ikon + kısa etiket). */
@Composable
fun ActionTile(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, big: Boolean = false) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (active) Ng.ActiveFill else if (big) Ng.Card else Color.Transparent)
            .border(1.dp, if (active) Ng.ActiveBorder else if (big) Ng.Border else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(vertical = if (big) 12.dp else 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(if (big) 34.dp else 30.dp).clip(RoundedCornerShape(8.dp)).background(Ng.Button)
            .border(1.dp, if (active) Ng.ActiveBorder else Ng.Border, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(16.dp), tint = if (active) Ng.ActiveIcon else Ng.Secondary)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = if (big) 11.sp else 10.sp, color = if (active) Ng.Text else Ng.Secondary, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Gruptaki uygulama ikonlarından önizleme (en fazla [max] + "+N"). */
@Composable
fun IconStrip(pkgs: List<String>, max: Int = 5, size: Dp = 24.dp) {
    val (shown, extra) = com.notifyguard.app.logic.GroupLogic.preview(pkgs, max)
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        shown.forEach { AppIcon(it, size) }
        if (extra > 0) Box(Modifier.size(size).clip(RoundedCornerShape(7.dp)).background(Ng.Border), contentAlignment = Alignment.Center) {
            Text("+$extra", fontSize = 10.sp, color = Ng.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, fontSize = 10.sp, letterSpacing = 1.2.sp, color = Ng.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
}

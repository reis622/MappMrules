package com.notifyguard.app.shizuku

import android.os.Build
import android.os.Process
import android.util.Log
import com.notifyguard.app.data.local.ChannelBackupDao
import com.notifyguard.app.data.local.ChannelBackupEntity
import com.notifyguard.app.logic.AlertMode
import org.json.JSONArray
import org.json.JSONObject

data class OpResult(val ok: Boolean, val message: String)

private const val TAG = "NG-Ctrl"

/** Ham kabuk çıktısı yalnızca log'a yazılır; kullanıcıya sade Türkçe mesaj gösterilir. */
private fun logFail(what: String, r: ShellResult) = Log.w(TAG, "$what failed code=${r.code}: ${r.out.take(300)}")

object PackageController {
    /** Geçerli kullanıcı (iş profili / ikinci kullanıcı desteği için 0 sabit değil). */
    private val user: Int get() = Process.myUid() / 100_000

    suspend fun suspendPkg(pkg: String) = run("pm suspend --user $user $pkg", "Uygulama dondurulamadı")
    suspend fun unsuspendPkg(pkg: String) = run("pm unsuspend --user $user $pkg", "Uygulama yeniden açılamadı")
    suspend fun hidePkg(pkg: String) = run("pm disable-user --user $user $pkg", "Uygulama gizlenemedi")
    suspend fun unhidePkg(pkg: String) = run("pm enable --user $user $pkg", "Uygulama yeniden gösterilemedi")

    /** Kullanıcı uygulamasını geçerli kullanıcı için sessizce kaldırır (sistem uygulamaları çağıran tarafta elenir). */
    suspend fun uninstall(pkg: String): OpResult {
        val r = ShizukuBridge.exec("pm uninstall --user $user $pkg")
        val ok = r.code == 0 && r.out.contains("Success", ignoreCase = true)
        if (!ok) logFail("uninstall $pkg", r)
        return if (ok) OpResult(true, "Kaldırıldı") else OpResult(false, "Kaldırılamadı")
    }

    private suspend fun run(cmd: String, failMsg: String): OpResult {
        val r = ShizukuBridge.exec(cmd)
        if (!r.ok) logFail(cmd.substringBefore(" --"), r)
        return if (r.ok) OpResult(true, "Tamam")
        else OpResult(false, "$failMsg. Telefon üreticisi bu işleme izin vermiyor olabilir.")
    }
}

object NetworkController {
    val supported: Boolean get() = Build.VERSION.SDK_INT >= 33

    suspend fun setBlocked(pkg: String, uid: Int, blocked: Boolean): OpResult {
        if (!supported) return OpResult(false, "İnternet kesme Android 13 ve üzeri sürümlerde kullanılabilir")
        if (uid % 100_000 < 10_000) return OpResult(false, "Sistem uygulamalarında internet kesilemez")
        if (blocked) {
            val c = ShizukuBridge.exec("cmd connectivity set-chain3-enabled true")
            if (!c.ok) { logFail("net-enable", c); return OpResult(false, "İnternet kesme bu telefonda desteklenmiyor olabilir") }
        }
        val r = ShizukuBridge.exec("cmd connectivity set-package-networking-enabled ${!blocked} $pkg")
        if (!r.ok) logFail("net-rule", r)
        return if (r.ok) OpResult(true, if (blocked) "İnternet kesildi" else "İnternet açıldı")
        else OpResult(false, if (blocked) "İnternet kesilemedi" else "İnternet yeniden açılamadı")
    }
}

object ShizukuChannelController {
    private fun modeCode(m: AlertMode) = when (m) { AlertMode.SOUND -> 1; AlertMode.VIBRATE -> 2; AlertMode.SILENT -> 3; else -> 0 }

    /** Kanalları yedekleyip seçilen şekle çeker. */
    suspend fun apply(pkg: String, uid: Int, mode: AlertMode, dao: ChannelBackupDao): OpResult {
        val raw = ShizukuBridge.withService { it.applyChannelMode(pkg, uid, modeCode(mode)) }
            ?: return OpResult(false, "Shizuku hazır değil")
        val o = JSONObject(raw)
        if (!o.optBoolean("ok")) { Log.w(TAG, "channel apply: ${o.optString("error")}"); return OpResult(false, "Telefon bu uygulamanın bildirim ayarını değiştirmeye izin vermedi") }
        val arr = o.getJSONArray("backup")
        val rows = (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            ChannelBackupEntity(pkg, it.getString("id"), it.getInt("importance"),
                if (it.isNull("sound")) null else it.getString("sound"), it.getBoolean("vib"),
                if (it.isNull("pattern")) null else it.getString("pattern"))
        }
        dao.insertIfAbsent(rows) // yalnızca ilk (orijinal) değerler saklanır
        val changed = o.optInt("changed")
        return if (changed == 0) OpResult(false, "Uygulama henüz bildirim göndermediği için ayar ilk bildirimde uygulanacak")
        else OpResult(true, "Bildirim şekli ayarlandı")
    }

    suspend fun restore(pkg: String, uid: Int, dao: ChannelBackupDao): OpResult {
        val rows = dao.forPackage(pkg)
        if (rows.isEmpty()) return OpResult(true, "Yedek yok")
        val json = JSONArray().apply {
            rows.forEach {
                put(JSONObject().put("id", it.channelId).put("importance", it.importance)
                    .put("sound", it.soundUri ?: JSONObject.NULL).put("vib", it.vibrationEnabled)
                    .put("pattern", it.vibrationPattern ?: JSONObject.NULL))
            }
        }.toString()
        val raw = ShizukuBridge.withService { it.restoreChannels(pkg, uid, json) }
            ?: return OpResult(false, "Shizuku hazır değil")
        val o = JSONObject(raw)
        return if (o.optBoolean("ok")) { dao.deleteForPackage(pkg); OpResult(true, "Orijinal bildirim ayarları geri yüklendi") }
        else { Log.w(TAG, "channel restore: ${o.optString("error")}"); OpResult(false, "Orijinal bildirim ayarları geri yüklenemedi") }
    }
}

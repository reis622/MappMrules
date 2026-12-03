package com.notifyguard.app.shizuku

import android.app.NotificationChannel
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Shizuku UserService: Shizuku tarafından ADB kabuk kimliğiyle (UID 2000) ayrı bir süreçte çalıştırılır.
 * Kabuk komutları ve INotificationManager Binder çağrıları burada yapılır.
 */
class ShellService : IShellService.Stub() {

    override fun destroy() { exitProcess(0) }

    override fun myUid(): Int = android.os.Process.myUid()

    override fun exec(cmd: String): String = try {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        val out = StringBuilder()
        val reader = Thread { runCatching { out.append(p.inputStream.bufferedReader().readText()) } }
        reader.start()
        val finished = p.waitFor(20, TimeUnit.SECONDS)
        if (!finished) p.destroy()
        reader.join(2000)
        "${if (finished) p.exitValue() else 124}\n${out.toString().trim()}"
    } catch (t: Throwable) {
        "255\n${t.javaClass.simpleName}: ${t.message}"
    }

    private fun notificationManager(): Any {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "notification") as IBinder
        return Class.forName("android.app.INotificationManager\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    @Suppress("UNCHECKED_CAST")
    private fun channels(nm: Any, pkg: String, uid: Int): List<NotificationChannel> {
        val m = nm.javaClass.getMethod("getNotificationChannelsForPackage",
            String::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
        val slice = m.invoke(nm, pkg, uid, false) ?: return emptyList()
        return slice.javaClass.getMethod("getList").invoke(slice) as List<NotificationChannel>
    }

    private fun update(nm: Any, pkg: String, uid: Int, ch: NotificationChannel) {
        nm.javaClass.getMethod("updateNotificationChannelForPackage",
            String::class.java, Int::class.javaPrimitiveType, NotificationChannel::class.java)
            .invoke(nm, pkg, uid, ch)
    }

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    /** mode: 1 = Sesli, 2 = Titreşimli, 3 = Sessiz. Orijinal değerleri JSON olarak döndürür. */
    override fun applyChannelMode(pkg: String, uid: Int, mode: Int): String = try {
        val nm = notificationManager()
        val backup = JSONArray()
        var changed = 0
        for (ch in channels(nm, pkg, uid)) {
            backup.put(JSONObject().apply {
                put("id", ch.id)
                put("importance", ch.importance)
                put("sound", ch.sound?.toString() ?: JSONObject.NULL)
                put("vib", ch.shouldVibrate())
                put("pattern", ch.vibrationPattern?.joinToString(",") ?: JSONObject.NULL)
            })
            if (ch.importance == 0) continue // kullanıcı kanalı tamamen kapatmış; dokunma
            when (mode) {
                1 -> {
                    ch.importance = maxOf(ch.importance, 3)
                    ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), attrs)
                    ch.enableVibration(false)
                }
                2 -> {
                    ch.importance = maxOf(ch.importance, 3)
                    ch.setSound(null, null)
                    ch.enableVibration(true)
                    ch.vibrationPattern = longArrayOf(0, 180, 120, 180)
                }
                3 -> {
                    ch.importance = 2 // IMPORTANCE_LOW
                    ch.setSound(null, null)
                    ch.enableVibration(false)
                }
            }
            update(nm, pkg, uid, ch)
            changed++
        }
        JSONObject().put("ok", true).put("changed", changed).put("backup", backup).toString()
    } catch (t: Throwable) {
        val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
        JSONObject().put("ok", false).put("error", "${c.javaClass.simpleName}: ${c.message}").toString()
    }

    override fun restoreChannels(pkg: String, uid: Int, backupJson: String): String = try {
        val nm = notificationManager()
        val arr = JSONArray(backupJson)
        val byId = (0 until arr.length()).map { arr.getJSONObject(it) }.associateBy { it.getString("id") }
        var restored = 0
        for (ch in channels(nm, pkg, uid)) {
            val b = byId[ch.id] ?: continue
            ch.importance = b.getInt("importance")
            val s = if (b.isNull("sound")) null else Uri.parse(b.getString("sound"))
            ch.setSound(s, if (s == null) null else attrs)
            ch.enableVibration(b.getBoolean("vib"))
            if (!b.isNull("pattern")) {
                ch.vibrationPattern = b.getString("pattern").split(',').mapNotNull { it.toLongOrNull() }.toLongArray()
            }
            update(nm, pkg, uid, ch)
            restored++
        }
        JSONObject().put("ok", true).put("restored", restored).toString()
    } catch (t: Throwable) {
        val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
        JSONObject().put("ok", false).put("error", "${c.javaClass.simpleName}: ${c.message}").toString()
    }
}

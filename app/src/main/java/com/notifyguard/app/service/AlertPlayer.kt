package com.notifyguard.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.notifyguard.app.logic.AlertMode

/** Shizuku kanal kontrolü yoksa kullanılan yedek: seçilen şekli MappMrules kendisi çalar. */
object AlertPlayer {
    private val pattern = longArrayOf(0, 180, 120, 180)
    @Volatile private var last = 0L

    fun play(context: Context, mode: AlertMode) {
        val now = System.currentTimeMillis()
        if (now - last < 1500) return // seri bildirimlerde tekrar çalma
        last = now
        when (mode) {
            AlertMode.SOUND -> runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
                    play()
                }
            }
            AlertMode.VIBRATE -> runCatching {
                val v: Vibrator = if (Build.VERSION.SDK_INT >= 31)
                    (context.getSystemService(VibratorManager::class.java)).defaultVibrator
                else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
                v.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
            else -> Unit
        }
    }
}

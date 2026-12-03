package com.notifyguard.app.logic

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

object ProfileScheduleEvaluator {
    const val ALL_DAYS = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    private fun normalizedEnd(end: Int) = if (end == 23 * 60 + 59) 24 * 60 else end

    /**
     * Pencere [start, end). Gece yarısını aşan pencerelerde (ör. 23:00–07:00) sabah kısmı,
     * başlangıç gününün (dün) gün maskesine göre değerlendirilir. start == end tüm gün demektir.
     */
    fun isInWindow(startMinute: Int, endMinute: Int, daysMask: Int, day: DayOfWeek, minuteOfDay: Int): Boolean {
        val end = normalizedEnd(endMinute)
        val today = daysMask and dayBit(day) != 0
        return when {
            startMinute == end -> today
            startMinute < end -> today && minuteOfDay >= startMinute && minuteOfDay < end
            else -> {
                val yesterday = daysMask and dayBit(day.minus(1)) != 0
                (today && minuteOfDay >= startMinute) || (yesterday && minuteOfDay < end)
            }
        }
    }

    fun isActive(p: Profile, at: LocalDateTime): Boolean =
        p.manualActive || (p.scheduleEnabled && isInWindow(p.startMinute, p.endMinute, p.daysMask, at.dayOfWeek, at.hour * 60 + at.minute))

    /** Profilin durumunun değişeceği bir sonraki dakika (en fazla 8 gün ileri bakar). */
    fun nextTransition(p: Profile, from: LocalDateTime): LocalDateTime? {
        if (!p.scheduleEnabled) return null
        var t = from.withSecond(0).withNano(0)
        val initial = isActive(p, t)
        repeat(8 * 24 * 60) {
            t = t.plusMinutes(1)
            if (isActive(p, t) != initial) return t
        }
        return null
    }

    fun nextTransitionEpochMs(p: Profile, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val now = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMs), zone)
        return nextTransition(p, now)?.atZone(zone)?.toInstant()?.toEpochMilli()
    }

    fun formatDays(mask: Int): String = when (mask and ALL_DAYS) {
        ALL_DAYS -> Tx.t(R.string.days_every)
        WEEKDAYS -> Tx.t(R.string.days_weekdays)
        WEEKEND -> Tx.t(R.string.days_weekend)
        0 -> Tx.t(R.string.days_none)
        else -> DayOfWeek.entries.filter { mask and dayBit(it) != 0 }.joinToString(", ") { DAY_SHORT[it.value - 1] }
    }

    val DAY_SHORT: List<String> get() = listOf(Tx.t(R.string.day_mon), Tx.t(R.string.day_tue), Tx.t(R.string.day_wed), Tx.t(R.string.day_thu), Tx.t(R.string.day_fri), Tx.t(R.string.day_sat), Tx.t(R.string.day_sun))

    fun formatMinute(m: Int): String = "%02d:%02d".format(m / 60, m % 60)
}

package com.notifyguard.app.logic

import com.notifyguard.app.logic.ProfileScheduleEvaluator.ALL_DAYS
import com.notifyguard.app.logic.ProfileScheduleEvaluator.WEEKDAYS
import com.notifyguard.app.logic.ProfileScheduleEvaluator.WEEKEND
import com.notifyguard.app.logic.ProfileScheduleEvaluator.isInWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.*
import java.time.LocalDateTime

class ProfileScheduleEvaluatorTest {
    init { com.notifyguard.app.TestResources.install("tr") }

    private fun m(h: Int, min: Int = 0) = h * 60 + min

    @Test fun workWindow_weekdaysOnly() {
        assertTrue(isInWindow(m(9), m(18), WEEKDAYS, MONDAY, m(9)))
        assertTrue(isInWindow(m(9), m(18), WEEKDAYS, FRIDAY, m(17, 59)))
        assertFalse(isInWindow(m(9), m(18), WEEKDAYS, FRIDAY, m(18)))
        assertFalse(isInWindow(m(9), m(18), WEEKDAYS, MONDAY, m(8, 59)))
        assertFalse(isInWindow(m(9), m(18), WEEKDAYS, SATURDAY, m(12)))
    }

    @Test fun overnightSleep_everyDay() {
        assertTrue(isInWindow(m(23), m(7), ALL_DAYS, TUESDAY, m(23, 30)))
        assertTrue(isInWindow(m(23), m(7), ALL_DAYS, WEDNESDAY, m(3)))
        assertTrue(isInWindow(m(23), m(7), ALL_DAYS, WEDNESDAY, m(6, 59)))
        assertFalse(isInWindow(m(23), m(7), ALL_DAYS, WEDNESDAY, m(7)))
        assertFalse(isInWindow(m(23), m(7), ALL_DAYS, WEDNESDAY, m(12)))
        assertFalse(isInWindow(m(23), m(7), ALL_DAYS, WEDNESDAY, m(22, 59)))
    }

    @Test fun overnightMorningPart_usesPreviousDayMask() {
        // Yalnızca Cuma gecesi 23:00–07:00 -> Cumartesi 03:00 aktif, Cuma 03:00 aktif değil
        val fridayOnly = ProfileScheduleEvaluator.dayBit(FRIDAY)
        assertTrue(isInWindow(m(23), m(7), fridayOnly, SATURDAY, m(3)))
        assertFalse(isInWindow(m(23), m(7), fridayOnly, FRIDAY, m(3)))
        assertTrue(isInWindow(m(23), m(7), fridayOnly, FRIDAY, m(23, 5)))
        // Pazar gecesi -> Pazartesi sabahı (hafta sarması)
        val sundayOnly = ProfileScheduleEvaluator.dayBit(SUNDAY)
        assertTrue(isInWindow(m(23), m(7), sundayOnly, MONDAY, m(1)))
    }

    @Test fun weekendAllDay_includesLastMinute() {
        assertTrue(isInWindow(0, m(23, 59), WEEKEND, SATURDAY, 0))
        assertTrue(isInWindow(0, m(23, 59), WEEKEND, SUNDAY, m(23, 59)))
        assertFalse(isInWindow(0, m(23, 59), WEEKEND, MONDAY, m(0, 30)))
    }

    @Test fun manualActivationAndNextTransition() {
        val p = Profile(1, "Uyku", true, false, m(23), m(7), ALL_DAYS, emptySet(), true,
            AlertMode.PASS_THROUGH, false, FreezeMode.NONE, true)
        val t = LocalDateTime.of(2026, 11, 13, 22, 0) // Cuma 22:00
        assertFalse(ProfileScheduleEvaluator.isActive(p, t))
        assertTrue(ProfileScheduleEvaluator.isActive(p.copy(manualActive = true), t))
        assertEquals(LocalDateTime.of(2026, 11, 13, 23, 0), ProfileScheduleEvaluator.nextTransition(p, t))
        assertEquals(LocalDateTime.of(2026, 11, 14, 7, 0),
            ProfileScheduleEvaluator.nextTransition(p, LocalDateTime.of(2026, 11, 13, 23, 30)))
    }
}

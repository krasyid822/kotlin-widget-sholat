package com.widgetsholat.app

import com.widgetsholat.app.domain.model.ActivePrayerWindow
import com.widgetsholat.app.domain.model.PrayerName
import com.widgetsholat.app.domain.util.PrayerArcCalculator
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerArcCalculatorTest {

    @Test
    fun `timeToDialAngle maps 12 oclock to -90 and 3 oclock to 0`() {
        assertEquals(-90f, PrayerArcCalculator.timeToDialAngle(12, 0), 0.01f)
        assertEquals(0f, PrayerArcCalculator.timeToDialAngle(3, 0), 0.01f)
        assertEquals(90f, PrayerArcCalculator.timeToDialAngle(18, 0), 0.01f)
    }

    @Test
    fun `calculateArc flags warning when remaining time under 30 minutes`() {
        val tz = TimeZone.UTC
        val now = LocalDateTime(2026, 5, 10, 14, 45).toInstant(tz)
        val end = LocalDateTime(2026, 5, 10, 15, 5).toInstant(tz)
        val window = ActivePrayerWindow(
            prayerName = PrayerName.DZUHUR,
            startTime = LocalDateTime(2026, 5, 10, 12, 0).toInstant(tz),
            endTime = end,
            isSyuruqForbidden = false
        )

        val arc = PrayerArcCalculator.calculateArc(now, window, tz)
        assertTrue(arc.isWarning)
        assertFalse(arc.isIshaAfterMidnight)
        assertNull(arc.ishaAfterMidnightArc)
        assertEquals(10f, arc.sweepAngle, 0.5f)
    }

    @Test
    fun `calculateArc splits isha into primary and after-midnight arc before midpoint`() {
        val tz = TimeZone.UTC
        val start = LocalDateTime(2026, 5, 10, 19, 0).toInstant(tz)
        val end = LocalDateTime(2026, 5, 11, 5, 0).toInstant(tz)
        val now = LocalDateTime(2026, 5, 10, 21, 0).toInstant(tz)
        val window = ActivePrayerWindow(
            prayerName = PrayerName.ISYA,
            startTime = start,
            endTime = end,
            isSyuruqForbidden = false
        )

        val arc = PrayerArcCalculator.calculateArc(now, window, tz)
        assertFalse(arc.isIshaAfterMidnight)
        assertEquals(180f, arc.startAngle, 0.1f)
        assertEquals(90f, arc.sweepAngle, 0.1f)

        val afterMidnight = arc.ishaAfterMidnightArc
        assertNotNull(afterMidnight)
        assertEquals(-90f, afterMidnight!!.startAngle, 0.1f)
        assertEquals(150f, afterMidnight.sweepAngle, 0.1f)
    }

    @Test
    fun `calculateArc flags isIshaAfterMidnight after midpoint when 30 or more minutes remain`() {
        val tz = TimeZone.UTC
        val start = LocalDateTime(2026, 5, 10, 19, 0).toInstant(tz)
        val end = LocalDateTime(2026, 5, 11, 5, 0).toInstant(tz)
        val now = LocalDateTime(2026, 5, 11, 1, 0).toInstant(tz)
        val window = ActivePrayerWindow(
            prayerName = PrayerName.ISYA,
            startTime = start,
            endTime = end,
            isSyuruqForbidden = false
        )

        val arc = PrayerArcCalculator.calculateArc(now, window, tz)
        assertTrue(arc.isIshaAfterMidnight)
        assertFalse(arc.isWarning)
        assertNull(arc.ishaAfterMidnightArc)
    }

    @Test
    fun `calculateArc flags both isIshaAfterMidnight and isWarning under 30 minutes before subuh`() {
        val tz = TimeZone.UTC
        val start = LocalDateTime(2026, 5, 10, 19, 0).toInstant(tz)
        val end = LocalDateTime(2026, 5, 11, 5, 0).toInstant(tz)
        val now = LocalDateTime(2026, 5, 11, 4, 40).toInstant(tz)
        val window = ActivePrayerWindow(
            prayerName = PrayerName.ISYA,
            startTime = start,
            endTime = end,
            isSyuruqForbidden = false
        )

        val arc = PrayerArcCalculator.calculateArc(now, window, tz)
        assertTrue(arc.isIshaAfterMidnight)
        assertTrue(arc.isWarning)
        assertNull(arc.ishaAfterMidnightArc)
    }

    @Test
    fun `resolveClockHourMinute with realSunAnchorMaghrib starts 00_00 at Maghrib`() {
        val tz = TimeZone.UTC
        val maghrib = LocalDateTime(2026, 5, 10, 17, 50).toInstant(tz)

        assertEquals(0 to 0, PrayerArcCalculator.resolveClockHourMinute(maghrib, tz, maghrib))
        val afterMaghrib = LocalDateTime(2026, 5, 10, 19, 20).toInstant(tz)
        assertEquals(1 to 30, PrayerArcCalculator.resolveClockHourMinute(afterMaghrib, tz, maghrib))

        val beforeMaghrib = LocalDateTime(2026, 5, 10, 17, 20).toInstant(tz)
        assertEquals(23 to 30, PrayerArcCalculator.resolveClockHourMinute(beforeMaghrib, tz, maghrib))
    }
}

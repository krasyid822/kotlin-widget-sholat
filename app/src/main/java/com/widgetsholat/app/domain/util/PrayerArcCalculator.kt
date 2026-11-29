package com.widgetsholat.app.domain.util

import com.widgetsholat.app.domain.model.ActivePrayerWindow
import com.widgetsholat.app.domain.model.PrayerArcSegment
import com.widgetsholat.app.domain.model.PrayerArcState
import com.widgetsholat.app.domain.model.PrayerName
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

object PrayerArcCalculator {

    fun resolveClockHourMinute(
        instant: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        realSunAnchorMaghrib: Instant? = null
    ): Pair<Int, Int> {
        if (realSunAnchorMaghrib == null) {
            val local = instant.toLocalDateTime(timeZone)
            return local.hour to local.minute
        }
        val diffMinutes = Math.floorDiv(
            instant.toEpochMilliseconds() - realSunAnchorMaghrib.toEpochMilliseconds(),
            60_000L
        )
        val normalized = (((diffMinutes % 1440L) + 1440L) % 1440L).toInt()
        return (normalized / 60) to (normalized % 60)
    }

    fun timeToDialAngle(hour: Int, minute: Int): Float {
        val h12 = (hour % 12) + (minute / 60f)
        return h12 * 30f - 90f
    }

    fun calculateArc(
        now: Instant,
        window: ActivePrayerWindow,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        realSunAnchorMaghrib: Instant? = null
    ): PrayerArcState {
        val (nowHour, nowMinute) = resolveClockHourMinute(now, timeZone, realSunAnchorMaghrib)
        val (endHour, endMinute) = resolveClockHourMinute(window.endTime, timeZone, realSunAnchorMaghrib)

        val startAngle = timeToDialAngle(nowHour, nowMinute)
        val endAngle = timeToDialAngle(endHour, endMinute)
        val remainingMinutes = ((window.endTime - now).inWholeMinutes).coerceAtLeast(0L)

        var sweepAngle = if (remainingMinutes >= 12 * 60L) {
            360f
        } else {
            positiveSweep(startAngle, endAngle)
        }
        var isIshaAfterMidnight = false
        var ishaAfterMidnightArc: PrayerArcSegment? = null

        if (window.prayerName == PrayerName.ISYA &&
            !window.isSyuruqForbidden &&
            window.endTime > window.startTime
        ) {
            val midpoint = window.startTime + ((window.endTime - window.startTime) / 2)
            if (now < midpoint) {
                val (midHour, midMinute) = resolveClockHourMinute(midpoint, timeZone, realSunAnchorMaghrib)
                val midAngle = timeToDialAngle(midHour, midMinute)
                val primaryMinutes = ((midpoint - now).inWholeMinutes).coerceAtLeast(0L)
                val primarySweep = if (primaryMinutes >= 12 * 60L) {
                    360f
                } else {
                    positiveSweep(startAngle, midAngle)
                }
                val secondMinutes = ((window.endTime - midpoint).inWholeMinutes).coerceAtLeast(0L)
                val rawSecondSweep = if (secondMinutes >= 12 * 60L) {
                    360f
                } else {
                    positiveSweep(midAngle, endAngle)
                }
                val clampedSecondSweep = rawSecondSweep.coerceAtMost((360f - primarySweep).coerceAtLeast(0f))
                sweepAngle = primarySweep
                if (clampedSecondSweep > 0f) {
                    ishaAfterMidnightArc = PrayerArcSegment(
                        startAngle = midAngle,
                        sweepAngle = clampedSecondSweep
                    )
                }
            } else {
                isIshaAfterMidnight = true
            }
        }

        val endTimeStr = "%02d:%02d".format(endHour, endMinute)
        val remainingStr = formatRemaining(remainingMinutes)

        val label = if (window.isSyuruqForbidden) {
            "Syuruq • Selesai $endTimeStr (-$remainingStr)"
        } else {
            "${window.prayerName.displayName} • Habis $endTimeStr (-$remainingStr)"
        }

        return PrayerArcState(
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            isWarning = window.isSyuruqForbidden || remainingMinutes < 30L,
            isSyuruq = window.isSyuruqForbidden,
            label = label,
            isIshaAfterMidnight = isIshaAfterMidnight,
            ishaAfterMidnightArc = ishaAfterMidnightArc
        )
    }

    fun calculateSyuruqDurationArc(
        syuruqStartTime: Instant,
        syuruqEndTime: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        realSunAnchorMaghrib: Instant? = null
    ): PrayerArcState {
        val (startHour, startMinute) = resolveClockHourMinute(syuruqStartTime, timeZone, realSunAnchorMaghrib)
        val (endHour, endMinute) = resolveClockHourMinute(syuruqEndTime, timeZone, realSunAnchorMaghrib)

        val startAngle = timeToDialAngle(startHour, startMinute)
        val endAngle = timeToDialAngle(endHour, endMinute)
        val rawSweep = endAngle - startAngle
        val normalizedSweep = if (rawSweep < 0f) rawSweep + 360f else rawSweep

        return PrayerArcState(
            startAngle = startAngle,
            sweepAngle = normalizedSweep.coerceAtLeast(3.5f),
            isWarning = true,
            isSyuruq = true,
            label = "Syuruq"
        )
    }

    fun formatWaitingDzuhurLabel(
        now: Instant,
        dzuhurTime: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        realSunAnchorMaghrib: Instant? = null
    ): String {
        val remainingMinutes = (dzuhurTime - now).inWholeMinutes.coerceAtLeast(0L)
        val (dzuhurHour, dzuhurMinute) = resolveClockHourMinute(dzuhurTime, timeZone, realSunAnchorMaghrib)
        val dzuhurStr = "%02d:%02d".format(dzuhurHour, dzuhurMinute)
        return "Menuju Dzuhur • $dzuhurStr (-${formatRemaining(remainingMinutes)})"
    }

    private fun positiveSweep(fromAngle: Float, toAngle: Float): Float {
        val rawSweep = toAngle - fromAngle
        return if (rawSweep < 0f) rawSweep + 360f else rawSweep
    }

    private fun formatRemaining(remainingMinutes: Long): String {
        val hours = remainingMinutes / 60L
        val mins = remainingMinutes % 60L
        return if (hours > 0) "${hours}j ${mins}m" else "${mins}m"
    }
}

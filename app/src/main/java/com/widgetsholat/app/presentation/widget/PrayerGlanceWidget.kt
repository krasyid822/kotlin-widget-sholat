package com.widgetsholat.app.presentation.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.widgetsholat.app.domain.model.DailyPrayerSchedule
import com.widgetsholat.app.domain.model.PrayerName
import com.widgetsholat.app.domain.repository.PrayerRepository
import com.widgetsholat.app.domain.repository.SettingsRepository
import com.widgetsholat.app.domain.util.CoordinateParser
import com.widgetsholat.app.domain.util.PrayerArcCalculator
import com.widgetsholat.app.presentation.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class PrayerGlanceWidget : GlanceAppWidget(), KoinComponent {

    private val settingsRepository: SettingsRepository by inject()
    private val prayerRepository: PrayerRepository by inject()

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(140.dp, 50.dp),
            DpSize(250.dp, 50.dp),
            DpSize(320.dp, 50.dp),
            DpSize(250.dp, 110.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = settingsRepository.settingsFlow.first()
        val coords = settings.coordinates
        val now = Instant.fromEpochMilliseconds(System.currentTimeMillis())
        val tz = TimeZone.currentSystemDefault()
        val today = now.toLocalDateTime(tz).date
        val schedule = coords?.let { prayerRepository.getScheduleForDate(today, it) }

        provideContent {
            GlanceTheme {
                if (schedule == null) {
                    EmptyLocationWidgetContent()
                } else {
                    ScheduleWidgetContent(schedule = schedule, now = now, tz = tz)
                }
            }
        }
    }

    @Composable
    private fun EmptyLocationWidgetContent() {
        val size = LocalSize.current
        val isWideShort = size.width >= 240.dp && size.height < 100.dp

        if (isWideShort) {
            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(GlanceTheme.colors.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lokasi belum diatur",
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Button(
                    text = "Atur Lokasi",
                    onClick = actionStartActivity<MainActivity>()
                )
            }
        } else {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(GlanceTheme.colors.surface)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Lokasi belum diatur",
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp)
                )
                Spacer(modifier = GlanceModifier.height(8.dp))
                Button(
                    text = "Atur Lokasi",
                    onClick = actionStartActivity<MainActivity>()
                )
            }
        }
    }

    @Composable
    private fun ScheduleWidgetContent(
        schedule: DailyPrayerSchedule,
        now: Instant,
        tz: TimeZone
    ) {
        val size = LocalSize.current
        val isExpanded = size.height >= 100.dp
        val isWideShort = size.width >= 240.dp && size.height < 100.dp
        val activeWindow = schedule.resolveActiveWindow(now)
        val locationLabel = schedule.coordinates.label.ifBlank {
            CoordinateParser.format(schedule.coordinates)
        }
        val statusText = when {
            activeWindow?.isSyuruqForbidden == true ->
                "Syuruq (Larangan) • Selesai ${formatTime(schedule.syuruqEndTime, tz)}"
            activeWindow != null ->
                "${activeWindow.prayerName.displayName} • Habis ${formatTime(activeWindow.endTime, tz)}"
            now >= schedule.syuruqEndTime && now < schedule.dzuhur ->
                PrayerArcCalculator.formatWaitingDzuhurLabel(now, schedule.dzuhur, tz)
            else ->
                "Menuju Subuh • ${formatTime(schedule.subuh, tz)}"
        }

        val isSyuruqActive = activeWindow?.isSyuruqForbidden == true
        val activePrayer = if (!isSyuruqActive) activeWindow?.prayerName else null
        val prayerItems = listOf(
            PrayerCellData("Subuh", formatTime(schedule.subuh, tz), activePrayer == PrayerName.SUBUH),
            PrayerCellData("Syuruq", formatTime(schedule.syuruqStartTime, tz), isSyuruqActive),
            PrayerCellData("Dzuhur", formatTime(schedule.dzuhur, tz), activePrayer == PrayerName.DZUHUR),
            PrayerCellData("Ashar", formatTime(schedule.ashar, tz), activePrayer == PrayerName.ASHAR),
            PrayerCellData("Maghrib", formatTime(schedule.maghrib, tz), activePrayer == PrayerName.MAGHRIB),
            PrayerCellData("Isya", formatTime(schedule.isya, tz), activePrayer == PrayerName.ISYA)
        )

        val rootModifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .clickable(actionStartActivity<MainActivity>())

        when {
            isExpanded -> {
                Column(modifier = rootModifier.padding(12.dp)) {
                    Text(
                        text = locationLabel,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = statusText,
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        prayerItems.take(3).forEach { item ->
                            PrayerCell(
                                name = item.name,
                                time = item.time,
                                isActive = item.isActive,
                                compact = false,
                                modifier = GlanceModifier.defaultWeight()
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        prayerItems.drop(3).forEach { item ->
                            PrayerCell(
                                name = item.name,
                                time = item.time,
                                isActive = item.isActive,
                                compact = false,
                                modifier = GlanceModifier.defaultWeight()
                            )
                        }
                    }
                }
            }

            isWideShort -> {
                Column(
                    modifier = rootModifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusText,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = GlanceTheme.colors.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = locationLabel,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 10.sp
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        prayerItems.forEach { item ->
                            PrayerCell(
                                name = item.name,
                                time = item.time,
                                isActive = item.isActive,
                                compact = true,
                                modifier = GlanceModifier.defaultWeight()
                            )
                        }
                    }
                }
            }

            else -> {
                Column(
                    modifier = rootModifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = locationLabel,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = statusText,
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 2
                    )
                }
            }
        }
    }

    private data class PrayerCellData(
        val name: String,
        val time: String,
        val isActive: Boolean
    )

    @Composable
    private fun PrayerCell(
        name: String,
        time: String,
        isActive: Boolean,
        compact: Boolean,
        modifier: GlanceModifier
    ) {
        val labelColor = if (isActive) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant
        val timeColor = if (isActive) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface
        Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = name,
                style = TextStyle(
                    color = labelColor,
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                ),
                maxLines = 1
            )
            Text(
                text = time,
                style = TextStyle(
                    color = timeColor,
                    fontSize = if (compact) 11.sp else 12.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }

    private fun formatTime(instant: Instant, tz: TimeZone): String {
        val local = instant.toLocalDateTime(tz)
        return "%02d:%02d".format(local.hour, local.minute)
    }
}

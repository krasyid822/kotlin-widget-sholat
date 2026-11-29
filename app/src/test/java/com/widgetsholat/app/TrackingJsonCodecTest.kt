package com.widgetsholat.app

import com.widgetsholat.app.domain.model.PrayerName
import com.widgetsholat.app.domain.model.PrayerTrackingSession
import com.widgetsholat.app.domain.model.TrackingCategory
import com.widgetsholat.app.domain.model.TrackingExecutionMode
import com.widgetsholat.app.domain.model.TrackingLocation
import com.widgetsholat.app.domain.model.TrackingStatus
import com.widgetsholat.app.domain.util.TrackingJsonCodec
import java.io.File
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingJsonCodecTest {

    @Test
    fun `encode and decode round-trip preserves completed and in-progress sessions`() {
        val sessions = listOf(
            PrayerTrackingSession(
                id = 42L,
                date = LocalDate.parse("2026-11-29"),
                prayerName = PrayerName.DZUHUR,
                prayerStartTime = Instant.parse("2026-11-29T05:10:00Z"),
                prayerEndTime = Instant.parse("2026-11-29T08:30:00Z"),
                p0Timestamp = Instant.parse("2026-11-29T05:25:00Z"),
                p1Mode = TrackingExecutionMode.JAMAAH,
                p2Location = TrackingLocation.MASJID,
                category = TrackingCategory.JAMAAH_MASJID,
                status = TrackingStatus.COMPLETED
            ),
            PrayerTrackingSession(
                id = 43L,
                date = LocalDate.parse("2026-11-29"),
                prayerName = PrayerName.ASHAR,
                prayerStartTime = Instant.parse("2026-11-29T08:30:00Z"),
                prayerEndTime = Instant.parse("2026-11-29T11:05:00Z"),
                status = TrackingStatus.IN_PROGRESS
            )
        )

        val json = TrackingJsonCodec.encode(
            sessions = sessions,
            exportedAt = Instant.parse("2026-11-29T14:30:00Z")
        )
        val decoded = TrackingJsonCodec.decode(json)

        assertEquals(2, decoded.size)
        assertEquals(sessions[0].copy(id = 0L), decoded[0])
        assertEquals(sessions[1].copy(id = 0L), decoded[1])
        assertNull(decoded[1].p0Timestamp)
        assertNull(decoded[1].category)
    }

    @Test
    fun `decode auto-evaluates category when omitted on completed session`() {
        val json = """
            {
              "schemaVersion": 1,
              "sessions": [
                {
                  "date": "2026-11-29",
                  "prayerName": "MAGHRIB",
                  "prayerStartTime": "2026-11-29T11:05:00Z",
                  "prayerEndTime": "2026-11-29T12:15:00Z",
                  "p0Timestamp": "2026-11-29T11:12:00Z",
                  "p1Mode": "SENDIRI",
                  "p2Location": "MASJID",
                  "category": null,
                  "status": "COMPLETED"
                }
              ]
            }
        """.trimIndent()

        val decoded = TrackingJsonCodec.decode(json)
        assertEquals(1, decoded.size)
        assertEquals(TrackingCategory.SENDIRI_MASJID, decoded[0].category)
    }

    @Test
    fun `decode parses root json example file`() {
        val candidates = listOf(
            File("json.example"),
            File("../json.example")
        )
        val exampleFile = candidates.firstOrNull { it.exists() }
            ?: error("json.example tidak ditemukan dari working directory test.")

        val decoded = TrackingJsonCodec.decode(exampleFile.readText(Charsets.UTF_8))
        assertEquals(3, decoded.size)
        assertEquals(TrackingCategory.JAMAAH_MASJID, decoded[0].category)
        assertEquals(TrackingCategory.QODHO, decoded[1].category)
        assertEquals(TrackingStatus.IN_PROGRESS, decoded[2].status)
    }

    @Test
    fun `decode rejects malformed json and unsupported schemaVersion`() {
        assertThrows(IllegalArgumentException::class.java) {
            TrackingJsonCodec.decode("{ invalid json")
        }

        val badVersion = assertThrows(IllegalArgumentException::class.java) {
            TrackingJsonCodec.decode("""{"schemaVersion": 99, "sessions": []}""")
        }
        assertTrue(badVersion.message?.contains("99") == true)

        assertThrows(IllegalArgumentException::class.java) {
            TrackingJsonCodec.decode(
                """
                {
                  "schemaVersion": 1,
                  "sessions": [
                    {
                      "date": "2026-11-29",
                      "prayerName": "INVALID_PRAYER",
                      "prayerStartTime": "2026-11-29T05:10:00Z",
                      "prayerEndTime": "2026-11-29T08:30:00Z",
                      "status": "COMPLETED"
                    }
                  ]
                }
                """.trimIndent()
            )
        }
    }
}

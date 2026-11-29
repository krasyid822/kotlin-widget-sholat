package com.widgetsholat.app.domain.util

import com.widgetsholat.app.domain.model.PrayerName
import com.widgetsholat.app.domain.model.PrayerTrackingSession
import com.widgetsholat.app.domain.model.TrackingCategory
import com.widgetsholat.app.domain.model.TrackingExecutionMode
import com.widgetsholat.app.domain.model.TrackingLocation
import com.widgetsholat.app.domain.model.TrackingStatus
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

/**
 * Pure-Kotlin JSON codec for exporting and importing [PrayerTrackingSession] records.
 */
object TrackingJsonCodec {
    const val CURRENT_SCHEMA_VERSION = 1
    const val SOURCE_APP = "kotlin-widget-sholat"

    fun encode(sessions: List<PrayerTrackingSession>, exportedAt: Instant): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"schemaVersion\": ").append(CURRENT_SCHEMA_VERSION).append(",\n")
        sb.append("  \"exportedAt\": ").append(jsonString(exportedAt.toString())).append(",\n")
        sb.append("  \"source\": ").append(jsonString(SOURCE_APP)).append(",\n")
        sb.append("  \"sessions\": [")
        if (sessions.isEmpty()) {
            sb.append("]\n")
        } else {
            sb.append("\n")
            sessions.forEachIndexed { index, session ->
                sb.append("    {\n")
                sb.append("      \"date\": ").append(jsonString(session.date.toString())).append(",\n")
                sb.append("      \"prayerName\": ").append(jsonString(session.prayerName.name)).append(",\n")
                sb.append("      \"prayerStartTime\": ").append(jsonString(session.prayerStartTime.toString())).append(",\n")
                sb.append("      \"prayerEndTime\": ").append(jsonString(session.prayerEndTime.toString())).append(",\n")
                sb.append("      \"p0Timestamp\": ").append(nullableJsonString(session.p0Timestamp?.toString())).append(",\n")
                sb.append("      \"p1Mode\": ").append(nullableJsonString(session.p1Mode?.name)).append(",\n")
                sb.append("      \"p2Location\": ").append(nullableJsonString(session.p2Location?.name)).append(",\n")
                sb.append("      \"category\": ").append(nullableJsonString(session.category?.name)).append(",\n")
                sb.append("      \"status\": ").append(jsonString(session.status.name)).append("\n")
                sb.append("    }")
                if (index < sessions.lastIndex) sb.append(",")
                sb.append("\n")
            }
            sb.append("  ]\n")
        }
        sb.append("}")
        return sb.toString()
    }

    fun decode(json: String): List<PrayerTrackingSession> {
        val root = JsonParser(json).parseRootObject()
        val versionVal = root["schemaVersion"]
            ?: throw IllegalArgumentException("Field 'schemaVersion' tidak ditemukan.")
        val version = (versionVal as? Number)?.toInt()
            ?: throw IllegalArgumentException("Field 'schemaVersion' harus berupa angka.")
        if (version != CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException(
                "Versi skema $version tidak didukung. Versi yang didukung: $CURRENT_SCHEMA_VERSION."
            )
        }

        val rawSessions = root["sessions"] as? List<*>
            ?: throw IllegalArgumentException("Field 'sessions' harus berupa array JSON.")

        return rawSessions.mapIndexed { index, item ->
            val obj = item as? Map<*, *>
                ?: throw IllegalArgumentException("Elemen sessions[$index] harus berupa objek JSON.")
            parseSession(obj, index)
        }
    }

    private fun parseSession(obj: Map<*, *>, index: Int): PrayerTrackingSession {
        val dateStr = requireString(obj, "date", index)
        val date = runCatching { LocalDate.parse(dateStr) }.getOrElse {
            throw IllegalArgumentException("sessions[$index].date tidak valid: '$dateStr'.")
        }

        val prayerNameStr = requireString(obj, "prayerName", index)
        val prayerName = parseEnum<PrayerName>(prayerNameStr, "prayerName", index)

        val startStr = requireString(obj, "prayerStartTime", index)
        val prayerStartTime = parseInstant(startStr, "prayerStartTime", index)

        val endStr = requireString(obj, "prayerEndTime", index)
        val prayerEndTime = parseInstant(endStr, "prayerEndTime", index)

        val statusStr = requireString(obj, "status", index)
        val status = parseEnum<TrackingStatus>(statusStr, "status", index)

        val p0Timestamp = optionalString(obj, "p0Timestamp", index)?.let {
            parseInstant(it, "p0Timestamp", index)
        }
        val p1Mode = optionalString(obj, "p1Mode", index)?.let {
            parseEnum<TrackingExecutionMode>(it, "p1Mode", index)
        }
        val p2Location = optionalString(obj, "p2Location", index)?.let {
            parseEnum<TrackingLocation>(it, "p2Location", index)
        }
        val parsedCategory = optionalString(obj, "category", index)?.let {
            parseEnum<TrackingCategory>(it, "category", index)
        }

        val category = if (
            status == TrackingStatus.COMPLETED &&
            parsedCategory == null &&
            p0Timestamp != null &&
            p1Mode != null &&
            p2Location != null
        ) {
            PrayerTrackingEvaluator.evaluate(
                p0Timestamp = p0Timestamp,
                prayerEndTime = prayerEndTime,
                p1Mode = p1Mode,
                p2Location = p2Location
            )
        } else {
            parsedCategory
        }

        return PrayerTrackingSession(
            id = 0L,
            date = date,
            prayerName = prayerName,
            prayerStartTime = prayerStartTime,
            prayerEndTime = prayerEndTime,
            p0Timestamp = p0Timestamp,
            p1Mode = p1Mode,
            p2Location = p2Location,
            category = category,
            status = status
        )
    }

    private fun requireString(obj: Map<*, *>, key: String, index: Int): String {
        val value = obj[key]
            ?: throw IllegalArgumentException("sessions[$index].$key wajib diisi.")
        return value as? String
            ?: throw IllegalArgumentException("sessions[$index].$key harus berupa string.")
    }

    private fun optionalString(obj: Map<*, *>, key: String, index: Int): String? {
        val value = obj[key] ?: return null
        return value as? String
            ?: throw IllegalArgumentException("sessions[$index].$key harus berupa string atau null.")
    }

    private fun parseInstant(raw: String, field: String, index: Int): Instant =
        runCatching { Instant.parse(raw) }.getOrElse {
            throw IllegalArgumentException("sessions[$index].$field bukan timestamp ISO-8601 yang valid: '$raw'.")
        }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String, field: String, index: Int): T =
        runCatching { enumValueOf<T>(raw) }.getOrElse {
            throw IllegalArgumentException("sessions[$index].$field memiliki nilai tidak dikenal: '$raw'.")
        }

    private fun nullableJsonString(value: String?): String =
        if (value == null) "null" else jsonString(value)

    private fun jsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseRootObject(): Map<String, Any?> {
            skipWhitespace()
            val value = parseValue()
            skipWhitespace()
            if (pos != input.length) {
                throw IllegalArgumentException("Karakter tidak terduga pada posisi $pos.")
            }
            @Suppress("UNCHECKED_CAST")
            return value as? Map<String, Any?>
                ?: throw IllegalArgumentException("Root JSON harus berupa objek.")
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) {
                throw IllegalArgumentException("JSON berakhir tidak terduga pada posisi $pos.")
            }
            return when (val ch = input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Karakter tidak valid '$ch' pada posisi $pos.")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            skipWhitespace()
            val map = linkedMapOf<String, Any?>()
            if (peek('}')) {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (!peek('"')) {
                    throw IllegalArgumentException("Kunci objek harus berupa string pada posisi $pos.")
                }
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when {
                    peek(',') -> pos++
                    peek('}') -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Diharapkan ',' atau '}' pada posisi $pos.")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (peek(']')) {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                when {
                    peek(',') -> pos++
                    peek(']') -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Diharapkan ',' atau ']' pada posisi $pos.")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) {
                            throw IllegalArgumentException("Escape sequence tidak lengkap pada posisi $pos.")
                        }
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) {
                                    throw IllegalArgumentException("Unicode escape tidak lengkap pada posisi $pos.")
                                }
                                val hex = input.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Unicode escape tidak valid '\\u$hex'.")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Escape tidak dikenal '\\$esc' pada posisi $pos.")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("String tidak ditutup dengan tanda kutip.")
        }

        private fun parseBoolean(): Boolean {
            return if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Nilai boolean tidak valid pada posisi $pos.")
            }
        }

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Nilai null tidak valid pada posisi $pos.")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek('-')) pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isDecimal = false
            if (pos < input.length && input[pos] == '.') {
                isDecimal = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isDecimal = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val raw = input.substring(start, pos)
            return if (isDecimal) {
                raw.toDoubleOrNull() ?: throw IllegalArgumentException("Angka tidak valid: '$raw'.")
            } else {
                raw.toLongOrNull() ?: throw IllegalArgumentException("Angka tidak valid: '$raw'.")
            }
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }

        private fun peek(expected: Char): Boolean = pos < input.length && input[pos] == expected

        private fun expect(expected: Char) {
            if (pos >= input.length || input[pos] != expected) {
                throw IllegalArgumentException("Diharapkan '$expected' pada posisi $pos.")
            }
            pos++
        }
    }
}

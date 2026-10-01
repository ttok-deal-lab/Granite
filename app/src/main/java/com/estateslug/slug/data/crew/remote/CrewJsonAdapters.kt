package com.estateslug.slug.data.crew.remote

import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/*
 * 임장크루 API의 날짜·시각 읽기. Swagger는 LocalTime을 {hour, minute, second, nano} 객체로 적어 두었고,
 * Spring 기본 설정이면 "10:00:00" 문자열로 온다. 설정에 따라 [2024, 6, 15] 같은 배열로 올 수도 있어 셋 다 받는다.
 * 읽지 못한 값은 null로 두고 매퍼가 대신할 값을 정한다 — 한 필드 때문에 응답 전체가 실패하지 않게.
 * 앱은 이 값들을 서버로 보내지 않으므로(요청은 문자열로 만든다) 쓰기는 ISO 문자열로만 둔다.
 */

/** "10:00", "10:00:00", "10:00:00.123", {hour, minute, second, nano}, [10, 0] */
internal class CrewLocalTimeAdapter : TypeAdapter<LocalTime>() {
    override fun write(out: JsonWriter, value: LocalTime?) {
        if (value == null) out.nullValue() else out.value(value.toString())
    }

    override fun read(reader: JsonReader): LocalTime? = when (reader.peek()) {
        JsonToken.NULL -> reader.nextNull().let { null }
        JsonToken.STRING -> parseTime(reader.nextString())
        JsonToken.BEGIN_OBJECT -> readObject(reader)
        JsonToken.BEGIN_ARRAY -> readNumbers(reader).let { n ->
            if (n.size >= 2) timeOf(n[0], n[1], n.getOrElse(2) { 0 }, n.getOrElse(3) { 0 }) else null
        }
        else -> reader.skipValue().let { null }
    }

    private fun readObject(reader: JsonReader): LocalTime? {
        var hour: Int? = null
        var minute = 0
        var second = 0
        var nano = 0
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (reader.peek() != JsonToken.NUMBER) {
                reader.skipValue()
                continue
            }
            when (name) {
                "hour" -> hour = reader.nextInt()
                "minute" -> minute = reader.nextInt()
                "second" -> second = reader.nextInt()
                "nano" -> nano = reader.nextInt()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return hour?.let { timeOf(it, minute, second, nano) }
    }

    private fun timeOf(hour: Int, minute: Int, second: Int, nano: Int): LocalTime? =
        runCatching { LocalTime.of(hour, minute, second, nano) }.getOrNull()

    private fun parseTime(text: String): LocalTime? =
        runCatching { LocalTime.parse(text.trim()) }.getOrNull()
}

/** "2024-06-15", [2024, 6, 15] */
internal class CrewLocalDateAdapter : TypeAdapter<LocalDate>() {
    override fun write(out: JsonWriter, value: LocalDate?) {
        if (value == null) out.nullValue() else out.value(value.toString())
    }

    override fun read(reader: JsonReader): LocalDate? = when (reader.peek()) {
        JsonToken.NULL -> reader.nextNull().let { null }
        JsonToken.STRING -> reader.nextString().trim().let { text ->
            runCatching { LocalDate.parse(text.take(DATE_LENGTH)) }.getOrNull()
        }
        JsonToken.BEGIN_ARRAY -> readNumbers(reader).let { n ->
            if (n.size >= 3) runCatching { LocalDate.of(n[0], n[1], n[2]) }.getOrNull() else null
        }
        else -> reader.skipValue().let { null }
    }
}

/** "2024-06-10T23:00:00", "2024-06-10T23:00:00.123456", "2024-06-10 23:00", 시간대 붙은 값, [2024, 6, 10, 23, 0] */
internal class CrewDateTimeAdapter : TypeAdapter<LocalDateTime>() {
    override fun write(out: JsonWriter, value: LocalDateTime?) {
        if (value == null) out.nullValue() else out.value(value.toString())
    }

    override fun read(reader: JsonReader): LocalDateTime? = when (reader.peek()) {
        JsonToken.NULL -> reader.nextNull().let { null }
        JsonToken.STRING -> parseCrewDateTime(reader.nextString())
        JsonToken.BEGIN_ARRAY -> readNumbers(reader).let { n ->
            if (n.size >= 3) {
                runCatching {
                    LocalDateTime.of(
                        n[0], n[1], n[2],
                        n.getOrElse(3) { 0 }, n.getOrElse(4) { 0 }, n.getOrElse(5) { 0 }, n.getOrElse(6) { 0 },
                    )
                }.getOrNull()
            } else {
                null
            }
        }
        else -> reader.skipValue().let { null }
    }
}

/** 서버 시각 문자열을 한국 시각으로 읽는다. 시간대가 붙어 있으면 한국 시각으로 옮긴다 */
internal fun parseCrewDateTime(raw: String): LocalDateTime? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    try {
        return LocalDateTime.parse(text)
    } catch (_: DateTimeParseException) {
    }
    try {
        return OffsetDateTime.parse(text).atZoneSameInstant(SEOUL).toLocalDateTime()
    } catch (_: DateTimeParseException) {
    }
    for (formatter in SPACE_FORMATS) {
        try {
            return LocalDateTime.parse(text, formatter)
        } catch (_: DateTimeParseException) {
        }
    }
    return runCatching { LocalDate.parse(text.take(DATE_LENGTH)).atStartOfDay() }.getOrNull()
}

private fun readNumbers(reader: JsonReader): List<Int> {
    val numbers = mutableListOf<Int>()
    reader.beginArray()
    while (reader.hasNext()) {
        if (reader.peek() == JsonToken.NUMBER) numbers += reader.nextInt() else reader.skipValue()
    }
    reader.endArray()
    return numbers
}

private const val DATE_LENGTH = 10
private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
private val SPACE_FORMATS = listOf(
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
)

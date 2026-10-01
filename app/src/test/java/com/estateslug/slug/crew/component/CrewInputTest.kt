package com.estateslug.slug.crew.component

import androidx.compose.ui.text.AnnotatedString
import com.estateslug.slug.ui.component.calendar.CalendarSelection
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CrewInputTest {

    @Test
    fun `참가비는 천 단위 쉼표로 보이고 커서 위치가 맞게 옮겨진다`() {
        val transformed = ThousandsSeparatorTransformation.filter(AnnotatedString("20000"))
        assertEquals("20,000", transformed.text.text)
        assertEquals(6, transformed.offsetMapping.originalToTransformed(5))
        assertEquals(0, transformed.offsetMapping.originalToTransformed(0))
        assertEquals(2, transformed.offsetMapping.transformedToOriginal(3))
        assertEquals("1,234,567", ThousandsSeparatorTransformation.filter(AnnotatedString("1234567")).text.text)
        assertEquals("500", ThousandsSeparatorTransformation.filter(AnnotatedString("500")).text.text)
    }

    @Test
    fun `기간 선택은 시작 다음 끝을 고르고 앞날을 누르면 새로 시작한다`() {
        val day = LocalDate.of(2026, 10, 10)
        val empty = CalendarSelection.Range(null, null)
        val started = empty.select(day)
        assertEquals(CalendarSelection.Range(day, null), started)
        val complete = started.select(day.plusDays(5))
        assertEquals(CalendarSelection.Range(day, day.plusDays(5)), complete)
        assertEquals(CalendarSelection.Range(day.plusDays(1), null), complete.select(day.plusDays(1)))
        assertEquals(CalendarSelection.Range(day.minusDays(1), null), started.select(day.minusDays(1)))
    }
}

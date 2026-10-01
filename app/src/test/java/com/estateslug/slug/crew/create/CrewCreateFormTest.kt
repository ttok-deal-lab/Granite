package com.estateslug.slug.crew.create

import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.CrewEditScope
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRegion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CrewCreateFormTest {

    private val today = LocalDate.of(2026, 9, 29)
    private val meeting = today.plusDays(20)

    /** 서버 기준(장소를 글자로 받는다)으로 필수 항목을 다 채운 폼 */
    private val complete = CrewCreateForm(
        title = "망원 시장 임장",
        region = CrewRegion("서울", "마포구"),
        properties = listOf(CrewProperty("9005", "아현 래미안푸르지오", "서울 마포구 마포대로 195")),
        placeText = "망원역 2번 출구 앞",
        meetingDate = meeting,
        meetingTime = LocalTime.of(10, 0),
        meetingEndTime = LocalTime.of(12, 0),
        recruitEnd = meeting.minusDays(1),
        capacity = "10",
        fee = "20000",
    )

    private fun CrewCreateForm.canCreate(placeSearch: Boolean = false) =
        isComplete(placeSearch = placeSearch, scope = CrewEditScope.FULL, today = today)

    private fun CrewCreateForm.canEditSchedule() =
        isComplete(placeSearch = false, scope = CrewEditScope.SCHEDULE, today = today)

    @Test
    fun `필수 항목이 다 차면 만들 수 있다`() {
        assertTrue(complete.canCreate())
    }

    @Test
    fun `장소는 글자로 받으면 글자가, 주소 검색이면 고른 주소가 있어야 한다`() {
        assertFalse(complete.copy(placeText = "  ").canCreate())
        assertFalse(complete.canCreate(placeSearch = true))
        val searched = complete.copy(
            placeText = "",
            place = AddressResult("서울 마포구 신촌로 270", "서울 마포구 아현동 613", 37.5571, 126.9559),
        )
        assertTrue(searched.canCreate(placeSearch = true))
        assertFalse(searched.canCreate(placeSearch = false))
    }

    @Test
    fun `대상 매물은 1곳에서 10곳까지다`() {
        val ten = (1..10).map { CrewProperty("p$it", "매물 $it", "") }
        assertFalse(complete.copy(properties = emptyList()).canCreate())
        assertTrue(complete.copy(properties = ten).canCreate())
        assertFalse(complete.copy(properties = ten + CrewProperty("p11", "매물 11", "")).canCreate())
    }

    @Test
    fun `끝나는 시간은 시작 시간보다 늦어야 한다`() {
        assertFalse(complete.copy(meetingEndTime = null).canCreate())
        assertFalse(complete.copy(meetingEndTime = LocalTime.of(10, 0)).canCreate())
        assertFalse(complete.copy(meetingEndTime = LocalTime.of(9, 50)).canCreate())
        assertTrue(complete.copy(meetingEndTime = LocalTime.of(10, 10)).canCreate())
    }

    @Test
    fun `모집은 임장 전날까지 끝나야 한다`() {
        assertFalse(complete.copy(recruitEnd = null).canCreate())
        assertFalse(complete.copy(recruitEnd = meeting).canCreate())
        assertTrue(complete.copy(recruitEnd = meeting.minusDays(1)).canCreate())
    }

    @Test
    fun `마감일은 오늘로부터 3일 뒤부터 29일 뒤까지 고른다`() {
        val far = complete.copy(meetingDate = today.plusDays(40))
        assertFalse(far.copy(recruitEnd = today.plusDays(2)).canCreate())
        assertTrue(far.copy(recruitEnd = today.plusDays(3)).canCreate())
        assertTrue(far.copy(recruitEnd = today.plusDays(29)).canCreate())
        assertFalse(far.copy(recruitEnd = today.plusDays(30)).canCreate())
        assertFalse(far.copy(recruitEnd = today.plusDays(2)).isRecruitEndValid(today))
    }

    @Test
    fun `모집인원은 2명에서 30명까지다`() {
        assertFalse(complete.copy(capacity = "1").canCreate())
        assertTrue(complete.copy(capacity = "2").canCreate())
        assertTrue(complete.copy(capacity = "30").canCreate())
        assertFalse(complete.copy(capacity = "31").canCreate())
        assertFalse(complete.copy(capacity = "").canCreate())
    }

    @Test
    fun `참가비는 0원보다 커야 한다`() {
        assertFalse(complete.copy(fee = "0").canCreate())
        assertFalse(complete.copy(fee = "").canCreate())
    }

    @Test
    fun `제목·지역·일시가 비면 만들 수 없다`() {
        assertFalse(complete.copy(title = "  ").canCreate())
        assertFalse(complete.copy(region = null).canCreate())
        assertFalse(complete.copy(meetingDate = null).canCreate())
        assertFalse(complete.copy(meetingTime = null).canCreate())
    }

    @Test
    fun `모집을 시작한 뒤에는 일시와 장소만 본다`() {
        // 나머지는 불러온 값을 그대로 보내므로 비었거나 범위를 벗어나도 막지 않는다
        val loaded = complete.copy(title = "", properties = emptyList(), recruitEnd = today.minusDays(1), capacity = "", fee = "")
        assertTrue(loaded.canEditSchedule())
        assertFalse(loaded.copy(placeText = "").canEditSchedule())
        assertFalse(loaded.copy(meetingEndTime = null).canEditSchedule())
        assertFalse(loaded.copy(meetingEndTime = LocalTime.of(9, 0)).canEditSchedule())
    }

    @Test
    fun `수정할 수 없는 크루는 제출할 수 없다`() {
        assertFalse(complete.isComplete(placeSearch = false, scope = CrewEditScope.NONE, today = today))
    }
}

package com.estateslug.slug.crew.create

import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CrewCreateFormSnapshotTest {

    @Test
    fun `저장했다 되살린 폼은 입력과 같다`() {
        val form = CrewCreateForm(
            title = "망원 시장 임장",
            introduction = "여러 줄\n소개",
            region = CrewRegion("서울", "마포구"),
            properties = listOf(
                CrewProperty("9005", "아현 래미안푸르지오", "서울 마포구 마포대로 195"),
                // 이름을 받지 못한 매물(id를 이름으로 둔다)도 순서대로 남는다
                CrewProperty("9001", "9001", ""),
            ),
            place = AddressResult("서울 마포구 신촌로 270", "서울 마포구 아현동 613", 37.5571, 126.9559),
            placeDetail = "1번 출구",
            placeText = "망원역 2번 출구 앞",
            meetingDate = LocalDate.of(2026, 10, 19),
            meetingTime = LocalTime.of(10, 30),
            meetingEndTime = LocalTime.of(12, 50),
            recruitEnd = LocalDate.of(2026, 10, 9),
            capacity = "10",
            fee = "20000",
            operationNotice = "편한 운동화\n물 챙기기",
            analysisItems = listOf(CrewAnalysisItem.COMMERCIAL, CrewAnalysisItem.PRICE),
            analysisNotes = mapOf(CrewAnalysisItem.COMMERCIAL to "상가 공실 세기"),
        )
        assertEquals(form, CrewCreateFormSnapshot.decode(CrewCreateFormSnapshot.encode(form)))
    }

    @Test
    fun `빈 폼도 그대로 되살린다`() {
        val form = CrewCreateForm()
        assertEquals(form, CrewCreateFormSnapshot.decode(CrewCreateFormSnapshot.encode(form)))
    }

    @Test
    fun `모집기간을 받던 때 저장한 값도 읽는다`() {
        // 예전 칸(모집 시작일·마감일)은 모르는 칸이라 버리고 나머지를 되살린다
        val old = """{"title":"망원 시장 임장","periodStartEpochDay":20729,"periodEndEpochDay":20735,"capacity":"10"}"""
        val form = CrewCreateFormSnapshot.decode(old)
        assertEquals("망원 시장 임장", form.title)
        assertEquals("10", form.capacity)
        assertNull(form.recruitEnd)
    }
}

package com.estateslug.slug.data.crew.mock

import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.CrewPlace
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderApplication
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.MyReportKind
import com.estateslug.slug.domain.crew.PaymentMethod
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.domain.crew.PaymentRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class MockCrewRepositoryTest {

    private val clock = Clock.fixed(Instant.parse("2026-09-29T01:00:00Z"), ZoneId.of("Asia/Seoul"))

    private fun TestScope.repository() = MockCrewRepository(backgroundScope, clock)

    private val today: LocalDate = LocalDate.now(clock)

    private val application = LeaderApplication(
        profileImageUri = "content://image",
        portfolio = CrewFile("content://report", "report.pdf"),
        introduction = "관악구 재개발 임장을 엽니다",
        links = listOf("https://blog"),
        contact = "010-1234-5678",
        careers = emptyList(),
        activityRegion = "서울 관악구",
        investmentYears = 5,
        investmentAssets = 500_000_000L,
    )

    /** 이 크루의 값으로 만든 입력. 모집 마감은 오늘부터 [recruitEndDays]일 뒤 */
    private fun draftFrom(
        crew: Crew,
        meetingAt: LocalDateTime = today.plusDays(20).atTime(10, 0),
        recruitEndDays: Long = 5,
        title: String = crew.title,
        place: CrewPlace = CrewPlace("서울대입구역 3번 출구"),
    ) = CrewDraft(
        title = title,
        introduction = crew.introduction,
        region = crew.region,
        place = place,
        meetingAt = meetingAt,
        meetingEndAt = meetingAt.plusHours(3),
        recruitEnd = today.plusDays(recruitEndDays),
        capacity = crew.capacity,
        fee = crew.fee,
        analysisItems = crew.analysisItems,
        analysisNotes = crew.analysisNotes,
        operationNotice = "운동화를 신고 오세요",
        propertyIds = listOf("9001"),
    )

    private suspend fun TestScope.approvedRepository(): MockCrewRepository {
        val repository = repository()
        repository.applyLeader(application)
        advanceTimeBy(MockCrewRepository.APPROVAL_DELAY_MS + 1)
        runCurrent()
        return repository
    }

    @Test
    fun `크루장 신청은 심사 중이 되고 정해진 시간 뒤 승인된다`() = runTest {
        val repository = repository()
        assertTrue(repository.applyLeader(application).isSuccess)
        assertEquals(LeaderQualification.PENDING, repository.leaderStatus.value.qualification)

        advanceTimeBy(MockCrewRepository.APPROVAL_DELAY_MS + 1)
        runCurrent()
        assertEquals(LeaderQualification.APPROVED, repository.leaderStatus.value.qualification)
    }

    @Test
    fun `승인 전에는 크루를 만들 수 없다`() = runTest {
        val repository = repository()
        val result = repository.createCrew(draftFrom(repository.crews.value.first()))
        assertEquals(CrewException.Reason.NOT_ALLOWED, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `참가 결제는 인원을 늘리고 크루원이 된다`() = runTest {
        val repository = repository()
        val receipt = repository.pay(join("crew-jamsil")).getOrThrow()
        assertEquals(20_000, receipt.amount)
        val crew = repository.crew("crew-jamsil").first()!!
        assertEquals(CrewRole.MEMBER, crew.myRole)
        assertEquals(6, crew.participantCount)
        assertEquals(receipt, repository.receipt(receipt.id).first())
    }

    @Test
    fun `마지막 자리를 먼저 빼앗기면 결제가 실패하고 모집이 마감된다`() = runTest {
        val repository = repository()
        val result = repository.pay(join(MockCrewSeed.RACE_CREW_ID))
        assertEquals(CrewException.Reason.SEAT_TAKEN, (result.exceptionOrNull() as CrewException).reason)
        assertEquals(CrewStatus.CLOSED, repository.crew(MockCrewSeed.RACE_CREW_ID).first()!!.status)
    }

    @Test
    fun `참가 취소는 인원을 줄이고 일반 사용자로 돌아간다`() = runTest {
        val repository = repository()
        assertTrue(repository.cancelParticipation("crew-sillim").isSuccess)
        val crew = repository.crew("crew-sillim").first()!!
        assertEquals(CrewRole.GUEST, crew.myRole)
        assertEquals(5, crew.participantCount)
    }

    @Test
    fun `크루장이 아니면 대댓글을 달 수 없다`() = runTest {
        val repository = repository()
        val result = repository.addReply("crew-jamsil", "cm-2", "답글")
        assertEquals(CrewException.Reason.NOT_ALLOWED, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `크루원은 크루장 보고서를 할인가로 사고 내 보고서 목록에 나온다`() = runTest {
        val repository = repository()
        val receipt = repository.pay(
            PaymentRequest(MockCrewSeed.FINISHED_CREW_ID, PaymentPurpose.LEADER_REPORT, PaymentMethod.KAKAO_PAY, null, 0),
        ).getOrThrow()
        assertEquals(MockCrewSeed.LEADER_REPORT_PRICE * 70 / 100, receipt.amount)
        assertTrue(repository.reportBoard(MockCrewSeed.FINISHED_CREW_ID).first()!!.leaderReport.isPurchased)

        repository.uploadMyReport(MockCrewSeed.FINISHED_CREW_ID, CrewFile("content://mine", "내 보고서.pdf")).getOrThrow()
        val mine = repository.myReports.first().filter { it.crewId == MockCrewSeed.FINISHED_CREW_ID }
        assertEquals(setOf(MyReportKind.LEADER_PURCHASED, MyReportKind.MINE), mine.map { it.kind }.toSet())
    }

    @Test
    fun `임장 전 크루에는 보고서를 올릴 수 없다`() = runTest {
        val repository = repository()
        val result = repository.uploadMyReport("crew-sillim", CrewFile("content://mine", "내 보고서.pdf"))
        assertEquals(CrewException.Reason.NOT_ALLOWED, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `주소 검색은 도로명과 지번을 공백 없이 찾는다`() = runTest {
        val repository = repository()
        val results = repository.searchAddress("봉천 동").getOrThrow()
        assertTrue(results.any { it.roadAddress == "서울 관악구 봉천로 400" })
        assertTrue(repository.searchAddress("  ").getOrThrow().isEmpty())
    }

    @Test
    fun `만든 크루는 작성 중이고 모집을 시작해야 공개된다`() = runTest {
        val repository = approvedRepository()
        val id = repository.createCrew(draftFrom(repository.crews.value.first())).getOrThrow()
        val draft = repository.crew(id).first()!!
        assertEquals(CrewStatus.DRAFT, draft.status)
        assertNull(draft.recruitPeriod.start)

        repository.publishCrew(id).getOrThrow()
        val published = repository.crew(id).first()!!
        assertEquals(CrewStatus.RECRUITING, published.status)
        assertEquals(today, published.recruitPeriod.start)
    }

    @Test
    fun `모집 마감일이 3일 안이면 모집을 시작할 수 없다`() = runTest {
        val repository = approvedRepository()
        val id = repository.createCrew(draftFrom(repository.crews.value.first(), recruitEndDays = 2)).getOrThrow()
        val result = repository.publishCrew(id)
        assertEquals(CrewException.Reason.PUBLISH_INVALID, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `모집을 시작한 뒤에는 일시·장소·안내만 바뀐다`() = runTest {
        val repository = approvedRepository()
        val template = repository.crews.value.first()
        val id = repository.createCrew(draftFrom(template)).getOrThrow()
        repository.publishCrew(id).getOrThrow()

        val moved = today.plusDays(21).atTime(14, 0)
        repository.updateCrew(
            id,
            draftFrom(template, meetingAt = moved, title = "바뀐 제목", place = CrewPlace("신림역 4번 출구")),
        ).getOrThrow()
        val crew = repository.crew(id).first()!!
        assertEquals(template.title, crew.title)
        assertEquals("신림역 4번 출구", crew.place?.address)
        assertEquals(moved, crew.meetingAt)
    }

    @Test
    fun `후기는 한 번만 쓸 수 있다`() = runTest {
        val repository = repository()
        val crewId = MockCrewSeed.FINISHED_CREW_ID
        assertTrue(repository.writeReview(crewId, com.estateslug.slug.domain.crew.ReviewSatisfaction.GOOD, "좋았어요").isSuccess)
        val second = repository.writeReview(crewId, com.estateslug.slug.domain.crew.ReviewSatisfaction.GOOD, "또 써요")
        assertEquals(CrewException.Reason.ALREADY_WRITTEN, (second.exceptionOrNull() as CrewException).reason)
        assertEquals(1, repository.reviews(crewId).first().count { it.isMine })
    }

    @Test
    fun `크루장이 아니면 후기에 답글을 달 수 없다`() = runTest {
        val repository = repository()
        val crewId = MockCrewSeed.PURCHASED_CREW_ID
        val reviewId = repository.reviews(crewId).first().first().id
        val result = repository.replyToReview(crewId, reviewId, "감사합니다")
        assertEquals(CrewException.Reason.NOT_ALLOWED, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `취소된 요청은 실패로 바뀌지 않고 취소로 끝난다`() = runTest {
        val repository = repository()
        var result: Result<*>? = null
        val job = launch { result = repository.reverseGeocode(37.5, 127.0) }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertTrue(job.isCancelled)
        assertEquals(null, result)
    }

    private fun join(crewId: String) =
        PaymentRequest(crewId, PaymentPurpose.JOIN, PaymentMethod.CARD, com.estateslug.slug.domain.crew.CardCompany.HYUNDAI, 0)
}

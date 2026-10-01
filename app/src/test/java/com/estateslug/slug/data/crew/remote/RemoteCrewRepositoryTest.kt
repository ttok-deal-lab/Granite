package com.estateslug.slug.data.crew.remote

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.sales.RemoteSalesDataRepository
import com.estateslug.slug.data.network.user.RemoteUserDataRepository
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewPlace
import com.estateslug.slug.domain.crew.CrewRegion
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.PaymentMethod
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.domain.crew.PaymentRequest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import com.estateslug.slug.domain.crew.CrewFile
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 서버 저장소의 흐름: 홈 목록 조립, 없는 크루, 참가 결제(결제 대기 신청 이어 쓰기·정원 마감), 모집 시작 오류,
 * 모집을 시작한 뒤의 수정 범위, 계정 전환. 서버 호출은 모의 객체로 대신한다(실제 서버에는 쓰지 않는다).
 * 사용자 저장소는 가짜 DataStore를 쓴 실제 인스턴스다 — kotlin.Result를 돌려주는 suspend 함수는 mockk로 스텁하면
 * value class 맹글링 때문에 깨진다(FavoriteStateStoreTest와 같은 방식).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoteCrewRepositoryTest {

    private val clock = Clock.fixed(Instant.parse("2026-09-29T01:00:00Z"), ZoneId.of("Asia/Seoul"))
    private val today: LocalDate = LocalDate.now(clock)

    private val publicService: CrewPublicService = mockk()
    private val userService: CrewUserService = mockk()
    private val localUser = LocalUserDataRepository(FakePreferencesDataStore())
    private val userData: RemoteUserDataRepository = mockk()
    private val salesData: RemoteSalesDataRepository = mockk()
    private val files: CrewFileTransfer = mockk()

    private suspend fun TestScope.repository(): RemoteCrewRepository {
        localUser.setUserId(ME)
        // 딸린 것(크루장 프로필·댓글·보고서)은 이 테스트들의 관심 밖이라 비워 둔다
        coEvery { publicService.getLeader(any()) } throws http(404)
        coEvery { userService.getComments(any(), any(), any(), any()) } returns page(emptyList())
        coEvery { publicService.getLeaderReportPreviews(any(), any()) } returns emptyList()
        coEvery { userService.getReports(any(), any()) } returns emptyList()
        return RemoteCrewRepository(
            publicService, userService, localUser, userData, salesData, files, backgroundScope, clock,
        )
    }

    @Test
    fun `크루장 신청 전이면 홈은 참가한 크루와 진행 중 크루로 채운다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyLeader(ME) } throws http(404)
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(
            listOf(match(500, 20, "CONFIRMED"), match(501, 21, "PENDING_PAYMENT")),
        )
        coEvery { publicService.searchSchedules(any(), any(), any()) } returns page(listOf(schedule(21), schedule(22)))
        coEvery { publicService.getSchedule("20", ME) } returns schedule(20)

        assertTrue(repository.refresh().isSuccess)
        runCurrent()

        assertEquals(LeaderQualification.NONE, repository.leaderStatus.value.qualification)
        val crews = repository.crews.value.associateBy { it.id }
        assertEquals(setOf("20", "21", "22"), crews.keys)
        assertEquals(CrewRole.MEMBER, crews.getValue("20").myRole)
        assertTrue(crews.getValue("21").hasPendingPayment)
        assertEquals(CrewRole.GUEST, crews.getValue("22").myRole)
        // 크루장이 아니면 크루장 목록을 부르지 않고, 검색에 이미 있는 크루는 따로 받지 않는다
        coVerify(exactly = 0) { userService.getMySchedules(any(), any(), any()) }
        coVerify(exactly = 0) { publicService.getSchedule("21", any()) }
    }

    @Test
    fun `서버에 없는 크루는 찾을 수 없다고 알리고 받아 둔 것을 지운다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()
        assertEquals("21", repository.crew("21").first()?.id)

        coEvery { publicService.getSchedule("21", ME) } throws http(404)
        val result = repository.refreshCrew("21")

        assertEquals(CrewException.Reason.NOT_FOUND, (result.exceptionOrNull() as CrewException).reason)
        assertNull(repository.crew("21").first())
    }

    @Test
    fun `결제 대기 신청이 있으면 새로 신청하지 않고 그 신청을 결제한다`() = runTest {
        val repository = repository()
        // 결제가 끝나면 서버의 신청 상태가 확정으로 바뀐다
        var matchStatus = "PENDING_PAYMENT"
        coEvery { userService.getMyMatches(ME, any(), any()) } coAnswers { page(listOf(match(501, 21, matchStatus))) }
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()
        coEvery { userService.payMatch(ME, "501", any()) } coAnswers {
            matchStatus = "CONFIRMED"
            order(900, status = "PAID", amount = 20_000)
        }

        val receipt = repository.pay(join("21")).getOrThrow()

        assertEquals("900", receipt.id)
        assertEquals(20_000, receipt.amount)
        assertEquals(PaymentMethod.CARD, receipt.method)
        assertEquals(CrewRole.MEMBER, repository.crew("21").first()!!.myRole)
        assertEquals(receipt, repository.receipt("900").first())
        coVerify(exactly = 0) { userService.createMatch(any(), any()) }
    }

    @Test
    fun `결제 뒤 신청 목록을 다시 받지 못해도 참가 확정으로 담는다`() = runTest {
        val repository = repository()
        var paid = false
        coEvery { userService.getMyMatches(ME, any(), any()) } coAnswers {
            if (paid) throw http(500) else page(listOf(match(501, 21, "PENDING_PAYMENT")))
        }
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()
        coEvery { userService.payMatch(ME, "501", any()) } coAnswers {
            paid = true
            order(900, status = "PAID", amount = 20_000)
        }

        repository.pay(join("21")).getOrThrow()

        val crew = repository.crew("21").first()!!
        assertEquals(CrewRole.MEMBER, crew.myRole)
        assertEquals(false, crew.hasPendingPayment)
    }

    @Test
    fun `결제 순간 정원이 차 환불되면 자리가 없다고 알린다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()
        coEvery { userService.createMatch(ME, any()) } returns CrewMatchApplicationDTO(
            match = match(502, 21, "PENDING_PAYMENT"),
            order = order(901, status = "READY", amount = 20_000),
        )
        coEvery { userService.payMatch(ME, "502", any()) } returns order(901, status = "REFUNDED", amount = 20_000)

        val result = repository.pay(join("21"))

        assertEquals(CrewException.Reason.SEAT_TAKEN, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `이미 신청한 크루라고 하면(409) 이미 참가했다고 알린다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()
        coEvery { userService.createMatch(ME, any()) } throws http(409)

        val result = repository.pay(join("21"))

        assertEquals(CrewException.Reason.ALREADY_JOINED, (result.exceptionOrNull() as CrewException).reason)
        coVerify(exactly = 0) { userService.payMatch(any(), any(), any()) }
    }

    @Test
    fun `모집 조건이 안 되면(400) 모집을 시작할 수 없다고 알린다`() = runTest {
        val repository = repository()
        coEvery { userService.publishSchedule(ME, "30") } throws http(400)

        val result = repository.publishCrew("30")

        assertEquals(CrewException.Reason.PUBLISH_INVALID, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `모집을 시작한 크루는 일시·장소·운영 안내만 보낸다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("30", ME) } returns schedule(30, leaderId = ME.toLong())
        repository.refreshCrew("30").getOrThrow()
        val sent = slot<UpdateScheduleRequestDTO>()
        coEvery { userService.updateSchedule(ME, "30", capture(sent)) } returns schedule(30, leaderId = ME.toLong())

        repository.updateCrew("30", draft()).getOrThrow()

        assertNull(sent.captured.title)
        assertNull(sent.captured.maxParticipants)
        assertNull(sent.captured.recruitEndAt)
        assertEquals("신림역 4번 출구", sent.captured.meetingPlace)
        assertEquals("14:00", sent.captured.startTime)
        coVerify(exactly = 0) { userService.updateScheduleProperties(any(), any(), any()) }
    }

    @Test
    fun `다른 계정으로 바뀌면 앞 계정의 크루를 보이지 않는다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyLeader(any()) } throws http(404)
        coEvery { userService.getMyMatches(any(), any(), any()) } returns page(emptyList())
        coEvery { publicService.searchSchedules(any(), any(), any()) } returns page(listOf(schedule(22)))
        repository.refresh().getOrThrow()
        runCurrent()
        assertEquals(listOf("22"), repository.crews.value.map { it.id })

        localUser.setUserId("4")
        coEvery { publicService.searchSchedules(any(), any(), any()) } throws http(500)
        assertTrue(repository.refresh().isFailure)
        runCurrent()

        assertTrue(repository.crews.value.isEmpty())
    }

    @Test
    fun `크루원 보고서 좋아요는 이 기기에서 누른 것을 기억해 다시 누르면 취소한다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(listOf(match(500, 20, "CONFIRMED")))
        coEvery { publicService.getSchedule("20", ME) } returns schedule(20, status = "COMPLETED")
        coEvery { userService.getReports(ME, "20") } returns listOf(memberReport(61, likes = 2))
        coEvery { publicService.getLeaderReviews(any(), any(), any()) } returns page(emptyList())
        coEvery { userService.getMyReviews(any(), any(), any()) } returns page(emptyList())
        repository.refreshCrew("20").getOrThrow()
        coEvery { userService.likeReport(ME, "20", "61") } returns memberReport(61, likes = 3)
        coEvery { userService.unlikeReport(ME, "20", "61") } returns memberReport(61, likes = 2)

        repository.toggleReportLike("20", "61").getOrThrow()
        val liked = repository.reportBoard("20").first()!!.memberReports.single()
        assertTrue(liked.isLiked)
        assertEquals(3, liked.likeCount)

        repository.toggleReportLike("20", "61").getOrThrow()
        coVerify(exactly = 1) { userService.unlikeReport(ME, "20", "61") }
        assertEquals(false, repository.reportBoard("20").first()!!.memberReports.single().isLiked)
    }

    @Test
    fun `남의 작성 중 크루(403)는 찾을 수 없다고 알린다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("40", ME) } throws http(403)

        val result = repository.refreshCrew("40")

        assertEquals(CrewException.Reason.NOT_FOUND, (result.exceptionOrNull() as CrewException).reason)
    }

    @Test
    fun `댓글을 올린 뒤 다시 받기가 실패해도 성공으로 알리고 올린 댓글을 넣어 둔다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()
        coEvery { userService.addComment(ME, "21", any()) } returns CrewCommentDTO(
            commentId = 99, crewScheduleId = 21, userId = ME.toLong(), userType = "GENERAL_USER", content = "질문",
            status = "ACTIVE", parentCommentId = null, createdAt = today.atTime(9, 0), replies = null,
        )
        coEvery { userService.getComments(ME, "21", any(), any()) } throws http(500)

        assertTrue(repository.addComment("21", "질문").isSuccess)

        val comment = repository.comments("21").first().single()
        assertEquals("99", comment.id)
        assertTrue(comment.author.isMe)
    }

    @Test
    fun `보고서 결제가 실패했던 주문은 새로 만들지 않고 이어 결제한다`() = runTest {
        val repository = repository()
        memberOfFinishedCrew20()
        coEvery { publicService.getLeaderReportPreviews("20", ME) } returns listOf(leaderPreview(purchased = false))
        repository.refreshCrew("20").getOrThrow()
        coEvery { userService.getMyOrders(ME, any(), any()) } returns page(
            listOf(order(700, status = "FAILED", amount = 8_400, productType = "REPORT_PURCHASE", reportId = 51)),
        )
        coEvery { userService.payOrder(ME, "700", any()) } returns
            order(700, status = "PAID", amount = 8_400, productType = "REPORT_PURCHASE", reportId = 51)

        val receipt = repository.pay(
            PaymentRequest("20", PaymentPurpose.LEADER_REPORT, PaymentMethod.KAKAO_PAY, null, 0),
        ).getOrThrow()

        assertEquals("700", receipt.id)
        assertEquals(8_400, receipt.amount)
        coVerify(exactly = 0) { userService.purchaseReport(any(), any(), any()) }
    }

    @Test
    fun `보고서를 올린 뒤 참가자 목록을 다시 받지 못하면 올린 보고서를 넣어 둔다`() = runTest {
        val repository = repository()
        memberOfFinishedCrew20()
        repository.refreshCrew("20").getOrThrow()
        assertNull(repository.reportBoard("20").first()!!.myReport)
        coEvery { files.formPart(any(), any()) } returns
            MultipartBody.Part.createFormData("file", "내.pdf", "pdf".toRequestBody())
        coEvery { userService.uploadMemberReport(ME, "20", any(), any(), any(), any(), any()) } returns
            memberReport(60, likes = 0).copy(userId = ME.toLong(), fileName = "내.pdf")
        // 미리보기는 받았지만 참가자 목록은 못 받았다 — 내 보고서 쪽은 새로 받지 못했다
        coEvery { userService.getReports(ME, "20") } throws http(500)

        assertTrue(repository.uploadMyReport("20", CrewFile("content://mine", "내.pdf")).isSuccess)

        assertEquals("60", repository.reportBoard("20").first()!!.myReport?.id)
    }

    @Test
    fun `보고서 탭이 옛 값이어도 주문 목록에 결제 완료가 있으면 이미 샀다고 알린다`() = runTest {
        val repository = repository()
        memberOfFinishedCrew20()
        coEvery { publicService.getLeaderReportPreviews("20", ME) } returns listOf(leaderPreview(purchased = false))
        repository.refreshCrew("20").getOrThrow()
        coEvery { userService.getMyOrders(ME, any(), any()) } returns page(
            listOf(order(701, status = "PAID", amount = 8_400, productType = "REPORT_PURCHASE", reportId = 51)),
        )

        val result = repository.pay(PaymentRequest("20", PaymentPurpose.LEADER_REPORT, PaymentMethod.CARD, null, 0))

        assertEquals(CrewException.Reason.ALREADY_PURCHASED, (result.exceptionOrNull() as CrewException).reason)
        coVerify(exactly = 0) { userService.purchaseReport(any(), any(), any()) }
        coVerify(exactly = 0) { userService.payOrder(any(), any(), any()) }
    }

    @Test
    fun `참가 취소는 다시 받기가 실패해도 취소된 신청을 바로 담는다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(listOf(match(500, 20, "CONFIRMED")))
        coEvery { publicService.getSchedule("20", ME) } returns schedule(20)
        repository.refreshCrew("20").getOrThrow()
        assertEquals(CrewRole.MEMBER, repository.crew("20").first()!!.myRole)
        coEvery { userService.cancelMatch(ME, "500", any()) } returns match(500, 20, "CANCELLED_BY_USER")
        coEvery { userService.getMyMatches(ME, any(), any()) } throws http(500)
        coEvery { publicService.getSchedule("20", ME) } throws http(500)

        assertTrue(repository.cancelParticipation("20").isSuccess)

        assertEquals(CrewRole.GUEST, repository.crew("20").first()!!.myRole)
    }

    @Test
    fun `공개 검색이 빈 장소로 가려도 상세에서 받은 장소를 지킨다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(listOf(match(500, 21, "CONFIRMED")))
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21, place = "서울대입구역 3번 출구")
        repository.refreshCrew("21").getOrThrow()
        coEvery { userService.getMyLeader(ME) } throws http(404)
        coEvery { publicService.searchSchedules(any(), any(), any()) } returns page(listOf(schedule(21, place = "")))

        repository.refresh().getOrThrow()

        assertEquals("서울대입구역 3번 출구", repository.crew("21").first()?.place?.address)
    }

    @Test
    fun `로그아웃 때 비우면 받아 둔 크루가 사라진다`() = runTest {
        val repository = repository()
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(emptyList())
        coEvery { publicService.getSchedule("21", ME) } returns schedule(21)
        repository.refreshCrew("21").getOrThrow()

        repository.clear()

        assertNull(repository.crew("21").first())
        assertEquals(LeaderQualification.NONE, repository.leaderStatus.value.qualification)
    }

    @Test
    fun `서버에 없는 기능은 할 수 없다고 알린다`() = runTest {
        val repository = repository()
        assertEquals(CrewException.Reason.UNSUPPORTED, (repository.setAlarm("1", true).exceptionOrNull() as CrewException).reason)
        assertEquals(CrewException.Reason.UNSUPPORTED, (repository.searchAddress("관악").exceptionOrNull() as CrewException).reason)
        assertEquals(
            CrewException.Reason.UNSUPPORTED,
            (repository.addReportFeedback("1", CrewReportBoard.LEADER_REPORT_ID, "좋아요").exceptionOrNull() as CrewException).reason,
        )
    }

    @Test
    fun `HTTP 오류는 호출마다 정한 뜻이 먼저이고 없으면 흔한 코드만 바꾼다`() {
        fun reason(code: Int, errors: Map<Int, CrewException.Reason> = emptyMap()) =
            (RemoteCrewRepository.mapHttp(http(code), errors) as? CrewException)?.reason
        assertEquals(CrewException.Reason.NOT_FOUND, reason(404))
        assertEquals(CrewException.Reason.NOT_ALLOWED, reason(403))
        assertEquals(CrewException.Reason.FILE_TOO_LARGE, reason(413))
        assertEquals(CrewException.Reason.SCHEDULE_CONFLICT, reason(409, mapOf(409 to CrewException.Reason.SCHEDULE_CONFLICT)))
        assertNull(reason(500))
    }

    // ---- 예시 값 ----

    /** 크루 20: 임장을 마친 크루, 나는 크루원. 후기는 비어 있다 */
    private fun memberOfFinishedCrew20() {
        coEvery { userService.getMyMatches(ME, any(), any()) } returns page(listOf(match(500, 20, "CONFIRMED")))
        coEvery { publicService.getSchedule("20", ME) } returns schedule(20, status = "COMPLETED")
        coEvery { publicService.getLeaderReviews(any(), any(), any()) } returns page(emptyList())
        coEvery { userService.getMyReviews(any(), any(), any()) } returns page(emptyList())
    }

    private fun leaderPreview(purchased: Boolean) = CrewReportPreviewDTO(
        reportId = 51, crewScheduleId = 20, reportType = "CREW_SUMMARY", title = "종합", previewText = null,
        likeCount = 0, price = 12_000, memberPrice = 8_400, applicablePrice = 8_400, purchased = purchased,
        liked = false, createdAt = null,
    )

    private fun schedule(id: Long, leaderId: Long = 8, status: String = "RECRUITING", place: String? = null) = CrewScheduleDTO(
        crewScheduleId = id,
        crewLeaderUserId = leaderId,
        title = "크루 $id",
        scheduleDate = today.plusDays(20),
        startTime = LocalTime.of(10, 0),
        endTime = LocalTime.of(13, 0),
        maxParticipants = 10,
        currentParticipants = 4,
        requiredParticipants = 5,
        cost = 20_000,
        description = "",
        status = status,
        province = "서울특별시",
        city = "관악구",
        district = null,
        recruitStartAt = today.minusDays(1).atStartOfDay(),
        recruitEndAt = today.plusDays(10).atTime(23, 59),
        meetingPlace = place,
        operationNotice = null,
        publishedAt = null,
        cancelReason = null,
        propertyIds = listOf(101),
        meetingStartAt = null,
        meetingEndAt = null,
    )

    private fun match(id: Long, scheduleId: Long, status: String) = CrewMatchDTO(
        crewMatchId = id,
        crewScheduleId = scheduleId,
        userId = ME.toLong(),
        status = status,
        orderId = null,
        createdAt = today.atStartOfDay(),
    )

    private fun order(
        id: Long,
        status: String,
        amount: Long,
        productType: String = "PARTICIPATION",
        reportId: Long? = null,
    ) = CrewOrderDTO(
        orderId = id,
        orderNo = "ORD-$id",
        productType = productType,
        crewScheduleId = 21,
        crewMatchId = null,
        reportId = reportId,
        amount = amount,
        status = status,
        paidAt = today.atTime(10, 0),
        createdAt = today.atTime(9, 0),
    )

    private fun memberReport(id: Long, likes: Long) = CrewReportDTO(
        reportId = id,
        crewScheduleId = 20,
        userId = 9,
        userType = "CREW_MEMBER",
        reportType = "CREW_SUMMARY",
        title = "남의 보고서",
        previewText = null,
        price = null,
        memberPrice = null,
        likeCount = likes,
        fileName = "남.pdf",
        status = "UPLOADED",
        visibility = "CREW_ONLY",
        createdAt = today.atStartOfDay(),
    )

    private fun <T> page(items: List<T>) = CrewCursorPageDTO(content = items, hasNext = false, cursor = null)

    private fun join(crewId: String) = PaymentRequest(crewId, PaymentPurpose.JOIN, PaymentMethod.CARD, null, 0)

    private fun draft() = CrewDraft(
        title = "바뀐 제목",
        introduction = "",
        region = CrewRegion("서울", "관악구"),
        place = CrewPlace("신림역 4번 출구"),
        meetingAt = today.plusDays(21).atTime(14, 0),
        meetingEndAt = today.plusDays(21).atTime(17, 0),
        recruitEnd = today.plusDays(12),
        capacity = 20,
        fee = 30_000,
        analysisItems = emptyList(),
        analysisNotes = emptyMap(),
        operationNotice = "우산을 챙겨 주세요",
        propertyIds = listOf("101", "102"),
    )

    private fun http(code: Int) =
        HttpException(Response.error<Any>(code, "{}".toResponseBody("application/json".toMediaType())))

    private class FakePreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            state.value = transform(state.value)
            return state.value
        }
    }

    private companion object {
        const val ME = "3"
    }
}

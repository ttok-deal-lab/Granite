package com.estateslug.slug.data.crew.remote

import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewPlace
import com.estateslug.slug.domain.crew.CrewRegion
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 서버 응답(JSON) → DTO → 도메인. Retrofit과 같은 기본 Gson으로 읽어 필드 이름·날짜 읽기까지 함께 확인한다.
 * 예시는 dev Swagger(2026-09-29)의 모양을 따랐고, 시간 형식은 서버 설정에 따라 달라질 수 있어 여러 모양을 넣었다.
 */
class CrewRemoteMapperTest {

    private val gson = Gson()

    private inline fun <reified T> parse(json: String): T = gson.fromJson(json, T::class.java)

    private fun schedule(extra: String = "", status: String = "RECRUITING") = parse<CrewScheduleDTO>(
        """
        {
          "crewScheduleId": 12,
          "crewLeaderUserId": 7,
          "title": "봉천동 재개발 임장",
          "scheduleDate": "2026-10-20",
          "startTime": "10:00:00",
          "endTime": {"hour": 13, "minute": 30, "second": 0, "nano": 0},
          "maxParticipants": 10,
          "currentParticipants": 4,
          "requiredParticipants": 5,
          "cost": 20000,
          "description": "소개",
          "status": "$status",
          "province": "서울특별시",
          "city": "관악구",
          "district": null,
          "recruitStartAt": "2026-10-01T09:12:30.123456",
          "recruitEndAt": "2026-10-10 23:59",
          "meetingPlace": null,
          "operationNotice": null,
          "propertyIds": [101, 102]
          $extra
        }
        """.trimIndent(),
    )

    private fun match(id: Long, scheduleId: Long, status: String, createdAt: String = "2026-10-01T10:00:00") =
        parse<CrewMatchDTO>(
            """{"crewMatchId": $id, "crewScheduleId": $scheduleId, "userId": 3, "status": "$status", "orderId": null, "createdAt": "$createdAt"}""",
        )

    // ---- 크루 ----

    @Test
    fun `스케줄을 크루로 바꾼다 - 시각 문자열과 객체를 모두 읽는다`() {
        val crew = CrewRemoteMapper.toCrew(schedule(), myUserId = "3", match = null, leader = null)!!
        assertEquals("12", crew.id)
        assertEquals(CrewStatus.RECRUITING, crew.status)
        assertEquals(CrewRole.GUEST, crew.myRole)
        assertEquals(LocalDateTime.of(2026, 10, 20, 10, 0), crew.meetingAt)
        assertEquals(LocalDateTime.of(2026, 10, 20, 13, 30), crew.meetingEndAt)
        assertEquals(LocalDate.of(2026, 10, 1), crew.recruitPeriod.start)
        assertEquals(LocalDate.of(2026, 10, 10), crew.recruitPeriod.end)
        assertEquals(CrewRegion("서울", "관악구"), crew.region)
        assertEquals(listOf("101", "102"), crew.propertyIds)
        assertEquals(5, crew.successThreshold)
        assertEquals(20_000, crew.fee)
        // 참가 확정 전이라 장소·안내는 가려져 온다
        assertNull(crew.place)
        assertNull(crew.operationNotice)
        assertTrue(crew.analysisItems.isEmpty())
    }

    @Test
    fun `날짜가 배열로 와도 읽는다`() {
        val dto = parse<CrewScheduleDTO>(
            """
            {"crewScheduleId": 1, "status": "RECRUITING", "scheduleDate": [2026, 10, 20], "startTime": [9, 30],
             "recruitEndAt": [2026, 10, 10, 23, 59], "recruitStartAt": "2026-10-01T00:00:00Z"}
            """.trimIndent(),
        )
        assertEquals(LocalDate.of(2026, 10, 20), dto.scheduleDate)
        assertEquals(LocalTime.of(9, 30), dto.startTime)
        assertEquals(LocalDateTime.of(2026, 10, 10, 23, 59), dto.recruitEndAt)
        // 시간대가 붙은 값은 한국 시각으로 옮긴다
        assertEquals(LocalDateTime.of(2026, 10, 1, 9, 0), dto.recruitStartAt)
    }

    @Test
    fun `읽지 못하는 시각은 그 필드만 비운다`() {
        val dto = parse<CrewScheduleDTO>("""{"crewScheduleId": 1, "startTime": "오전 열 시", "scheduleDate": "2026-10-20"}""")
        assertNull(dto.startTime)
        assertEquals(LocalDate.of(2026, 10, 20), dto.scheduleDate)
    }

    @Test
    fun `내 역할은 크루장 id와 내 참가 신청으로 정한다`() {
        assertEquals(CrewRole.LEADER, CrewRemoteMapper.toCrew(schedule(), "7", null, null)!!.myRole)
        assertEquals(CrewRole.MEMBER, CrewRemoteMapper.toCrew(schedule(), "3", match(1, 12, "CONFIRMED"), null)!!.myRole)
        assertEquals(CrewRole.MEMBER, CrewRemoteMapper.toCrew(schedule(), "3", match(1, 12, "COMPLETED"), null)!!.myRole)

        val pending = CrewRemoteMapper.toCrew(schedule(), "3", match(1, 12, "PENDING_PAYMENT"), null)!!
        assertEquals(CrewRole.GUEST, pending.myRole)
        assertTrue(pending.hasPendingPayment)

        val canceled = CrewRemoteMapper.toCrew(schedule(), "3", match(1, 12, "CANCELLED_BY_USER"), null)!!
        assertEquals(CrewRole.GUEST, canceled.myRole)
        assertFalse(canceled.hasPendingPayment)
    }

    @Test
    fun `상태를 바꾸고 삭제된 크루는 뺀다`() {
        assertEquals(CrewStatus.DRAFT, CrewRemoteMapper.toCrew(schedule(status = "DRAFT"), "7", null, null)!!.status)
        assertEquals(CrewStatus.FAILED, CrewRemoteMapper.toCrew(schedule(status = "FAILED"), "7", null, null)!!.status)
        assertEquals(CrewStatus.FINISHED, CrewRemoteMapper.toCrew(schedule(status = "COMPLETED"), "7", null, null)!!.status)
        assertEquals(CrewStatus.CANCELED, CrewRemoteMapper.toCrew(schedule(status = "CANCELLED"), "7", null, null)!!.status)
        assertNull(CrewRemoteMapper.toCrew(schedule(status = "DELETED"), "7", null, null))
    }

    @Test
    fun `참가자에게 온 장소·안내와 크루장 프로필을 담는다`() {
        val dto = schedule(extra = """, "meetingPlace": "서울대입구역 3번 출구", "operationNotice": "운동화" """)
        val leader = parse<CrewLeaderDTO>(
            """{"crewLeaderUserId": 7, "leaderName": "관악 연구소", "introduction": " 재개발 전문 ", "status": "ACTIVE", "averageRating": 4.5, "reviewCount": 12}""",
        )
        val crew = CrewRemoteMapper.toCrew(dto, "3", match(1, 12, "CONFIRMED"), leader)!!
        assertEquals(CrewPlace("서울대입구역 3번 출구"), crew.place)
        assertEquals("운동화", crew.operationNotice)
        assertEquals("관악 연구소", crew.leader.name)
        assertEquals("재개발 전문", crew.leader.headline)
        assertEquals(4.5, crew.leader.rating!!, 0.0)
        assertEquals(12, crew.leader.reviewCount)
    }

    @Test
    fun `후기가 없는 크루장은 평점을 비운다`() {
        val leader = parse<CrewLeaderDTO>("""{"crewLeaderUserId": 7, "averageRating": 0.0, "reviewCount": 0}""")
        assertNull(CrewRemoteMapper.toCrew(schedule(), "3", null, leader)!!.leader.rating)
    }

    @Test
    fun `작성 중인 크루는 모집 시작일이 없다`() {
        val dto = parse<CrewScheduleDTO>(
            """{"crewScheduleId": 1, "crewLeaderUserId": 7, "status": "DRAFT", "scheduleDate": "2026-10-20", "startTime": "10:00", "recruitEndAt": "2026-10-10T23:59:00"}""",
        )
        val crew = CrewRemoteMapper.toCrew(dto, "7", null, null)!!
        assertNull(crew.recruitPeriod.start)
        assertEquals(LocalDate.of(2026, 10, 10), crew.recruitPeriod.end)
    }

    @Test
    fun `시·도 이름은 짧은 이름과 전체 이름을 오간다`() {
        assertEquals("서울", CrewProvinceNames.shortName("서울특별시"))
        assertEquals("강원", CrewProvinceNames.shortName("강원도"))
        assertEquals("경기", CrewProvinceNames.shortName("경기"))
        assertEquals("알수없음시", CrewProvinceNames.shortName("알수없음시"))
        assertEquals("전북특별자치도", CrewProvinceNames.fullName("전북"))
        // 동은 따로 둔다 — 수정할 때 시·군·구에 섞여 "강남구 역삼동 역삼동"이 되지 않게
        val region = CrewRemoteMapper.regionOf("서울특별시", "강남구", "역삼동")
        assertEquals(CrewRegion("서울", "강남구", "역삼동"), region)
        assertEquals("서울 강남구 역삼동", region.label)
    }

    // ---- 크루장·참가 ----

    @Test
    fun `크루장 상태를 바꾸고 반려·정지일 때만 사유를 둔다`() {
        fun status(raw: String?) = CrewRemoteMapper.leaderStatusOf(
            raw?.let { parse<CrewLeaderDTO>("""{"status": "$it", "statusReason": "서류 부족"}""") },
        )
        assertEquals(LeaderQualification.NONE, status(null).qualification)
        assertEquals(LeaderQualification.PENDING, status("PENDING").qualification)
        assertEquals(LeaderQualification.APPROVED, status("ACTIVE").qualification)
        assertNull(status("ACTIVE").reason)
        assertEquals(LeaderQualification.REJECTED, status("REJECTED").qualification)
        assertEquals("서류 부족", status("REJECTED").reason)
        assertEquals(LeaderQualification.SUSPENDED, status("INACTIVE").qualification)
        assertEquals(LeaderQualification.NONE, status("DELETED").qualification)
    }

    @Test
    fun `한 크루에 신청이 여럿이면 살아 있는 나중 신청을 고른다`() {
        val current = CrewRemoteMapper.currentMatches(
            listOf(
                match(1, 12, "CANCELLED_BY_USER", "2026-10-03T10:00:00"),
                match(2, 12, "PENDING_PAYMENT", "2026-10-02T10:00:00"),
                match(3, 13, "CONFIRMED"),
            ),
        )
        assertEquals(2L, current.getValue("12").crewMatchId)
        assertEquals(3L, current.getValue("13").crewMatchId)
    }

    // ---- 댓글 ----

    @Test
    fun `댓글은 새 글이 위, 대댓글은 묶음과 평면 목록을 모두 모은다`() {
        val page = gson.fromJson(
            """
            [
              {"commentId": 1, "userId": 9, "userType": "GENERAL_USER", "content": "질문", "status": "ACTIVE", "createdAt": "2026-10-01T10:00:00",
               "replies": [{"commentId": 2, "userId": 7, "userType": "CREW_LEADER", "content": "답", "status": "ACTIVE", "parentCommentId": 1, "createdAt": "2026-10-01T11:00:00"}]},
              {"commentId": 3, "userId": 3, "userType": "CREW_MEMBER", "content": "내 글", "status": "ACTIVE", "createdAt": "2026-10-02T10:00:00"},
              {"commentId": 4, "userId": 7, "userType": "CREW_LEADER", "content": "평면 답", "status": "ACTIVE", "parentCommentId": 1, "createdAt": "2026-10-01T12:00:00"},
              {"commentId": 5, "userId": 9, "content": "", "status": "DELETED", "createdAt": "2026-10-03T10:00:00"},
              {"commentId": 6, "userId": 9, "content": "", "status": "DELETED", "createdAt": "2026-09-30T10:00:00",
               "replies": [{"commentId": 7, "userId": 7, "userType": "CREW_LEADER", "content": "남은 답", "status": "ACTIVE", "createdAt": "2026-09-30T11:00:00"}]}
            ]
            """.trimIndent(),
            Array<CrewCommentDTO>::class.java,
        ).toList()
        val comments = CrewRemoteMapper.toComments(page, myUserId = "3")

        assertEquals(listOf("3", "1", "6"), comments.map { it.id })
        val mine = comments[0]
        assertTrue(mine.author.isMe)
        assertEquals(CrewRole.MEMBER, mine.author.role)
        assertEquals("", mine.author.name)

        val question = comments[1]
        assertEquals(CrewRole.GUEST, question.author.role)
        assertEquals(listOf("2", "4"), question.replies.map { it.id })
        assertEquals(CrewRole.LEADER, question.replies[0].author.role)

        val deleted = comments[2]
        assertTrue(deleted.isDeleted)
        assertEquals("", deleted.content)
        assertEquals(listOf("7"), deleted.replies.map { it.id })
    }

    // ---- 보고서 ----

    @Test
    fun `보고서 탭은 크루장 종합 보고서와 내 것, 공개된 남의 것으로 나눈다`() {
        val previews = gson.fromJson(
            """
            [
              {"reportId": 50, "reportType": "PROPERTY", "title": "매물 보고서", "price": 5000},
              {"reportId": 51, "reportType": "CREW_SUMMARY", "title": "종합 보고서", "previewText": "목차", "likeCount": 3,
               "price": 12000, "memberPrice": 8400, "purchased": true, "liked": false}
            ]
            """.trimIndent(),
            Array<CrewReportPreviewDTO>::class.java,
        ).toList()
        val reports = gson.fromJson(
            """
            [
              {"reportId": 51, "userId": 7, "userType": "CREW_LEADER", "reportType": "CREW_SUMMARY", "fileName": "종합.pdf", "status": "UPLOADED"},
              {"reportId": 60, "userId": 3, "userType": "CREW_MEMBER", "fileName": "내.pdf", "visibility": "PRIVATE", "status": "UPLOADED", "createdAt": "2026-10-21T10:00:00"},
              {"reportId": 61, "userId": 9, "userType": "CREW_MEMBER", "fileName": "남.pdf", "visibility": "CREW_ONLY", "likeCount": 2, "status": "APPROVED"},
              {"reportId": 62, "userId": 10, "userType": "CREW_MEMBER", "fileName": "비공개.pdf", "visibility": "PRIVATE", "status": "UPLOADED"},
              {"reportId": 63, "userId": 11, "userType": "CREW_MEMBER", "fileName": "지움.pdf", "visibility": "PUBLIC", "status": "DELETED"}
            ]
            """.trimIndent(),
            Array<CrewReportDTO>::class.java,
        ).toList()

        val board = CrewRemoteMapper.toReportBoard("12", previews, reports, myUserId = "3", likedReportIds = setOf("61"))

        val leader = board.leaderReport
        assertEquals(LeaderReportStatus.PUBLISHED, leader.status)
        assertEquals("51", leader.id)
        assertEquals("종합.pdf", leader.fileName)
        assertEquals(12_000, leader.price)
        assertEquals(8_400, leader.memberPrice)
        assertTrue(leader.isPurchased)
        assertEquals(3, leader.likeCount)
        assertEquals("목차", leader.previewText)

        assertEquals("60", board.myReport!!.id)
        assertFalse(board.myReport!!.isPublic)
        assertEquals(listOf("61"), board.memberReports.map { it.id })
        assertTrue(board.memberReports.single().isLiked)
        assertEquals(2, board.memberReports.single().likeCount)
    }

    @Test
    fun `크루장 보고서가 없으면 작성 중이다`() {
        val board = CrewRemoteMapper.toReportBoard("12", emptyList(), emptyList(), "3", emptySet())
        assertEquals(LeaderReportStatus.WRITING, board.leaderReport.status)
        assertNull(board.leaderReport.id)
        assertNull(board.myReport)
    }

    // ---- 후기 ----

    @Test
    fun `후기는 내 것을 위에 두고 공개된 남의 것만 보인다`() {
        val leaderReviews = gson.fromJson(
            """
            [
              {"crewReviewId": 1, "crewMatchId": 100, "crewLeaderUserId": 7, "userId": 9, "rating": 4.5, "content": "좋아요",
               "crewLeaderReply": "감사해요", "repliedAt": "2026-10-22T10:00:00", "visibility": "PUBLIC", "createdAt": "2026-10-21T10:00:00"},
              {"crewReviewId": 2, "crewMatchId": 101, "userId": 10, "rating": 2.0, "content": "비공개", "visibility": "PRIVATE"}
            ]
            """.trimIndent(),
            Array<CrewReviewDTO>::class.java,
        ).toList()
        val myReviews = gson.fromJson(
            """[{"crewReviewId": 3, "crewMatchId": 200, "userId": 3, "rating": 5.0, "content": "내 후기", "visibility": "PRIVATE"}]""",
            Array<CrewReviewDTO>::class.java,
        ).toList()

        val reviews = CrewRemoteMapper.toReviews(leaderReviews, myReviews, myUserId = "3", myMatchId = "200")

        assertEquals(listOf("3", "1"), reviews.map { it.id })
        assertTrue(reviews[0].isMine)
        assertEquals(ReviewSatisfaction.GOOD, reviews[0].satisfaction)
        assertFalse(reviews[1].isMine)
        assertEquals("감사해요", reviews[1].leaderReply!!.content)
        assertEquals(CrewRole.LEADER, reviews[1].leaderReply!!.author.role)
        assertEquals(LocalDateTime.of(2026, 10, 22, 10, 0), reviews[1].leaderReply!!.createdAt)
    }

    @Test
    fun `만족도와 별점을 오간다`() {
        assertEquals(5.0, CrewRemoteMapper.ratingOf(ReviewSatisfaction.GOOD), 0.0)
        assertEquals(3.0, CrewRemoteMapper.ratingOf(ReviewSatisfaction.NORMAL), 0.0)
        assertEquals(1.0, CrewRemoteMapper.ratingOf(ReviewSatisfaction.BAD), 0.0)
        assertEquals(ReviewSatisfaction.GOOD, CrewRemoteMapper.satisfactionOf(4.0))
        assertEquals(ReviewSatisfaction.NORMAL, CrewRemoteMapper.satisfactionOf(3.9))
        assertEquals(ReviewSatisfaction.NORMAL, CrewRemoteMapper.satisfactionOf(2.5))
        assertEquals(ReviewSatisfaction.BAD, CrewRemoteMapper.satisfactionOf(2.4))
        assertEquals(ReviewSatisfaction.NORMAL, CrewRemoteMapper.satisfactionOf(null))
    }

    // ---- 요청 ----

    private val draft = CrewDraft(
        title = "봉천동 재개발 임장",
        introduction = "소개",
        region = CrewRegion("서울", "관악구"),
        place = CrewPlace("서울대입구역 3번 출구"),
        meetingAt = LocalDateTime.of(2026, 10, 20, 9, 5),
        meetingEndAt = LocalDateTime.of(2026, 10, 20, 13, 30),
        recruitEnd = LocalDate.of(2026, 10, 10),
        capacity = 10,
        fee = 20_000,
        analysisItems = listOf(CrewAnalysisItem.PRICE),
        analysisNotes = emptyMap(),
        operationNotice = " ",
        propertyIds = listOf("101", "잘못된 id", "102"),
    )

    @Test
    fun `생성 요청은 서버 형식으로 보낸다`() {
        val request = CrewRemoteMapper.toCreateRequest(draft)
        assertEquals("2026-10-20", request.scheduleDate)
        assertEquals("09:05", request.startTime)
        assertEquals("13:30", request.endTime)
        assertEquals("2026-10-10 23:59", request.recruitEndAt)
        assertEquals("서울특별시", request.province)
        assertEquals("관악구", request.city)
        assertEquals("서울대입구역 3번 출구", request.meetingPlace)
        assertNull(request.operationNotice)
        assertEquals(listOf(101L, 102L), request.propertyIds)
        assertEquals(20_000L, request.cost)
    }

    /** [draft]와 같은 일정·장소·안내를 가진 모집 중 크루 */
    private fun crewLike(draft: CrewDraft) = CrewRemoteMapper.toCrew(
        schedule(extra = """, "meetingPlace": "${draft.place.label}", "operationNotice": "안내" """),
        myUserId = "7", match = null, leader = null,
    )!!.copy(meetingAt = draft.meetingAt, meetingEndAt = draft.meetingEndAt)

    @Test
    fun `모집을 시작한 크루의 수정 요청에는 바뀐 일정 항목만 담는다`() {
        val current = crewLike(draft)
        // 안 바뀌었으면 보낼 것이 없다
        assertNull(CrewRemoteMapper.toScheduleUpdateRequest(draft.copy(operationNotice = "안내"), current))

        val moved = draft.copy(
            place = CrewPlace("신림역 4번 출구"),
            meetingEndAt = draft.meetingEndAt.plusHours(1),
            operationNotice = "",
        )
        val json = gson.fromJson(gson.toJson(CrewRemoteMapper.toScheduleUpdateRequest(moved, current)), JsonObject::class.java)
        // 날짜·시작 시각은 그대로라 보내지 않고, 지운 안내는 빈 문자열로 보낸다
        assertEquals(setOf("endTime", "meetingPlace", "operationNotice"), json.keySet())
        assertEquals("14:30", json.get("endTime").asString)
        assertEquals("", json.get("operationNotice").asString)

        val full = gson.fromJson(gson.toJson(CrewRemoteMapper.toFullUpdateRequest(draft)), JsonObject::class.java)
        assertTrue(full.has("title") && full.has("recruitEndAt") && full.has("maxParticipants"))
    }

    @Test
    fun `서버가 정한 적용 가격을 쓰고 크루원가가 없으면 정가로 판다`() {
        val previews = gson.fromJson(
            """[{"reportId": 51, "reportType": "CREW_SUMMARY", "price": 12000, "applicablePrice": 9000}]""",
            Array<CrewReportPreviewDTO>::class.java,
        ).toList()
        val leader = CrewRemoteMapper.toReportBoard("12", previews, emptyList(), "3", emptySet()).leaderReport
        assertEquals(12_000, leader.memberPrice)
        assertEquals(9_000, leader.priceFor(isMember = false))
        assertEquals(12_000, leader.copy(applicablePrice = null).priceFor(isMember = true))
    }

    @Test
    fun `남의 반려된 보고서는 숨기고 내 것은 반려돼도 보인다`() {
        val reports = gson.fromJson(
            """
            [
              {"reportId": 60, "userId": 3, "userType": "CREW_MEMBER", "fileName": "내.pdf", "visibility": "CREW_ONLY", "status": "REJECTED"},
              {"reportId": 61, "userId": 9, "userType": "CREW_MEMBER", "fileName": "남.pdf", "visibility": "CREW_ONLY", "status": "REJECTED"}
            ]
            """.trimIndent(),
            Array<CrewReportDTO>::class.java,
        ).toList()
        val board = CrewRemoteMapper.toReportBoard("12", emptyList(), reports, "3", emptySet())
        assertEquals("60", board.myReport?.id)
        assertTrue(board.memberReports.isEmpty())
    }

    @Test
    fun `내려받은 파일 이름을 응답 머리에서 읽는다`() {
        assertEquals(
            "임장.pdf",
            CrewFileTransfer.fileNameFromDisposition("attachment; filename*=UTF-8''%EC%9E%84%EC%9E%A5.pdf"),
        )
        assertEquals("report.pdf", CrewFileTransfer.fileNameFromDisposition("attachment; filename=\"report.pdf\""))
        assertNull(CrewFileTransfer.fileNameFromDisposition(null))
        assertEquals("a_b_c.pdf", CrewFileTransfer.safeFileName("a/b:c.pdf"))
    }
}

package com.estateslug.slug.data.crew.remote

import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewAuthor
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewLeader
import com.estateslug.slug.domain.crew.CrewPeriod
import com.estateslug.slug.domain.crew.CrewPlace
import com.estateslug.slug.domain.crew.CrewRegion
import com.estateslug.slug.domain.crew.CrewReply
import com.estateslug.slug.domain.crew.CrewReport
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewReview
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.LeaderReport
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.domain.crew.LeaderStatus
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import com.estateslug.slug.home.bottomsheet.location.Location
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 서버 응답 ↔ 도메인 모델. 순수 함수만 두어 단위 테스트로 확인한다(CrewRemoteMapperTest).
 * 서버는 id를 숫자로, 앱은 문자열로 다룬다. 이름이 없는 글쓴이는 빈 이름으로 두고 화면이 역할로 부른다.
 */
internal object CrewRemoteMapper {

    /** 서버 상태 → 앱 상태. 삭제됐거나 모르는 상태는 null(목록에서 뺀다) */
    fun crewStatusOf(raw: String?): CrewStatus? = when (raw) {
        "DRAFT" -> CrewStatus.DRAFT
        "RECRUITING" -> CrewStatus.RECRUITING
        "CLOSED" -> CrewStatus.CLOSED
        "FAILED" -> CrewStatus.FAILED
        "COMPLETED" -> CrewStatus.FINISHED
        "CANCELLED" -> CrewStatus.CANCELED
        else -> null
    }

    fun leaderStatusOf(dto: CrewLeaderDTO?): LeaderStatus {
        val qualification = when (dto?.status) {
            "ACTIVE" -> LeaderQualification.APPROVED
            "PENDING" -> LeaderQualification.PENDING
            "REJECTED" -> LeaderQualification.REJECTED
            "SUSPENDED", "INACTIVE" -> LeaderQualification.SUSPENDED
            else -> LeaderQualification.NONE
        }
        val reason = dto?.statusReason?.takeIf {
            it.isNotBlank() && (qualification == LeaderQualification.REJECTED || qualification == LeaderQualification.SUSPENDED)
        }
        return LeaderStatus(qualification, reason)
    }

    /** 참가가 확정된 신청(임장을 마친 것 포함) */
    fun isConfirmed(match: CrewMatchDTO?): Boolean = match?.status == MATCH_CONFIRMED || match?.status == MATCH_COMPLETED

    fun isPendingPayment(match: CrewMatchDTO?): Boolean = match?.status == MATCH_PENDING_PAYMENT

    /**
     * 한 크루에 신청이 여럿이면(취소 후 다시 신청) 살아 있는 신청을, 그중에서도 나중 것을 고른다.
     * @return 크루 id → 신청
     */
    fun currentMatches(matches: List<CrewMatchDTO>): Map<String, CrewMatchDTO> =
        matches.filter { it.crewScheduleId != null }
            .groupBy { it.crewScheduleId.toString() }
            .mapValues { (_, list) ->
                list.sortedWith(
                    compareBy<CrewMatchDTO> { if (it.status?.startsWith(MATCH_CANCELLED_PREFIX) == true) 0 else 1 }
                        .thenBy { it.createdAt ?: LocalDateTime.MIN }
                        .thenBy { it.crewMatchId ?: 0L }
                ).last()
            }

    fun toCrew(
        dto: CrewScheduleDTO,
        myUserId: String?,
        match: CrewMatchDTO?,
        leader: CrewLeaderDTO?,
    ): Crew? {
        val id = dto.crewScheduleId ?: return null
        val status = crewStatusOf(dto.status) ?: return null
        val meetingAt = dto.meetingStartAt
            ?: dto.scheduleDate?.atTime(dto.startTime ?: LocalTime.MIDNIGHT)
            ?: return null
        val meetingEndAt = dto.meetingEndAt ?: dto.endTime?.let { meetingAt.toLocalDate().atTime(it) }
        val leaderId = dto.crewLeaderUserId?.toString().orEmpty()
        val myRole = when {
            myUserId != null && leaderId == myUserId -> CrewRole.LEADER
            isConfirmed(match) -> CrewRole.MEMBER
            else -> CrewRole.GUEST
        }
        return Crew(
            id = id.toString(),
            title = dto.title.orEmpty(),
            introduction = dto.description.orEmpty(),
            region = regionOf(dto.province, dto.city, dto.district),
            place = dto.meetingPlace?.takeIf { it.isNotBlank() }?.let { CrewPlace(address = it.trim()) },
            meetingAt = meetingAt,
            recruitPeriod = CrewPeriod(
                start = (dto.recruitStartAt ?: dto.publishedAt)?.toLocalDate(),
                end = dto.recruitEndAt?.toLocalDate() ?: meetingAt.toLocalDate().minusDays(1),
            ),
            capacity = dto.maxParticipants ?: 0,
            participantCount = dto.currentParticipants ?: 0,
            fee = dto.cost.toIntAmount(),
            analysisItems = emptyList(),
            analysisNotes = emptyMap(),
            leader = CrewLeader(
                id = leaderId,
                name = leader?.leaderName.orEmpty(),
                headline = leader?.introduction.orEmpty().trim(),
                rating = leader?.averageRating?.takeIf { (leader.reviewCount ?: 0) > 0 },
                reviewCount = leader?.reviewCount ?: 0,
            ),
            status = status,
            myRole = myRole,
            isAlarmOn = false,
            alarmCount = 0,
            commentCount = 0,
            meetingEndAt = meetingEndAt,
            operationNotice = dto.operationNotice?.takeIf { it.isNotBlank() },
            propertyIds = dto.propertyIds.orEmpty().map(Long::toString),
            requiredParticipants = dto.requiredParticipants?.takeIf { it > 0 },
            hasPendingPayment = myRole == CrewRole.GUEST && isPendingPayment(match),
            cancelReason = dto.cancelReason?.takeIf { it.isNotBlank() },
        )
    }

    /** 서버 지역(시·도 전체 이름) → 앱 지역(시·도 짧은 이름 + 시·군·구 + 동) */
    fun regionOf(province: String?, city: String?, district: String?): CrewRegion = CrewRegion(
        main = CrewProvinceNames.shortName(province.orEmpty().trim()),
        sub = city.orEmpty().trim(),
        district = district.orEmpty().trim(),
    )

    fun authorOf(userId: Long?, userType: String?, myUserId: String?): CrewAuthor {
        val id = userId?.toString().orEmpty()
        val role = when (userType) {
            USER_LEADER -> CrewRole.LEADER
            USER_MEMBER -> CrewRole.MEMBER
            else -> CrewRole.GUEST
        }
        return CrewAuthor(id = id, name = "", role = role, isMe = myUserId != null && id == myUserId)
    }

    /**
     * 새 댓글이 위, 대댓글은 쓴 순서. 로그인 조회는 대댓글을 replies로 묶어 주지만, 평면 목록(parentCommentId)으로 와도
     * 같은 모양이 되게 둘 다 모은다. 지운 댓글은 대댓글이 없으면 빼고, 있으면 자리만 남긴다.
     */
    fun toComments(dtos: List<CrewCommentDTO>, myUserId: String?): List<CrewComment> {
        val flatReplies = dtos.filter { it.parentCommentId != null }.groupBy { it.parentCommentId }
        return dtos.filter { it.parentCommentId == null }.mapNotNull { dto ->
            val id = dto.commentId ?: return@mapNotNull null
            val replies = (dto.replies.orEmpty() + flatReplies[id].orEmpty())
                .distinctBy { it.commentId }
                .filter { it.status != COMMENT_DELETED }
                .mapNotNull { toReply(it, myUserId) }
                .sortedBy { it.createdAt }
            val isDeleted = dto.status == COMMENT_DELETED
            if (isDeleted && replies.isEmpty()) return@mapNotNull null
            CrewComment(
                id = id.toString(),
                author = authorOf(dto.userId, dto.userType, myUserId),
                content = if (isDeleted) "" else dto.content.orEmpty(),
                createdAt = dto.createdAt ?: LocalDateTime.MIN,
                replies = replies,
                isDeleted = isDeleted,
            )
        }.sortedByDescending { it.createdAt }
    }

    /** 대댓글 하나(댓글 쓰기 응답을 목록에 바로 넣을 때도 쓴다) */
    fun toReply(dto: CrewCommentDTO, myUserId: String?): CrewReply? {
        val id = dto.commentId ?: return null
        return CrewReply(
            id = id.toString(),
            author = authorOf(dto.userId, dto.userType, myUserId),
            content = dto.content.orEmpty(),
            createdAt = dto.createdAt ?: LocalDateTime.MIN,
        )
    }

    /**
     * 보고서 탭. 크루장 보고서는 종합 보고서(CREW_SUMMARY) 미리보기를 쓰고, 파일 이름은 참가자용 목록에서 찾는다.
     * 크루원 보고서 좋아요 여부는 서버가 주지 않아 이 기기에서 누른 것만 [likedReportIds]로 안다.
     */
    fun toReportBoard(
        crewId: String,
        previews: List<CrewReportPreviewDTO>,
        reports: List<CrewReportDTO>,
        myUserId: String?,
        likedReportIds: Set<String>,
    ): CrewReportBoard {
        val visible = reports.filter { it.reportId != null && it.status != REPORT_DELETED }
        val preview = previews.firstOrNull { it.reportType == REPORT_SUMMARY && it.reportId != null }
            ?: previews.firstOrNull { it.reportId != null }
        val leaderFile = visible.firstOrNull { it.userType == USER_LEADER && it.reportId == preview?.reportId }
            ?: visible.firstOrNull { it.userType == USER_LEADER && it.reportType == REPORT_SUMMARY }
        val leaderReportId = preview?.reportId ?: leaderFile?.reportId
        val leaderReport = LeaderReport(
            status = if (leaderReportId != null) LeaderReportStatus.PUBLISHED else LeaderReportStatus.WRITING,
            fileName = leaderFile?.fileName ?: preview?.title ?: leaderFile?.title,
            price = (preview?.price ?: leaderFile?.price).toIntAmount(),
            // 크루원가를 따로 두지 않은 보고서는 정가로 판다 — 0원으로 보여 결제가 막히지 않게
            memberPrice = (preview?.memberPrice ?: leaderFile?.memberPrice ?: preview?.price ?: leaderFile?.price).toIntAmount(),
            isPurchased = preview?.purchased == true,
            likeCount = (preview?.likeCount ?: leaderFile?.likeCount ?: 0L).toInt(),
            isLiked = preview?.liked == true,
            id = leaderReportId?.toString(),
            previewText = preview?.previewText?.takeIf { it.isNotBlank() },
            applicablePrice = preview?.applicablePrice?.toIntAmount(),
        )
        val memberFiles = visible.filter { it.userType != USER_LEADER }
        val mine = memberFiles.firstOrNull { myUserId != null && it.userId?.toString() == myUserId }
        // 남의 비공개·반려 보고서는 보이지 않는다. 내 것은 반려돼도 보여 알 수 있게 한다
        val others = memberFiles.filter {
            it !== mine && it.visibility != VISIBILITY_PRIVATE && it.status != REPORT_REJECTED
        }
        return CrewReportBoard(
            crewId = crewId,
            templateFileName = "",
            leaderReport = leaderReport,
            myReport = mine?.let { reportOf(it, myUserId, likedReportIds) },
            memberReports = others.mapNotNull { reportOf(it, myUserId, likedReportIds) },
        )
    }

    /** 크루원 보고서 하나(올리기 응답을 보고서 탭에 바로 넣을 때도 쓴다) */
    fun reportOf(dto: CrewReportDTO, myUserId: String?, likedReportIds: Set<String>): CrewReport? {
        val id = dto.reportId?.toString() ?: return null
        return CrewReport(
            id = id,
            owner = authorOf(dto.userId, dto.userType, myUserId),
            fileName = dto.fileName ?: dto.title.orEmpty(),
            isPublic = dto.visibility != VISIBILITY_PRIVATE,
            likeCount = (dto.likeCount ?: 0L).toInt(),
            isLiked = id in likedReportIds,
            uploadedAt = dto.createdAt ?: LocalDateTime.MIN,
            feedback = null,
        )
    }

    /** 만족도 3단계 ↔ 별점. 쓸 때는 5·3·1점, 읽을 때는 4점 이상 좋았어요·2.5점 이상 보통이에요 */
    fun ratingOf(satisfaction: ReviewSatisfaction): Double = when (satisfaction) {
        ReviewSatisfaction.GOOD -> 5.0
        ReviewSatisfaction.NORMAL -> 3.0
        ReviewSatisfaction.BAD -> 1.0
    }

    fun satisfactionOf(rating: Double?): ReviewSatisfaction = when {
        rating == null -> ReviewSatisfaction.NORMAL
        rating >= GOOD_MIN_RATING -> ReviewSatisfaction.GOOD
        rating >= NORMAL_MIN_RATING -> ReviewSatisfaction.NORMAL
        else -> ReviewSatisfaction.BAD
    }

    /**
     * 크루장이 받은 후기(공개만) + 이 크루에서 내가 쓴 후기. 내 후기는 공개가 아니어도 보이고 맨 위에 둔다.
     * @param myMatchId 이 크루에서 내 참가 신청 id — 서버 후기는 크루가 아니라 신청에 묶인다
     */
    fun toReviews(
        leaderReviews: List<CrewReviewDTO>,
        myReviews: List<CrewReviewDTO>,
        myUserId: String?,
        myMatchId: String?,
    ): List<CrewReview> {
        val mine = myReviews.filter { myMatchId != null && it.crewMatchId?.toString() == myMatchId }
        val mineIds = mine.mapNotNull { it.crewReviewId }.toSet()
        val others = leaderReviews.filter { it.crewReviewId !in mineIds && it.visibility == VISIBILITY_PUBLIC }
        return (mine + others).mapNotNull { reviewOf(it, myUserId, myMatchId) }
    }

    /** 후기 하나(쓰기·답글 응답을 후기 탭에 바로 넣을 때도 쓴다) */
    fun reviewOf(dto: CrewReviewDTO, myUserId: String?, myMatchId: String?): CrewReview? {
        val id = dto.crewReviewId ?: return null
        val createdAt = dto.createdAt ?: LocalDateTime.MIN
        val authorId = dto.userId?.toString().orEmpty()
        val leaderId = dto.crewLeaderUserId?.toString().orEmpty()
        return CrewReview(
            id = id.toString(),
            author = CrewAuthor(authorId, "", CrewRole.MEMBER, isMe = myUserId != null && authorId == myUserId),
            satisfaction = satisfactionOf(dto.rating),
            content = dto.content.orEmpty(),
            createdAt = createdAt,
            isMine = myMatchId != null && dto.crewMatchId?.toString() == myMatchId,
            leaderReply = dto.crewLeaderReply?.takeIf { it.isNotBlank() }?.let { reply ->
                CrewReply(
                    id = "$id$REPLY_ID_SUFFIX",
                    author = CrewAuthor(leaderId, "", CrewRole.LEADER, isMe = myUserId != null && leaderId == myUserId),
                    content = reply,
                    createdAt = dto.repliedAt ?: createdAt,
                )
            },
        )
    }

    /** 스케줄 생성 요청. 모집은 마감일 23:59에 끝난다 */
    fun toCreateRequest(draft: CrewDraft): CreateScheduleRequestDTO = CreateScheduleRequestDTO(
        title = draft.title,
        scheduleDate = draft.meetingAt.toLocalDate().toString(),
        startTime = draft.meetingAt.toLocalTime().format(TIME),
        endTime = draft.meetingEndAt.toLocalTime().format(TIME),
        maxParticipants = draft.capacity,
        cost = draft.fee.toLong(),
        description = draft.introduction,
        province = CrewProvinceNames.fullName(draft.region.main),
        city = draft.region.sub,
        district = draft.region.district.takeIf { it.isNotBlank() },
        recruitEndAt = recruitEndText(draft.recruitEnd),
        meetingPlace = draft.place.label,
        operationNotice = draft.operationNotice.takeIf { it.isNotBlank() },
        propertyIds = draft.propertyIds.mapNotNull(String::toLongOrNull),
    )

    /** 작성 중 크루는 모든 항목을 보낸다 */
    fun toFullUpdateRequest(draft: CrewDraft): UpdateScheduleRequestDTO = UpdateScheduleRequestDTO(
        title = draft.title,
        scheduleDate = draft.meetingAt.toLocalDate().toString(),
        startTime = draft.meetingAt.toLocalTime().format(TIME),
        endTime = draft.meetingEndAt.toLocalTime().format(TIME),
        maxParticipants = draft.capacity,
        cost = draft.fee.toLong(),
        description = draft.introduction,
        province = CrewProvinceNames.fullName(draft.region.main),
        city = draft.region.sub,
        district = draft.region.district,
        recruitEndAt = recruitEndText(draft.recruitEnd),
        meetingPlace = draft.place.label,
        operationNotice = draft.operationNotice,
    )

    /**
     * 모집을 시작한 크루는 일시·장소·운영 안내만, 그중 **바뀐 것만** 보낸다(서버 규칙 "변경할 경우 입력" — 나머지는 작성 중일
     * 때만 바뀐다). 안 바뀐 날짜를 다시 보내 임장 당일 장소만 고칠 때 거절되지 않게. 운영 안내를 지우면 빈 문자열을 보낸다.
     * 바뀐 것이 없으면 null.
     */
    fun toScheduleUpdateRequest(draft: CrewDraft, current: Crew): UpdateScheduleRequestDTO? {
        val date = draft.meetingAt.toLocalDate().takeIf { it != current.meetingAt.toLocalDate() }
        val start = draft.meetingAt.toLocalTime().takeIf { it != current.meetingAt.toLocalTime() }
        val end = draft.meetingEndAt.toLocalTime().takeIf { it != current.meetingEndAt?.toLocalTime() }
        val place = draft.place.label.takeIf { it != current.place?.label }
        val notice = draft.operationNotice.trim().takeIf { it != current.operationNotice.orEmpty() }
        if (date == null && start == null && end == null && place == null && notice == null) return null
        return UpdateScheduleRequestDTO(
            scheduleDate = date?.toString(),
            startTime = start?.format(TIME),
            endTime = end?.format(TIME),
            meetingPlace = place,
            operationNotice = notice,
        )
    }

    fun recruitEndText(date: LocalDate): String = "$date $RECRUIT_END_TIME"

    /** 원 단위 금액을 Int로. 앱이 다루는 참가비·보고서 가격 범위를 넘으면 최대값에 맞춘다 */
    private fun Long?.toIntAmount(): Int = (this ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    const val USER_LEADER = "CREW_LEADER"
    const val USER_MEMBER = "CREW_MEMBER"
    const val REPORT_SUMMARY = "CREW_SUMMARY"
    const val VISIBILITY_PUBLIC = "PUBLIC"
    const val VISIBILITY_CREW_ONLY = "CREW_ONLY"
    const val VISIBILITY_PRIVATE = "PRIVATE"
    const val MATCH_PENDING_PAYMENT = "PENDING_PAYMENT"
    const val MATCH_CONFIRMED = "CONFIRMED"
    private const val MATCH_COMPLETED = "COMPLETED"
    private const val MATCH_CANCELLED_PREFIX = "CANCELLED"
    private const val COMMENT_DELETED = "DELETED"
    private const val REPORT_DELETED = "DELETED"
    private const val REPORT_REJECTED = "REJECTED"
    private const val REPLY_ID_SUFFIX = "-reply"
    private const val GOOD_MIN_RATING = 4.0
    private const val NORMAL_MIN_RATING = 2.5
    private const val RECRUIT_END_TIME = "23:59"
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
}

/**
 * 시·도 이름. 서버는 "서울특별시"처럼 전체 이름을, 앱 화면은 "서울"처럼 짧은 이름을 쓴다.
 * 홈 필터의 지역 목록([Location.LocationMain])을 기준으로 하고, 바뀌기 전 이름(강원도·전라북도)도 읽는다.
 */
internal object CrewProvinceNames {
    private val provinces = Location.LocationMain.entries.filter { it != Location.LocationMain.ALL }
    private val legacyNames = mapOf("강원도" to "강원", "전라북도" to "전북")

    fun shortName(fullName: String): String =
        provinces.firstOrNull { it.displayName == fullName || it.shortDisplayName == fullName }?.shortDisplayName
            ?: legacyNames[fullName]
            ?: fullName

    fun fullName(shortName: String): String =
        provinces.firstOrNull { it.shortDisplayName == shortName || it.displayName == shortName }?.displayName
            ?: shortName
}

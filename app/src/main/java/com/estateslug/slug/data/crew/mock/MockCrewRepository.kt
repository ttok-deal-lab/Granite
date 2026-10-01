package com.estateslug.slug.data.crew.mock

import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.data.favorite.ApplicationScope
import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewAuthor
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewEditScope
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewException.Reason
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.CrewLeader
import com.estateslug.slug.domain.crew.CrewPeriod
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewReply
import com.estateslug.slug.domain.crew.CrewReport
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewReview
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderApplication
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.domain.crew.LeaderStatus
import com.estateslug.slug.domain.crew.MyReportItem
import com.estateslug.slug.domain.crew.MyReportKind
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.domain.crew.PaymentReceipt
import com.estateslug.slug.domain.crew.PaymentRequest
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 메모리 저장소. 단위 테스트와 Compose 미리보기에서 쓴다(앱은 [com.estateslug.slug.data.crew.remote.RemoteCrewRepository]).
 * 서버에 없는 기능(분석 항목·모집 예정 알림·보고서 피드백·주소 검색)도 흉내 내어 [CrewFeatures.ALL]을 켠다.
 *
 * 흉내 내는 서버 동작(문서: docs/design-system/imjang-crew-wireframe-design_26_09_29.md):
 * - 쓰기 요청마다 짧은 지연을 둔다.
 * - 크루는 작성 중으로 만들어지고 모집 시작으로 공개된다(서버와 같다).
 * - 크루장 신청은 심사 중이 되고 [APPROVAL_DELAY_MS] 뒤 승인된다. 실제 심사는 영업일 5일이다.
 * - '을지로' 크루는 마지막 자리를 다른 사람이 먼저 결제한 상황을 만들어 결제 실패 흐름을 보여 준다.
 * - 날짜는 오늘을 기준으로 잡아 언제 실행해도 모집예정·모집중·종료가 섞여 보인다.
 */
@Singleton
class MockCrewRepository @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val clock: Clock,
) : CrewRepository {

    override val features: CrewFeatures = CrewFeatures.ALL

    private val today: LocalDate get() = LocalDate.now(clock)
    private val now: LocalDateTime get() = LocalDateTime.now(clock)
    private val sequence = AtomicInteger(1000)
    private fun newId(prefix: String) = "$prefix${sequence.incrementAndGet()}"

    private val seed = MockCrewSeed(LocalDate.now(clock), LocalDateTime.now(clock))

    private val _leaderStatus = MutableStateFlow(LeaderStatus())
    override val leaderStatus: StateFlow<LeaderStatus> = _leaderStatus.asStateFlow()

    private val _crews = MutableStateFlow(seed.crews())
    override val crews: StateFlow<List<Crew>> = _crews.asStateFlow()

    private val commentStore = MutableStateFlow(seed.comments())
    private val boardStore = MutableStateFlow(seed.boards(_crews.value))
    private val reviewStore = MutableStateFlow(seed.reviews())
    private val receiptStore = MutableStateFlow<Map<String, PaymentReceipt>>(emptyMap())

    override val myReports: Flow<List<MyReportItem>> =
        combine(_crews, boardStore) { crewList, boardMap ->
            crewList.filter { it.myRole == CrewRole.MEMBER }.flatMap { crew ->
                val board = boardMap[crew.id] ?: return@flatMap emptyList()
                buildList {
                    if (board.leaderReport.isPurchased && board.leaderReport.fileName != null) {
                        add(
                            MyReportItem(
                                crewId = crew.id,
                                crewTitle = crew.title,
                                reportId = CrewReportBoard.LEADER_REPORT_ID,
                                fileName = board.leaderReport.fileName,
                                kind = MyReportKind.LEADER_PURCHASED,
                            )
                        )
                    }
                    board.myReport?.let {
                        add(MyReportItem(crew.id, crew.title, it.id, it.fileName, MyReportKind.MINE))
                    }
                }
            }
        }

    override fun crew(crewId: String): Flow<Crew?> =
        _crews.map { list -> list.find { it.id == crewId } }.distinctUntilChanged()

    override fun comments(crewId: String): Flow<List<CrewComment>> =
        commentStore.map { it[crewId].orEmpty() }.distinctUntilChanged()

    override fun reportBoard(crewId: String): Flow<CrewReportBoard?> =
        boardStore.map { it[crewId] }.distinctUntilChanged()

    override fun reviews(crewId: String): Flow<List<CrewReview>> =
        reviewStore.map { it[crewId].orEmpty() }.distinctUntilChanged()

    override fun receipt(receiptId: String): Flow<PaymentReceipt?> =
        receiptStore.map { it[receiptId] }.distinctUntilChanged()

    /** 메모리에 다 있어 받을 것이 없다 */
    override suspend fun refresh(): Result<Unit> = Result.success(Unit)

    override suspend fun refreshCrew(crewId: String): Result<Unit> = Result.success(Unit)

    override suspend fun refreshMyReports(): Result<Unit> = Result.success(Unit)

    /** 메모리 데이터는 계정과 묶여 있지 않아 비울 것이 없다 */
    override fun clear() = Unit

    override suspend fun applyLeader(application: LeaderApplication): Result<Unit> = mockCall {
        latency()
        if (_leaderStatus.value.qualification != LeaderQualification.NONE) throw CrewException(Reason.NOT_ALLOWED)
        _leaderStatus.value = LeaderStatus(LeaderQualification.PENDING)
        scope.launch {
            delay(APPROVAL_DELAY_MS)
            _leaderStatus.update {
                if (it.qualification == LeaderQualification.PENDING) LeaderStatus(LeaderQualification.APPROVED) else it
            }
        }
    }

    override suspend fun createCrew(draft: CrewDraft): Result<String> = mockCall {
        latency()
        if (_leaderStatus.value.qualification != LeaderQualification.APPROVED) throw CrewException(Reason.NOT_ALLOWED)
        val id = newId("crew")
        val crew = Crew(
            id = id,
            title = draft.title,
            introduction = draft.introduction,
            region = draft.region,
            place = draft.place,
            meetingAt = draft.meetingAt,
            recruitPeriod = CrewPeriod(start = null, end = draft.recruitEnd),
            capacity = draft.capacity,
            participantCount = 0,
            fee = draft.fee,
            analysisItems = draft.analysisItems,
            analysisNotes = draft.analysisNotes,
            leader = CrewLeader(ME_ID, ME_NAME, ME_HEADLINE),
            status = CrewStatus.DRAFT,
            myRole = CrewRole.LEADER,
            isAlarmOn = false,
            alarmCount = 0,
            commentCount = 0,
            meetingEndAt = draft.meetingEndAt,
            operationNotice = draft.operationNotice.takeIf { it.isNotBlank() },
            propertyIds = draft.propertyIds,
        )
        _crews.update { listOf(crew) + it }
        boardStore.update { it + (id to seed.emptyBoard(id)) }
        id
    }

    override suspend fun publishCrew(crewId: String): Result<Unit> = mockCall {
        latency()
        val today = today
        modifyCrew(crewId) { crew ->
            if (!CrewPolicy.canPublish(crew, today)) throw CrewException(Reason.PUBLISH_INVALID)
            crew.copy(status = CrewStatus.RECRUITING, recruitPeriod = crew.recruitPeriod.copy(start = today))
        }
    }

    override suspend fun updateCrew(crewId: String, draft: CrewDraft): Result<Unit> = mockCall {
        latency()
        val today = today
        modifyCrew(crewId) { crew ->
            when (CrewPolicy.editScope(crew, today)) {
                CrewEditScope.FULL -> crew.copy(
                    title = draft.title,
                    introduction = draft.introduction,
                    region = draft.region,
                    place = draft.place,
                    meetingAt = draft.meetingAt,
                    meetingEndAt = draft.meetingEndAt,
                    recruitPeriod = crew.recruitPeriod.copy(end = draft.recruitEnd),
                    capacity = draft.capacity,
                    fee = draft.fee,
                    analysisItems = draft.analysisItems,
                    analysisNotes = draft.analysisNotes,
                    operationNotice = draft.operationNotice.takeIf { it.isNotBlank() },
                    propertyIds = draft.propertyIds,
                )

                // 모집을 시작한 뒤에는 일시·장소·운영 안내만 바뀐다(서버 규칙)
                CrewEditScope.SCHEDULE -> crew.copy(
                    place = draft.place,
                    meetingAt = draft.meetingAt,
                    meetingEndAt = draft.meetingEndAt,
                    operationNotice = draft.operationNotice.takeIf { it.isNotBlank() },
                )

                CrewEditScope.NONE -> throw CrewException(
                    if (crew.myRole == CrewRole.LEADER) Reason.EDIT_LOCKED else Reason.NOT_ALLOWED,
                )
            }
        }
    }

    override suspend fun completeCrew(crewId: String): Result<Unit> = mockCall {
        latency()
        val today = today
        modifyCrew(crewId) { crew ->
            if (!CrewPolicy.canComplete(crew, today)) throw CrewException(Reason.NOT_ALLOWED)
            crew.copy(status = CrewStatus.FINISHED)
        }
    }

    override suspend fun cancelRecruit(crewId: String): Result<Unit> = mockCall {
        latency()
        modifyCrew(crewId) { crew ->
            if (crew.myRole != CrewRole.LEADER || crew.status !in CANCELABLE) throw CrewException(Reason.NOT_ALLOWED)
            // 참가비는 전액 환불된다고 가정 — 참가자 수는 기록으로 남긴다
            crew.copy(status = CrewStatus.CANCELED)
        }
    }

    override suspend fun deleteCrew(crewId: String): Result<Unit> = mockCall {
        latency()
        _crews.update { list ->
            val crew = list.find { it.id == crewId } ?: throw CrewException(Reason.NOT_FOUND)
            if (crew.myRole != CrewRole.LEADER || crew.status !in DELETABLE) throw CrewException(Reason.NOT_ALLOWED)
            list.filterNot { it.id == crewId }
        }
        boardStore.update { it - crewId }
        commentStore.update { it - crewId }
    }

    override suspend fun setAlarm(crewId: String, isOn: Boolean): Result<Unit> = mockCall {
        latency(SHORT_LATENCY_MS)
        modifyCrew(crewId) { crew ->
            if (crew.status != CrewStatus.UPCOMING) throw CrewException(Reason.NOT_ALLOWED)
            if (crew.isAlarmOn == isOn) {
                crew
            } else {
                crew.copy(
                    isAlarmOn = isOn,
                    alarmCount = (crew.alarmCount + if (isOn) 1 else -1).coerceAtLeast(0),
                )
            }
        }
    }

    override suspend fun pay(request: PaymentRequest): Result<PaymentReceipt> = mockCall {
        latency(PAYMENT_LATENCY_MS)
        val (itemTitle, amount) = when (request.purpose) {
            PaymentPurpose.JOIN -> {
                var seatTaken = false
                val crew = modifyCrew(request.crewId) { crew ->
                    if (crew.myRole != CrewRole.GUEST) throw CrewException(Reason.ALREADY_JOINED)
                    if (crew.status != CrewStatus.RECRUITING) throw CrewException(Reason.NOT_RECRUITING)
                    seatTaken = crew.id == MockCrewSeed.RACE_CREW_ID || crew.isFull
                    if (seatTaken) {
                        // 마지막 자리를 다른 사람이 먼저 결제했다 — 시안 메모 "마지막 10번째에 2명 결제했을 때"
                        crew.copy(participantCount = crew.capacity, status = CrewStatus.CLOSED)
                    } else {
                        val joinedCount = crew.participantCount + 1
                        crew.copy(
                            participantCount = joinedCount,
                            myRole = CrewRole.MEMBER,
                            status = if (joinedCount >= crew.capacity) CrewStatus.CLOSED else crew.status,
                        )
                    }
                }
                if (seatTaken) throw CrewException(Reason.SEAT_TAKEN)
                crew.title to crew.fee
            }

            PaymentPurpose.LEADER_REPORT -> {
                val crew = requireCrew(request.crewId)
                if (crew.myRole == CrewRole.LEADER) throw CrewException(Reason.NOT_ALLOWED)
                var price = 0
                var fileName: String? = null
                updateBoard(crew.id) { board ->
                    val report = board.leaderReport
                    if (report.status != LeaderReportStatus.PUBLISHED || report.isPurchased) {
                        throw CrewException(Reason.NOT_ALLOWED)
                    }
                    price = if (crew.myRole == CrewRole.MEMBER) report.memberPrice else report.price
                    fileName = report.fileName
                    board.copy(leaderReport = report.copy(isPurchased = true))
                }
                (fileName ?: crew.title) to price
            }
        }
        PaymentReceipt(
            id = newId("pay"),
            crewId = request.crewId,
            purpose = request.purpose,
            itemTitle = itemTitle,
            method = request.method,
            cardCompany = request.cardCompany,
            installmentMonths = request.installmentMonths,
            amount = amount,
            paidAt = now,
        ).also { receipt -> receiptStore.update { it + (receipt.id to receipt) } }
    }

    override suspend fun cancelParticipation(crewId: String): Result<Unit> = mockCall {
        latency()
        val today = today
        modifyCrew(crewId) { crew ->
            if (crew.myRole != CrewRole.MEMBER) throw CrewException(Reason.NOT_ALLOWED)
            if (!CrewPolicy.canCancelParticipation(crew, today)) throw CrewException(Reason.CANCEL_LOCKED)
            crew.copy(
                participantCount = (crew.participantCount - 1).coerceAtLeast(0),
                myRole = CrewRole.GUEST,
                status = CrewPolicy.statusAfterCancel(crew, today),
            )
        }
    }

    override suspend fun addComment(crewId: String, content: String): Result<Unit> = mockCall {
        latency(SHORT_LATENCY_MS)
        val crew = requireCrew(crewId)
        val comment = CrewComment(
            id = newId("cm"),
            author = me(crew.myRole),
            content = content.trim(),
            createdAt = now,
            replies = emptyList(),
        )
        commentStore.update { it + (crewId to listOf(comment) + it[crewId].orEmpty()) }
        modifyCrew(crewId) { it.copy(commentCount = it.commentCount + 1) }
    }

    override suspend fun addReply(crewId: String, commentId: String, content: String): Result<Unit> =
        mockCall {
            latency(SHORT_LATENCY_MS)
            val crew = requireCrew(crewId)
            val reply = CrewReply(newId("rp"), me(crew.myRole), content.trim(), now)
            commentStore.update { map ->
                val list = map[crewId].orEmpty()
                val target = list.find { it.id == commentId } ?: throw CrewException(Reason.NOT_FOUND)
                if (!target.canReply(crew.myRole)) throw CrewException(Reason.NOT_ALLOWED)
                map + (crewId to list.map { if (it.id == commentId) it.copy(replies = it.replies + reply) else it })
            }
        }

    override suspend fun uploadMyReport(crewId: String, file: CrewFile): Result<Unit> = mockCall {
        latency()
        val crew = requireCrew(crewId)
        if (crew.myRole != CrewRole.MEMBER || !CrewPolicy.canUploadReport(crew)) throw CrewException(Reason.NOT_ALLOWED)
        val report = CrewReport(
            id = newId("rpt"),
            owner = me(CrewRole.MEMBER),
            fileName = file.name,
            isPublic = true,
            likeCount = 0,
            isLiked = false,
            uploadedAt = now,
            feedback = null,
        )
        updateBoard(crewId) { it.copy(myReport = report) }
    }

    override suspend fun setMyReportPublic(crewId: String, isPublic: Boolean): Result<Unit> = mockCall {
        latency(SHORT_LATENCY_MS)
        updateBoard(crewId) { board ->
            val mine = board.myReport ?: throw CrewException(Reason.NOT_FOUND)
            board.copy(myReport = mine.copy(isPublic = isPublic))
        }
    }

    override suspend fun deleteMyReport(crewId: String): Result<Unit> = mockCall {
        latency(SHORT_LATENCY_MS)
        updateBoard(crewId) { it.copy(myReport = null) }
    }

    override suspend fun uploadLeaderReport(crewId: String, file: CrewFile): Result<Unit> = mockCall {
        latency()
        val crew = requireCrew(crewId)
        if (crew.myRole != CrewRole.LEADER || !CrewPolicy.canUploadReport(crew)) throw CrewException(Reason.NOT_ALLOWED)
        updateBoard(crewId) {
            it.copy(leaderReport = it.leaderReport.copy(status = LeaderReportStatus.PUBLISHED, fileName = file.name))
        }
    }

    /** 다른 사람 보고서에만 누른다. 내 보고서는 화면에서 개수만 보인다 */
    override suspend fun toggleReportLike(crewId: String, reportId: String): Result<Unit> = mockCall {
        latency(SHORT_LATENCY_MS)
        updateBoard(crewId) { board ->
            if (reportId == CrewReportBoard.LEADER_REPORT_ID) {
                val r = board.leaderReport
                board.copy(leaderReport = r.copy(isLiked = !r.isLiked, likeCount = r.likeCount + if (r.isLiked) -1 else 1))
            } else {
                if (board.memberReports.none { it.id == reportId }) throw CrewException(Reason.NOT_ALLOWED)
                board.copy(memberReports = board.memberReports.map { r ->
                    if (r.id == reportId) r.copy(isLiked = !r.isLiked, likeCount = r.likeCount + if (r.isLiked) -1 else 1)
                    else r
                })
            }
        }
    }

    override suspend fun addReportFeedback(crewId: String, reportId: String, content: String): Result<Unit> =
        mockCall {
            latency(SHORT_LATENCY_MS)
            val crew = requireCrew(crewId)
            if (crew.myRole != CrewRole.LEADER) throw CrewException(Reason.NOT_ALLOWED)
            val feedback = CrewReply(newId("fb"), me(CrewRole.LEADER), content.trim(), now)
            updateBoard(crewId) { board ->
                board.copy(memberReports = board.memberReports.map {
                    if (it.id == reportId) it.copy(feedback = feedback) else it
                })
            }
        }

    /** 파일이 없는 mock이라 내려받기·템플릿은 할 수 없다 */
    override suspend fun downloadReport(crewId: String, reportId: String): Result<CrewDownload> =
        Result.failure(CrewException(Reason.UNSUPPORTED))

    override suspend fun reportTemplateUrl(crewId: String): Result<String> =
        Result.failure(CrewException(Reason.UNSUPPORTED))

    override suspend fun writeReview(
        crewId: String,
        satisfaction: ReviewSatisfaction,
        content: String,
    ): Result<Unit> = mockCall {
        latency()
        val crew = requireCrew(crewId)
        if (crew.myRole != CrewRole.MEMBER || crew.status != CrewStatus.FINISHED) {
            throw CrewException(Reason.NOT_ALLOWED)
        }
        val review = CrewReview(newId("rv"), me(CrewRole.MEMBER), satisfaction, content.trim(), now, isMine = true)
        reviewStore.update { map ->
            val list = map[crewId].orEmpty()
            // 후기는 한 사람이 한 번만 쓴다 — [등록]을 연달아 눌러도 하나만 남는다
            if (list.any { it.isMine }) throw CrewException(Reason.ALREADY_WRITTEN)
            map + (crewId to listOf(review) + list)
        }
    }

    override suspend fun replyToReview(crewId: String, reviewId: String, content: String): Result<Unit> =
        mockCall {
            latency(SHORT_LATENCY_MS)
            val crew = requireCrew(crewId)
            if (crew.myRole != CrewRole.LEADER) throw CrewException(Reason.NOT_ALLOWED)
            val reply = CrewReply(newId("rr"), me(CrewRole.LEADER), content.trim(), now)
            reviewStore.update { map ->
                val list = map[crewId].orEmpty()
                val target = list.find { it.id == reviewId } ?: throw CrewException(Reason.NOT_FOUND)
                if (target.leaderReply != null) throw CrewException(Reason.ALREADY_WRITTEN)
                map + (crewId to list.map { if (it.id == reviewId) it.copy(leaderReply = reply) else it })
            }
        }

    override suspend fun favoriteProperties(): Result<List<CrewProperty>> = mockCall {
        latency(SHORT_LATENCY_MS)
        MockCrewSeed.properties
    }

    override suspend fun properties(ids: List<String>): Result<List<CrewProperty>> = mockCall {
        latency(SHORT_LATENCY_MS)
        ids.mapNotNull { id -> MockCrewSeed.properties.find { it.id == id } }
    }

    override suspend fun searchAddress(query: String): Result<List<AddressResult>> = mockCall {
        latency(SHORT_LATENCY_MS)
        val key = query.normalized()
        if (key.isEmpty()) {
            emptyList()
        } else {
            MockCrewSeed.addresses.filter {
                it.roadAddress.normalized().contains(key) || it.jibunAddress.normalized().contains(key)
            }
        }
    }

    override suspend fun reverseGeocode(latitude: Double, longitude: Double): Result<AddressResult> =
        mockCall {
            latency(SHORT_LATENCY_MS)
            // 실제로는 카카오 로컬 API의 좌표→주소 변환을 쓴다. mock은 가장 가까운 예시 주소를 돌려준다
            MockCrewSeed.addresses.minBy {
                val dLat = it.latitude - latitude
                val dLng = it.longitude - longitude
                dLat * dLat + dLng * dLng
            }
        }

    private fun me(role: CrewRole) = CrewAuthor(ME_ID, ME_NAME, role, isMe = true)

    private fun requireCrew(crewId: String): Crew =
        _crews.value.find { it.id == crewId } ?: throw CrewException(Reason.NOT_FOUND)

    /**
     * 크루 하나를 검사하고 바꾸는 일을 update 안에서 한 번에 한다 — 검사와 쓰기 사이에 다른 변경이 끼어들지 않게.
     * [transform]은 다시 불릴 수 있으니 부수 효과 없이 쓴다(검사 실패는 예외로 알린다).
     */
    private fun modifyCrew(crewId: String, transform: (Crew) -> Crew): Crew {
        lateinit var changed: Crew
        _crews.update { list ->
            val crew = list.find { it.id == crewId } ?: throw CrewException(Reason.NOT_FOUND)
            changed = transform(crew)
            list.map { if (it.id == crewId) changed else it }
        }
        return changed
    }

    private fun updateBoard(crewId: String, transform: (CrewReportBoard) -> CrewReportBoard) {
        boardStore.update { map ->
            val board = map[crewId] ?: throw CrewException(Reason.NOT_FOUND)
            map + (crewId to transform(board))
        }
    }

    /** runCatching과 같지만 취소는 삼키지 않는다 — 취소된 요청이 실패로 바뀌어 화면 상태를 덮어쓰지 않게 */
    private inline fun <T> mockCall(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun latency(millis: Long = DEFAULT_LATENCY_MS) = delay(millis)

    private fun String.normalized() = filterNot { it.isWhitespace() }

    companion object {
        const val ME_ID = "me"
        const val ME_NAME = "나"
        const val ME_HEADLINE = "크루장"
        const val APPROVAL_DELAY_MS = 10_000L
        private const val DEFAULT_LATENCY_MS = 400L
        private const val SHORT_LATENCY_MS = 200L
        private const val PAYMENT_LATENCY_MS = 1_500L

        private val CANCELABLE = setOf(CrewStatus.UPCOMING, CrewStatus.RECRUITING, CrewStatus.CLOSED)
        private val DELETABLE = setOf(CrewStatus.DRAFT, CrewStatus.UPCOMING, CrewStatus.CANCELED)

        /** 시안의 시각(10:00)처럼 임장은 정각·30분 단위로 잡는다 */
        internal fun at(date: LocalDate, hour: Int, minute: Int = 0): LocalDateTime =
            LocalDateTime.of(date, LocalTime.of(hour, minute))
    }
}

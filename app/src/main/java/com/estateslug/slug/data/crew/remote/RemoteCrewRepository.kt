package com.estateslug.slug.data.crew.remote

import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.data.favorite.ApplicationScope
import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.SkipBodyLogging
import com.estateslug.slug.data.network.sales.RemoteSalesDataRepository
import com.estateslug.slug.data.network.user.RemoteUserDataRepository
import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewEditScope
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewException.Reason
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewProperty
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 임장크루 서버 저장소(dev 게이트웨이 Swagger 2026-09-29 기준).
 *
 * 서버에서 받은 응답(DTO)을 그대로 모아 두고, 관찰하는 쪽에 도메인 모델로 바꿔 내보낸다 — 크루장 프로필·내 참가 신청이
 * 나중에 와도 같은 크루가 다시 그려진다. 받는 시점은 화면이 정한다(refresh 계열). 쓰기가 끝나면 바뀐 것만 다시 받는다.
 *
 * 서버와 앱이 다른 점(문서: docs/design-system/imjang-crew-wireframe-design_26_09_29.md "서버 연동"):
 * - 모집은 크루를 공개하는 순간 시작한다(작성 중 → 모집 시작). 모집 예정·알림은 없다([CrewFeatures.SERVER]).
 * - 참가는 신청(매치) 뒤 결제로 확정된다. 결제 대기 신청이 있으면 새로 신청하지 않고 그 신청을 결제한다.
 * - 글쓴이 이름이 오지 않는다. 크루원 보고서의 좋아요 여부도 오지 않아 이 기기에서 누른 것만 기억한다.
 * - 후기는 크루장 단위로 모인다. 크루 상세의 후기 탭은 그 크루장이 받은 후기를 보인다.
 */
@Singleton
class RemoteCrewRepository @Inject constructor(
    private val publicService: CrewPublicService,
    private val userService: CrewUserService,
    private val localUser: LocalUserDataRepository,
    private val userData: RemoteUserDataRepository,
    private val salesData: RemoteSalesDataRepository,
    private val files: CrewFileTransfer,
    @ApplicationScope scope: CoroutineScope,
    private val clock: Clock,
) : CrewRepository {

    override val features: CrewFeatures = CrewFeatures.SERVER

    private val today: LocalDate get() = LocalDate.now(clock)
    private val now: LocalDateTime get() = LocalDateTime.now(clock)

    /** 지금 로그인한 사용자. 바뀌면(다른 계정으로 로그인) 받아 둔 것을 모두 버린다 */
    private val me = MutableStateFlow<String?>(null)
    private val schedules = MutableStateFlow<Map<String, CrewScheduleDTO>>(emptyMap())
    private val leaders = MutableStateFlow<Map<String, CrewLeaderDTO>>(emptyMap())

    /** 크루 id → 내 참가 신청(살아 있는 것 우선) */
    private val matches = MutableStateFlow<Map<String, CrewMatchDTO>>(emptyMap())
    private val homeIds = MutableStateFlow(HomeIds())
    private val _leaderStatus = MutableStateFlow(LeaderStatus())
    private val commentStore = MutableStateFlow<Map<String, List<CrewComment>>>(emptyMap())
    private val boardStore = MutableStateFlow<Map<String, CrewReportBoard>>(emptyMap())
    private val reviewStore = MutableStateFlow<Map<String, List<CrewReview>>>(emptyMap())
    private val receiptStore = MutableStateFlow<Map<String, PaymentReceipt>>(emptyMap())
    private val myReportStore = MutableStateFlow<List<MyReportItem>>(emptyList())

    /** 이 기기에서 좋아요를 누른 크루원 보고서 — 서버가 크루원 보고서의 좋아요 여부를 주지 않는다 */
    private val likedReports = MutableStateFlow<Set<String>>(emptySet())

    /** 홈 목록의 크루 id. 내가 이끄는 크루 → 참가(결제 대기 포함) → 진행 중(공개 검색) 순 */
    private data class HomeIds(
        val leading: List<String> = emptyList(),
        val joined: List<String> = emptyList(),
        val ongoing: List<String> = emptyList(),
    )

    override val leaderStatus: StateFlow<LeaderStatus> = _leaderStatus.asStateFlow()

    override val crews: StateFlow<List<Crew>> =
        combine(schedules, matches, leaders, homeIds, me) { schedules, matches, leaders, ids, me ->
            (ids.leading + ids.joined + ids.ongoing).distinct().mapNotNull { id ->
                schedules[id]?.let { toCrew(it, me, matches, leaders) }
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val myReports: Flow<List<MyReportItem>> = myReportStore.asStateFlow()

    override fun crew(crewId: String): Flow<Crew?> =
        combine(schedules, matches, leaders, me) { schedules, matches, leaders, me ->
            schedules[crewId]?.let { toCrew(it, me, matches, leaders) }
        }.distinctUntilChanged()

    override fun comments(crewId: String): Flow<List<CrewComment>> =
        commentStore.map { it[crewId].orEmpty() }.distinctUntilChanged()

    override fun reportBoard(crewId: String): Flow<CrewReportBoard?> =
        boardStore.map { it[crewId] }.distinctUntilChanged()

    override fun reviews(crewId: String): Flow<List<CrewReview>> =
        reviewStore.map { it[crewId].orEmpty() }.distinctUntilChanged()

    /** 이 기기에서 결제한 영수증은 결제 수단까지 남아 있다. 앱을 다시 켠 뒤에는 서버 주문으로 만든다(수단 없음) */
    override fun receipt(receiptId: String): Flow<PaymentReceipt?> =
        receiptStore
            .onStart { if (receiptStore.value[receiptId] == null) quietly { loadReceipt(receiptId) } }
            .map { it[receiptId] }
            .distinctUntilChanged()

    // ---- 받기 ----

    override suspend fun refresh(): Result<Unit> = call {
        val me = requireMe()
        coroutineScope {
            val status = async { loadLeaderStatus(me) }
            val myMatches = async { loadMatches(me) }
            val ongoing = async { publicService.searchSchedules(ORDER_RECENT, null, HOME_PAGE_SIZE).content.orEmpty() }
            val leading = if (status.await().qualification in LEADER_WITH_SCHEDULES) {
                // 정지된 크루장은 목록을 막을 수 있다 — 막히면 빈 목록으로 본다
                denied { userService.getMySchedules(me, null, HOME_PAGE_SIZE) }?.content.orEmpty()
            } else {
                emptyList()
            }
            val ongoingList = ongoing.await()
            putSchedules(leading)
            putMaskedSchedules(ongoingList)

            // 참가한 크루 중 다른 목록에 없는 것은 하나씩 받는다(참가자에게만 오는 장소·안내 포함).
            // 이미 끝난 크루는 받아 둔 것을 쓴다 — 탭에 올 때마다 지난 크루 수십 개를 다시 받지 않게
            val known = (leading + ongoingList).mapNotNull { it.crewScheduleId?.toString() }.toSet()
            val cached = schedules.value
            val joinedIds = myMatches.await().filterValues { CrewRemoteMapper.isConfirmed(it) || CrewRemoteMapper.isPendingPayment(it) }
                .keys.toList()
            joinedIds.filter { it !in known && cached[it]?.status !in FINAL_SCHEDULE_STATUSES }
                .map { id -> async { quietly { publicService.getSchedule(id, me) } } }
                .awaitAll()
                .filterNotNull()
                .let(::putSchedules)

            homeIds.value = HomeIds(
                leading = leading.mapNotNull { it.crewScheduleId?.toString() },
                joined = joinedIds,
                ongoing = ongoingList.mapNotNull { it.crewScheduleId?.toString() },
            )
        }
    }

    override suspend fun refreshCrew(crewId: String): Result<Unit> = call {
        val me = requireMe()
        // 자식 작업이 실패하면 coroutineScope는 그 예외를 그대로 던진다 — 바꾸기는 자식 안에서, 지우기는 밖에서 한다
        val (dto, myMatches) = try {
            coroutineScope {
                val schedule = async { scheduleOrNotFound(crewId, me) }
                val myMatches = async { loadMatches(me) }
                schedule.await() to myMatches.await()
            }
        } catch (e: CrewException) {
            if (e.reason == Reason.NOT_FOUND) forgetCrew(crewId)
            throw e
        }
        putSchedules(listOf(dto))
        val crew = toCrew(dto, me, myMatches, leaders.value) ?: run {
            forgetCrew(crewId)
            throw CrewException(Reason.NOT_FOUND)
        }
        // 딸린 것은 따로 실패해도 크루는 보인다 — 받아 둔 값을 그대로 둔다
        coroutineScope {
            launch { quietly { loadLeader(crew.leader.id) } }
            launch { quietly { loadComments(me, crewId) } }
            if (crew.myRole != CrewRole.GUEST || crew.status == CrewStatus.FINISHED) {
                // 참가자 전용 목록은 참가자만 부른다. 끝난 크루를 보는 사람은 크루장 보고서 미리보기만 받는다
                launch { quietly { loadBoard(me, crewId, withReports = crew.myRole != CrewRole.GUEST) } }
            }
            if (crew.status == CrewStatus.FINISHED) {
                launch { quietly { loadReviews(me, crewId, crew.leader.id, myMatches[crewId]) } }
            }
        }
    }

    /** 산 크루장 보고서(결제한 주문) + 참가한 크루에서 내가 올린 보고서 */
    override suspend fun refreshMyReports(): Result<Unit> = call {
        val me = requireMe()
        val purchases = userService.getMyOrders(me, null, ORDER_PAGE_SIZE).content.orEmpty()
            .filter { it.productType == PRODUCT_REPORT && it.status == ORDER_PAID && it.crewScheduleId != null }
        val myMatches = loadMatches(me)
        val finishedMemberCrews = myMatches.filterValues(CrewRemoteMapper::isConfirmed).keys.filter { id ->
            schedules.value[id]?.status == SCHEDULE_COMPLETED
        }
        val purchasedCrews = purchases.map { it.crewScheduleId.toString() }
        val items = coroutineScope {
            (purchasedCrews + finishedMemberCrews).distinct().map { crewId ->
                async { quietly { myReportsIn(me, crewId, crewId in purchasedCrews, crewId in finishedMemberCrews) }.orEmpty() }
            }.awaitAll().flatten()
        }
        myReportStore.value = items
    }

    private suspend fun myReportsIn(me: String, crewId: String, purchased: Boolean, member: Boolean): List<MyReportItem> =
        coroutineScope {
            val title = async { scheduleOf(me, crewId).title.orEmpty() }
            val previews = async { if (purchased) quietly { publicService.getLeaderReportPreviews(crewId, me) }.orEmpty() else emptyList() }
            val reports = async { if (member) quietly { userService.getReports(me, crewId) }.orEmpty() else emptyList() }
            val crewTitle = title.await()
            buildList {
                previews.await().firstOrNull { it.purchased == true }?.let { preview ->
                    add(
                        MyReportItem(
                            crewId = crewId,
                            crewTitle = crewTitle,
                            reportId = CrewReportBoard.LEADER_REPORT_ID,
                            fileName = preview.title.orEmpty(),
                            kind = MyReportKind.LEADER_PURCHASED,
                        )
                    )
                }
                reports.await().firstOrNull { it.userId?.toString() == me && it.userType != CrewRemoteMapper.USER_LEADER }
                    ?.let { mine ->
                        add(
                            MyReportItem(
                                crewId = crewId,
                                crewTitle = crewTitle,
                                reportId = mine.reportId.toString(),
                                fileName = mine.fileName ?: mine.title.orEmpty(),
                                kind = MyReportKind.MINE,
                            )
                        )
                    }
            }
        }

    // ---- 크루장 ----

    override suspend fun applyLeader(application: LeaderApplication): Result<Unit> =
        call(HTTP_CONFLICT to Reason.NOT_ALLOWED) {
            val me = requireMe()
            val request = CreateCrewLeaderRequestDTO(
                leaderName = localUser.getUserName().getOrNull().orEmpty(),
                introduction = application.introduction,
                snsLinks = application.links,
                activityRegion = application.activityRegion,
                certifications = application.careers.joinToString(", ").takeIf { it.isNotBlank() },
                contact = application.contact,
                investmentAssets = application.investmentAssets,
                investmentYears = application.investmentYears,
            )
            val dto = userService.applyLeader(me, request, files.formPart(PART_PORTFOLIO, application.portfolio), SkipBodyLogging)
            leaders.update { it + (me to dto) }
            _leaderStatus.value = CrewRemoteMapper.leaderStatusOf(dto)
        }

    override suspend fun createCrew(draft: CrewDraft): Result<String> =
        call(HTTP_CONFLICT to Reason.SCHEDULE_CONFLICT) {
            val me = requireMe()
            // 프로세스가 되살아나 크루 만들기에서 바로 시작했으면 상태를 아직 모른다 — 한 번 받아 본다
            val approved = _leaderStatus.value.qualification == LeaderQualification.APPROVED ||
                loadLeaderStatus(me).qualification == LeaderQualification.APPROVED
            if (!approved) throw CrewException(Reason.NOT_ALLOWED)
            val dto = userService.createSchedule(me, CrewRemoteMapper.toCreateRequest(draft))
            val id = dto.crewScheduleId?.toString() ?: throw CrewException(Reason.NOT_FOUND)
            putSchedules(listOf(dto))
            homeIds.update { it.copy(leading = listOf(id) + it.leading.filterNot { leading -> leading == id }) }
            id
        }

    override suspend fun publishCrew(crewId: String): Result<Unit> =
        call(HTTP_BAD_REQUEST to Reason.PUBLISH_INVALID) {
            val me = requireMe()
            putSchedules(listOf(userService.publishSchedule(me, crewId)))
        }

    override suspend fun updateCrew(crewId: String, draft: CrewDraft): Result<Unit> =
        call(HTTP_CONFLICT to Reason.SCHEDULE_CONFLICT) {
            val me = requireMe()
            val crew = currentCrew(me, crewId)
            when (CrewPolicy.editScope(crew, today)) {
                CrewEditScope.FULL -> {
                    // 대상 매물 설정만 실패해도 앞의 수정은 서버에 남는다 — 받은 응답을 먼저 담는다
                    putSchedules(listOf(userService.updateSchedule(me, crewId, CrewRemoteMapper.toFullUpdateRequest(draft))))
                    if (draft.propertyIds != crew.propertyIds) {
                        val ids = draft.propertyIds.mapNotNull(String::toLongOrNull)
                        putSchedules(listOf(userService.updateScheduleProperties(me, crewId, UpdateSchedulePropertiesRequestDTO(ids))))
                    }
                }

                CrewEditScope.SCHEDULE -> CrewRemoteMapper.toScheduleUpdateRequest(draft, crew)?.let { request ->
                    putSchedules(listOf(userService.updateSchedule(me, crewId, request)))
                }

                CrewEditScope.NONE -> throw CrewException(Reason.EDIT_LOCKED)
            }
        }

    override suspend fun completeCrew(crewId: String): Result<Unit> = call {
        val me = requireMe()
        if (!CrewPolicy.canComplete(currentCrew(me, crewId), today)) throw CrewException(Reason.NOT_ALLOWED)
        userService.completeSchedule(me, crewId)
        refreshScheduleOr(me, crewId) { it.copy(status = SCHEDULE_COMPLETED) }
    }

    override suspend fun cancelRecruit(crewId: String): Result<Unit> = call {
        val me = requireMe()
        userService.cancelSchedule(me, crewId, CancelScheduleRequestDTO(LEADER_CANCEL_REASON))
        refreshScheduleOr(me, crewId) { it.copy(status = SCHEDULE_CANCELLED, cancelReason = LEADER_CANCEL_REASON) }
    }

    override suspend fun deleteCrew(crewId: String): Result<Unit> = call {
        val me = requireMe()
        userService.deleteSchedule(me, crewId)
        forgetCrew(crewId)
    }

    override suspend fun setAlarm(crewId: String, isOn: Boolean): Result<Unit> = unsupported()

    // ---- 결제 ----

    override suspend fun pay(request: PaymentRequest): Result<PaymentReceipt> = call {
        val me = requireMe()
        val crew = currentCrew(me, request.crewId)
        val receipt = when (request.purpose) {
            PaymentPurpose.JOIN -> payJoin(me, crew, request)
            PaymentPurpose.LEADER_REPORT -> payLeaderReport(me, crew, request)
        }
        receiptStore.update { it + (receipt.id to receipt) }
        receipt
    }

    /** 참가: 결제 대기 신청이 있으면 그것을, 없으면 새로 신청해 결제한다. 무료 크루는 신청만으로 확정된다 */
    private suspend fun payJoin(me: String, crew: Crew, request: PaymentRequest): PaymentReceipt {
        if (crew.myRole != CrewRole.GUEST) throw CrewException(Reason.ALREADY_JOINED)
        val pending = loadMatches(me)[crew.id]?.takeIf(CrewRemoteMapper::isPendingPayment)
        val match = pending ?: httpErrors(HTTP_CONFLICT to Reason.ALREADY_JOINED, HTTP_BAD_REQUEST to Reason.NOT_RECRUITING) {
            userService.createMatch(me, CreateMatchRequestDTO(crew.id.toServerId(), PARTICIPANT_COUNT)).match
        } ?: throw CrewException(Reason.NOT_FOUND)
        matches.update { it + (crew.id to match) }
        val order = if (CrewRemoteMapper.isConfirmed(match)) {
            null
        } else {
            val matchId = match.crewMatchId?.toString() ?: throw CrewException(Reason.NOT_FOUND)
            httpErrors(HTTP_BAD_REQUEST to Reason.SEAT_TAKEN) {
                userService.payMatch(me, matchId, PayOrderRequestDTO(payToken = null))
            }
        }
        // 확정·인원을 다시 받는다. 결제 순간 정원이 찼으면 서버가 환불하고 신청을 취소한다
        quietly { loadMatches(me) }
        quietly { putSchedules(listOf(publicService.getSchedule(crew.id, me))) }
        if (order != null && order.status != ORDER_PAID) throw CrewException(Reason.SEAT_TAKEN)
        // 결제됐다 — 신청 목록을 다시 받지 못했어도 확정으로 담아 [결제 이어하기]가 남지 않게
        matches.update { current ->
            if (CrewRemoteMapper.isConfirmed(current[crew.id])) current
            else current + (crew.id to match.copy(status = CrewRemoteMapper.MATCH_CONFIRMED))
        }
        // 이제 참가자다 — 상세로 돌아가면 보고서 탭이 생기므로 미리 받아 둔다
        quietly { loadBoard(me, crew.id) }
        return PaymentReceipt(
            id = order?.orderId?.toString() ?: "$FREE_RECEIPT_PREFIX${match.crewMatchId}",
            crewId = crew.id,
            purpose = PaymentPurpose.JOIN,
            itemTitle = crew.title,
            method = request.method,
            cardCompany = request.cardCompany,
            installmentMonths = request.installmentMonths,
            amount = order?.amount?.toInt() ?: 0,
            paidAt = order?.paidAt ?: now,
        )
    }

    /**
     * 크루장 보고서: 구매 주문을 만들고 그 주문을 결제한다(크루원은 크루원가).
     * 결제가 실패했거나 응답을 놓친 뒤 다시 누르면, 이미 샀는지 먼저 보고 결제되지 않은 주문을 이어 결제한다 —
     * 누를 때마다 새 주문을 만들지 않게(서버: "READY/FAILED 주문을 결제합니다").
     */
    private suspend fun payLeaderReport(me: String, crew: Crew, request: PaymentRequest): PaymentReceipt {
        if (crew.myRole == CrewRole.LEADER) throw CrewException(Reason.NOT_ALLOWED)
        val board = quietly { loadBoard(me, crew.id, withReports = crew.myRole != CrewRole.GUEST) }?.board
            ?: boardStore.value[crew.id]
            ?: throw CrewException(Reason.NOT_FOUND)
        val report = board.leaderReport
        val reportId = report.id ?: throw CrewException(Reason.NOT_ALLOWED)
        if (report.isPurchased) throw CrewException(Reason.ALREADY_PURCHASED)
        // 보고서 탭이 옛 값일 수 있다 — 주문 목록에서도 이미 결제했는지 본다(이중 결제 방지). 목록을 못 받으면 사지 않는다
        val orders = userService.getMyOrders(me, null, ORDER_PAGE_SIZE).content.orEmpty()
            .filter { it.productType == PRODUCT_REPORT && it.reportId?.toString() == reportId }
        if (orders.any { it.status == ORDER_PAID }) throw CrewException(Reason.ALREADY_PURCHASED)
        val unpaid = orders.firstOrNull { it.status in RETRYABLE_ORDER_STATUSES }
        val orderId = unpaid?.orderId?.toString() ?: httpErrors(HTTP_BAD_REQUEST to Reason.NOT_ALLOWED) {
            userService.purchaseReport(me, crew.id, reportId).orderId?.toString()
        } ?: throw CrewException(Reason.NOT_FOUND)
        val order = httpErrors(HTTP_BAD_REQUEST to Reason.PAYMENT_FAILED) {
            userService.payOrder(me, orderId, PayOrderRequestDTO(payToken = null))
        }
        quietly { loadBoard(me, crew.id) }
        if (order.status != ORDER_PAID) throw CrewException(Reason.PAYMENT_FAILED)
        return PaymentReceipt(
            id = orderId,
            crewId = crew.id,
            purpose = PaymentPurpose.LEADER_REPORT,
            itemTitle = report.fileName ?: crew.title,
            method = request.method,
            cardCompany = request.cardCompany,
            installmentMonths = request.installmentMonths,
            amount = (order.amount ?: report.priceFor(crew.myRole == CrewRole.MEMBER).toLong()).toInt(),
            paidAt = order.paidAt ?: now,
        )
    }

    private suspend fun loadReceipt(receiptId: String) {
        val me = requireMe()
        val order = userService.getOrder(me, receiptId)
        val crewId = order.crewScheduleId?.toString() ?: return
        val title = quietly { scheduleOf(me, crewId).title }.orEmpty()
        val receipt = PaymentReceipt(
            id = receiptId,
            crewId = crewId,
            purpose = if (order.productType == PRODUCT_REPORT) PaymentPurpose.LEADER_REPORT else PaymentPurpose.JOIN,
            itemTitle = title,
            method = null,
            cardCompany = null,
            installmentMonths = 0,
            amount = (order.amount ?: 0L).toInt(),
            paidAt = order.paidAt ?: order.createdAt ?: now,
        )
        receiptStore.update { if (receiptId in it) it else it + (receiptId to receipt) }
    }

    override suspend fun cancelParticipation(crewId: String): Result<Unit> = call {
        val me = requireMe()
        val crew = currentCrew(me, crewId)
        if (crew.myRole != CrewRole.MEMBER) throw CrewException(Reason.NOT_ALLOWED)
        if (!CrewPolicy.canCancelParticipation(crew, today)) throw CrewException(Reason.CANCEL_LOCKED)
        val matchId = matches.value[crewId]?.crewMatchId?.toString() ?: throw CrewException(Reason.NOT_FOUND)
        val canceled = userService.cancelMatch(me, matchId, MEMBER_CANCEL_REASON)
        // 다시 받기가 실패해도 [참가 취소]가 남지 않게 취소된 신청을 먼저 담는다
        matches.update { it + (crewId to canceled) }
        quietly { loadMatches(me) }
        quietly { putSchedules(listOf(publicService.getSchedule(crewId, me))) }
    }

    // ---- 댓글 ----

    override suspend fun addComment(crewId: String, content: String): Result<Unit> = call {
        val me = requireMe()
        val written = userService.addComment(me, crewId, CreateScheduleCommentRequestDTO(crewId.toServerId(), content.trim(), null))
        // 이미 저장됐다 — 다시 받지 못해도 실패로 알리면 사용자가 또 등록해 같은 댓글이 둘 생긴다
        if (quietly { loadComments(me, crewId) } == null) {
            CrewRemoteMapper.toComments(listOf(written), me).firstOrNull()?.let { comment ->
                commentStore.update { it + (crewId to listOf(comment) + it[crewId].orEmpty()) }
            }
        }
    }

    override suspend fun addReply(crewId: String, commentId: String, content: String): Result<Unit> = call {
        val me = requireMe()
        val role = currentCrew(me, crewId).myRole
        val target = commentStore.value[crewId]?.find { it.id == commentId } ?: throw CrewException(Reason.NOT_FOUND)
        if (!target.canReply(role)) throw CrewException(Reason.NOT_ALLOWED)
        val written = userService.addComment(
            me, crewId, CreateScheduleCommentRequestDTO(crewId.toServerId(), content.trim(), commentId.toServerId()),
        )
        if (quietly { loadComments(me, crewId) } == null) {
            CrewRemoteMapper.toReply(written, me)?.let { reply ->
                commentStore.update { map ->
                    map + (crewId to map[crewId].orEmpty().map { if (it.id == commentId) it.copy(replies = it.replies + reply) else it })
                }
            }
        }
    }

    // ---- 보고서 ----

    override suspend fun uploadMyReport(crewId: String, file: CrewFile): Result<Unit> =
        call(HTTP_CONFLICT to Reason.ALREADY_UPLOADED) {
            val me = requireMe()
            val crew = currentCrew(me, crewId)
            if (crew.myRole != CrewRole.MEMBER || !CrewPolicy.canUploadReport(crew)) throw CrewException(Reason.NOT_ALLOWED)
            val uploaded = userService.uploadMemberReport(
                userId = me,
                scheduleId = crewId,
                visibility = CrewRemoteMapper.VISIBILITY_CREW_ONLY,
                reportType = CrewRemoteMapper.REPORT_SUMMARY,
                title = titleOf(file.name),
                file = files.formPart(PART_FILE, file),
                skipBodyLogging = SkipBodyLogging,
            )
            reloadBoardOr(me, crewId, BoardPart.MEMBERS) { board ->
                board.copy(myReport = CrewRemoteMapper.reportOf(uploaded, me, likedReports.value) ?: board.myReport)
            }
        }

    /** 공개 = 크루원에게 공개(CREW_ONLY). 모든 사용자 공개(PUBLIC)는 화면이 그렇게 알리지 않아 쓰지 않는다 */
    override suspend fun setMyReportPublic(crewId: String, isPublic: Boolean): Result<Unit> = call {
        val me = requireMe()
        val mine = boardStore.value[crewId]?.myReport ?: throw CrewException(Reason.NOT_FOUND)
        val visibility = if (isPublic) CrewRemoteMapper.VISIBILITY_CREW_ONLY else CrewRemoteMapper.VISIBILITY_PRIVATE
        userService.updateReport(me, crewId, mine.id, UpdateReportRequestDTO(visibility))
        reloadBoardOr(me, crewId, BoardPart.MEMBERS) { board -> board.copy(myReport = board.myReport?.copy(isPublic = isPublic)) }
    }

    override suspend fun deleteMyReport(crewId: String): Result<Unit> = call {
        val me = requireMe()
        val mine = boardStore.value[crewId]?.myReport ?: throw CrewException(Reason.NOT_FOUND)
        userService.deleteReport(me, crewId, mine.id)
        reloadBoardOr(me, crewId, BoardPart.MEMBERS) { board -> board.copy(myReport = null) }
    }

    override suspend fun uploadLeaderReport(crewId: String, file: CrewFile): Result<Unit> =
        call(HTTP_CONFLICT to Reason.ALREADY_UPLOADED) {
            val me = requireMe()
            val crew = currentCrew(me, crewId)
            if (crew.myRole != CrewRole.LEADER || !CrewPolicy.canUploadReport(crew)) throw CrewException(Reason.NOT_ALLOWED)
            val uploaded = userService.uploadLeaderReport(
                userId = me,
                scheduleId = crewId,
                reportType = CrewRemoteMapper.REPORT_SUMMARY,
                title = titleOf(file.name),
                file = files.formPart(PART_FILE, file),
                skipBodyLogging = SkipBodyLogging,
            )
            reloadBoardOr(me, crewId, BoardPart.LEADER) { board ->
                board.copy(
                    leaderReport = board.leaderReport.copy(
                        status = LeaderReportStatus.PUBLISHED,
                        id = uploaded.reportId?.toString() ?: board.leaderReport.id,
                        fileName = uploaded.fileName ?: file.name,
                    ),
                )
            }
        }

    override suspend fun toggleReportLike(crewId: String, reportId: String): Result<Unit> = call {
        val me = requireMe()
        val board = boardStore.value[crewId] ?: throw CrewException(Reason.NOT_FOUND)
        if (reportId == CrewReportBoard.LEADER_REPORT_ID) {
            val leader = board.leaderReport
            val id = leader.id ?: throw CrewException(Reason.NOT_ALLOWED)
            val updated = if (leader.isLiked) userService.unlikeReport(me, crewId, id) else userService.likeReport(me, crewId, id)
            reloadBoardOr(me, crewId, BoardPart.LEADER) { current ->
                val count = updated.likeCount?.toInt() ?: (leader.likeCount + if (leader.isLiked) -1 else 1)
                current.copy(leaderReport = current.leaderReport.copy(isLiked = !leader.isLiked, likeCount = count))
            }
        } else {
            val report = board.memberReports.find { it.id == reportId } ?: throw CrewException(Reason.NOT_ALLOWED)
            val updated = if (report.isLiked) {
                userService.unlikeReport(me, crewId, reportId)
            } else {
                // 앱을 다시 켜 기억이 사라진 뒤 이미 누른 보고서를 또 누르면 서버가 거절한다 — 눌린 것으로 맞춘다
                try {
                    userService.likeReport(me, crewId, reportId)
                } catch (e: HttpException) {
                    if (e.code() != HTTP_CONFLICT && e.code() != HTTP_BAD_REQUEST) throw e
                    null
                }
            }
            likedReports.update { if (report.isLiked) it - reportId else it + reportId }
            val likeCount = updated?.likeCount?.toInt() ?: report.likeCount
            boardStore.update { map ->
                val current = map[crewId] ?: return@update map
                map + (crewId to current.copy(memberReports = current.memberReports.map {
                    if (it.id == reportId) it.copy(isLiked = !report.isLiked, likeCount = likeCount) else it
                }))
            }
        }
    }

    override suspend fun addReportFeedback(crewId: String, reportId: String, content: String): Result<Unit> = unsupported()

    override suspend fun downloadReport(crewId: String, reportId: String): Result<CrewDownload> = call {
        val me = requireMe()
        // 홈의 임장보고서 탭에서 바로 받으면 이 크루의 보고서 탭을 아직 받지 않았다 — 크루장 보고서 id를 알려고 받는다
        val board = boardStore.value[crewId] ?: quietly { loadBoard(me, crewId) }?.board
        val (serverId, knownName) = if (reportId == CrewReportBoard.LEADER_REPORT_ID) {
            val leader = board?.leaderReport
            (leader?.id ?: throw CrewException(Reason.NOT_FOUND)) to leader?.fileName
        } else {
            val report = (listOfNotNull(board?.myReport) + board?.memberReports.orEmpty()).find { it.id == reportId }
            reportId to (report?.fileName ?: myReportStore.value.find { it.reportId == reportId }?.fileName)
        }
        val response = userService.downloadReport(me, crewId, serverId, SkipBodyLogging)
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            throw mapHttp(HttpException(response), mapOf(HTTP_PAYMENT_REQUIRED to Reason.NOT_PURCHASED))
        }
        val name = CrewFileTransfer.fileNameFromDisposition(response.headers()[HEADER_DISPOSITION])
            ?: knownName?.takeIf { it.isNotBlank() }
            ?: "$DOWNLOAD_NAME_PREFIX$serverId"
        files.saveDownload(body, name)
    }

    /** 템플릿 응답은 문자열 맵이다(명세에 키가 없다) — 주소처럼 보이는 값을 고른다 */
    override suspend fun reportTemplateUrl(crewId: String): Result<String> =
        call(HTTP_NOT_FOUND to Reason.TEMPLATE_NOT_READY) {
            val me = requireMe()
            userService.getReportTemplate(me, crewId).values
                .map(String::trim)
                .firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
                ?: throw CrewException(Reason.TEMPLATE_NOT_READY)
        }

    // ---- 후기 ----

    override suspend fun writeReview(crewId: String, satisfaction: ReviewSatisfaction, content: String): Result<Unit> =
        call(HTTP_CONFLICT to Reason.ALREADY_WRITTEN) {
            val me = requireMe()
            val crew = currentCrew(me, crewId)
            if (crew.myRole != CrewRole.MEMBER || crew.status != CrewStatus.FINISHED) throw CrewException(Reason.NOT_ALLOWED)
            val match = matches.value[crewId]?.takeIf(CrewRemoteMapper::isConfirmed) ?: throw CrewException(Reason.NOT_ALLOWED)
            val matchId = match.crewMatchId ?: throw CrewException(Reason.NOT_ALLOWED)
            val written = userService.writeReview(
                me,
                CreateReviewRequestDTO(
                    crewMatchId = matchId,
                    rating = CrewRemoteMapper.ratingOf(satisfaction),
                    content = content.trim(),
                    visibility = CrewRemoteMapper.VISIBILITY_PUBLIC,
                ),
            )
            // 이미 저장됐다 — 다시 받지 못해도 내 후기를 넣어 두어 [후기 쓰기]가 다시 열리지 않게
            if (quietly { loadReviews(me, crewId, crew.leader.id, match) } == null) {
                CrewRemoteMapper.reviewOf(written, me, matchId.toString())?.let { review ->
                    reviewStore.update { it + (crewId to listOf(review) + it[crewId].orEmpty().filterNot { old -> old.id == review.id }) }
                }
            }
        }

    override suspend fun replyToReview(crewId: String, reviewId: String, content: String): Result<Unit> =
        call(HTTP_CONFLICT to Reason.ALREADY_WRITTEN) {
            val me = requireMe()
            val crew = currentCrew(me, crewId)
            if (crew.myRole != CrewRole.LEADER) throw CrewException(Reason.NOT_ALLOWED)
            val replied = userService.replyToReview(me, reviewId, content.trim())
            if (quietly { loadReviews(me, crewId, crew.leader.id, null) } == null) {
                val reply = CrewRemoteMapper.reviewOf(replied, me, null)?.leaderReply
                reviewStore.update { map ->
                    map + (crewId to map[crewId].orEmpty().map { if (it.id == reviewId) it.copy(leaderReply = reply) else it })
                }
            }
        }

    // ---- 매물 ----

    override suspend fun favoriteProperties(): Result<List<CrewProperty>> = call {
        val me = requireMe()
        userData.getFavoriteProductsByCursor(me, null, FAVORITE_PAGE_SIZE).items.map { item ->
            CrewProperty(
                id = item.id,
                name = item.buildingName?.takeIf { it.isNotBlank() } ?: item.address,
                address = item.address,
            )
        }
    }

    override suspend fun properties(ids: List<String>): Result<List<CrewProperty>> = call {
        if (ids.isEmpty()) return@call emptyList()
        val byId = salesData.getCourtSales(ids.toTypedArray()).getOrThrow().associateBy { it.id }
        ids.mapNotNull { id ->
            byId[id]?.let { item ->
                CrewProperty(id = id, name = item.salesBuildingName.ifBlank { item.salesAddress }, address = item.salesAddress)
            }
        }
    }

    override suspend fun searchAddress(query: String): Result<List<AddressResult>> = unsupported()

    override suspend fun reverseGeocode(latitude: Double, longitude: Double): Result<AddressResult> = unsupported()

    // ---- 내부 ----

    private fun toCrew(
        dto: CrewScheduleDTO,
        me: String?,
        matches: Map<String, CrewMatchDTO>,
        leaders: Map<String, CrewLeaderDTO>,
    ): Crew? {
        val id = dto.crewScheduleId?.toString() ?: return null
        return CrewRemoteMapper.toCrew(dto, me, matches[id], leaders[dto.crewLeaderUserId?.toString()])
    }

    private suspend fun requireMe(): String {
        val id = localUser.getUserId().getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw CrewException(Reason.NOT_ALLOWED)
        if (me.value != id) {
            clear()
            me.value = id
        }
        return id
    }

    override fun clear() {
        me.value = null
        schedules.value = emptyMap()
        leaders.value = emptyMap()
        matches.value = emptyMap()
        homeIds.value = HomeIds()
        _leaderStatus.value = LeaderStatus()
        commentStore.value = emptyMap()
        boardStore.value = emptyMap()
        reviewStore.value = emptyMap()
        receiptStore.value = emptyMap()
        myReportStore.value = emptyList()
        likedReports.value = emptySet()
    }

    /** 개인화된 응답(크루장 목록·상세·참가 크루)으로 바꾼다 */
    private fun putSchedules(list: List<CrewScheduleDTO>) {
        if (list.isEmpty()) return
        schedules.update { map -> map + list.mapNotNull { dto -> dto.crewScheduleId?.let { it.toString() to dto } } }
    }

    /**
     * 공개 검색 결과는 장소·운영 안내가 가려져 온다. 상세에서 받아 둔 값을 지우지 않게 남긴다
     * (참가를 취소하면 상세를 다시 받으며 가려진 값으로 바뀐다).
     */
    private fun putMaskedSchedules(list: List<CrewScheduleDTO>) {
        if (list.isEmpty()) return
        schedules.update { map ->
            map + list.mapNotNull { dto ->
                val id = dto.crewScheduleId?.toString() ?: return@mapNotNull null
                val old = map[id]
                id to dto.copy(
                    meetingPlace = dto.meetingPlace?.takeIf { it.isNotBlank() } ?: old?.meetingPlace,
                    operationNotice = dto.operationNotice?.takeIf { it.isNotBlank() } ?: old?.operationNotice,
                )
            }
        }
    }

    private fun forgetCrew(crewId: String) {
        schedules.update { it - crewId }
        homeIds.update { ids ->
            ids.copy(
                leading = ids.leading - crewId,
                joined = ids.joined - crewId,
                ongoing = ids.ongoing - crewId,
            )
        }
        commentStore.update { it - crewId }
        boardStore.update { it - crewId }
        reviewStore.update { it - crewId }
    }

    /** 쓰기 뒤 크루를 다시 받는다. 받지 못하면 받아 둔 크루를 [patch]로 고쳐 둔다 — 쓰기는 이미 성공했다 */
    private suspend fun refreshScheduleOr(me: String, crewId: String, patch: (CrewScheduleDTO) -> CrewScheduleDTO) {
        val fresh = quietly { publicService.getSchedule(crewId, me) }
        if (fresh != null) {
            putSchedules(listOf(fresh))
        } else {
            schedules.update { map -> map[crewId]?.let { map + (crewId to patch(it)) } ?: map }
        }
    }

    /** 보고서 탭에서 쓰기가 바꾼 쪽 — 크루장 보고서(미리보기) 또는 내 보고서·크루원 보고서(참가자용 목록) */
    private enum class BoardPart { LEADER, MEMBERS }

    /**
     * 쓰기 뒤 보고서 탭을 다시 받는다. 쓰기가 바꾼 쪽([part])을 새로 받지 못했으면 받아 둔 보고서 탭을 [patch]로 고쳐 둔다 —
     * 쓰기는 이미 성공했으니 [업로드] 등이 옛 모양으로 남아 다시 누르면 오류가 나지 않게.
     */
    private suspend fun reloadBoardOr(
        me: String,
        crewId: String,
        part: BoardPart,
        patch: (CrewReportBoard) -> CrewReportBoard,
    ) {
        val load = quietly { loadBoard(me, crewId) }
        val fresh = when (part) {
            BoardPart.LEADER -> load?.previewsFresh == true
            BoardPart.MEMBERS -> load?.reportsFresh == true
        }
        if (!fresh) boardStore.update { map -> map[crewId]?.let { map + (crewId to patch(it)) } ?: map }
    }

    /** 크루 상세. 없거나(404) 남의 작성 중 크루(403, 크루장만 본다)면 찾을 수 없다고 알린다 */
    private suspend fun scheduleOrNotFound(crewId: String, me: String): CrewScheduleDTO =
        try {
            publicService.getSchedule(crewId, me)
        } catch (e: HttpException) {
            if (e.code() == HTTP_NOT_FOUND || e.code() == HTTP_FORBIDDEN) throw CrewException(Reason.NOT_FOUND, e)
            throw e
        }

    private suspend fun scheduleOf(me: String, crewId: String): CrewScheduleDTO =
        schedules.value[crewId] ?: publicService.getSchedule(crewId, me).also { putSchedules(listOf(it)) }

    private suspend fun currentCrew(me: String, crewId: String): Crew =
        toCrew(scheduleOf(me, crewId), me, matches.value, leaders.value) ?: throw CrewException(Reason.NOT_FOUND)

    private suspend fun loadLeaderStatus(me: String): LeaderStatus {
        val dto = try {
            userService.getMyLeader(me)
        } catch (e: HttpException) {
            // 신청한 적이 없으면 404
            if (e.code() == HTTP_NOT_FOUND) null else throw e
        }
        dto?.let { leader -> leaders.update { it + (me to leader) } }
        return CrewRemoteMapper.leaderStatusOf(dto).also { _leaderStatus.value = it }
    }

    private suspend fun loadMatches(me: String): Map<String, CrewMatchDTO> {
        val all = mutableListOf<CrewMatchDTO>()
        var cursor: Long? = null
        var pages = 0
        do {
            val page = userService.getMyMatches(me, cursor, MATCH_PAGE_SIZE)
            all += page.content.orEmpty()
            cursor = page.cursor
            pages++
        } while (page.hasNext == true && cursor != null && pages < MATCH_MAX_PAGES)
        return CrewRemoteMapper.currentMatches(all).also { matches.value = it }
    }

    private suspend fun loadLeader(leaderId: String) {
        if (leaderId.isEmpty()) return
        val dto = publicService.getLeader(leaderId)
        leaders.update { it + (leaderId to dto) }
    }

    private suspend fun loadComments(me: String, crewId: String) {
        val page = userService.getComments(me, crewId, null, COMMENT_PAGE_SIZE)
        commentStore.update { it + (crewId to CrewRemoteMapper.toComments(page.content.orEmpty(), me)) }
    }

    /** 보고서 탭을 받은 결과. 크루장 보고서는 미리보기에서, 내 보고서·크루원 보고서는 참가자용 목록에서 온다 */
    private class BoardLoad(val board: CrewReportBoard, val previewsFresh: Boolean, val reportsFresh: Boolean)

    /**
     * 미리보기(공개)와 참가자용 목록을 받아 보고서 탭을 만든다. 받은 쪽만 새로 쓰고, 받지 못한 쪽(부르지 않은 쪽 포함)은
     * 받아 둔 값을 둔다 — 한쪽 실패가 빈 목록으로 캐시를 덮지 않게. 둘 다 받지 못했으면 null(받아 둔 값은 그대로).
     * @param withReports 참가자용 목록도 부를지. 참가하지 않은 사람은 권한이 없어(403) 부르지 않는다
     */
    private suspend fun loadBoard(me: String, crewId: String, withReports: Boolean = true): BoardLoad? = coroutineScope {
        val previewsAsync = async { quietly { publicService.getLeaderReportPreviews(crewId, me) } }
        val reportsAsync = async { if (withReports) quietly { userService.getReports(me, crewId) } else null }
        val previews = previewsAsync.await()
        val reports = reportsAsync.await()
        if (previews == null && reports == null) return@coroutineScope null
        val fresh = CrewRemoteMapper.toReportBoard(crewId, previews.orEmpty(), reports.orEmpty(), me, likedReports.value)
        val cached = boardStore.value[crewId]
        val leaderReport = when {
            previews == null -> cached?.leaderReport ?: fresh.leaderReport
            // 파일 이름은 참가자용 목록에 있다 — 그쪽을 못 받았으면 받아 둔 이름을 쓴다
            reports == null && cached?.leaderReport?.id == fresh.leaderReport.id ->
                fresh.leaderReport.copy(fileName = cached?.leaderReport?.fileName ?: fresh.leaderReport.fileName)
            else -> fresh.leaderReport
        }
        val board = fresh.copy(
            leaderReport = leaderReport,
            myReport = if (reports != null) fresh.myReport else cached?.myReport,
            memberReports = if (reports != null) fresh.memberReports else cached?.memberReports.orEmpty(),
        )
        boardStore.update { it + (crewId to board) }
        BoardLoad(board, previewsFresh = previews != null, reportsFresh = reports != null)
    }

    private suspend fun loadReviews(me: String, crewId: String, leaderId: String, myMatch: CrewMatchDTO?) = coroutineScope {
        if (leaderId.isEmpty()) return@coroutineScope
        val leaderReviews = async { publicService.getLeaderReviews(leaderId, null, REVIEW_PAGE_SIZE).content.orEmpty() }
        val myReviews = async {
            if (myMatch == null) emptyList() else quietly { userService.getMyReviews(me, null, REVIEW_PAGE_SIZE).content }.orEmpty()
        }
        val reviews = CrewRemoteMapper.toReviews(leaderReviews.await(), myReviews.await(), me, myMatch?.crewMatchId?.toString())
        reviewStore.update { it + (crewId to reviews) }
    }

    /** 서버 호출 묶음 하나. HTTP 오류는 [errors]에서 업무 오류를 고르고, 없으면 흔한 코드만 바꾼다. 취소는 삼키지 않는다 */
    private suspend inline fun <T> call(vararg errors: Pair<Int, Reason>, block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(mapHttp(e, errors.toMap()))
        } catch (e: Exception) {
            Result.failure(e)
        }

    /** 단계마다 다른 업무 오류를 주고 싶을 때. HTTP 오류를 [CrewException]으로 바꿔 던진다 */
    private inline fun <T> httpErrors(vararg errors: Pair<Int, Reason>, block: () -> T): T =
        try {
            block()
        } catch (e: HttpException) {
            throw mapHttp(e, errors.toMap())
        }

    /** 권한이 없거나(403) 없는 것(404)이면 null. 다른 오류는 그대로 던진다 */
    private inline fun <T> denied(block: () -> T): T? =
        try {
            block()
        } catch (e: HttpException) {
            if (e.code() == HTTP_FORBIDDEN || e.code() == HTTP_NOT_FOUND) null else throw e
        }

    /** 실패해도 흐름을 이어 가는 호출. 취소는 삼키지 않는다 */
    private suspend inline fun <T> quietly(block: () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    private fun <T> unsupported(): Result<T> = Result.failure(CrewException(Reason.UNSUPPORTED))

    private fun String.toServerId(): Long = toLongOrNull() ?: throw CrewException(Reason.NOT_FOUND)

    private fun titleOf(fileName: String): String = fileName.substringBeforeLast('.').ifBlank { fileName }

    companion object {
        /** HTTP 오류 → 업무 오류. 특정 호출의 뜻은 [errors]가 먼저다 */
        internal fun mapHttp(e: HttpException, errors: Map<Int, Reason>): Throwable {
            val reason = errors[e.code()] ?: when (e.code()) {
                HTTP_PAYMENT_REQUIRED -> Reason.PAYMENT_FAILED
                HTTP_FORBIDDEN -> Reason.NOT_ALLOWED
                HTTP_NOT_FOUND -> Reason.NOT_FOUND
                HTTP_TOO_LARGE -> Reason.FILE_TOO_LARGE
                HTTP_UNSUPPORTED_MEDIA -> Reason.UNSUPPORTED_FILE
                else -> null
            }
            return if (reason != null) CrewException(reason, e) else e
        }

        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_PAYMENT_REQUIRED = 402
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_CONFLICT = 409
        private const val HTTP_TOO_LARGE = 413
        private const val HTTP_UNSUPPORTED_MEDIA = 415

        private const val ORDER_RECENT = "RECENT"
        private const val ORDER_PAID = "PAID"
        private const val PRODUCT_REPORT = "REPORT_PURCHASE"
        private const val SCHEDULE_COMPLETED = "COMPLETED"
        private const val SCHEDULE_CANCELLED = "CANCELLED"

        /** 다시 받을 필요가 없는 끝난 크루 */
        private val FINAL_SCHEDULE_STATUSES = setOf(SCHEDULE_COMPLETED, SCHEDULE_CANCELLED, "FAILED", "DELETED")

        /** 이어서 결제할 수 있는 주문(서버: READY/FAILED 주문을 결제한다) */
        private val RETRYABLE_ORDER_STATUSES = setOf("READY", "FAILED")
        private const val PART_PORTFOLIO = "portfolio"
        private const val PART_FILE = "file"
        private const val HEADER_DISPOSITION = "Content-Disposition"
        private const val DOWNLOAD_NAME_PREFIX = "report-"
        private const val FREE_RECEIPT_PREFIX = "match-"
        private const val PARTICIPANT_COUNT = 1

        private const val HOME_PAGE_SIZE = 50
        private const val MATCH_PAGE_SIZE = 100
        private const val MATCH_MAX_PAGES = 5
        private const val COMMENT_PAGE_SIZE = 100
        private const val REVIEW_PAGE_SIZE = 50
        private const val ORDER_PAGE_SIZE = 50
        private const val FAVORITE_PAGE_SIZE = 50

        /** 취소 사유(서버 필수). 사용자가 적는 칸이 없어 정해 둔 문구를 보낸다 */
        private const val LEADER_CANCEL_REASON = "크루장이 모집을 취소했어요"
        private const val MEMBER_CANCEL_REASON = "참가자가 참가를 취소했어요"

        /** 크루장 목록을 받을 상태 — 승인됐거나, 정지됐어도 전에 만든 크루가 있을 수 있다 */
        private val LEADER_WITH_SCHEDULES = setOf(LeaderQualification.APPROVED, LeaderQualification.SUSPENDED)
    }
}

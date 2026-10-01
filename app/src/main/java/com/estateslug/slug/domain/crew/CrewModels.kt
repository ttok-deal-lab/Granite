package com.estateslug.slug.domain.crew

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil

/**
 * 임장크루 도메인 모델. 서버(dev 게이트웨이 Swagger의 임장스케줄·매치·주문·보고서·후기 API)와 Figma 시안(1:21)을 함께 담는다.
 * 서버에 없는 기능(분석 항목·모집 예정 알림·보고서 피드백 등)은 [CrewFeatures]로 끄고, 목 저장소에서만 켠다.
 */

/**
 * 크루 상태.
 * - [DRAFT] 만들었지만 모집을 시작하지 않았다. 크루장에게만 보인다
 * - [UPCOMING] 모집 시작일을 기다린다. 목 저장소만 쓴다 — 서버는 모집을 시작하는 순간 공개한다
 * - [RECRUITING] → [CLOSED](모집완료) 또는 [FAILED](인원이 모자라 성사되지 않음) → [FINISHED](임장 완료)
 * - [CANCELED] 크루장이나 운영에서 취소했다
 */
enum class CrewStatus { DRAFT, UPCOMING, RECRUITING, CLOSED, FAILED, CANCELED, FINISHED }

/** 크루장이 고르는 분석 항목(중복 선택). 서버에 없어 [CrewFeatures.analysis]가 켜진 저장소에서만 쓴다 */
enum class CrewAnalysisItem { COMMERCIAL, INFRA, PRICE, SCHOOL }

/** 내 크루장 자격 심사 상태 */
enum class LeaderQualification { NONE, PENDING, APPROVED, REJECTED, SUSPENDED }

/** 내 크루장 상태. [reason]은 반려·정지 사유(서버 statusReason) */
data class LeaderStatus(
    val qualification: LeaderQualification = LeaderQualification.NONE,
    val reason: String? = null,
)

/** 한 크루 안에서 내 역할. GUEST는 참가가 확정되지 않은 사용자다 */
enum class CrewRole { GUEST, MEMBER, LEADER }

/**
 * 저장소가 지원하는 기능. 서버에 없는 기능은 화면에서 숨긴다(2026-09-29 결정 — 서버 요청 목록은 와이어프레임 문서).
 * 서버가 지원하게 되면 [SERVER]의 값을 켠다.
 */
data class CrewFeatures(
    /** 분석할 내용(항목 선택·항목별 설명) */
    val analysis: Boolean,
    /** 모집 예정 크루와 모집 시작 알림 */
    val upcomingAlarm: Boolean,
    /** 크루원 보고서에 크루장이 남기는 피드백 */
    val reportFeedback: Boolean,
    /** 크루장 신청서의 프로필 사진 */
    val leaderProfileImage: Boolean,
    /** 모임 장소를 주소 검색·지도로 고른다. 꺼져 있으면 글자로 받는다 */
    val placeSearch: Boolean,
) {
    companion object {
        val ALL = CrewFeatures(
            analysis = true,
            upcomingAlarm = true,
            reportFeedback = true,
            leaderProfileImage = true,
            placeSearch = true,
        )

        /** dev 서버(2026-09-29 Swagger) 기준 */
        val SERVER = CrewFeatures(
            analysis = false,
            upcomingAlarm = false,
            reportFeedback = false,
            leaderProfileImage = false,
            placeSearch = false,
        )
    }
}

/**
 * @param main 시·도 짧은 이름(예: 서울) @param sub 시·군·구(예: 관악구). 시·도 전체면 빈 문자열
 * @param district 동·읍·면. 앱은 고르지 않지만 서버에 있으면 그대로 두어, 수정할 때 시·군·구에 섞여 들어가지 않게 한다
 */
data class CrewRegion(val main: String, val sub: String, val district: String = "") {
    val label: String get() = listOf(main, sub, district).filter { it.isNotBlank() }.joinToString(" ")
}

data class CrewPlace(
    val address: String,
    val detail: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val label: String get() = if (detail.isBlank()) address else "$address $detail"
}

/** 모집 기간. [start]가 없으면 아직 모집을 시작하지 않았다(서버는 모집을 시작한 날이 시작일이다) */
data class CrewPeriod(val start: LocalDate?, val end: LocalDate)

/** @param rating 받은 후기의 평균 별점(1~5). 후기가 없으면 null */
data class CrewLeader(
    val id: String,
    val name: String,
    val headline: String,
    val rating: Double? = null,
    val reviewCount: Int = 0,
)

/** 글쓴이. 서버는 이름을 주지 않아 [name]이 빈 문자열일 수 있다 — 화면은 역할로 부른다 */
data class CrewAuthor(
    val id: String,
    val name: String,
    val role: CrewRole,
    val isMe: Boolean = false,
)

/** 임장 대상 매물(관심 매물에서 고른다) */
data class CrewProperty(val id: String, val name: String, val address: String)

data class Crew(
    val id: String,
    val title: String,
    val introduction: String,
    val region: CrewRegion,
    /** 모임 장소. null이면 알 수 없다 — 서버는 크루장과 참가가 확정된 사람에게만 알려 준다 */
    val place: CrewPlace?,
    val meetingAt: LocalDateTime,
    val recruitPeriod: CrewPeriod,
    val capacity: Int,
    val participantCount: Int,
    val fee: Int,
    val analysisItems: List<CrewAnalysisItem>,
    val analysisNotes: Map<CrewAnalysisItem, String>,
    val leader: CrewLeader,
    val status: CrewStatus,
    val myRole: CrewRole,
    val isAlarmOn: Boolean,
    val alarmCount: Int,
    val commentCount: Int,
    /** 임장이 끝나는 시각 */
    val meetingEndAt: LocalDateTime? = null,
    /** 준비물·운영 안내. 장소처럼 크루장과 참가가 확정된 사람에게만 온다 */
    val operationNotice: String? = null,
    /** 대상 매물 id(방문 순서) */
    val propertyIds: List<String> = emptyList(),
    /** 서버가 정한 성사 인원. 없으면 정원의 50% */
    val requiredParticipants: Int? = null,
    /** 참가를 신청했지만 결제를 마치지 않았다 — [결제 이어하기]를 보인다 */
    val hasPendingPayment: Boolean = false,
    /** 크루장이 모집을 취소한 사유 */
    val cancelReason: String? = null,
) {
    /** 성사 기준: 서버 값, 없으면 정원의 50% 이상(올림) — 경험 설계 보드 "크루모집 기준: 50%이상 모이는 경우" */
    val successThreshold: Int get() = requiredParticipants ?: ceil(capacity * SUCCESS_RATIO).toInt()
    val isSuccessReached: Boolean get() = participantCount >= successThreshold
    val isFull: Boolean get() = participantCount >= capacity

    companion object {
        const val SUCCESS_RATIO = 0.5
        const val MIN_CAPACITY = 2

        /** 최대 정원은 기획 미정이라 임시로 30명(사양 7절 질문) */
        const val MAX_CAPACITY = 30

        /** 대상 매물은 1~10개(서버 규칙) */
        const val MAX_PROPERTIES = 10
    }
}

/** 크루장이 수정할 수 있는 범위 */
enum class CrewEditScope {
    /** 모든 항목 */
    FULL,

    /** 모집을 시작한 뒤 — 임장 일시·모임 장소·운영 안내만(서버 규칙) */
    SCHEDULE,

    NONE,
}

/** 크루 운영 규칙. 서버 규칙을 따르고, 서버에 없는 규칙(모집 예정·취소 기한)은 보드 메모의 임시 값이다 */
object CrewPolicy {
    /** 크루의 날짜·시각 기준. 서버가 한국 시각으로 저장·검증하므로 기기 시간대와 관계없이 서울 시각으로 센다 */
    val ZONE: ZoneId = ZoneId.of("Asia/Seoul")

    /** 모집예정 크루는 모집 시작 3일 전부터 목록에 보인다 */
    const val VISIBLE_DAYS_BEFORE_RECRUIT = 3L

    /** 카드가 보이기 시작하면(모집 3일 전) 알림을 신청한 사람이 있을 수 있어 더는 수정할 수 없다 */
    const val EDIT_LOCK_DAYS_BEFORE_RECRUIT = VISIBLE_DAYS_BEFORE_RECRUIT

    /** 참가 취소는 임장 3일 전까지(보드의 "n일 전" — 임시 값) */
    const val CANCEL_LOCK_DAYS_BEFORE_MEETING = 3L

    /** 크루원은 크루장 보고서를 할인가로 산다(할인율 미정 — 임시 30%). 서버는 크루원가를 직접 준다 */
    const val MEMBER_REPORT_DISCOUNT_PERCENT = 30

    /** 모집 마감은 모집을 시작한 날로부터 3일 뒤부터(서버 검증 "시작 후 3~30일") */
    const val RECRUIT_MIN_DAYS = 3L

    /**
     * 모집 마감의 가장 먼 날. 서버는 30일까지 받지만, 마감 시각을 그날 23:59로 보내므로 30일째를 고르면
     * "시작 후 30일"을 몇 시간 넘는다 — 시각까지 재는 서버 검증에도 걸리지 않게 29일로 둔다.
     */
    const val RECRUIT_MAX_DAYS = 29L

    /** 다른 크루장의 모집예정 크루를 목록에 보일지(모집 시작 3일 전부터). 다른 상태는 늘 보인다 */
    fun isListed(crew: Crew, today: LocalDate): Boolean {
        if (crew.status != CrewStatus.UPCOMING) return true
        val start = crew.recruitPeriod.start ?: return false
        return !today.isBefore(start.minusDays(VISIBLE_DAYS_BEFORE_RECRUIT))
    }

    /**
     * 크루장이 수정할 수 있는 범위. 모집 전(작성 중)은 전부, 모집을 시작한 뒤에는 일시·장소·안내만 바꾼다(서버 규칙).
     * 목 저장소의 모집예정 크루는 카드가 보이기 전(모집 시작 4일 전)까지만 고친다(보드 수정 정책).
     */
    fun editScope(crew: Crew, today: LocalDate): CrewEditScope {
        if (crew.myRole != CrewRole.LEADER) return CrewEditScope.NONE
        return when (crew.status) {
            CrewStatus.DRAFT -> CrewEditScope.FULL
            CrewStatus.UPCOMING -> {
                val start = crew.recruitPeriod.start
                if (start != null && today.isBefore(start.minusDays(EDIT_LOCK_DAYS_BEFORE_RECRUIT))) {
                    CrewEditScope.FULL
                } else {
                    CrewEditScope.NONE
                }
            }

            CrewStatus.RECRUITING, CrewStatus.CLOSED -> CrewEditScope.SCHEDULE
            CrewStatus.FAILED, CrewStatus.CANCELED, CrewStatus.FINISHED -> CrewEditScope.NONE
        }
    }

    fun canCancelParticipation(crew: Crew, today: LocalDate): Boolean =
        crew.myRole == CrewRole.MEMBER &&
            (crew.status == CrewStatus.RECRUITING || crew.status == CrewStatus.CLOSED) &&
            !today.isAfter(crew.meetingAt.toLocalDate().minusDays(CANCEL_LOCK_DAYS_BEFORE_MEETING))

    /** 생성·수정 시 모집기간으로 상태를 정한다(목 저장소). 시작일이 없으면 바로 모집한다 */
    fun statusFor(period: CrewPeriod, today: LocalDate): CrewStatus {
        val start = period.start ?: return CrewStatus.RECRUITING
        return if (today.isBefore(start)) CrewStatus.UPCOMING else CrewStatus.RECRUITING
    }

    /** 보고서(내 보고서·크루장 보고서)는 임장이 끝난 뒤에 올린다 — 보드 흐름 "임장 → 보고서 업로드" */
    fun canUploadReport(crew: Crew): Boolean = crew.status == CrewStatus.FINISHED

    /** 누군가 참가를 취소한 뒤의 상태. 정원이 차 마감됐던 크루는 모집기간 안이면 다시 모집한다 */
    fun statusAfterCancel(crew: Crew, today: LocalDate): CrewStatus =
        if (crew.status == CrewStatus.CLOSED && !today.isAfter(crew.recruitPeriod.end)) CrewStatus.RECRUITING else crew.status

    /**
     * 모집 마감일로 고를 수 있는 날: 오늘(모집 시작)로부터 3~29일, 그리고 임장 전날까지. 고를 날이 없으면 null.
     * 마감은 그날 23:59라 임장은 다음 날부터 잡는다.
     */
    fun recruitEndRange(today: LocalDate, meetingDate: LocalDate?): ClosedRange<LocalDate>? {
        val first = today.plusDays(RECRUIT_MIN_DAYS)
        val last = today.plusDays(RECRUIT_MAX_DAYS).let { max ->
            if (meetingDate == null) max else minOf(max, meetingDate.minusDays(1))
        }
        return if (first <= last) first..last else null
    }

    /** 임장 날짜로 고를 수 있는 첫날: 모집 마감 다음 날. 마감일을 아직 안 골랐으면 가장 이른 마감일의 다음 날 */
    fun firstMeetingDate(today: LocalDate, recruitEnd: LocalDate?): LocalDate =
        maxOf(recruitEnd ?: today.plusDays(RECRUIT_MIN_DAYS), today.plusDays(RECRUIT_MIN_DAYS)).plusDays(1)

    /** 작성 중인 크루의 모집을 시작할 수 있는가: 대상 매물이 있고 마감일이 오늘 기준 범위 안(서버 검증과 같다) */
    fun canPublish(crew: Crew, today: LocalDate): Boolean =
        crew.myRole == CrewRole.LEADER &&
            crew.status == CrewStatus.DRAFT &&
            crew.propertyIds.isNotEmpty() &&
            recruitEndRange(today, crew.meetingAt.toLocalDate())?.contains(crew.recruitPeriod.end) == true

    /** 크루장이 임장을 마쳤다고 알릴 수 있는가: 성사된 크루의 임장 날이 된 뒤 */
    fun canComplete(crew: Crew, today: LocalDate): Boolean =
        crew.myRole == CrewRole.LEADER &&
            crew.status == CrewStatus.CLOSED &&
            !today.isBefore(crew.meetingAt.toLocalDate())
}

data class CrewReply(
    val id: String,
    val author: CrewAuthor,
    val content: String,
    val createdAt: LocalDateTime,
)

/** @param isDeleted 지운 댓글. 대댓글이 남아 있어 자리만 보인다 */
data class CrewComment(
    val id: String,
    val author: CrewAuthor,
    val content: String,
    val createdAt: LocalDateTime,
    val replies: List<CrewReply>,
    val isDeleted: Boolean = false,
) {
    /** 크루장 댓글에는 대댓글을 달 수 없고, 크루원·일반인 댓글에는 크루장만 대댓글을 단다 */
    fun canReply(viewerRole: CrewRole): Boolean =
        viewerRole == CrewRole.LEADER && author.role != CrewRole.LEADER
}

enum class LeaderReportStatus { WRITING, PUBLISHED }

/**
 * 크루장 보고서. 서버는 판매 가격·크루원가를 정해 준다.
 * @param id 서버 보고서 id. 아직 올리지 않았으면 null
 * @param previewText 사기 전에 보이는 미리보기(목차·핵심 결론)
 */
data class LeaderReport(
    val status: LeaderReportStatus,
    val fileName: String?,
    val price: Int,
    val memberPrice: Int,
    val isPurchased: Boolean,
    val likeCount: Int,
    val isLiked: Boolean,
    val id: String? = null,
    val previewText: String? = null,
    /** 서버가 이 사용자에게 정한 가격(크루원이면 크루원가). 없으면 역할로 고른다 */
    val applicablePrice: Int? = null,
) {
    /** 내가 낼 가격: 서버가 정한 값, 없으면 크루원가/정가 */
    fun priceFor(isMember: Boolean): Int = applicablePrice ?: if (isMember) memberPrice else price
}

/** 크루원 보고서. [feedback]은 크루장 피드백이며 크루원에게만 보인다 */
data class CrewReport(
    val id: String,
    val owner: CrewAuthor,
    val fileName: String,
    val isPublic: Boolean,
    val likeCount: Int,
    val isLiked: Boolean,
    val uploadedAt: LocalDateTime,
    val feedback: CrewReply?,
)

data class CrewReportBoard(
    val crewId: String,
    val templateFileName: String,
    val leaderReport: LeaderReport,
    val myReport: CrewReport?,
    /** 다른 크루원의 공개 보고서 */
    val memberReports: List<CrewReport>,
) {
    companion object {
        /** 화면 경로에서 크루장 보고서를 가리키는 id. 저장소가 서버 id로 바꾼다 */
        const val LEADER_REPORT_ID = "leader"
    }
}

enum class ReviewSatisfaction { GOOD, NORMAL, BAD }

/**
 * 후기. 서버는 크루장 단위로 모으고 별점(1~5)을 쓴다 — 화면의 만족도 3단계와는 저장소가 바꾼다.
 * @param isMine 이 크루에서 내가 쓴 후기
 * @param leaderReply 크루장 답글
 */
data class CrewReview(
    val id: String,
    val author: CrewAuthor,
    val satisfaction: ReviewSatisfaction,
    val content: String,
    val createdAt: LocalDateTime,
    val isMine: Boolean = false,
    val leaderReply: CrewReply? = null,
)

enum class PaymentPurpose { JOIN, LEADER_REPORT }

enum class PaymentMethod { CARD, KAKAO_PAY, NAVER_PAY }

enum class CardCompany { KB, HYUNDAI, SHINHAN, SAMSUNG, BC, LOTTE, HANA, NH, WOORI, CITI }

data class PaymentRequest(
    val crewId: String,
    val purpose: PaymentPurpose,
    val method: PaymentMethod,
    val cardCompany: CardCompany?,
    val installmentMonths: Int,
)

/** 결제 영수증. [method]는 이 기기에서 고른 수단이다 — 서버 주문에는 없어, 앱을 다시 켠 뒤 서버에서 받으면 null */
data class PaymentReceipt(
    val id: String,
    val crewId: String,
    val purpose: PaymentPurpose,
    val itemTitle: String,
    val method: PaymentMethod?,
    val cardCompany: CardCompany?,
    val installmentMonths: Int,
    val amount: Int,
    val paidAt: LocalDateTime,
)

/** 사용자가 고른 파일. [uri]는 문서 선택기가 준 content Uri 문자열 */
data class CrewFile(val uri: String, val name: String)

/** 내려받은 파일. [uri]로 열 수 있으면 content Uri 문자열, 열 수 없는 위치에 저장했으면 null */
data class CrewDownload(val displayName: String, val uri: String?)

/**
 * 크루장 신청서.
 * @param portfolio 임장보고서(포트폴리오) 파일
 * @param careers 경력·자격증 — 서버에는 한 줄(certifications)로 보낸다
 * @param investmentAssets 투자 자산(원)
 */
data class LeaderApplication(
    val profileImageUri: String?,
    val portfolio: CrewFile,
    val introduction: String,
    val links: List<String>,
    val contact: String,
    val careers: List<String>,
    val activityRegion: String,
    val investmentYears: Int,
    val investmentAssets: Long,
)

/**
 * 크루 만들기·수정 입력. 모집은 만들고 바로 시작하므로 [recruitEnd](마감일)만 받는다.
 * @param meetingEndAt 임장이 끝나는 시각(서버 필수)
 */
data class CrewDraft(
    val title: String,
    val introduction: String,
    val region: CrewRegion,
    val place: CrewPlace,
    val meetingAt: LocalDateTime,
    val meetingEndAt: LocalDateTime,
    val recruitEnd: LocalDate,
    val capacity: Int,
    val fee: Int,
    val analysisItems: List<CrewAnalysisItem>,
    val analysisNotes: Map<CrewAnalysisItem, String>,
    val operationNotice: String,
    val propertyIds: List<String>,
)

data class AddressResult(
    val roadAddress: String,
    val jibunAddress: String,
    val latitude: Double,
    val longitude: Double,
)

enum class MyReportKind { LEADER_PURCHASED, MINE }

data class MyReportItem(
    val crewId: String,
    val crewTitle: String,
    val reportId: String,
    val fileName: String,
    val kind: MyReportKind,
)

/** 저장소가 돌려주는 업무 오류. 화면은 [reason]으로 문구를 고른다 */
class CrewException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        NOT_FOUND,
        NOT_RECRUITING,
        SEAT_TAKEN,
        ALREADY_JOINED,
        NOT_ALLOWED,
        EDIT_LOCKED,
        CANCEL_LOCKED,

        /** 같은 시간대에 내 다른 크루가 있다(서버 409) */
        SCHEDULE_CONFLICT,

        /** 모집을 시작할 조건이 안 된다 — 마감일·대상 매물(서버 400) */
        PUBLISH_INVALID,

        /** 이미 올린 보고서가 있다 */
        ALREADY_UPLOADED,

        /** 이미 쓴 후기·답글이 있다 */
        ALREADY_WRITTEN,
        FILE_TOO_LARGE,
        UNSUPPORTED_FILE,

        /** 결제가 거절됐다(서버 402) */
        PAYMENT_FAILED,

        /** 사지 않은 크루장 보고서를 내려받으려 했다 */
        NOT_PURCHASED,

        /** 이미 산 크루장 보고서다(결제는 됐는데 응답을 놓쳤을 수 있다) */
        ALREADY_PURCHASED,

        /** 보고서 템플릿이 아직 없다 */
        TEMPLATE_NOT_READY,

        /** 이 저장소(목 데이터)에서는 할 수 없다 */
        UNSUPPORTED,
    }
}

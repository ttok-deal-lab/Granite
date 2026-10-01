package com.estateslug.slug.data.crew.remote

import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * 임장크루 API 응답·요청 모양(dev 게이트웨이 Swagger, 2026-09-29). 서버가 빼먹거나 새 값을 보내도 앱이 멈추지 않게
 * 응답 필드는 모두 null을 허용하고, 상태 같은 열거 값은 문자열로 받아 매퍼([CrewRemoteMapper])에서 바꾼다.
 * 난독화 규칙은 이름 끝의 DTO로 잡힌다(proguard-rules.pro "*DTO").
 */

data class CrewCursorPageDTO<T>(
    @SerializedName("content") val content: List<T>?,
    @SerializedName("hasNext") val hasNext: Boolean?,
    @SerializedName("cursor") val cursor: Long?,
)

/** 임장스케줄 = 앱의 크루 */
data class CrewScheduleDTO(
    @SerializedName("crewScheduleId") val crewScheduleId: Long?,
    @SerializedName("crewLeaderUserId") val crewLeaderUserId: Long?,
    @SerializedName("title") val title: String?,
    @JsonAdapter(CrewLocalDateAdapter::class)
    @SerializedName("scheduleDate") val scheduleDate: LocalDate?,
    @JsonAdapter(CrewLocalTimeAdapter::class)
    @SerializedName("startTime") val startTime: LocalTime?,
    @JsonAdapter(CrewLocalTimeAdapter::class)
    @SerializedName("endTime") val endTime: LocalTime?,
    @SerializedName("maxParticipants") val maxParticipants: Int?,
    @SerializedName("currentParticipants") val currentParticipants: Int?,
    @SerializedName("requiredParticipants") val requiredParticipants: Int?,
    @SerializedName("cost") val cost: Long?,
    @SerializedName("description") val description: String?,
    /** DRAFT, RECRUITING, CLOSED, FAILED, COMPLETED, CANCELLED, DELETED */
    @SerializedName("status") val status: String?,
    @SerializedName("province") val province: String?,
    @SerializedName("city") val city: String?,
    @SerializedName("district") val district: String?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("recruitStartAt") val recruitStartAt: LocalDateTime?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("recruitEndAt") val recruitEndAt: LocalDateTime?,
    /** 크루장과 참가 확정자에게만 온다 */
    @SerializedName("meetingPlace") val meetingPlace: String?,
    /** 크루장과 참가 확정자에게만 온다 */
    @SerializedName("operationNotice") val operationNotice: String?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("publishedAt") val publishedAt: LocalDateTime?,
    @SerializedName("cancelReason") val cancelReason: String?,
    @SerializedName("propertyIds") val propertyIds: List<Long>?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("meetingStartAt") val meetingStartAt: LocalDateTime?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("meetingEndAt") val meetingEndAt: LocalDateTime?,
)

data class CrewLeaderDTO(
    @SerializedName("crewLeaderUserId") val crewLeaderUserId: Long?,
    @SerializedName("leaderName") val leaderName: String?,
    @SerializedName("introduction") val introduction: String?,
    /** ACTIVE, INACTIVE, PENDING, REJECTED, SUSPENDED, DELETED */
    @SerializedName("status") val status: String?,
    @SerializedName("statusReason") val statusReason: String?,
    @SerializedName("averageRating") val averageRating: Double?,
    @SerializedName("reviewCount") val reviewCount: Int?,
    @SerializedName("activityRegion") val activityRegion: String?,
    @SerializedName("investmentYears") val investmentYears: Int?,
)

/** 내 참가 신청 */
data class CrewMatchDTO(
    @SerializedName("crewMatchId") val crewMatchId: Long?,
    @SerializedName("crewScheduleId") val crewScheduleId: Long?,
    @SerializedName("userId") val userId: Long?,
    /** PENDING_PAYMENT, CONFIRMED, CANCELLED_BY_USER, CANCELLED_BY_LEADER, CANCELLED_BY_SYSTEM, COMPLETED */
    @SerializedName("status") val status: String?,
    @SerializedName("orderId") val orderId: Long?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("createdAt") val createdAt: LocalDateTime?,
)

/** 주문(참가비·보고서 구매) */
data class CrewOrderDTO(
    @SerializedName("orderId") val orderId: Long?,
    @SerializedName("orderNo") val orderNo: String?,
    /** PARTICIPATION, REPORT_PURCHASE */
    @SerializedName("productType") val productType: String?,
    @SerializedName("crewScheduleId") val crewScheduleId: Long?,
    @SerializedName("crewMatchId") val crewMatchId: Long?,
    @SerializedName("reportId") val reportId: Long?,
    @SerializedName("amount") val amount: Long?,
    /** READY, PENDING, PAID, CANCELLED, REFUNDED, PARTIAL_REFUNDED, FAILED */
    @SerializedName("status") val status: String?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("paidAt") val paidAt: LocalDateTime?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("createdAt") val createdAt: LocalDateTime?,
)

/** 참가 신청 결과. 무료 크루는 바로 확정되고, 유료 크루는 결제 대기 신청과 주문이 함께 온다 */
data class CrewMatchApplicationDTO(
    @SerializedName("match") val match: CrewMatchDTO?,
    @SerializedName("order") val order: CrewOrderDTO?,
)

/** 댓글. 로그인 조회는 대댓글을 [replies]로 묶어 준다 */
data class CrewCommentDTO(
    @SerializedName("commentId") val commentId: Long?,
    @SerializedName("crewScheduleId") val crewScheduleId: Long?,
    @SerializedName("userId") val userId: Long?,
    /** GENERAL_USER, CREW_LEADER, CREW_MEMBER */
    @SerializedName("userType") val userType: String?,
    @SerializedName("content") val content: String?,
    /** ACTIVE, DELETED */
    @SerializedName("status") val status: String?,
    @SerializedName("parentCommentId") val parentCommentId: Long?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("createdAt") val createdAt: LocalDateTime?,
    @SerializedName("replies") val replies: List<CrewCommentDTO>?,
)

/** 크루 보고서(크루장·크루원). 로그인한 참가자만 받는다 */
data class CrewReportDTO(
    @SerializedName("reportId") val reportId: Long?,
    @SerializedName("crewScheduleId") val crewScheduleId: Long?,
    @SerializedName("userId") val userId: Long?,
    /** CREW_LEADER, CREW_MEMBER */
    @SerializedName("userType") val userType: String?,
    /** CREW_SUMMARY, PROPERTY */
    @SerializedName("reportType") val reportType: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("previewText") val previewText: String?,
    @SerializedName("price") val price: Long?,
    @SerializedName("memberPrice") val memberPrice: Long?,
    @SerializedName("likeCount") val likeCount: Long?,
    @SerializedName("fileName") val fileName: String?,
    /** UPLOADED, APPROVED, REJECTED, DELETED */
    @SerializedName("status") val status: String?,
    /** PUBLIC, CREW_ONLY, PRIVATE */
    @SerializedName("visibility") val visibility: String?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("createdAt") val createdAt: LocalDateTime?,
)

/** 크루장 보고서 미리보기. 로그인 사용자면 적용 가격·구매 여부·좋아요 여부가 붙는다 */
data class CrewReportPreviewDTO(
    @SerializedName("reportId") val reportId: Long?,
    @SerializedName("crewScheduleId") val crewScheduleId: Long?,
    /** CREW_SUMMARY, PROPERTY */
    @SerializedName("reportType") val reportType: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("previewText") val previewText: String?,
    @SerializedName("likeCount") val likeCount: Long?,
    @SerializedName("price") val price: Long?,
    @SerializedName("memberPrice") val memberPrice: Long?,
    @SerializedName("applicablePrice") val applicablePrice: Long?,
    @SerializedName("purchased") val purchased: Boolean?,
    @SerializedName("liked") val liked: Boolean?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("createdAt") val createdAt: LocalDateTime?,
)

data class CrewReportPurchaseDTO(
    @SerializedName("purchaseId") val purchaseId: Long?,
    @SerializedName("reportId") val reportId: Long?,
    @SerializedName("orderId") val orderId: Long?,
    @SerializedName("price") val price: Long?,
    /** PENDING, PAID, REFUNDED */
    @SerializedName("status") val status: String?,
)

/** 후기. 크루장 단위로 모인다 */
data class CrewReviewDTO(
    @SerializedName("crewReviewId") val crewReviewId: Long?,
    @SerializedName("crewMatchId") val crewMatchId: Long?,
    @SerializedName("crewLeaderUserId") val crewLeaderUserId: Long?,
    @SerializedName("userId") val userId: Long?,
    @SerializedName("rating") val rating: Double?,
    @SerializedName("content") val content: String?,
    @SerializedName("crewLeaderReply") val crewLeaderReply: String?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("repliedAt") val repliedAt: LocalDateTime?,
    /** PUBLIC, PRIVATE, BLOCKED */
    @SerializedName("visibility") val visibility: String?,
    @JsonAdapter(CrewDateTimeAdapter::class)
    @SerializedName("createdAt") val createdAt: LocalDateTime?,
)

// ---- 요청 ----

/** 크루장 신청(multipart의 request 부분) */
data class CreateCrewLeaderRequestDTO(
    @SerializedName("leaderName") val leaderName: String,
    @SerializedName("introduction") val introduction: String,
    @SerializedName("snsLinks") val snsLinks: List<String>,
    @SerializedName("activityRegion") val activityRegion: String,
    @SerializedName("certifications") val certifications: String?,
    @SerializedName("contact") val contact: String,
    @SerializedName("investmentAssets") val investmentAssets: Long,
    @SerializedName("investmentYears") val investmentYears: Int,
)

/** 스케줄 생성. 날짜는 yyyy-MM-dd, 시각은 HH:mm, 모집 마감은 yyyy-MM-dd HH:mm 문자열 */
data class CreateScheduleRequestDTO(
    @SerializedName("title") val title: String,
    @SerializedName("scheduleDate") val scheduleDate: String,
    @SerializedName("startTime") val startTime: String,
    @SerializedName("endTime") val endTime: String,
    @SerializedName("maxParticipants") val maxParticipants: Int,
    @SerializedName("cost") val cost: Long,
    @SerializedName("description") val description: String,
    @SerializedName("province") val province: String,
    @SerializedName("city") val city: String,
    @SerializedName("district") val district: String?,
    @SerializedName("recruitEndAt") val recruitEndAt: String,
    @SerializedName("meetingPlace") val meetingPlace: String,
    @SerializedName("operationNotice") val operationNotice: String?,
    @SerializedName("propertyIds") val propertyIds: List<Long>,
)

/** 스케줄 수정. 바꿀 항목만 채운다(Gson은 null을 보내지 않는다). 제목·정원·참가비·설명·지역·마감은 작성 중일 때만 바뀐다 */
data class UpdateScheduleRequestDTO(
    @SerializedName("title") val title: String? = null,
    @SerializedName("scheduleDate") val scheduleDate: String? = null,
    @SerializedName("startTime") val startTime: String? = null,
    @SerializedName("endTime") val endTime: String? = null,
    @SerializedName("maxParticipants") val maxParticipants: Int? = null,
    @SerializedName("cost") val cost: Long? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("province") val province: String? = null,
    @SerializedName("city") val city: String? = null,
    @SerializedName("district") val district: String? = null,
    @SerializedName("recruitEndAt") val recruitEndAt: String? = null,
    @SerializedName("meetingPlace") val meetingPlace: String? = null,
    @SerializedName("operationNotice") val operationNotice: String? = null,
)

data class UpdateSchedulePropertiesRequestDTO(
    @SerializedName("propertyIds") val propertyIds: List<Long>,
)

data class CancelScheduleRequestDTO(
    @SerializedName("reason") val reason: String,
)

data class CreateScheduleCommentRequestDTO(
    @SerializedName("crewScheduleId") val crewScheduleId: Long,
    @SerializedName("content") val content: String,
    @SerializedName("parentCommentId") val parentCommentId: Long?,
)

data class CreateMatchRequestDTO(
    @SerializedName("crewScheduleId") val crewScheduleId: Long,
    @SerializedName("participantCount") val participantCount: Int,
)

/** 결제. PG 연동 전(manual 게이트웨이)이라 토큰은 비워 보낸다 */
data class PayOrderRequestDTO(
    @SerializedName("payToken") val payToken: String?,
)

data class CreateReviewRequestDTO(
    @SerializedName("crewMatchId") val crewMatchId: Long,
    @SerializedName("rating") val rating: Double,
    @SerializedName("content") val content: String,
    @SerializedName("visibility") val visibility: String,
)

data class UpdateReportRequestDTO(
    @SerializedName("visibility") val visibility: String,
)

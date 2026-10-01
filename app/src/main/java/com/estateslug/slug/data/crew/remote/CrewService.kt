package com.estateslug.slug.data.crew.remote

import com.estateslug.slug.data.network.SkipBodyLogging
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Tag

/**
 * 공개 조회(sherbet-api). 게이트웨이가 토큰 없는 요청을 막아 토큰을 붙이는 Retrofit으로 부른다.
 * [X_USER_ID] 헤더를 주면 개인화된 값(작성 중 크루·모임 장소·운영 안내·구매 여부)이 함께 온다.
 */
interface CrewPublicService {

    @GET("$API/$V1/schedules")
    suspend fun searchSchedules(
        @Query("order") order: String?,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewScheduleDTO>

    @GET("$API/$V1/schedules/{$SCHEDULE_ID}")
    suspend fun getSchedule(
        @Path(SCHEDULE_ID) scheduleId: String,
        @Header(X_USER_ID) userId: String?,
    ): CrewScheduleDTO

    @GET("$API/$V1/schedules/{$SCHEDULE_ID}/reports/preview")
    suspend fun getLeaderReportPreviews(
        @Path(SCHEDULE_ID) scheduleId: String,
        @Header(X_USER_ID) userId: String?,
    ): List<CrewReportPreviewDTO>

    @GET("$API/$V1/reviews/{$LEADER_ID}")
    suspend fun getLeaderReviews(
        @Path(LEADER_ID) leaderId: String,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewReviewDTO>

    @GET("$API/$V1/crew-leaders/{$LEADER_ID}")
    suspend fun getLeader(@Path(LEADER_ID) leaderId: String): CrewLeaderDTO
}

/** 사용자별 조회·쓰기(sherbet-auth). 모든 경로가 /v1/users/{userId} 아래에 있다 */
interface CrewUserService {

    // ---- 크루장 ----
    @GET("$USER/crew-leaders")
    suspend fun getMyLeader(@Path(USER_ID) userId: String): CrewLeaderDTO

    /** [request]는 JSON 부분(Gson 변환), [portfolio]는 포트폴리오 파일. 파일이 든 요청은 디버그 로그에 본문을 남기지 않는다 */
    @Multipart
    @POST("$USER/crew-leaders")
    suspend fun applyLeader(
        @Path(USER_ID) userId: String,
        @Part("request") request: CreateCrewLeaderRequestDTO,
        @Part portfolio: MultipartBody.Part?,
        @Tag skipBodyLogging: SkipBodyLogging,
    ): CrewLeaderDTO

    @GET("$USER/crew-leader/schedules")
    suspend fun getMySchedules(
        @Path(USER_ID) userId: String,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewScheduleDTO>

    @POST("$USER/crew-leader/schedules")
    suspend fun createSchedule(
        @Path(USER_ID) userId: String,
        @Body body: CreateScheduleRequestDTO,
    ): CrewScheduleDTO

    @PUT("$USER/crew-leader/schedules/{$SCHEDULE_ID}")
    suspend fun updateSchedule(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Body body: UpdateScheduleRequestDTO,
    ): CrewScheduleDTO

    @PUT("$USER/crew-leader/schedules/{$SCHEDULE_ID}/properties")
    suspend fun updateScheduleProperties(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Body body: UpdateSchedulePropertiesRequestDTO,
    ): CrewScheduleDTO

    @DELETE("$USER/crew-leader/schedules/{$SCHEDULE_ID}")
    suspend fun deleteSchedule(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
    ): Unit

    @POST("$USER/crew-leader/schedules/{$SCHEDULE_ID}/publish")
    suspend fun publishSchedule(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
    ): CrewScheduleDTO

    @POST("$USER/crew-leader/schedules/{$SCHEDULE_ID}/complete")
    suspend fun completeSchedule(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
    ): Unit

    @POST("$USER/crew-leader/schedules/{$SCHEDULE_ID}/cancel")
    suspend fun cancelSchedule(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Body body: CancelScheduleRequestDTO,
    ): Unit

    @POST("$USER/crew-leader/reviews/{$REVIEW_ID}/reply")
    suspend fun replyToReview(
        @Path(USER_ID) userId: String,
        @Path(REVIEW_ID) reviewId: String,
        @Query("content") content: String,
    ): CrewReviewDTO

    // ---- 댓글 ----
    @GET("$USER/schedules/{$SCHEDULE_ID}/comments")
    suspend fun getComments(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewCommentDTO>

    @POST("$USER/schedules/{$SCHEDULE_ID}/comments")
    suspend fun addComment(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Body body: CreateScheduleCommentRequestDTO,
    ): CrewCommentDTO

    // ---- 보고서 ----
    @GET("$USER/schedules/{$SCHEDULE_ID}/reports")
    suspend fun getReports(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
    ): List<CrewReportDTO>

    /** 값 모양이 명세에 없다(문자열 맵) — 주소처럼 보이는 값을 찾아 쓴다 */
    @GET("$USER/schedules/{$SCHEDULE_ID}/reports/template")
    suspend fun getReportTemplate(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
    ): Map<String, String>

    @Multipart
    @POST("$USER/schedules/{$SCHEDULE_ID}/reports/crew-member")
    suspend fun uploadMemberReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Query("visibility") visibility: String,
        @Query("reportType") reportType: String,
        @Query("title") title: String,
        @Part file: MultipartBody.Part,
        @Tag skipBodyLogging: SkipBodyLogging,
    ): CrewReportDTO

    @Multipart
    @POST("$USER/schedules/{$SCHEDULE_ID}/reports/crew-leader")
    suspend fun uploadLeaderReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Query("reportType") reportType: String,
        @Query("title") title: String,
        @Part file: MultipartBody.Part,
        @Tag skipBodyLogging: SkipBodyLogging,
    ): CrewReportDTO

    @PUT("$USER/schedules/{$SCHEDULE_ID}/reports/{$REPORT_ID}")
    suspend fun updateReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Path(REPORT_ID) reportId: String,
        @Body body: UpdateReportRequestDTO,
    ): CrewReportDTO

    @DELETE("$USER/schedules/{$SCHEDULE_ID}/reports/{$REPORT_ID}")
    suspend fun deleteReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Path(REPORT_ID) reportId: String,
    ): Unit

    /** 파일 본문. 받는 쪽이 바로 흘려 쓰도록 메모리에 모으지 않고, 디버그 로그도 머리만 남긴다([SkipBodyLogging]) */
    @Streaming
    @GET("$USER/schedules/{$SCHEDULE_ID}/reports/{$REPORT_ID}")
    suspend fun downloadReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Path(REPORT_ID) reportId: String,
        @Tag skipBodyLogging: SkipBodyLogging,
    ): Response<ResponseBody>

    @POST("$USER/schedules/{$SCHEDULE_ID}/reports/{$REPORT_ID}/like")
    suspend fun likeReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Path(REPORT_ID) reportId: String,
    ): CrewReportDTO

    @DELETE("$USER/schedules/{$SCHEDULE_ID}/reports/{$REPORT_ID}/like")
    suspend fun unlikeReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Path(REPORT_ID) reportId: String,
    ): CrewReportDTO

    @POST("$USER/schedules/{$SCHEDULE_ID}/reports/{$REPORT_ID}/purchase")
    suspend fun purchaseReport(
        @Path(USER_ID) userId: String,
        @Path(SCHEDULE_ID) scheduleId: String,
        @Path(REPORT_ID) reportId: String,
    ): CrewReportPurchaseDTO

    // ---- 후기 ----
    @GET("$USER/reviews")
    suspend fun getMyReviews(
        @Path(USER_ID) userId: String,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewReviewDTO>

    @POST("$USER/reviews")
    suspend fun writeReview(
        @Path(USER_ID) userId: String,
        @Body body: CreateReviewRequestDTO,
    ): CrewReviewDTO

    // ---- 참가 ----
    @GET("$USER/matches")
    suspend fun getMyMatches(
        @Path(USER_ID) userId: String,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewMatchDTO>

    @POST("$USER/matches")
    suspend fun createMatch(
        @Path(USER_ID) userId: String,
        @Body body: CreateMatchRequestDTO,
    ): CrewMatchApplicationDTO

    @POST("$USER/matches/{$MATCH_ID}/pay")
    suspend fun payMatch(
        @Path(USER_ID) userId: String,
        @Path(MATCH_ID) matchId: String,
        @Body body: PayOrderRequestDTO,
    ): CrewOrderDTO

    @POST("$USER/matches/{$MATCH_ID}/cancel")
    suspend fun cancelMatch(
        @Path(USER_ID) userId: String,
        @Path(MATCH_ID) matchId: String,
        @Query("reason") reason: String,
    ): CrewMatchDTO

    // ---- 주문 ----
    @GET("$USER/orders")
    suspend fun getMyOrders(
        @Path(USER_ID) userId: String,
        @Query("cursor") cursor: Long?,
        @Query("size") size: Int,
    ): CrewCursorPageDTO<CrewOrderDTO>

    @GET("$USER/orders/{$ORDER_ID}")
    suspend fun getOrder(
        @Path(USER_ID) userId: String,
        @Path(ORDER_ID) orderId: String,
    ): CrewOrderDTO

    @POST("$USER/orders/{$ORDER_ID}/pay")
    suspend fun payOrder(
        @Path(USER_ID) userId: String,
        @Path(ORDER_ID) orderId: String,
        @Body body: PayOrderRequestDTO,
    ): CrewOrderDTO
}

private const val V1 = "v1"
private const val USER_ID = "userId"
private const val API = "api/sherbet-api"
private const val USER = "api/sherbet-auth/$V1/users/{$USER_ID}"
private const val X_USER_ID = "X-USER-ID"
private const val SCHEDULE_ID = "scheduleId"
private const val LEADER_ID = "crewLeaderUserId"
private const val REPORT_ID = "reportId"
private const val REVIEW_ID = "reviewId"
private const val MATCH_ID = "matchId"
private const val ORDER_ID = "orderId"

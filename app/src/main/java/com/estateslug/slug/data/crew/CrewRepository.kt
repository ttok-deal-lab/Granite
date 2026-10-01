package com.estateslug.slug.data.crew

import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewReview
import com.estateslug.slug.domain.crew.LeaderApplication
import com.estateslug.slug.domain.crew.LeaderStatus
import com.estateslug.slug.domain.crew.MyReportItem
import com.estateslug.slug.domain.crew.PaymentReceipt
import com.estateslug.slug.domain.crew.PaymentRequest
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * 임장크루 데이터 창구. 서버 구현([com.estateslug.slug.data.crew.remote.RemoteCrewRepository])과
 * 테스트·미리보기용 목 구현([com.estateslug.slug.data.crew.mock.MockCrewRepository])이 있다.
 *
 * 읽기는 Flow로 관찰하고, 서버에서 새로 받을 때는 refresh 계열을 부른다. 쓰기가 성공하면 관찰 중인 값도 바뀐다.
 * 쓰기의 업무 오류는 [com.estateslug.slug.domain.crew.CrewException]으로 돌려준다.
 */
interface CrewRepository {
    /** 지원하는 기능. 지원하지 않는 기능은 화면에서 숨긴다 */
    val features: CrewFeatures
    val leaderStatus: StateFlow<LeaderStatus>

    /** 홈에 보일 크루(내가 이끄는·참가한·진행 중인 크루) */
    val crews: StateFlow<List<Crew>>
    val myReports: Flow<List<MyReportItem>>
    fun crew(crewId: String): Flow<Crew?>
    fun comments(crewId: String): Flow<List<CrewComment>>
    fun reportBoard(crewId: String): Flow<CrewReportBoard?>
    fun reviews(crewId: String): Flow<List<CrewReview>>
    fun receipt(receiptId: String): Flow<PaymentReceipt?>

    /** 크루장 상태와 홈 목록을 다시 받는다 */
    suspend fun refresh(): Result<Unit>

    /** 받아 둔 것을 모두 버린다. 로그아웃·세션 만료 때 불러, 다음 계정에 앞 계정의 크루가 잠깐이라도 보이지 않게 한다 */
    fun clear()

    /** 크루 하나와 딸린 댓글·보고서·후기를 다시 받는다 */
    suspend fun refreshCrew(crewId: String): Result<Unit>

    /** 홈 임장보고서 탭(산 크루장 보고서·내 보고서)을 다시 받는다 */
    suspend fun refreshMyReports(): Result<Unit>

    suspend fun applyLeader(application: LeaderApplication): Result<Unit>

    /** 작성 중(DRAFT)인 크루를 만든다. 모집은 [publishCrew]로 시작한다 */
    suspend fun createCrew(draft: CrewDraft): Result<String>
    suspend fun publishCrew(crewId: String): Result<Unit>
    suspend fun updateCrew(crewId: String, draft: CrewDraft): Result<Unit>

    /** 크루장이 임장을 마쳤다고 알린다 — 보고서·후기가 열린다 */
    suspend fun completeCrew(crewId: String): Result<Unit>
    suspend fun cancelRecruit(crewId: String): Result<Unit>
    suspend fun deleteCrew(crewId: String): Result<Unit>
    suspend fun setAlarm(crewId: String, isOn: Boolean): Result<Unit>
    suspend fun pay(request: PaymentRequest): Result<PaymentReceipt>
    suspend fun cancelParticipation(crewId: String): Result<Unit>
    suspend fun addComment(crewId: String, content: String): Result<Unit>
    suspend fun addReply(crewId: String, commentId: String, content: String): Result<Unit>
    suspend fun uploadMyReport(crewId: String, file: CrewFile): Result<Unit>
    suspend fun setMyReportPublic(crewId: String, isPublic: Boolean): Result<Unit>
    suspend fun deleteMyReport(crewId: String): Result<Unit>
    suspend fun uploadLeaderReport(crewId: String, file: CrewFile): Result<Unit>
    suspend fun toggleReportLike(crewId: String, reportId: String): Result<Unit>
    suspend fun addReportFeedback(crewId: String, reportId: String, content: String): Result<Unit>

    /** 보고서 파일을 기기의 다운로드 폴더에 저장한다 */
    suspend fun downloadReport(crewId: String, reportId: String): Result<CrewDownload>

    /** 보고서 템플릿을 받을 주소(브라우저로 연다) */
    suspend fun reportTemplateUrl(crewId: String): Result<String>
    suspend fun writeReview(crewId: String, satisfaction: ReviewSatisfaction, content: String): Result<Unit>
    suspend fun replyToReview(crewId: String, reviewId: String, content: String): Result<Unit>

    /** 대상 매물로 고를 내 관심 매물 */
    suspend fun favoriteProperties(): Result<List<CrewProperty>>

    /** 매물 id로 이름·주소를 받는다(순서는 [ids]를 따른다) */
    suspend fun properties(ids: List<String>): Result<List<CrewProperty>>
    suspend fun searchAddress(query: String): Result<List<AddressResult>>
    suspend fun reverseGeocode(latitude: Double, longitude: Double): Result<AddressResult>
}

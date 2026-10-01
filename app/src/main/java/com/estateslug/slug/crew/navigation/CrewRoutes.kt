package com.estateslug.slug.crew.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.estateslug.slug.crew.home.CrewHomeRoute
import com.estateslug.slug.main.Route
import kotlinx.serialization.Serializable

/** 하단 탭 "임장크루" — 메인 NavHost에 등록한다 */
@Serializable
data object RouteCrewHome : Route

fun NavGraphBuilder.crewHomeNavGraph(padding: PaddingValues) {
    composable<RouteCrewHome> {
        CrewHomeRoute(padding = padding)
    }
}

// ---- 아래는 CrewActivity의 NavHost 경로 ----

@Serializable
data class RouteCrewDetail(val crewId: String)

@Serializable
data object RouteCrewLeaderIntro

@Serializable
data object RouteCrewLeaderApply

@Serializable
data object RouteCrewLeaderApplyDone

/** 크루 만들기·수정 흐름(폼·대상 매물·주소 검색·지도·날짜·모집 마감일)이 한 ViewModel을 나눠 쓰는 중첩 그래프 */
@Serializable
data class RouteCrewCreateGraph(val editCrewId: String? = null)

@Serializable
data object RouteCrewCreateForm

/** 대상 매물 고르기(관심 매물 중에서) */
@Serializable
data object RouteCrewPropertyPicker

@Serializable
data object RouteCrewAddressSearch

@Serializable
data object RouteCrewMapLocation

@Serializable
data object RouteCrewMeetingDate

@Serializable
data object RouteCrewRecruitEnd

/** @param isPublished 새 크루의 모집을 시작했는가. false면 작성 중으로 저장만 됐다 — 상세에서 다시 시작한다 */
@Serializable
data class RouteCrewCreateDone(val crewId: String, val isEdit: Boolean, val isPublished: Boolean = true)

/** @param purpose [com.estateslug.slug.domain.crew.PaymentPurpose] 이름 */
@Serializable
data class RouteCrewPayment(val crewId: String, val purpose: String)

@Serializable
data class RouteCrewPaymentDone(val receiptId: String)

@Serializable
data class RouteCrewPaymentDetail(val receiptId: String)

/** @param type [com.estateslug.slug.crew.payment.CrewTerms] 이름 */
@Serializable
data class RouteCrewTerms(val type: String)

@Serializable
data class RouteCrewReportDetail(val crewId: String, val reportId: String)

@Serializable
data class RouteCrewReview(val crewId: String)

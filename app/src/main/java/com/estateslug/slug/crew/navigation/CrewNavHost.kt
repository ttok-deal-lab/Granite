package com.estateslug.slug.crew.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.estateslug.slug.crew.create.crewCreateNavGraph
import com.estateslug.slug.crew.detail.CrewDetailRoute
import com.estateslug.slug.crew.leader.LeaderApplyDoneScreen
import com.estateslug.slug.crew.leader.LeaderApplyRoute
import com.estateslug.slug.crew.leader.LeaderIntroRoute
import com.estateslug.slug.crew.payment.CrewPaymentDetailRoute
import com.estateslug.slug.crew.payment.CrewPaymentDoneRoute
import com.estateslug.slug.crew.payment.CrewPaymentRoute
import com.estateslug.slug.crew.payment.CrewTermsRoute
import com.estateslug.slug.crew.report.CrewReportDetailRoute
import com.estateslug.slug.crew.report.CrewReviewRoute
import com.estateslug.slug.domain.crew.PaymentPurpose

/** [com.estateslug.slug.crew.CrewActivity]의 NavHost. 첫 화면은 들어온 입구([CrewEntry])로 정한다 */
@Composable
fun CrewNavHost(
    navController: NavHostController,
    entry: CrewEntry,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val startDestination: Any = remember(entry) {
        when (entry) {
            is CrewEntry.Detail -> RouteCrewDetail(entry.crewId)
            CrewEntry.LeaderIntro -> RouteCrewLeaderIntro
            CrewEntry.Create -> RouteCrewCreateGraph()
            is CrewEntry.ReportDetail -> RouteCrewReportDetail(entry.crewId, entry.reportId)
        }
    }
    // 첫 화면에서 뒤로 가면 Activity를 닫는다 — 시작 화면까지 꺼내 빈 화면이 되지 않게
    val back: () -> Unit = {
        if (navController.previousBackStackEntry != null) navController.popBackStack() else onFinish()
    }
    // 알림(삭제·후기 완료·결제 나가기)으로 화면을 닫을 때는 그 화면이 아직 맨 위일 때만 뒤로 간다 —
    // 요청 중에 사용자가 먼저 뒤로 갔다면 한 칸 더 가서 앞 화면이나 Activity까지 닫지 않게
    val closeIfTop: (NavBackStackEntry) -> Unit = { backStackEntry ->
        if (navController.currentBackStackEntry?.id == backStackEntry.id) back()
    }

    // 사람이 누른 이동은 rememberResumedGuard로 감싸 전환 중 나가는 화면의 두 번째 클릭을 버린다.
    // 알림(완료·삭제 등)으로 가는 이동은 버리면 안 되므로, 클릭과 알림을 함께 받는 화면은 Route 안에서 클릭만 감싼다
    NavHost(navController = navController, startDestination = startDestination, modifier = modifier) {
        composable<RouteCrewDetail> { backStackEntry ->
            CrewDetailRoute(
                onBack = back,
                onClosed = { closeIfTop(backStackEntry) },
                onOpenPayment = { crewId, purpose -> navController.navigate(RouteCrewPayment(crewId, purpose.name)) },
                onOpenEdit = { crewId -> navController.navigate(RouteCrewCreateGraph(editCrewId = crewId)) },
                onOpenReport = { crewId, reportId -> navController.navigate(RouteCrewReportDetail(crewId, reportId)) },
                onOpenReview = { crewId -> navController.navigate(RouteCrewReview(crewId)) },
            )
        }

        crewCreateNavGraph(navController = navController, onBack = back)

        composable<RouteCrewLeaderIntro> {
            val guard = rememberResumedGuard()
            LeaderIntroRoute(onBack = { guard(back) }, onApply = { guard { navController.navigate(RouteCrewLeaderApply) } })
        }
        composable<RouteCrewLeaderApply> {
            val guard = rememberResumedGuard()
            LeaderApplyRoute(
                onBack = { guard(back) },
                onSubmitted = {
                    navController.navigate(RouteCrewLeaderApplyDone) {
                        popUpTo<RouteCrewLeaderIntro> { inclusive = true }
                    }
                },
            )
        }
        composable<RouteCrewLeaderApplyDone> {
            val guard = rememberResumedGuard()
            LeaderApplyDoneScreen(onConfirm = { guard(onFinish) })
        }

        composable<RouteCrewPayment> { backStackEntry ->
            CrewPaymentRoute(
                onLeave = { closeIfTop(backStackEntry) },
                onPaid = { receiptId ->
                    // 결제 화면은 백스택에서 뺀다 — 완료에서 뒤로 가면 결제 전 화면(상세·보고서)으로 돌아간다
                    navController.navigate(RouteCrewPaymentDone(receiptId)) {
                        popUpTo<RouteCrewPayment> { inclusive = true }
                    }
                },
                onOpenTerms = { terms -> navController.navigate(RouteCrewTerms(terms.name)) },
            )
        }
        composable<RouteCrewPaymentDone> {
            val guard = rememberResumedGuard()
            CrewPaymentDoneRoute(
                onDetail = { receiptId -> guard { navController.navigate(RouteCrewPaymentDetail(receiptId)) } },
                onClose = { guard(back) },
            )
        }
        composable<RouteCrewPaymentDetail> {
            val guard = rememberResumedGuard()
            CrewPaymentDetailRoute(onBack = { guard(back) })
        }
        composable<RouteCrewTerms> {
            val guard = rememberResumedGuard()
            CrewTermsRoute(onBack = { guard(back) })
        }

        composable<RouteCrewReportDetail> {
            val guard = rememberResumedGuard()
            CrewReportDetailRoute(
                onBack = { guard(back) },
                onPurchase = { crewId ->
                    guard { navController.navigate(RouteCrewPayment(crewId, PaymentPurpose.LEADER_REPORT.name)) }
                },
            )
        }
        composable<RouteCrewReview> { backStackEntry ->
            CrewReviewRoute(onBack = back, onDone = { closeIfTop(backStackEntry) })
        }
    }
}

package com.estateslug.slug.crew.create

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CollectCrewEvents
import com.estateslug.slug.crew.navigation.RouteCrewAddressSearch
import com.estateslug.slug.crew.navigation.RouteCrewCreateDone
import com.estateslug.slug.crew.navigation.RouteCrewCreateForm
import com.estateslug.slug.crew.navigation.RouteCrewCreateGraph
import com.estateslug.slug.crew.navigation.RouteCrewDetail
import com.estateslug.slug.crew.navigation.RouteCrewMapLocation
import com.estateslug.slug.crew.navigation.RouteCrewMeetingDate
import com.estateslug.slug.crew.navigation.RouteCrewPropertyPicker
import com.estateslug.slug.crew.navigation.RouteCrewRecruitEnd
import com.estateslug.slug.crew.navigation.rememberResumedGuard
import com.estateslug.slug.home.bottomsheet.location.Location

/**
 * 크루 만들기·수정 흐름. 폼과 하위 화면(대상 매물·주소 검색·지도·날짜·모집 마감일)은 [RouteCrewCreateGraph] 항목에 묶인
 * [CrewCreateViewModel] 하나를 나눠 쓴다. 완료 화면은 그래프 밖에 두어, 완료하면 그래프가 통째로 빠진다.
 * 주소 검색·지도는 장소를 주소로 고르는 저장소(목)에서만 쓴다 — 서버는 장소를 글자로 받는다.
 *
 * 사람이 누른 이동은 [rememberResumedGuard]로 감싸 전환 중 두 번 눌려도 한 번만 간다.
 */
fun NavGraphBuilder.crewCreateNavGraph(navController: NavHostController, onBack: () -> Unit) {
    navigation<RouteCrewCreateGraph>(startDestination = RouteCrewCreateForm) {
        composable<RouteCrewCreateForm> { entry ->
            val viewModel = navController.createViewModel(entry)
            val context = LocalContext.current
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val guard = rememberResumedGuard()
            CreateEventsEffect(viewModel, navController)
            CrewCreateFormScreen(
                uiState = uiState,
                actions = CrewCreateFormActions(
                    onBack = { guard(onBack) },
                    onTitleChange = viewModel::setTitle,
                    onIntroductionChange = viewModel::setIntroduction,
                    onOpenRegion = { viewModel.showRegionSheet(true) },
                    onDismissRegion = { viewModel.showRegionSheet(false) },
                    onRegionSelected = { main, sub ->
                        if (main == Location.LocationMain.ALL) {
                            Toast.makeText(context, context.getString(R.string.crew_create_region_invalid), Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.setRegion(crewRegionOf(main, sub))
                        }
                    },
                    onOpenProperties = { guard { navController.navigate(RouteCrewPropertyPicker) } },
                    // 장소를 글자로 받는 저장소(서버)는 주소 검색으로 가지 않는다
                    onOpenPlace = {
                        if (uiState.features.placeSearch) guard { navController.navigate(RouteCrewAddressSearch) }
                    },
                    onPlaceDetailChange = viewModel::setPlaceDetail,
                    onPlaceTextChange = viewModel::setPlaceText,
                    onOpenMeeting = { guard { navController.navigate(RouteCrewMeetingDate) } },
                    onOpenRecruitEnd = { guard { navController.navigate(RouteCrewRecruitEnd) } },
                    onCapacityChange = viewModel::setCapacity,
                    onFeeChange = viewModel::setFee,
                    onOperationNoticeChange = viewModel::setOperationNotice,
                    onToggleAnalysis = viewModel::toggleAnalysis,
                    onAnalysisNoteChange = viewModel::setAnalysisNote,
                    onSubmit = { guard(viewModel::submit) },
                ),
            )
        }

        composable<RouteCrewPropertyPicker> { entry ->
            val viewModel = navController.createViewModel(entry)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val guard = rememberResumedGuard()
            CreateEventsEffect(viewModel, navController)
            CrewPropertyPickerScreen(
                state = uiState.propertyPicker,
                initialSelection = uiState.form.properties,
                onEnter = { viewModel.preparePropertyPicker(entry.id) },
                onBack = { guard { navController.popBackStack() } },
                onRetry = viewModel::loadFavoriteProperties,
                onConfirm = { selected ->
                    guard {
                        viewModel.setProperties(selected)
                        navController.popBackStack()
                    }
                },
            )
        }

        composable<RouteCrewAddressSearch> { entry ->
            val viewModel = navController.createViewModel(entry)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val guard = rememberResumedGuard()
            CreateEventsEffect(viewModel, navController)
            CrewAddressSearchScreen(
                state = uiState.address,
                onBack = { guard { navController.popBackStack() } },
                onQueryChange = viewModel::setAddressQuery,
                onSearch = viewModel::searchNow,
                onOpenMap = { guard { navController.navigate(RouteCrewMapLocation) } },
                onChoose = { address -> guard { viewModel.choosePlace(address) } },
            )
        }

        composable<RouteCrewMapLocation> { entry ->
            val viewModel = navController.createViewModel(entry)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val guard = rememberResumedGuard()
            CreateEventsEffect(viewModel, navController)
            CrewMapLocationScreen(
                state = uiState.map,
                onBack = { guard { navController.popBackStack() } },
                onEnter = { viewModel.prepareMap(entry.id) },
                onMoveStart = viewModel::onMapMoveStart,
                onMoveEnd = viewModel::onMapMoved,
                onChoose = { guard(viewModel::chooseMapAddress) },
            )
        }

        composable<RouteCrewMeetingDate> { entry ->
            val viewModel = navController.createViewModel(entry)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val guard = rememberResumedGuard()
            val form = uiState.form
            CrewMeetingDateScreen(
                initialDate = form.meetingDate,
                initialStart = form.meetingTime,
                initialEnd = form.meetingEndTime,
                firstSelectableDate = uiState.firstMeetingDate,
                today = uiState.today,
                onBack = { guard { navController.popBackStack() } },
                onConfirm = { date, start, end ->
                    guard {
                        viewModel.setMeeting(date, start, end)
                        navController.popBackStack()
                    }
                },
            )
        }

        composable<RouteCrewRecruitEnd> { entry ->
            val viewModel = navController.createViewModel(entry)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val guard = rememberResumedGuard()
            val form = uiState.form
            CrewRecruitEndScreen(
                initialEnd = form.recruitEnd,
                meetingDate = form.meetingDate,
                today = uiState.today,
                onBack = { guard { navController.popBackStack() } },
                onConfirm = { end ->
                    guard {
                        viewModel.setRecruitEnd(end)
                        navController.popBackStack()
                    }
                },
            )
        }
    }

    composable<RouteCrewCreateDone> { entry ->
        val route = entry.toRoute<RouteCrewCreateDone>()
        val guard = rememberResumedGuard()
        CrewCreateDoneScreen(
            isEdit = route.isEdit,
            isPublished = route.isPublished,
            onConfirm = {
                guard {
                    if (route.isEdit) {
                        // 수정은 상세에서 들어왔다 — 상세로 돌아간다
                        onBack()
                    } else {
                        // 만든 크루의 상세로 간다(보드 "확인 → 방금 만든 크루 상세페이지로"). 모집을 시작하지 못했으면 상세에서 다시 시작한다
                        navController.navigate(RouteCrewDetail(route.crewId)) {
                            popUpTo<RouteCrewCreateDone> { inclusive = true }
                        }
                    }
                }
            },
        )
    }
}

/** 그래프 항목에 묶인 ViewModel — 폼과 하위 화면이 같은 인스턴스를 받는다 */
@Composable
private fun NavHostController.createViewModel(entry: NavBackStackEntry): CrewCreateViewModel {
    val graphEntry = remember(entry) { getBackStackEntry<RouteCrewCreateGraph>() }
    return hiltViewModel(graphEntry)
}

/**
 * 크루 만들기 알림 처리. 알림은 한 번에 한 화면만 받으므로(보이는 화면 하나), 폼·대상 매물·주소 검색·지도가 같은 처리를 쓴다 —
 * 하위 화면에서 난 오류 안내가 그 화면에서 버려지지 않게.
 */
@Composable
private fun CreateEventsEffect(viewModel: CrewCreateViewModel, navController: NavHostController) {
    val context = LocalContext.current
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            is CrewCreateEvent.Done ->
                navController.navigate(RouteCrewCreateDone(event.crewId, event.isEdit, event.isPublished)) {
                    popUpTo<RouteCrewCreateGraph> { inclusive = true }
                }

            is CrewCreateEvent.Message ->
                Toast.makeText(context, context.getString(event.res), Toast.LENGTH_SHORT).show()

            // 주소를 골랐다 — 검색·지도 화면을 닫고 폼으로 돌아간다(폼에서 받으면 이미 폼이라 그대로)
            CrewCreateEvent.PlaceChosen -> navController.popBackStack<RouteCrewCreateForm>(inclusive = false)
        }
    }
}

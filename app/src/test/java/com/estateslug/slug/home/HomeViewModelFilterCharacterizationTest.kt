package com.estateslug.slug.home

import com.estateslug.slug.data.favorite.FavoriteStateStore
import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.search.Region
import com.estateslug.slug.data.network.search.SearchResponseDTO
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.data.network.user.RemoteUserDataRepository
import com.estateslug.slug.data.network.user.UserPrivateService
import com.estateslug.slug.home.bottomsheet.location.Location
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.BuildingFilterType
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.Price
import com.estateslug.slug.productfilter.SortingType
import com.estateslug.slug.productfilter.ToggleFilterType
import com.estateslug.slug.testutil.FakePreferencesDataStore
import com.estateslug.slug.testutil.FilterDriver
import com.estateslug.slug.testutil.HomeFilterDriver
import com.estateslug.slug.testutil.MainDispatcherRule
import com.estateslug.slug.testutil.RecordingSearchService
import com.estateslug.slug.testutil.RecordingSearchService.SearchCall
import com.estateslug.slug.testutil.createFavoriteStateStore
import com.estateslug.slug.testutil.createRemoteSearchRepository
import com.estateslug.slug.testutil.hitResponse
import com.estateslug.slug.testutil.itemResponse
import com.estateslug.slug.testutil.pageResponse
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 홈 목록 필터 동작 특성화(현행 고정). 필터 공통화 리팩터 전후로 서버 요청·칩·임시 개수·타이밍이 같아야 한다.
 *
 * - 서버 요청은 RecordingSearchService가 기록한 search() 인자(서버로 나가는 문자열) 그대로 단언한다.
 * - 이 파일은 리팩터 동안 바꾸지 않는다(타입 이동에 따른 import 줄만 예외). 필터 API가 바뀌면 testutil/FilterDrivers.kt만 고친다.
 * - '[현행 버그 고정]' 사례는 결함 수정 커밋에서만 기대값을 뒤집는다.
 * - 4~8·11~16번은 아래 공용 시나리오 함수로, 검색 특성화 9번이 같은 함수를 돌린다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelFilterCharacterizationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val service = RecordingSearchService()
    private val repository = createRemoteSearchRepository(service)

    private fun TestScope.createViewModel(
        favoriteStateStore: FavoriteStateStore = createFavoriteStateStore(),
    ) = HomeViewModel(remoteSearchRepository = repository, favoriteStateStore = favoriteStateStore)

    /** 첫 조회까지 끝낸 홈. 요청 기록은 비운다 */
    private fun TestScope.settledHome(): Pair<HomeViewModel, FilterDriver> {
        val viewModel = createViewModel()
        advanceUntilIdle()
        service.clearCalls()
        return viewModel to HomeFilterDriver(viewModel)
    }

    @Test
    fun `1 생성 후 249ms에는 요청 0건, 251ms에 기본 쿼리 1건이 나가고 생성 중 예외가 없다`() =
        runTest(mainDispatcherRule.dispatcher) {
            createViewModel()

            advanceTimeBy(249)
            assertEquals(emptyList<SearchCall>(), service.calls)

            advanceTimeBy(2)
            assertEquals(
                listOf(
                    SearchCall(
                        keyword = "unknown",
                        region = Region.ALL,
                        district = "unkwon",
                        buildType = "ALL",
                        auctionFailCount = "ALL",
                        verificationStatus = "ALL",
                        minimumPrice = -1L,
                        maximumPrice = -1L,
                        nextCursor = "unknown",
                        soldOutStatus = "ALL",
                        sort = Sort.LATEST_REGISTERED,
                    )
                ),
                service.calls,
            )
        }

    @Test
    fun `2 첫 조회 응답 총계가 상품 수와 임시 개수에 함께 들어간다`() = runTest(mainDispatcherRule.dispatcher) {
        service.enqueueHit(42)
        val driver = HomeFilterDriver(createViewModel())

        advanceUntilIdle()

        assertEquals(42L, driver.numberOfProduct)
        assertEquals(42L, driver.tempCount)
    }

    @Test
    fun `3 초기 칩 목록은 defaultStateList 그대로다`() = runTest(mainDispatcherRule.dispatcher) {
        val driver = HomeFilterDriver(createViewModel())
        assertEquals(FilterButtonState.defaultStateList, driver.buttonStates)

        advanceUntilIdle()
        assertEquals(FilterButtonState.defaultStateList, driver.buttonStates)
    }

    @Test
    fun `4 인증 토글은 VERIFIED로 다시 조회하고 첫 칩을 선택한다 - district는 ALL`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (_, driver) = settledHome()
            scenario04Verified(driver, service, HOME_DISTRICT)
        }

    @Test
    fun `5 건물 유형은 선언 순서로 정렬해 보내고, 비우면 ALL과 APARTMENT 자리값 칩이다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (_, driver) = settledHome()
            scenario05Building(driver, service, HOME_DISTRICT)
        }

    @Test
    fun `6 경매 상태는 선언 순서로 정렬해 회차로 보낸다`() = runTest(mainDispatcherRule.dispatcher) {
        val (_, driver) = settledHome()
        scenario06Auction(driver, service, HOME_DISTRICT)
    }

    @Test
    fun `7 가격 표 - 쿼리 경계값과 칩 선택 여부(전체 범위는 -1, 한쪽 경계 Range는 미선택)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (_, driver) = settledHome()
            scenario07Price(driver, service, HOME_DISTRICT)
        }

    @Test
    fun `8 낙찰 토글은 SOLD_OUT으로 조회한다`() = runTest(mainDispatcherRule.dispatcher) {
        val (_, driver) = settledHome()
        scenario08Finished(driver, service, HOME_DISTRICT)
    }

    @Test
    fun `9 첫 동작이 정렬이면 PRICE_LOW로 조회하고 칩은 다시 계산하지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (_, driver) = settledHome()

            driver.applySort(SortingType.PRICE_ASCENDING)
            advanceUntilIdle()

            assertEquals(listOf(expectedCall(district = HOME_DISTRICT, sort = Sort.PRICE_LOW)), service.calls)
            assertEquals(FilterButtonState.defaultStateList, driver.buttonStates)
        }

    @Test
    fun `10 지역을 바꾸면 region과 district가 바뀌고 앞서 켠 필터는 유지된다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledHome()
            driver.toggleVerified()
            advanceUntilIdle()
            service.clearCalls()

            viewModel.requestChangeLocationChanged(
                Location.LocationMain.SEOUL,
                Location.LocationSub.SEOUL.GANGNAM,
            )
            advanceUntilIdle()

            assertEquals(
                listOf(expectedCall(region = Region.SEOUL, district = "GANGNAM", verificationStatus = "VERIFIED")),
                service.calls,
            )
            assertEquals(FilterButtonState(true, ToggleFilterType.VERIFIED), driver.buttonStates[0])
        }

    @Test
    fun `11 250ms 안의 연속 변경은 마지막 쿼리 1건, 같은 쿼리를 다시 넣으면 0건`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (_, driver) = settledHome()
            scenario11Debounce(driver, service, HOME_DISTRICT)
        }

    @Test
    fun `12 건물 임시 선택은 300ms 뒤 확정 쿼리에서 buildType만 바꿔 개수를 조회한다(지역 포함)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledHome()
            scenario12PreviewBuilding(
                driver = driver,
                service = service,
                expectedDistrict = HOME_DISTRICT,
                prepare = {
                    viewModel.requestChangeLocationChanged(
                        Location.LocationMain.SEOUL,
                        Location.LocationSub.SEOUL.GANGNAM,
                    )
                },
                expectedRegion = Region.SEOUL,
                expectedAppliedDistrict = "GANGNAM",
            )
        }

    @Test
    fun `13 300ms 안에 임시 선택을 두 번 하면 마지막 쿼리 1건만 나간다`() = runTest(mainDispatcherRule.dispatcher) {
        val (_, driver) = settledHome()
        scenario13PreviewTwice(driver, service, HOME_DISTRICT)
    }

    @Test
    fun `14 임시 개수 조회가 실패하면 개수는 그대로이고 로딩은 꺼진다`() = runTest(mainDispatcherRule.dispatcher) {
        val (_, driver) = settledHome()
        scenario14PreviewFailure(driver, service, HOME_DISTRICT)
    }

    @Test
    fun `15 가격 임시 선택 - 전체 범위 Range는 -1, -1로 보낸다`() = runTest(mainDispatcherRule.dispatcher) {
        val (_, driver) = settledHome()
        scenario15PreviewPrice(driver, service, HOME_DISTRICT)
    }

    @Test
    fun `16 시트를 열 때 임시 개수를 목록 총계로 맞춘다(launch 안에서 읽음)`() = runTest(mainDispatcherRule.dispatcher) {
        val (_, driver) = settledHome()
        scenario16ResetTempToTotal(driver, service, HOME_DISTRICT)
    }

    @Test
    fun `17 첫 조회 실패 뒤 다시 시도로 성공하면 상품 수와 임시 개수가 채워진다(F21 수정)`() =
        runTest(mainDispatcherRule.dispatcher) {
            service.enqueueFailure()
            val viewModel = createViewModel()
            val driver = HomeFilterDriver(viewModel)
            backgroundScope.launch { viewModel.paginationState.collect {} }
            advanceUntilIdle()
            assertEquals(0L, driver.numberOfProduct)
            assertTrue(viewModel.paginationState.value.isInitialError)

            service.enqueueHit(50)
            viewModel.retryInitialLoad()
            advanceUntilIdle()

            // 재시도는 같은 쿼리로 나가고, 목록과 함께 개수도 채워진다
            assertEquals(listOf(expectedCall(), expectedCall()), service.calls)
            assertEquals(50L, viewModel.paginationState.value.totalCount)
            assertNull(viewModel.paginationState.value.error)
            assertEquals(50L, driver.numberOfProduct)
            assertEquals(50L, driver.tempCount)
        }

    @Test
    fun `17-2 다시 시도가 또 실패하면 상품 수와 임시 개수는 0으로 남는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            service.enqueueFailure()
            val viewModel = createViewModel()
            val driver = HomeFilterDriver(viewModel)
            backgroundScope.launch { viewModel.paginationState.collect {} }
            advanceUntilIdle()

            service.enqueueFailure()
            viewModel.retryInitialLoad()
            advanceUntilIdle()

            assertTrue(viewModel.paginationState.value.isInitialError)
            assertEquals(0L, driver.numberOfProduct)
            assertEquals(0L, driver.tempCount)
        }

    @Test
    fun `18 관심 변경 이벤트는 목록 원본을 패치해서 오버레이가 축출된 뒤에도 하트가 유지된다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val local = LocalUserDataRepository(FakePreferencesDataStore())
            local.setUserId(USER_ID)
            val privateService = mockk<UserPrivateService>()
            coEvery { privateService.requestAddFavoriteProduct(USER_ID, PRODUCT_ID, any()) } returns "ok"
            val store = createFavoriteStateStore(
                localUserDataRepository = local,
                remoteUserDataRepository = RemoteUserDataRepository(mockk(), privateService),
            )
            service.enqueue(pageResponse(count = 1, items = listOf(itemResponse(PRODUCT_ID, zzimCount = 3))))
            val viewModel = createViewModel(favoriteStateStore = store)
            backgroundScope.launch { viewModel.paginationState.collect {} }
            advanceUntilIdle()
            assertFalse(viewModel.paginationState.value.items.single().isFavorite)

            store.setFavorite(PRODUCT_ID, isFavorite = true)
            advanceUntilIdle()
            // 오버레이와 원본 패치가 겹쳐도 관심 수는 한 번만 오른다
            viewModel.paginationState.value.items.single().let {
                assertTrue(it.isFavorite)
                assertEquals(4L, it.favoritePersons)
            }

            // 서버가 같은 값을 확인하면 오버레이가 축출된다 — 이후 하트는 changes 패치만으로 유지
            store.onServerStateObserved(mapOf(PRODUCT_ID to true))
            advanceUntilIdle()
            assertTrue(store.overrides.value.isEmpty())
            viewModel.paginationState.value.items.single().let {
                assertTrue(it.isFavorite)
                assertEquals(4L, it.favoritePersons)
            }
        }

    @Test
    fun `19 목록 재조회 중에 시트를 열면 임시 개수는 0이 아니라 직전 총계다`() =
        runTest(mainDispatcherRule.dispatcher) {
            service.enqueueHit(100)
            val (_, driver) = settledHome()
            assertEquals(100L, driver.numberOfProduct)

            val gate = service.enqueueGate()
            driver.toggleVerified()
            advanceTimeBy(251)
            assertEquals(1, service.calls.size)

            // 재조회 응답을 기다리는 중에 시트를 연다
            driver.resetTempToTotal()
            runCurrent()
            assertEquals(100L, driver.numberOfProduct)
            assertEquals(100L, driver.tempCount)

            gate.complete(hitResponse(42))
            runCurrent()
            assertEquals(42L, driver.numberOfProduct)
            assertEquals(42L, driver.tempCount)
        }

    @Test
    fun `20 필터 확정 뒤 목록 총계가 늦게 와도 다른 시트에서 바꾼 임시 개수를 덮어쓰지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (_, driver) = settledHome()

            val gate = service.enqueueGate()
            driver.toggleVerified()
            advanceTimeBy(251)

            // 목록 재조회가 끝나기 전에 건물 시트를 열고 임시 선택을 바꾼다
            driver.resetTempToTotal()
            service.enqueueHit(7)
            driver.previewBuilding(listOf(BuildingFilterType.VILLA))
            advanceTimeBy(301)
            assertEquals(7L, driver.tempCount)

            gate.complete(hitResponse(42))
            runCurrent()
            assertEquals(42L, driver.numberOfProduct)
            assertEquals(7L, driver.tempCount)
        }

    @Test
    fun `21 인증매물 배너는 처음엔 보이고, 성공한 첫 조회의 총계로만 바뀌며 조회 중·실패 때는 그대로다(F12)`() =
        runTest(mainDispatcherRule.dispatcher) {
            service.enqueueHit(0)
            val viewModel = createViewModel()
            val driver = HomeFilterDriver(viewModel)
            backgroundScope.launch { viewModel.paginationState.collect {} }
            assertTrue(viewModel.hasProducts.value)

            advanceUntilIdle()
            assertFalse(viewModel.hasProducts.value)

            // 조회 중에는 직전 값(숨김)을 그대로 둔다 — 조회마다 깜빡이지 않는다
            val gate = service.enqueueGate()
            driver.toggleVerified()
            advanceTimeBy(251)
            assertTrue(viewModel.paginationState.value.isInitialLoading)
            assertFalse(viewModel.hasProducts.value)

            gate.complete(hitResponse(5))
            runCurrent()
            assertTrue(viewModel.hasProducts.value)

            // 실패하면 직전 값(보임)을 둔다
            service.enqueueFailure()
            driver.toggleFinished()
            advanceUntilIdle()
            assertTrue(viewModel.paginationState.value.isInitialError)
            assertTrue(viewModel.hasProducts.value)
        }

    /** 첫 조회가 실패한 홈. 요청 기록은 비우지 않는다(첫 요청 1건) */
    private fun TestScope.failedHome(): Pair<HomeViewModel, FilterDriver> {
        service.enqueueFailure()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.paginationState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.paginationState.value.isInitialError)
        return viewModel to HomeFilterDriver(viewModel)
    }

    @Test
    fun `22 다시 시도 응답을 기다리는 중에 필터를 바꾸면 재시도의 늦은 응답이 새 목록을 덮어쓰지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = failedHome()

            val retryGate = service.enqueueGate()
            viewModel.retryInitialLoad()
            runCurrent()
            assertEquals(2, service.calls.size)

            service.enqueueHit(7)
            driver.toggleVerified()
            advanceTimeBy(251)
            assertEquals(expectedCall(district = HOME_DISTRICT, verificationStatus = "VERIFIED"), service.calls.last())
            assertEquals(7L, viewModel.paginationState.value.totalCount)

            // 재시도는 새 조회에 밀려 취소됐다 — 응답이 늦게 와도 반영하지 않는다
            retryGate.complete(hitResponse(99))
            advanceUntilIdle()
            assertEquals(7L, viewModel.paginationState.value.totalCount)
            assertEquals(7L, driver.numberOfProduct)
            assertNull(viewModel.paginationState.value.error)
        }

    @Test
    fun `23 다시 시도를 두 번 누르면 앞 재시도를 취소하고 마지막 재시도만 반영한다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = failedHome()

            val firstGate = service.enqueueGate()
            viewModel.retryInitialLoad()
            runCurrent()
            val secondGate = service.enqueueGate()
            viewModel.retryInitialLoad()
            runCurrent()
            assertEquals(listOf(expectedCall(), expectedCall(), expectedCall()), service.calls)

            secondGate.complete(hitResponse(5))
            runCurrent()
            firstGate.complete(hitResponse(9))
            advanceUntilIdle()

            assertEquals(5L, viewModel.paginationState.value.totalCount)
            assertEquals(5L, driver.numberOfProduct)
            assertEquals(3, service.calls.size)
        }

    @Test
    fun `24 필터 변경이 debounce 중일 때 다시 시도하면 새 쿼리로 바로 한 번만 부른다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = failedHome()
            service.clearCalls()

            service.enqueueHit(12)
            driver.toggleVerified()
            advanceTimeBy(100)
            viewModel.retryInitialLoad()
            runCurrent()
            assertEquals(listOf(expectedCall(district = HOME_DISTRICT, verificationStatus = "VERIFIED")), service.calls)

            // debounce가 끝나도 같은 쿼리라 다시 부르지 않는다
            advanceUntilIdle()
            assertEquals(1, service.calls.size)
            assertEquals(12L, driver.numberOfProduct)
        }

    @Test
    fun `25 필터를 바꾼 직후 debounce 중의 더 불러오기는 옛 쿼리와 옛 커서로 나가고, 새 목록에 붙지 않는다(F33)`() =
        runTest(mainDispatcherRule.dispatcher) {
            service.enqueue(
                SearchResponseDTO(
                    searchHitCount = 3,
                    auctionItemResponses = listOf(itemResponse("a1")),
                    nextCursor = "c1",
                )
            )
            val viewModel = createViewModel()
            backgroundScope.launch { viewModel.paginationState.collect {} }
            val driver = HomeFilterDriver(viewModel)
            advanceUntilIdle()
            service.clearCalls()

            // 확정 쿼리는 바로 VERIFIED로 바뀌지만 목록은 아직 옛 쿼리의 것이다
            driver.toggleVerified()
            val moreGate = service.enqueueGate()
            viewModel.loadMore()
            runCurrent()
            assertEquals(listOf(expectedCall(nextCursor = "c1")), service.calls)

            // 더 불러오기 응답을 기다리는 사이 새 쿼리의 목록이 들어온다
            service.enqueue(pageResponse(count = 1, items = listOf(itemResponse("b1"))))
            advanceTimeBy(251)
            assertEquals(
                expectedCall(district = HOME_DISTRICT, verificationStatus = "VERIFIED"),
                service.calls.last(),
            )
            assertEquals(listOf("b1"), viewModel.paginationState.value.items.map { it.id })

            moreGate.complete(pageResponse(count = 3, items = listOf(itemResponse("a2"))))
            advanceUntilIdle()
            assertEquals(listOf("b1"), viewModel.paginationState.value.items.map { it.id })
            assertFalse(viewModel.paginationState.value.isLoadingMore)
            assertEquals(1L, driver.numberOfProduct)
        }

    companion object {
        /** 홈은 필터·지역을 한 번 바꾼 뒤부터 district가 LocationSub.ALL.ALL.toDistrict() = "ALL" */
        private const val HOME_DISTRICT = "ALL"
        private const val USER_ID = "user-1"
        private const val PRODUCT_ID = "product-1"
    }
}

// ───── 홈·검색 공용 시나리오(홈 4~8·11~16번, 검색 9번) ─────
// 케이스 파일은 리팩터 동안 바뀌지 않아야 하므로 공용 시나리오도 testutil이 아니라 여기에 둔다.
// 모든 시나리오는 '첫 조회까지 끝내고 요청 기록을 비운' 화면에서 시작한다.

/**
 * 아무 필터도 고르지 않은 쿼리가 서버로 나가는 모양(현행).
 * district 기본값은 오타 그대로 "unkwon" — 홈 첫 조회와 검색은 이 값, 홈은 필터·지역을 바꾼 뒤부터 "ALL".
 */
internal fun expectedCall(
    keyword: String = "unknown",
    region: Region = Region.ALL,
    district: String = "unkwon",
    buildType: String = "ALL",
    auctionFailCount: String = "ALL",
    verificationStatus: String = "ALL",
    minimumPrice: Long = -1L,
    maximumPrice: Long = -1L,
    nextCursor: String = "unknown",
    soldOutStatus: String = "ALL",
    sort: Sort = Sort.LATEST_REGISTERED,
) = SearchCall(
    keyword = keyword,
    region = region,
    district = district,
    buildType = buildType,
    auctionFailCount = auctionFailCount,
    verificationStatus = verificationStatus,
    minimumPrice = minimumPrice,
    maximumPrice = maximumPrice,
    nextCursor = nextCursor,
    soldOutStatus = soldOutStatus,
    sort = sort,
)

/** 키워드 없는 쿼리의 keyword 값(홈) */
private const val DEFAULT_KEYWORD = "unknown"

/** 가격 필터 전체 범위(현행 VM 상수 MIN_PRICE·MAX_PRICE) */
private const val PRICE_MIN = 0L
private const val PRICE_MAX = 200_000_000L

/** 임시 개수 시나리오(12~16번)에서 확정 쿼리 조회가 돌려주는 총계 */
private const val APPLIED_TOTAL = 42L

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario04Verified(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    driver.toggleVerified()
    advanceUntilIdle()

    assertEquals(
        listOf(expectedCall(keyword = expectedKeyword, district = expectedDistrict, verificationStatus = "VERIFIED")),
        service.calls,
    )
    // 첫 재계산부터 가격 칩은 defaultStateList의 자리값 대신 전체 범위 Range(미선택)
    assertEquals(
        listOf(
            FilterButtonState(true, ToggleFilterType.VERIFIED),
            FilterButtonState(false, BuildingFilterType.APARTMENT),
            FilterButtonState(false, AuctionStatusFilterType.NEW),
            FilterButtonState(false, Price.Range(PRICE_MIN, PRICE_MAX)),
            FilterButtonState(false, ToggleFilterType.FINISHED_PRODUCT),
        ),
        driver.buttonStates,
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario05Building(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    driver.applyBuilding(listOf(BuildingFilterType.HOUSE, BuildingFilterType.APARTMENT))
    advanceUntilIdle()

    assertEquals(
        listOf(expectedCall(keyword = expectedKeyword, district = expectedDistrict, buildType = "APARTMENT,HOUSE")),
        service.calls,
    )
    assertEquals(
        FilterButtonState(true, listOf(BuildingFilterType.APARTMENT, BuildingFilterType.HOUSE)),
        driver.buttonStates[1],
    )

    service.clearCalls()
    driver.applyBuilding(emptyList())
    advanceUntilIdle()

    assertEquals(listOf(expectedCall(keyword = expectedKeyword, district = expectedDistrict)), service.calls)
    assertEquals(FilterButtonState(false, BuildingFilterType.APARTMENT), driver.buttonStates[1])
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario06Auction(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    driver.applyAuction(listOf(AuctionStatusFilterType.FAILED2, AuctionStatusFilterType.NEW))
    advanceUntilIdle()

    assertEquals(
        listOf(
            expectedCall(
                keyword = expectedKeyword,
                district = expectedDistrict,
                auctionFailCount = "FIRST_AUCTION,THIRD_AUCTION",
            )
        ),
        service.calls,
    )
    assertEquals(
        FilterButtonState(true, listOf(AuctionStatusFilterType.NEW, AuctionStatusFilterType.FAILED2)),
        driver.buttonStates[2],
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario07Price(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    data class Row(val price: Price, val min: Long, val max: Long, val isChipSelected: Boolean)

    // 앞 행과 쿼리가 달라지도록 순서를 잡았다(같으면 distinctUntilChanged로 요청이 나가지 않음)
    val rows = listOf(
        Row(Price.Above(50_000_000L), 50_000_000L, -1L, true),
        Row(Price.Below(100_000_000L), -1L, 100_000_000L, true),
        Row(Price.Range(10_000_000L, 100_000_000L), 10_000_000L, 100_000_000L, true),
        // 칩 선택 판정이 `start != min && end != max`라서 한쪽만 경계인 Range는 미선택(현행)
        Row(Price.Range(PRICE_MIN, 100_000_000L), PRICE_MIN, 100_000_000L, false),
        Row(Price.Range(10_000_000L, PRICE_MAX), 10_000_000L, PRICE_MAX, false),
        Row(Price.Range(PRICE_MIN, PRICE_MAX), -1L, -1L, false),
    )
    rows.forEach { row ->
        service.clearCalls()
        driver.applyPrice(row.price)
        advanceUntilIdle()

        assertEquals(
            "${row.price}",
            listOf(expectedCall(keyword = expectedKeyword, district = expectedDistrict, minimumPrice = row.min, maximumPrice = row.max)),
            service.calls,
        )
        assertEquals("${row.price}", FilterButtonState(row.isChipSelected, row.price), driver.buttonStates[3])
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario08Finished(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    driver.toggleFinished()
    advanceUntilIdle()

    assertEquals(listOf(expectedCall(keyword = expectedKeyword, district = expectedDistrict, soldOutStatus = "SOLD_OUT")), service.calls)
    assertEquals(FilterButtonState(true, ToggleFilterType.FINISHED_PRODUCT), driver.buttonStates[4])
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario11Debounce(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    driver.toggleVerified()
    advanceTimeBy(100)
    driver.applyBuilding(listOf(BuildingFilterType.VILLA))
    advanceTimeBy(100)
    driver.toggleFinished()

    // 마지막 변경 기준 250ms가 지나야 나간다
    advanceTimeBy(249)
    assertEquals(emptyList<SearchCall>(), service.calls)
    advanceTimeBy(2)
    assertEquals(
        listOf(
            expectedCall(
                keyword = expectedKeyword,
                district = expectedDistrict,
                buildType = "VILLA",
                verificationStatus = "VERIFIED",
                soldOutStatus = "SOLD_OUT",
            )
        ),
        service.calls,
    )

    // 같은 선택을 다시 확정하면 쿼리가 같아 0건
    service.clearCalls()
    driver.applyBuilding(listOf(BuildingFilterType.VILLA))
    advanceUntilIdle()
    assertEquals(emptyList<SearchCall>(), service.calls)

    // 250ms 안에 켰다 끄면 직전 쿼리로 돌아와 0건(distinctUntilChanged)
    driver.toggleVerified()
    advanceTimeBy(100)
    driver.toggleVerified()
    advanceUntilIdle()
    assertEquals(emptyList<SearchCall>(), service.calls)
}

/** 인증을 켜고 목록 조회(총계 [APPLIED_TOTAL])까지 끝낸다. 확정 쿼리 요청을 돌려주고 요청 기록은 비운다 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.applyVerifiedAndSettle(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedApplied: SearchCall,
): SearchCall {
    service.enqueueHit(APPLIED_TOTAL)
    driver.toggleVerified()
    advanceUntilIdle()
    assertEquals(listOf(expectedApplied), service.calls)
    assertEquals(APPLIED_TOTAL, driver.numberOfProduct)
    assertEquals(APPLIED_TOTAL, driver.tempCount)
    service.clearCalls()
    return expectedApplied
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario12PreviewBuilding(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
    prepare: () -> Unit = {},
    expectedRegion: Region = Region.ALL,
    expectedAppliedDistrict: String = expectedDistrict,
) {
    prepare()
    val applied = applyVerifiedAndSettle(
        driver,
        service,
        expectedCall(keyword = expectedKeyword, region = expectedRegion, district = expectedAppliedDistrict, verificationStatus = "VERIFIED"),
    )

    service.enqueueHit(7)
    driver.previewBuilding(listOf(BuildingFilterType.VILLA))
    runCurrent()
    assertTrue(driver.isTempLoading)
    assertEquals(emptyList<SearchCall>(), service.calls)

    advanceTimeBy(299)
    assertEquals(emptyList<SearchCall>(), service.calls)
    advanceTimeBy(2)

    assertEquals(listOf(applied.copy(buildType = "VILLA")), service.calls)
    assertEquals(7L, driver.tempCount)
    assertFalse(driver.isTempLoading)
    // 임시 조회는 목록 상품 수를 건드리지 않는다
    assertEquals(APPLIED_TOTAL, driver.numberOfProduct)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario13PreviewTwice(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    val applied = applyVerifiedAndSettle(
        driver,
        service,
        expectedCall(keyword = expectedKeyword, district = expectedDistrict, verificationStatus = "VERIFIED"),
    )

    service.enqueueHit(3)
    driver.previewBuilding(listOf(BuildingFilterType.VILLA))
    runCurrent()
    advanceTimeBy(100)
    driver.previewBuilding(listOf(BuildingFilterType.HOUSE))

    // 두 번째 선택 기준 300ms
    advanceTimeBy(299)
    assertEquals(emptyList<SearchCall>(), service.calls)
    assertTrue(driver.isTempLoading)
    advanceTimeBy(2)

    assertEquals(listOf(applied.copy(buildType = "HOUSE")), service.calls)
    assertEquals(3L, driver.tempCount)
    assertFalse(driver.isTempLoading)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario14PreviewFailure(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    val applied = applyVerifiedAndSettle(
        driver,
        service,
        expectedCall(keyword = expectedKeyword, district = expectedDistrict, verificationStatus = "VERIFIED"),
    )

    service.enqueueFailure()
    driver.previewAuction(listOf(AuctionStatusFilterType.NEW))
    advanceUntilIdle()

    assertEquals(listOf(applied.copy(auctionFailCount = "FIRST_AUCTION")), service.calls)
    assertEquals(APPLIED_TOTAL, driver.tempCount)
    assertFalse(driver.isTempLoading)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario15PreviewPrice(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    applyVerifiedAndSettle(
        driver,
        service,
        expectedCall(keyword = expectedKeyword, district = expectedDistrict, verificationStatus = "VERIFIED"),
    )
    // 확정 가격을 전체 범위가 아닌 값으로 둬야 임시 쿼리의 -1, -1이 드러난다
    driver.applyPrice(Price.Above(50_000_000L))
    advanceUntilIdle()
    val applied = expectedCall(
        keyword = expectedKeyword,
        district = expectedDistrict,
        verificationStatus = "VERIFIED",
        minimumPrice = 50_000_000L,
    )
    assertEquals(listOf(applied), service.calls)
    service.clearCalls()

    driver.previewPrice(Price.Range(PRICE_MIN, PRICE_MAX))
    advanceUntilIdle()
    assertEquals(listOf(applied.copy(minimumPrice = -1L, maximumPrice = -1L)), service.calls)

    service.clearCalls()
    driver.previewPrice(Price.Range(10_000_000L, 100_000_000L))
    advanceUntilIdle()
    assertEquals(listOf(applied.copy(minimumPrice = 10_000_000L, maximumPrice = 100_000_000L)), service.calls)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.scenario16ResetTempToTotal(
    driver: FilterDriver,
    service: RecordingSearchService,
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
) {
    applyVerifiedAndSettle(
        driver,
        service,
        expectedCall(keyword = expectedKeyword, district = expectedDistrict, verificationStatus = "VERIFIED"),
    )
    service.enqueueHit(7)
    driver.previewBuilding(listOf(BuildingFilterType.VILLA))
    advanceUntilIdle()
    assertEquals(7L, driver.tempCount)

    driver.resetTempToTotal()
    // launch 안에서 총계를 읽어 넣으므로 디스패치 전에는 그대로
    assertEquals(7L, driver.tempCount)
    runCurrent()

    assertEquals(APPLIED_TOTAL, driver.numberOfProduct)
    assertEquals(driver.numberOfProduct, driver.tempCount)
}

/** 공용 시나리오 하나. [name]은 실패 메시지용 */
internal class FilterScenario(
    val name: String,
    val run: TestScope.(
        driver: FilterDriver,
        service: RecordingSearchService,
        expectedDistrict: String,
        expectedKeyword: String,
    ) -> Unit,
)

internal val sharedFilterScenarios: List<FilterScenario> = listOf(
    FilterScenario("4 인증 토글") { d, s, district, keyword -> scenario04Verified(d, s, district, expectedKeyword = keyword) },
    FilterScenario("5 건물 유형") { d, s, district, keyword -> scenario05Building(d, s, district, expectedKeyword = keyword) },
    FilterScenario("6 경매 상태") { d, s, district, keyword -> scenario06Auction(d, s, district, expectedKeyword = keyword) },
    FilterScenario("7 가격 표") { d, s, district, keyword -> scenario07Price(d, s, district, expectedKeyword = keyword) },
    FilterScenario("8 낙찰 토글") { d, s, district, keyword -> scenario08Finished(d, s, district, expectedKeyword = keyword) },
    FilterScenario("11 디바운스") { d, s, district, keyword -> scenario11Debounce(d, s, district, expectedKeyword = keyword) },
    FilterScenario("12 건물 임시 선택") { d, s, district, keyword -> scenario12PreviewBuilding(d, s, district, expectedKeyword = keyword) },
    FilterScenario("13 임시 선택 두 번") { d, s, district, keyword -> scenario13PreviewTwice(d, s, district, expectedKeyword = keyword) },
    FilterScenario("14 임시 조회 실패") { d, s, district, keyword -> scenario14PreviewFailure(d, s, district, expectedKeyword = keyword) },
    FilterScenario("15 가격 임시 선택") { d, s, district, keyword -> scenario15PreviewPrice(d, s, district, expectedKeyword = keyword) },
    FilterScenario("16 임시 개수 초기화") { d, s, district, keyword -> scenario16ResetTempToTotal(d, s, district, expectedKeyword = keyword) },
)

/**
 * 공용 시나리오를 화면마다 새 인스턴스로 차례로 돌린다.
 * [newScreen]은 ViewModel을 만들어 (드라이버, 요청 기록)을 돌려준다. 첫 조회 정리는 여기서 한다.
 * 검색은 검색어를 확정해야 목록을 부르므로 [newScreen]에서 확정하고 그 키워드를 [expectedKeyword]로 넘긴다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.assertFilterScenarios(
    expectedDistrict: String,
    expectedKeyword: String = DEFAULT_KEYWORD,
    newScreen: () -> Pair<FilterDriver, RecordingSearchService>,
) {
    sharedFilterScenarios.forEach { scenario ->
        val (driver, service) = newScreen()
        advanceUntilIdle()
        service.clearCalls()
        try {
            scenario.run(this, driver, service, expectedDistrict, expectedKeyword)
        } catch (e: AssertionError) {
            throw AssertionError("공용 시나리오 '${scenario.name}' 실패: ${e.message}", e)
        }
    }
}

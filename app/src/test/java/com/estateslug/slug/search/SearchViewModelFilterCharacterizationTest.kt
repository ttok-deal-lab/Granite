package com.estateslug.slug.search

import androidx.lifecycle.SavedStateHandle
import com.estateslug.slug.data.network.search.Region
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.home.assertFilterScenarios
import com.estateslug.slug.home.expectedCall
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.testutil.FakeRecentSearchRepository
import com.estateslug.slug.testutil.MainDispatcherRule
import com.estateslug.slug.testutil.RecordingSearchService
import com.estateslug.slug.testutil.RecordingSearchService.SearchCall
import com.estateslug.slug.testutil.SearchFilterDriver
import com.estateslug.slug.testutil.createRemoteSearchRepository
import com.estateslug.slug.testutil.hitResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 검색 결과 필터 동작 특성화(현행 고정). 필터 공통화 리팩터 전후로 서버 요청·칩·임시 개수·타이밍이 같아야 한다.
 *
 * - 검색 쿼리는 region=ALL, district="unkwon"(SearchQuery 기본값) 그대로 나간다.
 * - 이 파일은 리팩터 동안 바꾸지 않는다(타입 이동에 따른 import 줄만 예외). 필터 API가 바뀌면 testutil/FilterDrivers.kt만 고친다.
 * - '[현행 버그 고정]' 사례는 결함 수정 커밋에서만 기대값을 뒤집는다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelFilterCharacterizationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val service = RecordingSearchService()
    private val repository = createRemoteSearchRepository(service)
    private val recentSearchRepository = FakeRecentSearchRepository()

    /** 빈 SavedStateHandle — toRoute 실패를 runCatching이 잡아 route=null(키워드 없이 연 검색 화면과 같음) */
    private fun createViewModel() = SearchViewModel(
        savedStateHandle = SavedStateHandle(),
        remoteSearchRepository = repository,
        recentSearchRepository = recentSearchRepository,
    )

    /** 첫 조회까지 끝낸 검색 화면. 요청 기록은 비운다 */
    private fun TestScope.settledSearch(): Pair<SearchViewModel, SearchFilterDriver> {
        val viewModel = createViewModel()
        advanceUntilIdle()
        service.clearCalls()
        return viewModel to SearchFilterDriver(viewModel)
    }

    @Test
    fun `1 빈 핸들로 생성하면 251ms 뒤 keyword unknown 전체 조회가 1건 나간다(F19 현행)`() =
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
    fun `2 검색어 입력만으로는 목록 요청이 늘지 않는다`() = runTest(mainDispatcherRule.dispatcher) {
        val (viewModel, _) = settledSearch()

        viewModel.updateSearchKeyword("강남")
        advanceUntilIdle()

        assertEquals(emptyList<SearchCall>(), service.calls)
        // 자동완성만 나간다
        assertEquals(listOf("강남"), service.autoCompleteCalls)
    }

    @Test
    fun `2-2 자동완성 요청이 진행 중에 취소돼도 앞서 받은 자동완성 목록을 비우지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, _) = settledSearch()

            service.enqueueAutoComplete(listOf("강남역", "강남구"))
            viewModel.updateSearchKeyword("강남")
            advanceUntilIdle()
            assertEquals(listOf("강남역", "강남구"), viewModel.autoCompleteResults.value)

            // 다음 입력의 자동완성은 응답을 기다리는 중이다
            service.enqueueAutoCompleteGate()
            viewModel.updateSearchKeyword("강남역")
            advanceTimeBy(301)
            assertEquals(listOf("강남", "강남역"), service.autoCompleteCalls)

            // 또 입력하면 기다리던 요청은 취소된다 — 취소를 실패로 보고 목록을 비우면 안 된다
            service.enqueueAutoComplete(listOf("강남역 2번 출구"))
            viewModel.updateSearchKeyword("강남역 2")
            runCurrent()
            assertEquals(listOf("강남역", "강남구"), viewModel.autoCompleteResults.value)

            advanceUntilIdle()
            assertEquals(listOf("강남역 2번 출구"), viewModel.autoCompleteResults.value)
        }

    @Test
    fun `3 searchWithCheck는 현재 필터로 사전 확인한 뒤 결과가 있으면 같은 쿼리로 본 조회를 한다(F09 수정)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()
            var hasResultCount = 0

            driver.toggleVerified()
            advanceUntilIdle()
            service.clearCalls()
            service.enqueueHit(5)
            viewModel.searchWithCheck("  강남 ") { hasResultCount++ }
            runCurrent()

            // 사전 확인도 trim한 키워드에 켜 둔 인증 필터를 싣는다 — 본 조회와 같은 조건
            assertEquals(listOf(expectedCall(keyword = "강남", verificationStatus = "VERIFIED")), service.calls)
            assertEquals(1, hasResultCount)
            assertFalse(viewModel.isSearchLoading.value)
            assertFalse(viewModel.isSearchResultEmpty.value)
            assertEquals(listOf("강남"), recentSearchRepository.keywords.value)

            advanceTimeBy(249)
            assertEquals(1, service.calls.size)
            advanceTimeBy(2)

            assertEquals(
                listOf(
                    expectedCall(keyword = "강남", verificationStatus = "VERIFIED"),
                    expectedCall(keyword = "강남", verificationStatus = "VERIFIED"),
                ),
                service.calls,
            )
            assertEquals(1, hasResultCount)
        }

    @Test
    fun `3-2 필터를 켠 채 검색어를 바꿔 사전 확인이 0건이면 결과 없음으로 두고 필터는 유지한다(F09)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()
            var hasResultCount = 0
            driver.toggleFinished()
            advanceUntilIdle()
            service.clearCalls()

            // 필터 없이는 결과가 있어도, 낙찰 필터를 얹은 결과가 0건이면 결과 화면으로 넘기지 않는다
            service.enqueueHit(0)
            viewModel.searchWithCheck("서초") { hasResultCount++ }
            advanceUntilIdle()

            assertEquals(listOf(expectedCall(keyword = "서초", soldOutStatus = "SOLD_OUT")), service.calls)
            assertTrue(viewModel.isSearchResultEmpty.value)
            assertEquals(0, hasResultCount)
            assertTrue(viewModel.filter.filterState.value.isFinishedSelected)
        }

    @Test
    fun `4 사전 확인이 0건이면 결과 없음으로 두고 본 조회와 콜백이 없다`() = runTest(mainDispatcherRule.dispatcher) {
        val (viewModel, _) = settledSearch()
        var hasResultCount = 0

        service.enqueueHit(0)
        viewModel.searchWithCheck("없는곳") { hasResultCount++ }
        advanceUntilIdle()

        assertEquals(listOf(expectedCall(keyword = "없는곳")), service.calls)
        assertTrue(viewModel.isSearchResultEmpty.value)
        assertFalse(viewModel.isSearchLoading.value)
        assertEquals(0, hasResultCount)
    }

    @Test
    fun `4 사전 확인이 예외면 결과 없음으로 두고 본 조회와 콜백이 없다`() = runTest(mainDispatcherRule.dispatcher) {
        val (viewModel, _) = settledSearch()
        var hasResultCount = 0

        service.enqueueFailure()
        viewModel.searchWithCheck("강남") { hasResultCount++ }
        advanceUntilIdle()

        assertEquals(listOf(expectedCall(keyword = "강남")), service.calls)
        assertTrue(viewModel.isSearchResultEmpty.value)
        assertFalse(viewModel.isSearchLoading.value)
        assertEquals(0, hasResultCount)
    }

    @Test
    fun `4-2 사전 확인 응답을 기다리는 중에 빈 검색어로 다시 검색하면 앞 검색을 버리고 로딩을 끈다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, _) = settledSearch()
            var hasResultCount = 0

            val gate = service.enqueueGate()
            viewModel.searchWithCheck("부산") { hasResultCount++ }
            runCurrent()
            assertEquals(listOf(expectedCall(keyword = "부산")), service.calls)
            assertTrue(viewModel.isSearchLoading.value)

            viewModel.searchWithCheck("   ") { hasResultCount++ }
            advanceUntilIdle()

            // 취소된 검색은 결과 없음으로 바꾸지도, 스피너를 남기지도 않는다
            assertFalse(viewModel.isSearchLoading.value)
            assertFalse(viewModel.isSearchResultEmpty.value)

            // 버려진 요청의 응답이 늦게 와도 결과 화면으로 넘기지 않는다
            gate.complete(hitResponse(5))
            advanceUntilIdle()
            assertEquals(0, hasResultCount)
            assertEquals(listOf(expectedCall(keyword = "부산")), service.calls)
        }

    @Test
    fun `4-3 사전 확인 응답을 기다리는 중에 다른 검색어로 검색하면 뒤 검색만 결과를 낸다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, _) = settledSearch()
            val results = mutableListOf<String>()

            val firstGate = service.enqueueGate()
            viewModel.searchWithCheck("부산") { results += "부산" }
            runCurrent()

            val secondGate = service.enqueueGate()
            viewModel.searchWithCheck("강남") { results += "강남" }
            runCurrent()

            // 앞 검색이 취소돼도 뒤 검색이 끝날 때까지 로딩은 켜져 있고 결과 없음도 켜지지 않는다
            assertTrue(viewModel.isSearchLoading.value)
            assertFalse(viewModel.isSearchResultEmpty.value)

            firstGate.complete(hitResponse(5))
            runCurrent()
            assertTrue(viewModel.isSearchLoading.value)
            assertEquals(emptyList<String>(), results)

            secondGate.complete(hitResponse(3))
            runCurrent()
            assertEquals(listOf("강남"), results)
            assertFalse(viewModel.isSearchLoading.value)
            assertFalse(viewModel.isSearchResultEmpty.value)
        }

    @Test
    fun `5 search는 사전 확인 없이 trim한 키워드와 현재 필터로 본 조회를 한다`() = runTest(mainDispatcherRule.dispatcher) {
        val (viewModel, driver) = settledSearch()
        driver.toggleFinished()
        advanceUntilIdle()
        service.clearCalls()

        viewModel.search(" 서초 ")
        advanceUntilIdle()

        assertEquals(listOf(expectedCall(keyword = "서초", soldOutStatus = "SOLD_OUT")), service.calls)
        assertEquals(listOf("서초"), recentSearchRepository.keywords.value)
    }

    @Test
    fun `6 필터를 바꾸면 확정 전 입력값을 trim해 키워드로 싣고, 공백이면 unknown이다(F13 현행)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()

            viewModel.updateSearchKeyword(" abc ")
            driver.toggleFinished()
            advanceUntilIdle()
            assertEquals(listOf(expectedCall(keyword = "abc", soldOutStatus = "SOLD_OUT")), service.calls)

            service.clearCalls()
            viewModel.updateSearchKeyword("   ")
            driver.toggleVerified()
            advanceUntilIdle()
            assertEquals(
                listOf(expectedCall(keyword = "unknown", soldOutStatus = "SOLD_OUT", verificationStatus = "VERIFIED")),
                service.calls,
            )
        }

    @Test
    fun `7 경매 임시 선택의 키워드는 입력값이 아니라 확정 쿼리의 값이다`() = runTest(mainDispatcherRule.dispatcher) {
        val (viewModel, driver) = settledSearch()
        viewModel.search("강남")
        advanceUntilIdle()
        assertEquals(listOf(expectedCall(keyword = "강남")), service.calls)
        service.clearCalls()

        viewModel.updateSearchKeyword("서초")
        driver.previewAuction(listOf(AuctionStatusFilterType.NEW))
        advanceUntilIdle()

        assertEquals(listOf(expectedCall(keyword = "강남", auctionFailCount = "FIRST_AUCTION")), service.calls)
    }

    @Test
    fun `8 첫 조회 실패 뒤 다시 시도로 성공하면 상품 수와 임시 개수가 채워진다(F21 수정)`() =
        runTest(mainDispatcherRule.dispatcher) {
            service.enqueueFailure()
            val viewModel = createViewModel()
            val driver = SearchFilterDriver(viewModel)
            advanceUntilIdle()
            assertEquals(0L, driver.numberOfProduct)
            assertTrue(viewModel.paginationState.value.isInitialError)

            service.enqueueHit(50)
            viewModel.retryInitialLoad()
            advanceUntilIdle()

            // 재시도는 같은 쿼리로 나가고, 목록과 함께 개수도 채워진다
            assertEquals(listOf(expectedCall(), expectedCall()), service.calls)
            assertEquals(50L, viewModel.paginationState.value.totalCount)
            assertEquals(50L, driver.numberOfProduct)
            assertEquals(50L, driver.tempCount)
        }

    @Test
    fun `8-2 인증매물 배너는 처음엔 보이고, 성공한 첫 조회의 총계로만 바뀌며 실패 때는 그대로다(F12)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, _) = settledSearch()
            assertTrue(viewModel.hasProducts.value)

            service.enqueueHit(0)
            viewModel.search("없는곳")
            advanceUntilIdle()
            assertFalse(viewModel.hasProducts.value)

            service.enqueueFailure()
            viewModel.search("강남")
            advanceUntilIdle()
            assertTrue(viewModel.paginationState.value.isInitialError)
            assertFalse(viewModel.hasProducts.value)

            service.enqueueHit(3)
            viewModel.retryInitialLoad()
            advanceUntilIdle()
            assertTrue(viewModel.hasProducts.value)
        }

    @Test
    fun `8-3 다시 시도를 두 번 누르면 앞 재시도를 취소하고 마지막 재시도만 반영한다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()
            service.enqueueFailure()
            viewModel.search("강남")
            advanceUntilIdle()
            assertTrue(viewModel.paginationState.value.isInitialError)
            service.clearCalls()

            val firstGate = service.enqueueGate()
            viewModel.retryInitialLoad()
            runCurrent()
            val secondGate = service.enqueueGate()
            viewModel.retryInitialLoad()
            runCurrent()
            assertEquals(listOf(expectedCall(keyword = "강남"), expectedCall(keyword = "강남")), service.calls)

            secondGate.complete(hitResponse(5))
            runCurrent()
            firstGate.complete(hitResponse(9))
            advanceUntilIdle()

            assertEquals(5L, viewModel.paginationState.value.totalCount)
            assertEquals(5L, driver.numberOfProduct)
            assertEquals(2, service.calls.size)
        }

    @Test
    fun `9 홈 4~8·11~16번 공용 시나리오가 검색에서도 같다 - district만 unkwon`() =
        runTest(mainDispatcherRule.dispatcher) {
            assertFilterScenarios(expectedDistrict = SEARCH_DISTRICT) {
                val screenService = RecordingSearchService()
                val viewModel = SearchViewModel(
                    savedStateHandle = SavedStateHandle(),
                    remoteSearchRepository = createRemoteSearchRepository(screenService),
                    recentSearchRepository = FakeRecentSearchRepository(),
                )
                SearchFilterDriver(viewModel) to screenService
            }
        }

    companion object {
        /** 검색 쿼리는 지역을 싣지 않아 SearchQuery 기본값(오타 그대로)이 나간다 */
        private const val SEARCH_DISTRICT = "unkwon"
    }
}

package com.estateslug.slug.search

import androidx.lifecycle.SavedStateHandle
import com.estateslug.slug.data.network.search.Region
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.home.assertFilterScenarios
import com.estateslug.slug.home.expectedCall
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.ProductFilterController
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
 * - 검색어를 확정(search·searchWithCheck 성공)하기 전에는 목록을 부르지 않는다(F19). 확정하면 debounce 없이 바로 부른다.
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

    /** 빈 SavedStateHandle — 처음 연 검색 화면(최근 검색어 화면)과 같다 */
    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) = SearchViewModel(
        savedStateHandle = savedStateHandle,
        remoteSearchRepository = repository,
        recentSearchRepository = recentSearchRepository,
    )

    /** 생성 직후 할 일까지 끝낸 검색 화면(검색어 확정 전). 요청 기록은 비운다 */
    private fun TestScope.settledSearch(): Pair<SearchViewModel, SearchFilterDriver> {
        val viewModel = createViewModel()
        advanceUntilIdle()
        service.clearCalls()
        return viewModel to SearchFilterDriver(viewModel)
    }

    @Test
    fun `1 검색어를 확정하기 전에는 생성·입력·필터 변경으로 목록을 부르지 않는다(F19 수정)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            val driver = SearchFilterDriver(viewModel)
            advanceUntilIdle()
            assertEquals(emptyList<SearchCall>(), service.calls)

            viewModel.updateSearchKeyword("강남")
            driver.toggleVerified()
            advanceUntilIdle()

            assertEquals(emptyList<SearchCall>(), service.calls)
            assertEquals(listOf("강남"), service.autoCompleteCalls)
        }

    @Test
    fun `1-2 search로 확정하면 debounce 없이 trim한 키워드와 현재 필터로 첫 요청이 1건 나간다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()
            driver.toggleVerified()

            viewModel.search(" 강남 ")
            runCurrent()

            assertEquals(
                listOf(
                    SearchCall(
                        keyword = "강남",
                        region = Region.ALL,
                        district = "unkwon",
                        buildType = "ALL",
                        auctionFailCount = "ALL",
                        verificationStatus = "VERIFIED",
                        minimumPrice = -1L,
                        maximumPrice = -1L,
                        nextCursor = "unknown",
                        soldOutStatus = "ALL",
                        sort = Sort.LATEST_REGISTERED,
                    )
                ),
                service.calls,
            )
            // debounce가 끝나도 같은 쿼리를 다시 부르지 않는다
            advanceUntilIdle()
            assertEquals(1, service.calls.size)
            assertFalse(viewModel.paginationState.value.isInitialLoading)
        }

    @Test
    fun `1-3 결과 화면으로 넘어가는 순간 목록은 이미 로딩 상태라 결과 없음이 잠깐 보이지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, _) = settledSearch()
            var loadingOnNavigate: Boolean? = null
            var emptyOnNavigate: Boolean? = null

            service.enqueueHit(5)
            viewModel.searchWithCheck("강남") {
                loadingOnNavigate = viewModel.paginationState.value.isInitialLoading
                emptyOnNavigate = viewModel.paginationState.value.isEmpty
            }
            runCurrent()

            assertEquals(true, loadingOnNavigate)
            assertEquals(false, emptyOnNavigate)
        }

    @Test
    fun `1-4 같은 검색어로 다시 검색해도 한 번 부르고 로딩 상태에 머물지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, _) = settledSearch()
            viewModel.search("강남")
            advanceUntilIdle()
            service.clearCalls()

            viewModel.search("강남")
            advanceUntilIdle()

            assertEquals(listOf(expectedCall(keyword = "강남")), service.calls)
            assertFalse(viewModel.paginationState.value.isInitialLoading)
            assertEquals(RecordingSearchService.DEFAULT_HIT_COUNT, viewModel.paginationState.value.totalCount)
        }

    @Test
    fun `1-5 프로세스가 죽었다 살아나면 확정 검색어로 다시 검색한다(F24)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val handle = SavedStateHandle()
            val before = createViewModel(handle)
            SearchFilterDriver(before).toggleFinished()
            before.searchWithCheck(" 강남 ") {}
            advanceUntilIdle()
            service.clearCalls()

            // 저장된 값만 옮긴 새 핸들로 새 VM을 만든다(프로세스 복원과 같다)
            val restored = createViewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))

            assertEquals("강남", restored.searchKeyword.value)
            assertTrue(restored.paginationState.value.isInitialLoading)
            runCurrent()
            // 필터 선택은 남기지 않으므로 기본 필터로 다시 부른다
            assertEquals(listOf(expectedCall(keyword = "강남")), service.calls)
            advanceUntilIdle()
            assertEquals(1, service.calls.size)
            assertFalse(restored.paginationState.value.isInitialLoading)
            assertEquals(RecordingSearchService.DEFAULT_HIT_COUNT, restored.numberOfProduct.value)
        }

    @Test
    fun `1-6 검색어를 고쳐 최근 검색어 화면으로 돌아간 뒤 복원되면 목록을 부르지 않고 입력값만 살린다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val handle = SavedStateHandle()
            val before = createViewModel(handle)
            before.search("강남")
            advanceUntilIdle()
            before.updateSearchKeyword("서초")
            advanceUntilIdle()
            service.clearCalls()

            val restored = createViewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
            advanceUntilIdle()

            assertEquals("서초", restored.searchKeyword.value)
            assertEquals(emptyList<SearchCall>(), service.calls)
            assertFalse(restored.paginationState.value.isInitialLoading)
        }

    @Test
    fun `1-7 결과 화면에서 뒤로 최근 검색어 화면에 돌아온 뒤 복원되면 목록을 부르지 않고 입력값만 살린다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val handle = SavedStateHandle()
            val before = createViewModel(handle)
            before.search("강남")
            advanceUntilIdle()
            // 시스템 뒤로 — 입력값은 그대로 두고 화면만 돌아온다
            before.onReturnedToRecentSearches()
            service.clearCalls()

            val restored = createViewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
            advanceUntilIdle()

            assertEquals("강남", before.searchKeyword.value)
            assertEquals("강남", restored.searchKeyword.value)
            assertEquals(emptyList<SearchCall>(), service.calls)
            assertFalse(restored.paginationState.value.isInitialLoading)
        }

    @Test
    fun `1-8 지난 검색 뒤 다른 검색어의 사전 확인이 0건·실패로 남으면 복원 때 지난 검색어로 덮거나 목록을 부르지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            for (failure in listOf(false, true)) {
                val handle = SavedStateHandle()
                val before = createViewModel(handle)
                before.search("강남")
                advanceUntilIdle()

                if (failure) service.enqueueFailure() else service.enqueueHit(0)
                before.searchWithCheck("서초") {}
                advanceUntilIdle()
                assertTrue(before.isSearchResultEmpty.value)
                service.clearCalls()

                val restored = createViewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
                advanceUntilIdle()

                assertEquals("서초", restored.searchKeyword.value)
                assertEquals(emptyList<SearchCall>(), service.calls)
                assertFalse(restored.paginationState.value.isInitialLoading)
            }
        }

    @Test
    fun `2 검색어 입력만으로는 목록 요청이 늘지 않는다`()= runTest(mainDispatcherRule.dispatcher) {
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
            // 결과가 있으면 debounce 없이 바로 본 조회까지 나간다
            assertEquals(expectedCall(keyword = "강남", verificationStatus = "VERIFIED"), service.calls.first())
            assertEquals(1, hasResultCount)
            assertFalse(viewModel.isSearchLoading.value)
            assertFalse(viewModel.isSearchResultEmpty.value)
            assertEquals(listOf("강남"), recentSearchRepository.keywords.value)

            advanceUntilIdle()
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
    fun `6 검색 뒤 필터를 바꾸면 확정 전 입력값을 trim해 키워드로 싣고, 공백이면 unknown이다(F13 현행)`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()
            viewModel.search("강남")
            advanceUntilIdle()
            service.clearCalls()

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
            viewModel.search("강남")
            advanceUntilIdle()
            assertEquals(0L, driver.numberOfProduct)
            assertTrue(viewModel.paginationState.value.isInitialError)

            service.enqueueHit(50)
            viewModel.retryInitialLoad()
            advanceUntilIdle()

            // 재시도는 같은 쿼리로 나가고, 목록과 함께 개수도 채워진다
            assertEquals(listOf(expectedCall(keyword = "강남"), expectedCall(keyword = "강남")), service.calls)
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
    fun `8-4 필터 변경 조회 중에 새 검색어를 확정해 앞 조회가 밀려나면 상품 수와 임시 개수를 0으로 덮지 않는다`() =
        runTest(mainDispatcherRule.dispatcher) {
            val (viewModel, driver) = settledSearch()
            service.enqueueHit(7)
            viewModel.search("강남")
            advanceUntilIdle()
            assertEquals(7L, driver.numberOfProduct)
            service.clearCalls()

            // 필터를 바꿔 debounce 뒤 목록 조회가 진행 중인 상태
            val filterGate = service.enqueueGate()
            driver.toggleVerified()
            advanceTimeBy(ProductFilterController.LIST_DEBOUNCE_MILLIS + 1)
            runCurrent()
            assertEquals(1, service.calls.size)

            // 새 검색어를 확정한 직후, 재조회 신호가 수집기에 닿기 전에 앞 조회의 응답이 처리된다
            val newGate = service.enqueueGate()
            viewModel.search("서초")
            filterGate.complete(hitResponse(9))
            runCurrent()

            // 새 조회는 아직 진행 중 — 밀려난 앞 조회가 로딩 상태의 0을 내보내면 이때 연 시트가 '0개 매물보기'를 띄운다
            assertTrue(viewModel.paginationState.value.isInitialLoading)
            assertEquals(7L, driver.numberOfProduct)
            assertEquals(7L, driver.tempCount)
            assertTrue(viewModel.hasProducts.value)

            newGate.complete(hitResponse(3))
            advanceUntilIdle()
            assertEquals(3L, driver.numberOfProduct)
            assertEquals(3L, driver.tempCount)
        }

    @Test
    fun `9 홈 4~8·11~16번 공용 시나리오가 검색 뒤에도 같다 - district만 unkwon`() =
        runTest(mainDispatcherRule.dispatcher) {
            assertFilterScenarios(expectedDistrict = SEARCH_DISTRICT, expectedKeyword = SEARCH_KEYWORD) {
                val screenService = RecordingSearchService()
                val viewModel = SearchViewModel(
                    savedStateHandle = SavedStateHandle(),
                    remoteSearchRepository = createRemoteSearchRepository(screenService),
                    recentSearchRepository = FakeRecentSearchRepository(),
                )
                // 검색어를 확정해야 목록을 부른다 — 첫 조회는 assertFilterScenarios가 끝내고 기록을 비운다
                viewModel.search(SEARCH_KEYWORD)
                SearchFilterDriver(viewModel) to screenService
            }
        }

    companion object {
        /** 검색 쿼리는 지역을 싣지 않아 SearchQuery 기본값(오타 그대로)이 나간다 */
        private const val SEARCH_DISTRICT = "unkwon"
        private const val SEARCH_KEYWORD = "강남"
    }
}

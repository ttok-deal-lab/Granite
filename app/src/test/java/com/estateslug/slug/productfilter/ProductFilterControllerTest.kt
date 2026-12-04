package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.AuctionFailCount
import com.estateslug.slug.data.network.search.BuildType
import com.estateslug.slug.data.network.search.Region
import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.data.network.search.SoldOutStatus
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.data.network.search.VerificationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 합성용 필터 상태 보유자 — 기존 두 VM의 change*·refreshPagingByCurrentFilters·updateTemp*와 같은 결과·타이밍인지 고정한다.
 * apply 뒤 단언은 일부러 runCurrent 없이 한다(동기 갱신이어야 한다, stateIn 파생 금지).
 * 컨트롤러는 runTest의 backgroundScope에서 돌린다(테스트 끝에 남은 잡은 자동 취소).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProductFilterControllerTest {

    private val hundredMillion = 100_000_000L

    /** 홈처럼 지역이 들어간 기본 조건 — 필터 변경이 keyword·region·district를 건드리지 않는지 보려고 쓴다 */
    private val homeBase = SearchQuery(keyword = "unknown", region = Region.SEOUL, district = "ALL")

    /** 호출 횟수를 세고, 돌려줄 값을 바꿀 수 있는 baseQuery */
    private class FakeBase(var query: SearchQuery) {
        var calls = 0
        fun invoke(): SearchQuery {
            calls++
            return query
        }
    }

    /** 호출 쿼리를 기록하고, 응답 큐가 비면 기본값을 돌려주는 가짜 개수 조회 */
    private class FakeFetch(private val defaultCount: Long = 7L) {
        val calls = mutableListOf<SearchQuery>()
        val responses = ArrayDeque<Result<Long>>()

        suspend fun invoke(query: SearchQuery): Result<Long> {
            calls += query
            return responses.removeFirstOrNull() ?: Result.success(defaultCount)
        }
    }

    private fun TestScope.advanceAll() {
        advanceTimeBy(10_000)
        runCurrent()
    }

    private fun TestScope.controller(
        base: FakeBase = FakeBase(homeBase),
        fetch: FakeFetch = FakeFetch(),
        initialQuery: SearchQuery = SearchQuery(),
        currentTotalCount: () -> Long = { 0L },
        scope: CoroutineScope = backgroundScope,
    ) = ProductFilterController(
        scope = scope,
        initialQuery = initialQuery,
        baseQuery = base::invoke,
        fetchCount = fetch::invoke,
        currentTotalCount = currentTotalCount,
    )

    // --- 생성 ---

    @Test
    fun `생성 중 baseQuery를 부르지 않고 코루틴도 시작하지 않는다`() = runTest {
        val job = Job()
        val scope = CoroutineScope(job + StandardTestDispatcher(testScheduler))
        val base = FakeBase(homeBase)
        val fetch = FakeFetch()

        controller(base = base, fetch = fetch, scope = scope)

        assertEquals(0, base.calls)
        assertEquals(0, job.children.count())

        advanceAll()
        assertEquals(0, base.calls)
        assertTrue(fetch.calls.isEmpty())
        scope.cancel()
    }

    @Test
    fun `초기 칩은 defaultStateList이고 확정 쿼리는 initialQuery 그대로다`() = runTest {
        val initial = SearchQuery(keyword = "강남")
        val controller = controller(initialQuery = initial)

        assertEquals(FilterButtonState.defaultStateList, controller.buttonStates.value)
        assertEquals(initial, controller.appliedQuery.value)
        assertEquals(ProductFilterState(), controller.filterState.value)
        assertEquals(0L, controller.tempProductSize.value)
        assertFalse(controller.isTempCountLoading.value)
    }

    // --- apply: 동기 갱신 ---

    @Test
    fun `인증 토글은 바로 상태·칩·확정 쿼리를 갱신한다`() = runTest {
        val base = FakeBase(homeBase)
        val controller = controller(base = base)

        controller.changeVerifiedSelected()

        assertEquals(1, base.calls)
        assertTrue(controller.filterState.value.isVerifiedSelected)
        assertTrue(controller.buttonStates.value[0].isFilterSelected)
        assertEquals(
            homeBase.copy(verificationStatus = VerificationStatus.VERIFIED),
            controller.appliedQuery.value,
        )
    }

    @Test
    fun `낙찰 토글은 바로 soldOutStatus를 SOLD_OUT으로 바꾼다`() = runTest {
        val controller = controller()

        controller.changeFinishedSelected()

        assertTrue(controller.buttonStates.value[4].isFilterSelected)
        assertEquals(SoldOutStatus.SOLD_OUT, controller.appliedQuery.value.soldOutStatus)
    }

    @Test
    fun `건물 선택은 enum 순서로 정렬해 칩과 쿼리에 바로 반영한다`() = runTest {
        val controller = controller()

        controller.changeBuildingFilterSelectList(listOf(BuildingFilterType.HOUSE, BuildingFilterType.APARTMENT))

        assertEquals(
            listOf(BuildingFilterType.APARTMENT, BuildingFilterType.HOUSE),
            controller.filterState.value.buildingTypes,
        )
        assertEquals(
            FilterButtonState(true, listOf(BuildingFilterType.APARTMENT, BuildingFilterType.HOUSE)),
            controller.buttonStates.value[1],
        )
        assertEquals(listOf(BuildType.APARTMENT, BuildType.HOUSE), controller.appliedQuery.value.buildType)
        assertEquals(homeBase.region, controller.appliedQuery.value.region)
        assertEquals(homeBase.district, controller.appliedQuery.value.district)
    }

    @Test
    fun `경매 선택은 바로 auctionFailCount에 반영한다`() = runTest {
        val controller = controller()

        controller.changeAuctionFilterSelectList(listOf(AuctionStatusFilterType.FAILED2, AuctionStatusFilterType.NEW))

        assertEquals(
            listOf(AuctionFailCount.FIRST_AUCTION, AuctionFailCount.THIRD_AUCTION),
            controller.appliedQuery.value.auctionFailCount,
        )
        assertTrue(controller.buttonStates.value[2].isFilterSelected)
    }

    @Test
    fun `가격 변경은 바로 칩·쿼리 경계에 반영한다`() = runTest {
        val controller = controller()

        controller.changePriceRange(Price.Below(hundredMillion))

        assertEquals(FilterButtonState(true, Price.Below(hundredMillion)), controller.buttonStates.value[3])
        assertEquals(-1L, controller.appliedQuery.value.minimumPrice)
        assertEquals(hundredMillion, controller.appliedQuery.value.maximumPrice)
    }

    @Test
    fun `칩 목록은 ProductFilterState의 toButtonStates와 같다`() = runTest {
        val controller = controller()

        controller.changeVerifiedSelected()
        controller.changeAuctionFilterSelectList(listOf(AuctionStatusFilterType.FAILED1))
        controller.changePriceRange(Price.Above(50_000_000L))

        assertEquals(controller.filterState.value.toButtonStates(), controller.buttonStates.value)
        assertEquals(controller.filterState.value.applyTo(homeBase), controller.appliedQuery.value)
    }

    // --- 정렬 ---

    @Test
    fun `첫 동작으로 정렬만 바꾸면 칩은 defaultStateList 그대로이고 쿼리 sort만 바뀐다`() = runTest {
        val controller = controller()

        controller.requestChangeSortingType(SortingType.PRICE_ASCENDING)

        assertEquals(FilterButtonState.defaultStateList, controller.buttonStates.value)
        assertEquals(SortingType.PRICE_ASCENDING, controller.filterState.value.sortingType)
        assertEquals(Sort.PRICE_LOW, controller.appliedQuery.value.sort)
        assertEquals(homeBase.district, controller.appliedQuery.value.district)
    }

    @Test
    fun `정렬을 바꿔도 앞서 켠 인증 필터는 확정 쿼리에 남는다`() = runTest {
        val controller = controller()
        controller.changeVerifiedSelected()

        controller.requestChangeSortingType(SortingType.PRICE_DESCENDING)

        assertEquals(Sort.PRICE_HIGH, controller.appliedQuery.value.sort)
        assertEquals(VerificationStatus.VERIFIED, controller.appliedQuery.value.verificationStatus)
    }

    // --- refresh ---

    @Test
    fun `refresh는 바뀐 baseQuery로 확정 쿼리를 다시 만들고 필터는 유지한다`() = runTest {
        val base = FakeBase(homeBase)
        val controller = controller(base = base)
        controller.changeFinishedSelected()

        base.query = SearchQuery(keyword = "unknown", region = Region.BUSAN, district = "해운대구")
        controller.refresh()

        assertEquals(2, base.calls)
        assertEquals(Region.BUSAN, controller.appliedQuery.value.region)
        assertEquals("해운대구", controller.appliedQuery.value.district)
        assertEquals(SoldOutStatus.SOLD_OUT, controller.appliedQuery.value.soldOutStatus)
    }

    @Test
    fun `currentQuery는 refresh가 확정할 쿼리를 돌려주고 확정 쿼리는 바꾸지 않는다`() = runTest {
        val base = FakeBase(homeBase)
        val controller = controller(base = base)
        controller.changeVerifiedSelected()
        val applied = controller.appliedQuery.value

        base.query = SearchQuery(keyword = "강남")
        val current = controller.currentQuery()

        assertEquals(applied, controller.appliedQuery.value)
        assertEquals("강남", current.keyword)
        assertEquals(VerificationStatus.VERIFIED, current.verificationStatus)
        controller.refresh()
        assertEquals(current, controller.appliedQuery.value)
    }

    @Test
    fun `첫 동작으로 refresh하면 칩은 defaultStateList 그대로다`() = runTest {
        // 지역 변경은 칩을 다시 계산하지 않는다(현행). 다시 계산하면 가격 자리값이 기본 Range로 바뀌어 드러난다
        // (필터를 먼저 바꾼 뒤에는 같은 내용의 목록이 되어 MutableStateFlow가 참조를 유지하므로 구분이 안 된다)
        val base = FakeBase(homeBase)
        val controller = controller(base = base)

        base.query = SearchQuery(keyword = "unknown", region = Region.BUSAN, district = "해운대구")
        controller.refresh()

        assertEquals(FilterButtonState.defaultStateList, controller.buttonStates.value)
        assertEquals(Region.BUSAN, controller.appliedQuery.value.region)
    }

    @Test
    fun `필터를 바꾸지 않고 refresh하면 기본 필터가 base에 덮인다`() = runTest {
        // 검색 base: district는 SearchQuery 기본값 "unkwon"을 그대로 유지한다
        val searchBase = SearchQuery(keyword = "강남")
        val controller = controller(base = FakeBase(searchBase))

        controller.refresh()

        assertEquals(searchBase, controller.appliedQuery.value)
        assertEquals("unkwon", controller.appliedQuery.value.district)
    }

    // --- 임시 개수 ---

    @Test
    fun `건물 미리보기는 300ms 뒤 확정 쿼리에서 buildType만 바꿔 조회한다`() = runTest {
        val fetch = FakeFetch(defaultCount = 42L)
        val controller = controller(fetch = fetch)
        controller.changeVerifiedSelected()
        val applied = controller.appliedQuery.value

        controller.updateTempBuildingFilter(listOf(BuildingFilterType.VILLA))
        runCurrent()
        assertTrue(controller.isTempCountLoading.value)
        assertTrue(fetch.calls.isEmpty())

        advanceTimeBy(299)
        runCurrent()
        assertTrue(fetch.calls.isEmpty())

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(applied.copy(buildType = listOf(BuildType.VILLA))), fetch.calls)
        assertEquals(42L, controller.tempProductSize.value)
        assertFalse(controller.isTempCountLoading.value)
        // 미리보기는 확정 상태를 바꾸지 않는다
        assertEquals(applied, controller.appliedQuery.value)
    }

    @Test
    fun `경매·가격 미리보기는 각자 해당 필드만 바꾼다`() = runTest {
        val fetch = FakeFetch()
        val controller = controller(fetch = fetch)
        controller.changeFinishedSelected()
        val applied = controller.appliedQuery.value

        controller.updateTempAuctionFilter(listOf(AuctionStatusFilterType.FAILED1))
        advanceAll()
        controller.updateTempPriceRange(Price.Range(PriceFilterSpec.MIN_PRICE, PriceFilterSpec.MAX_PRICE))
        advanceAll()

        assertEquals(
            listOf(
                applied.copy(auctionFailCount = listOf(AuctionFailCount.SECOND_AUCTION)),
                applied.copy(minimumPrice = -1L, maximumPrice = -1L),
            ),
            fetch.calls,
        )
    }

    @Test
    fun `지연 안에 미리보기를 다시 하면 이전 잡은 취소되고 마지막 쿼리만 나간다`() = runTest {
        val fetch = FakeFetch()
        val controller = controller(fetch = fetch)

        controller.updateTempBuildingFilter(listOf(BuildingFilterType.VILLA))
        runCurrent()
        advanceTimeBy(100)
        controller.updateTempBuildingFilter(listOf(BuildingFilterType.HOUSE))
        advanceAll()

        assertEquals(listOf(SearchQuery(buildType = listOf(BuildType.HOUSE))), fetch.calls)
        assertFalse(controller.isTempCountLoading.value)
    }

    @Test
    fun `미리보기 조회가 실패하면 임시 개수는 그대로이고 loading만 꺼진다`() = runTest {
        val fetch = FakeFetch()
        val controller = controller(fetch = fetch)
        controller.onTotalCountLoaded(13L)
        fetch.responses += Result.failure(IllegalStateException("boom"))

        controller.updateTempPriceRange(Price.Above(50_000_000L))
        advanceAll()

        assertEquals(1, fetch.calls.size)
        assertEquals(13L, controller.tempProductSize.value)
        assertFalse(controller.isTempCountLoading.value)
    }

    @Test
    fun `tempCountDelayMillis를 바꾸면 그 시간만큼 기다린다`() = runTest {
        val fetch = FakeFetch()
        val controller = ProductFilterController(
            scope = backgroundScope,
            initialQuery = SearchQuery(),
            baseQuery = { homeBase },
            fetchCount = fetch::invoke,
            currentTotalCount = { 0L },
            tempCountDelayMillis = 50L,
        )

        controller.updateTempBuildingFilter(listOf(BuildingFilterType.VILLA))
        advanceTimeBy(49)
        runCurrent()
        assertTrue(fetch.calls.isEmpty())

        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, fetch.calls.size)
    }

    @Test
    fun `onTotalCountLoaded는 임시 개수에 바로 반영된다`() = runTest {
        val controller = controller()

        controller.onTotalCountLoaded(99L)

        assertEquals(99L, controller.tempProductSize.value)
    }

    @Test
    fun `fetchTempCountFromTotal은 launch 안에서 currentTotalCount를 읽는다`() = runTest {
        var total = 10L
        val controller = controller(currentTotalCount = { total })

        controller.fetchTempCountFromTotal()
        // 실행 전에 값이 바뀌면 바뀐 값이 들어간다 — 호출 시점이 아니라 launch 안에서 읽기 때문
        total = 20L
        assertEquals(0L, controller.tempProductSize.value)

        runCurrent()
        assertEquals(20L, controller.tempProductSize.value)
    }

    @Test
    fun `cancelTempCount는 진행 중인 조회를 버리고 스피너를 끄며 임시 개수는 그대로 둔다`() = runTest {
        val fetch = FakeFetch()
        val controller = controller(fetch = fetch)
        controller.onTotalCountLoaded(5L)
        controller.updateTempBuildingFilter(listOf(BuildingFilterType.VILLA))
        runCurrent()
        assertTrue(controller.isTempCountLoading.value)

        controller.cancelTempCount()
        assertFalse(controller.isTempCountLoading.value)

        advanceAll()
        assertEquals(5L, controller.tempProductSize.value)
        assertTrue(fetch.calls.isEmpty())
    }

    @Test
    fun `fetchTempCountFromTotal은 진행 중인 미리보기 조회를 버리고 총계로 맞춘다`() = runTest {
        val fetch = FakeFetch()
        val controller = controller(fetch = fetch, currentTotalCount = { 40L })
        controller.updateTempBuildingFilter(listOf(BuildingFilterType.VILLA))
        runCurrent()
        assertTrue(controller.isTempCountLoading.value)

        controller.fetchTempCountFromTotal()
        assertFalse(controller.isTempCountLoading.value)

        advanceAll()
        assertEquals(40L, controller.tempProductSize.value)
        assertTrue(fetch.calls.isEmpty())
    }
}

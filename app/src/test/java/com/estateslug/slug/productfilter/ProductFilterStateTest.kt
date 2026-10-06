package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.AuctionFailCount
import com.estateslug.slug.data.network.search.BuildType
import com.estateslug.slug.data.network.search.Region
import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.data.network.search.SoldOutStatus
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.data.network.search.VerificationStatus
import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.ToggleFilterType
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import com.estateslug.slug.home.component.FilterButtonState
import com.estateslug.slug.productfilter.PriceFilterSpec.MAX_PRICE
import com.estateslug.slug.productfilter.PriceFilterSpec.MIN_PRICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 칩 목록·쿼리 조립 순수 로직 — 기존 두 VM의 updateFilterState·buildQueryFromCurrentStates와 같은 결과인지 고정한다 */
class ProductFilterStateTest {

    private val hundredMillion = 100_000_000L

    // --- toButtonStates ---

    @Test
    fun `기본 상태의 칩은 자리값 APARTMENT·NEW와 전체 가격 범위로 모두 미선택이다`() {
        val expected = listOf(
            FilterButtonState(isFilterSelected = false, filterOption = ToggleFilterType.VERIFIED),
            FilterButtonState(isFilterSelected = false, filterOption = BuildingFilterType.APARTMENT),
            FilterButtonState(isFilterSelected = false, filterOption = AuctionStatusFilterType.NEW),
            FilterButtonState(isFilterSelected = false, filterOption = Price.Range(MIN_PRICE, MAX_PRICE)),
            FilterButtonState(isFilterSelected = false, filterOption = ToggleFilterType.FINISHED_PRODUCT),
        )

        assertEquals(expected, ProductFilterState().toButtonStates())
    }

    @Test
    fun `기본 상태의 칩은 가격 자리값만 defaultStateList와 다르다`() {
        // defaultStateList의 가격 자리값 Range(8.2억, 8.2억)은 초기값으로만 쓰인다(F02) — 한 번 바꾸면 이 목록이 된다
        val actual = ProductFilterState().toButtonStates()
        val default = FilterButtonState.defaultStateList

        assertEquals(default.size, actual.size)
        listOf(0, 1, 2, 4).forEach { assertEquals(default[it], actual[it]) }
        assertEquals(Price.Range(MIN_PRICE, MAX_PRICE), actual[3].filterOption)
    }

    @Test
    fun `인증·낙찰 토글은 각자 0번·4번 칩에만 반영된다`() {
        val chips = ProductFilterState().toggleVerified().toggleFinished().toButtonStates()

        assertEquals(listOf(true, false, false, false, true), chips.map { it.isFilterSelected })
    }

    @Test
    fun `건물 유형을 고르면 1번 칩이 선택되고 고른 목록을 그대로 담는다`() {
        val chips = ProductFilterState()
            .withBuildingTypes(listOf(BuildingFilterType.HOUSE, BuildingFilterType.APARTMENT))
            .toButtonStates()

        assertEquals(
            FilterButtonState(
                isFilterSelected = true,
                filterOptions = listOf(BuildingFilterType.APARTMENT, BuildingFilterType.HOUSE),
            ),
            chips[1],
        )
    }

    @Test
    fun `경매 상태를 고르면 2번 칩이 선택되고 고른 목록을 그대로 담는다`() {
        val chips = ProductFilterState()
            .withAuctionStatuses(listOf(AuctionStatusFilterType.FAILED2, AuctionStatusFilterType.NEW))
            .toButtonStates()

        assertEquals(
            FilterButtonState(
                isFilterSelected = true,
                filterOptions = listOf(AuctionStatusFilterType.NEW, AuctionStatusFilterType.FAILED2),
            ),
            chips[2],
        )
    }

    @Test
    fun `가격 칩은 고른 Price를 담고 선택 여부는 isPriceChipSelected를 따른다`() {
        val inner = Price.Range(10_000_000L, hundredMillion)
        assertEquals(
            FilterButtonState(isFilterSelected = true, filterOption = inner),
            ProductFilterState().withPrice(inner).toButtonStates()[3],
        )

        // 한쪽만 경계인 Range는 && 판정이라 미선택(현행)
        val oneSided = Price.Range(MIN_PRICE, hundredMillion)
        assertEquals(
            FilterButtonState(isFilterSelected = false, filterOption = oneSided),
            ProductFilterState().withPrice(oneSided).toButtonStates()[3],
        )

        assertTrue(ProductFilterState().withPrice(Price.Above(50_000_000L)).toButtonStates()[3].isFilterSelected)
        assertTrue(ProductFilterState().withPrice(Price.Below(hundredMillion)).toButtonStates()[3].isFilterSelected)
    }

    @Test
    fun `정렬은 칩 목록에 영향을 주지 않는다`() {
        assertEquals(
            ProductFilterState().toButtonStates(),
            ProductFilterState().withSortingType(SortingType.PRICE_ASCENDING).toButtonStates(),
        )
    }

    // --- with* / toggle ---

    @Test
    fun `withBuildingTypes·withAuctionStatuses는 고른 순서와 무관하게 enum 선언 순서로 정렬한다`() {
        val state = ProductFilterState()
            .withBuildingTypes(
                listOf(BuildingFilterType.HOUSE, BuildingFilterType.VILLA, BuildingFilterType.APARTMENT)
            )
            .withAuctionStatuses(
                listOf(AuctionStatusFilterType.FAILED_ABOVE3, AuctionStatusFilterType.FAILED1)
            )

        assertEquals(
            listOf(BuildingFilterType.APARTMENT, BuildingFilterType.VILLA, BuildingFilterType.HOUSE),
            state.buildingTypes,
        )
        assertEquals(
            listOf(AuctionStatusFilterType.FAILED1, AuctionStatusFilterType.FAILED_ABOVE3),
            state.auctionStatuses,
        )
    }

    @Test
    fun `withBuildingTypes는 중복을 한 번만 남기고, 빈 목록이면 비운다`() {
        val state = ProductFilterState()
            .withBuildingTypes(listOf(BuildingFilterType.VILLA, BuildingFilterType.VILLA))
        assertEquals(listOf(BuildingFilterType.VILLA), state.buildingTypes)
        assertEquals(emptyList<BuildingFilterType>(), state.withBuildingTypes(emptyList()).buildingTypes)
    }

    @Test
    fun `토글을 두 번 하면 원상태다`() {
        val state = ProductFilterState()
        assertEquals(state, state.toggleVerified().toggleVerified())
        assertEquals(state, state.toggleFinished().toggleFinished())
        assertTrue(state.toggleVerified().isVerifiedSelected)
        assertFalse(state.toggleVerified().isFinishedSelected)
    }

    // --- applyTo ---

    @Test
    fun `기본 상태를 기본 쿼리에 적용하면 기본 쿼리 그대로다`() {
        assertEquals(SearchQuery(), ProductFilterState().applyTo(SearchQuery()))
    }

    @Test
    fun `applyTo는 필터·정렬 필드를 서버 값으로 채운다`() {
        val query = ProductFilterState()
            .toggleVerified()
            .toggleFinished()
            .withBuildingTypes(listOf(BuildingFilterType.HOUSE, BuildingFilterType.COMMERCIAL_HOUSE))
            .withAuctionStatuses(listOf(AuctionStatusFilterType.FAILED2, AuctionStatusFilterType.NEW))
            .withPrice(Price.Range(10_000_000L, hundredMillion))
            .withSortingType(SortingType.PRICE_ASCENDING)
            .applyTo(SearchQuery())

        assertEquals(
            SearchQuery(
                buildType = listOf(BuildType.COMMERCIAL, BuildType.HOUSE),
                auctionFailCount = listOf(AuctionFailCount.FIRST_AUCTION, AuctionFailCount.THIRD_AUCTION),
                verificationStatus = VerificationStatus.VERIFIED,
                minimumPrice = 10_000_000L,
                maximumPrice = hundredMillion,
                soldOutStatus = SoldOutStatus.SOLD_OUT,
                sort = Sort.PRICE_LOW,
            ),
            query,
        )
    }

    @Test
    fun `applyTo의 가격은 toQueryBounds 규칙을 따른다`() {
        val base = SearchQuery()
        val above = ProductFilterState().withPrice(Price.Above(50_000_000L)).applyTo(base)
        assertEquals(50_000_000L, above.minimumPrice)
        assertEquals(-1L, above.maximumPrice)

        val below = ProductFilterState().withPrice(Price.Below(hundredMillion)).applyTo(base)
        assertEquals(-1L, below.minimumPrice)
        assertEquals(hundredMillion, below.maximumPrice)

        val whole = ProductFilterState().withPrice(Price.Range(MIN_PRICE, MAX_PRICE)).applyTo(base)
        assertEquals(-1L, whole.minimumPrice)
        assertEquals(-1L, whole.maximumPrice)
    }

    @Test
    fun `홈 base에 적용하면 keyword·region·district를 그대로 둔다`() {
        val homeBase = SearchQuery(keyword = "unknown", region = Region.SEOUL, district = "GANGNAM")

        val query = ProductFilterState().toggleVerified().applyTo(homeBase)

        assertEquals("unknown", query.keyword)
        assertEquals(Region.SEOUL, query.region)
        assertEquals("GANGNAM", query.district)
        assertEquals(VerificationStatus.VERIFIED, query.verificationStatus)
    }

    @Test
    fun `검색 base에 적용하면 키워드와 district 센티널 unkwon을 그대로 둔다`() {
        val searchBase = SearchQuery(keyword = "강남")

        val query = ProductFilterState().toggleFinished().applyTo(searchBase)

        assertEquals("강남", query.keyword)
        assertEquals(Region.ALL, query.region)
        assertEquals("unkwon", query.district)
        assertEquals(SoldOutStatus.SOLD_OUT, query.soldOutStatus)
    }

    @Test
    fun `applyTo는 base의 필터 필드를 상태 값으로 덮어쓴다`() {
        val dirtyBase = SearchQuery(
            buildType = listOf(BuildType.VILLA),
            verificationStatus = VerificationStatus.VERIFIED,
            minimumPrice = 1L,
            maximumPrice = 2L,
            sort = Sort.PRICE_HIGH,
        )

        assertEquals(SearchQuery(), ProductFilterState().applyTo(dirtyBase))
    }

    // --- withTemp* ---

    @Test
    fun `withTempBuildingTypes는 buildType만 바꾸고 나머지는 확정 쿼리 그대로다`() {
        val applied = SearchQuery(
            keyword = "unknown",
            region = Region.SEOUL,
            district = "GANGNAM",
            verificationStatus = VerificationStatus.VERIFIED,
        )

        assertEquals(
            applied.copy(buildType = listOf(BuildType.VILLA)),
            applied.withTempBuildingTypes(listOf(BuildingFilterType.VILLA)),
        )
        assertEquals(
            applied.copy(buildType = listOf(BuildType.ALL)),
            applied.withTempBuildingTypes(emptyList()),
        )
    }

    @Test
    fun `withTempBuildingTypes·withTempAuctionStatuses는 임시 목록을 정렬하지 않는다(현행)`() {
        val applied = SearchQuery()

        assertEquals(
            listOf(BuildType.HOUSE, BuildType.APARTMENT),
            applied.withTempBuildingTypes(listOf(BuildingFilterType.HOUSE, BuildingFilterType.APARTMENT)).buildType,
        )
        assertEquals(
            listOf(AuctionFailCount.THIRD_AUCTION, AuctionFailCount.FIRST_AUCTION),
            applied.withTempAuctionStatuses(
                listOf(AuctionStatusFilterType.FAILED2, AuctionStatusFilterType.NEW)
            ).auctionFailCount,
        )
    }

    @Test
    fun `withTempAuctionStatuses는 auctionFailCount만 바꾼다`() {
        val applied = SearchQuery(keyword = "강남", sort = Sort.PRICE_LOW)

        assertEquals(
            applied.copy(auctionFailCount = listOf(AuctionFailCount.MULTIPLE_AUCTION)),
            applied.withTempAuctionStatuses(listOf(AuctionStatusFilterType.FAILED_ABOVE3)),
        )
    }

    @Test
    fun `withTempPrice는 가격 두 필드만 toQueryBounds 규칙으로 바꾼다`() {
        val applied = SearchQuery(keyword = "강남", minimumPrice = 1L, maximumPrice = 2L)

        assertEquals(
            applied.copy(minimumPrice = -1L, maximumPrice = -1L),
            applied.withTempPrice(Price.Range(MIN_PRICE, MAX_PRICE)),
        )
        assertEquals(
            applied.copy(minimumPrice = 50_000_000L, maximumPrice = -1L),
            applied.withTempPrice(Price.Above(50_000_000L)),
        )
        assertEquals(
            applied.copy(minimumPrice = -1L, maximumPrice = hundredMillion),
            applied.withTempPrice(Price.Below(hundredMillion)),
        )
    }
}

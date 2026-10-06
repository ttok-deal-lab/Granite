package com.estateslug.slug.home

import com.estateslug.slug.data.network.search.AuctionFailCount
import com.estateslug.slug.data.network.search.BuildType
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.AuctionStatusFilterType.Companion.toAuctionFailCount
import com.estateslug.slug.productfilter.BuildingFilterType
import com.estateslug.slug.productfilter.BuildingFilterType.Companion.toBuildType
import com.estateslug.slug.productfilter.SortingType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 필터 선택값 → 서버 쿼리 enum 매핑 특성화(현행 고정).
 * 필터 공통화 리팩터 동안 이 파일은 바꾸지 않는다(타입 이동에 따른 import 줄만 예외).
 */
class FilterOptionMappingTest {

    @Test
    fun `toBuildType은 건물 유형을 하나씩 서버 값으로 바꾼다`() {
        val expected = mapOf(
            BuildingFilterType.APARTMENT to BuildType.APARTMENT,
            BuildingFilterType.VILLA to BuildType.VILLA,
            BuildingFilterType.OFFICETEL to BuildType.OFFICETEL,
            BuildingFilterType.COMMERCIAL_HOUSE to BuildType.COMMERCIAL,
            BuildingFilterType.HOUSE to BuildType.HOUSE,
        )
        assertEquals(BuildingFilterType.entries.toSet(), expected.keys)
        expected.forEach { (type, buildType) ->
            assertEquals("$type", listOf(buildType), listOf(type).toBuildType())
        }
    }

    @Test
    fun `toBuildType은 빈 목록이면 ALL 하나다`() {
        assertEquals(listOf(BuildType.ALL), emptyList<BuildingFilterType>().toBuildType())
    }

    @Test
    fun `toBuildType은 입력 순서를 그대로 둔다 - 선언 순서 정렬은 ViewModel 몫`() {
        assertEquals(
            listOf(BuildType.HOUSE, BuildType.APARTMENT),
            listOf(BuildingFilterType.HOUSE, BuildingFilterType.APARTMENT).toBuildType(),
        )
    }

    @Test
    fun `toAuctionFailCount는 경매 상태 4종을 회차로 바꾼다`() {
        val expected = mapOf(
            AuctionStatusFilterType.NEW to AuctionFailCount.FIRST_AUCTION,
            AuctionStatusFilterType.FAILED1 to AuctionFailCount.SECOND_AUCTION,
            AuctionStatusFilterType.FAILED2 to AuctionFailCount.THIRD_AUCTION,
            AuctionStatusFilterType.FAILED_ABOVE3 to AuctionFailCount.MULTIPLE_AUCTION,
        )
        assertEquals(AuctionStatusFilterType.entries.toSet(), expected.keys)
        expected.forEach { (type, failCount) ->
            assertEquals("$type", listOf(failCount), listOf(type).toAuctionFailCount())
        }
    }

    @Test
    fun `toAuctionFailCount는 빈 목록이면 ALL 하나다`() {
        assertEquals(listOf(AuctionFailCount.ALL), emptyList<AuctionStatusFilterType>().toAuctionFailCount())
    }

    @Test
    fun `SortingType toSort는 정렬 6종을 서버 값으로 바꾼다`() {
        val expected = mapOf(
            SortingType.NEWEST to Sort.LATEST_REGISTERED,
            SortingType.MOST_FAVORITE to Sort.MOST_INTERESTED,
            SortingType.LEAST_DAY_LEFT to Sort.DEADLINE_SOON,
            SortingType.LEAST_FAILED to Sort.LEAST_FAILED,
            SortingType.PRICE_DESCENDING to Sort.PRICE_HIGH,
            SortingType.PRICE_ASCENDING to Sort.PRICE_LOW,
        )
        assertEquals(SortingType.entries.toSet(), expected.keys)
        expected.forEach { (type, sort) -> assertEquals("$type", sort, type.toSort()) }
    }
}

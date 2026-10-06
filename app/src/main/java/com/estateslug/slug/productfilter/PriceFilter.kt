package com.estateslug.slug.productfilter

import com.estateslug.slug.home.Price

/** 홈·검색 공통 가격 필터 범위. 값이 바뀌지 않으므로 StateFlow가 아니라 상수 */
object PriceFilterSpec {
    const val MIN_PRICE: Long = 0L
    const val MAX_PRICE: Long = 200_000_000L

    /** 서버 쿼리의 '제한 없음' */
    const val NO_LIMIT: Long = -1L

    /** SlugRangeSlider 칸 수 — 현행 39 그대로 */
    const val SLIDER_SEGMENTS: Int = 39
}

/** 쿼리용 (minimumPrice, maximumPrice). 전체 범위 Range면 (-1, -1) — 기존 VM 4벌과 같다 */
fun Price.toQueryBounds(
    min: Long = PriceFilterSpec.MIN_PRICE,
    max: Long = PriceFilterSpec.MAX_PRICE,
): Pair<Long, Long> = when (this) {
    is Price.Range ->
        if (start == min && end == max) PriceFilterSpec.NO_LIMIT to PriceFilterSpec.NO_LIMIT
        else start to end

    is Price.Above -> value to PriceFilterSpec.NO_LIMIT
    is Price.Below -> PriceFilterSpec.NO_LIMIT to value
}

/**
 * 가격 칩 선택 판정 — 현행 `start != min && end != max`(&&) 그대로. Above·Below는 항상 true.
 * 한쪽만 경계인 Range는 [priceFromSliderValues]가 Above/Below로 바꿔 주기 때문에만 맞다(F03·F25). 두 함수는 함께 고칠 것.
 */
fun Price.isPriceChipSelected(
    min: Long = PriceFilterSpec.MIN_PRICE,
    max: Long = PriceFilterSpec.MAX_PRICE,
): Boolean = if (this is Price.Range) start != min && end != max else true

/** 시트 '전체' 문구 판정(PriceRangeFilter 106-116행과 같은 조건) */
fun Price.isWholeRange(
    min: Long = PriceFilterSpec.MIN_PRICE,
    max: Long = PriceFilterSpec.MAX_PRICE,
): Boolean = this is Price.Range && start == min && end == max

/** 슬라이더 값 쌍 → Price. 한쪽 끝만 경계면 Below/Above (시트 2벌·Preview 1벌 대체) */
fun priceFromSliderValues(
    values: Pair<Long, Long>,
    min: Long = PriceFilterSpec.MIN_PRICE,
    max: Long = PriceFilterSpec.MAX_PRICE,
): Price = when {
    values.first == min && values.second != max -> Price.Below(values.second)
    values.second == max && values.first != min -> Price.Above(values.first)
    else -> Price.Range(values.first, values.second)
}

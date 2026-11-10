package com.estateslug.slug.productfilter

import kotlin.math.roundToInt

/** 홈·검색 공통 가격 필터 범위. 값이 바뀌지 않으므로 StateFlow가 아니라 상수 */
object PriceFilterSpec {
    const val MIN_PRICE: Long = 0L
    const val MAX_PRICE: Long = 200_000_000L

    /** 서버 쿼리의 '제한 없음' */
    const val NO_LIMIT: Long = -1L

    /** SlugRangeSlider에 넘기는 segments 값. 슬라이더는 양 끝을 포함해 [SLIDER_STEPS] + 1곳에 멈춘다 */
    const val SLIDER_SEGMENTS: Int = 39

    /** 슬라이더 구간 수(멈춤 지점 사이 간격의 개수) */
    const val SLIDER_STEPS: Int = SLIDER_SEGMENTS + 1

    /** 슬라이더 한 칸의 금액 — 500만원 */
    const val STEP: Long = (MAX_PRICE - MIN_PRICE) / SLIDER_STEPS
}

/**
 * 슬라이더 비율(0f..1f) → 금액. 비율을 가장 가까운 칸 번호로 바꾼 뒤 정수로 계산한다.
 * 비율에 범위를 바로 곱하면((ratio * 범위).toLong()) float32 정밀도 때문에 금액이 칸의 배수에서 몇 원씩 어긋난다.
 */
fun sliderRatioToPrice(
    ratio: Float,
    min: Long = PriceFilterSpec.MIN_PRICE,
    max: Long = PriceFilterSpec.MAX_PRICE,
    steps: Int = PriceFilterSpec.SLIDER_STEPS,
): Long {
    // NaN은 roundToInt가 예외를 던지므로 맨 앞 칸으로 본다
    val index = if (ratio.isNaN()) 0 else (ratio * steps).roundToInt().coerceIn(0, steps)
    return min + (max - min) * index / steps
}

/** 금액 → 슬라이더 비율(0f..1f). [sliderRatioToPrice]의 역변환 */
fun priceToSliderRatio(
    price: Long,
    min: Long = PriceFilterSpec.MIN_PRICE,
    max: Long = PriceFilterSpec.MAX_PRICE,
): Float =
    if (max <= min) 0f
    else ((price - min).toDouble() / (max - min)).toFloat().coerceIn(0f, 1f)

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

/** 시트 '전체' 문구 판정 — 시작이 min이고 끝이 max인 Range일 때만 true(Above·Below는 false) */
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

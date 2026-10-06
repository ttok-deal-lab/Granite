package com.estateslug.slug.productfilter

import com.estateslug.slug.home.Price
import com.estateslug.slug.productfilter.PriceFilterSpec.MAX_PRICE
import com.estateslug.slug.productfilter.PriceFilterSpec.MIN_PRICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 가격 필터 순수 함수 — 기존 VM·시트에 흩어져 있던 분기와 같은 결과인지 고정한다 */
class PriceFilterTest {

    private val tenMillion = 10_000_000L
    private val hundredMillion = 100_000_000L

    @Test
    fun `상수는 현행 값 그대로다`() {
        assertEquals(0L, MIN_PRICE)
        assertEquals(200_000_000L, MAX_PRICE)
        assertEquals(-1L, PriceFilterSpec.NO_LIMIT)
        assertEquals(39, PriceFilterSpec.SLIDER_SEGMENTS)
    }

    // --- toQueryBounds ---

    @Test
    fun `toQueryBounds - 전체 범위 Range는 양쪽 제한 없음`() {
        assertEquals(-1L to -1L, Price.Range(MIN_PRICE, MAX_PRICE).toQueryBounds())
    }

    @Test
    fun `toQueryBounds - 그 밖의 Range는 값 그대로`() {
        assertEquals(tenMillion to hundredMillion, Price.Range(tenMillion, hundredMillion).toQueryBounds())
        // 한쪽만 경계여도 Range면 값 그대로 실린다
        assertEquals(0L to hundredMillion, Price.Range(MIN_PRICE, hundredMillion).toQueryBounds())
        assertEquals(tenMillion to MAX_PRICE, Price.Range(tenMillion, MAX_PRICE).toQueryBounds())
    }

    @Test
    fun `toQueryBounds - Above는 최소만, Below는 최대만`() {
        assertEquals(50_000_000L to -1L, Price.Above(50_000_000L).toQueryBounds())
        assertEquals(-1L to hundredMillion, Price.Below(hundredMillion).toQueryBounds())
    }

    @Test
    fun `toQueryBounds - 범위를 넘기면 그 범위 기준으로 전체를 판정한다`() {
        assertEquals(-1L to -1L, Price.Range(5L, 50L).toQueryBounds(min = 5L, max = 50L))
        assertEquals(MIN_PRICE to MAX_PRICE, Price.Range(MIN_PRICE, MAX_PRICE).toQueryBounds(min = 5L, max = 50L))
    }

    // --- isPriceChipSelected ---

    @Test
    fun `isPriceChipSelected - 전체 범위 Range는 미선택`() {
        assertFalse(Price.Range(MIN_PRICE, MAX_PRICE).isPriceChipSelected())
    }

    @Test
    fun `isPriceChipSelected - 한쪽만 경계인 Range는 미선택(&& 현행)`() {
        assertFalse(Price.Range(MIN_PRICE, hundredMillion).isPriceChipSelected())
        assertFalse(Price.Range(tenMillion, MAX_PRICE).isPriceChipSelected())
    }

    @Test
    fun `isPriceChipSelected - 내부 Range는 선택`() {
        assertTrue(Price.Range(tenMillion, hundredMillion).isPriceChipSelected())
    }

    @Test
    fun `isPriceChipSelected - Above·Below는 항상 선택`() {
        assertTrue(Price.Above(50_000_000L).isPriceChipSelected())
        assertTrue(Price.Below(hundredMillion).isPriceChipSelected())
        assertTrue(Price.Above(MAX_PRICE).isPriceChipSelected())
        assertTrue(Price.Below(MIN_PRICE).isPriceChipSelected())
    }

    // --- isWholeRange ---

    @Test
    fun `isWholeRange - 양 끝이 모두 경계인 Range만 전체`() {
        assertTrue(Price.Range(MIN_PRICE, MAX_PRICE).isWholeRange())
        assertFalse(Price.Range(MIN_PRICE, hundredMillion).isWholeRange())
        assertFalse(Price.Range(tenMillion, MAX_PRICE).isWholeRange())
        assertFalse(Price.Range(tenMillion, hundredMillion).isWholeRange())
        assertFalse(Price.Above(MIN_PRICE).isWholeRange())
        assertFalse(Price.Below(MAX_PRICE).isWholeRange())
    }

    @Test
    fun `isWholeRange - 넘긴 범위 기준으로 판정한다`() {
        val previewMax = 2_000_000_000L
        assertTrue(Price.Range(MIN_PRICE, previewMax).isWholeRange(max = previewMax))
        assertFalse(Price.Range(MIN_PRICE, MAX_PRICE).isWholeRange(max = previewMax))
    }

    // --- priceFromSliderValues ---

    @Test
    fun `priceFromSliderValues - 양 끝이면 전체 Range`() {
        assertEquals(Price.Range(MIN_PRICE, MAX_PRICE), priceFromSliderValues(MIN_PRICE to MAX_PRICE))
    }

    @Test
    fun `priceFromSliderValues - 왼쪽만 최소면 Below`() {
        assertEquals(Price.Below(hundredMillion), priceFromSliderValues(MIN_PRICE to hundredMillion))
    }

    @Test
    fun `priceFromSliderValues - 오른쪽만 최대면 Above`() {
        assertEquals(Price.Above(tenMillion), priceFromSliderValues(tenMillion to MAX_PRICE))
    }

    @Test
    fun `priceFromSliderValues - 양쪽 모두 안쪽이면 Range`() {
        assertEquals(Price.Range(tenMillion, hundredMillion), priceFromSliderValues(tenMillion to hundredMillion))
    }

    @Test
    fun `priceFromSliderValues - 퇴화 범위도 현행대로 만든다(F25)`() {
        // (0,0)은 Below(0) — '0원이하'
        assertEquals(Price.Below(MIN_PRICE), priceFromSliderValues(MIN_PRICE to MIN_PRICE))
        // (v,v)는 Range(v,v)
        assertEquals(Price.Range(hundredMillion, hundredMillion), priceFromSliderValues(hundredMillion to hundredMillion))
        // (max,max)는 Above(max)
        assertEquals(Price.Above(MAX_PRICE), priceFromSliderValues(MAX_PRICE to MAX_PRICE))
    }

    @Test
    fun `priceFromSliderValues - 넘긴 범위 기준으로 분류한다`() {
        val previewMax = 2_000_000_000L
        assertEquals(Price.Range(MIN_PRICE, previewMax), priceFromSliderValues(MIN_PRICE to previewMax, max = previewMax))
        assertEquals(Price.Below(MAX_PRICE), priceFromSliderValues(MIN_PRICE to MAX_PRICE, max = previewMax))
    }

    @Test
    fun `슬라이더 분류 결과는 칩 판정과 맞물린다 - 한쪽 경계는 Above·Below라 선택`() {
        assertTrue(priceFromSliderValues(MIN_PRICE to hundredMillion).isPriceChipSelected())
        assertTrue(priceFromSliderValues(tenMillion to MAX_PRICE).isPriceChipSelected())
        assertFalse(priceFromSliderValues(MIN_PRICE to MAX_PRICE).isPriceChipSelected())
    }
}

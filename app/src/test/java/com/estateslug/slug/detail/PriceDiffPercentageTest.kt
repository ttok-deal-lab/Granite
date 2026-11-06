package com.estateslug.slug.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 상세 "감정가대비" 비율 — 감정가 0(서버 누락 시 Gson 기본값)에서 0.0.6이 크래시했던 계산.
 */
class PriceDiffPercentageTest {

    @Test
    fun `감정가가 있으면 차이 비율을 소수 둘째 자리까지 버림으로 낸다`() {
        assertEquals(30.0, priceDiffPercentage(priceDiff = 30_000_000L, appraisalPrice = 100_000_000L)!!, 0.0)
        assertEquals(33.33, priceDiffPercentage(priceDiff = 1_000L, appraisalPrice = 3_000L)!!, 0.0)
        assertEquals(-20.0, priceDiffPercentage(priceDiff = -20_000_000L, appraisalPrice = 100_000_000L)!!, 0.0)
    }

    @Test
    fun `가격 차이가 0이면 0퍼센트`() {
        assertEquals(0.0, priceDiffPercentage(priceDiff = 0L, appraisalPrice = 140_000_000L)!!, 0.0)
    }

    @Test
    fun `감정가가 0이나 음수면 예외 없이 null`() {
        assertNull(priceDiffPercentage(priceDiff = -140_000_000L, appraisalPrice = 0L))
        assertNull(priceDiffPercentage(priceDiff = 0L, appraisalPrice = 0L))
        assertNull(priceDiffPercentage(priceDiff = 5L, appraisalPrice = -1L))
    }
}

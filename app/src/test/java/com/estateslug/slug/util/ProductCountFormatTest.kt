package com.estateslug.slug.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** 매물 수 표기 — 목록 상단 '상품 N'과 홈·검색 필터 시트 버튼('N개 매물보기')이 함께 쓴다 */
class ProductCountFormatTest {

    @Test
    fun `천 단위마다 쉼표를 넣는다`() {
        assertEquals("0", formatProductCount(0L))
        assertEquals("999", formatProductCount(999L))
        assertEquals("1,234", formatProductCount(1_234L))
        assertEquals("9,999", formatProductCount(9_999L))
    }

    @Test
    fun `상한 9,999를 넘으면 9,999+로 표기한다`() {
        assertEquals("9,999+", formatProductCount(10_000L))
        assertEquals("9,999+", formatProductCount(123_456L))
    }
}

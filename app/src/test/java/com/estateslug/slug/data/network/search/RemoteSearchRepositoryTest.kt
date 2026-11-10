package com.estateslug.slug.data.network.search

import com.estateslug.slug.testutil.RecordingSearchService
import com.estateslug.slug.testutil.createRemoteSearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** getProductListByCursor의 결과 포장 — 실패는 Result로 돌려주되 취소는 그대로 던진다 */
class RemoteSearchRepositoryTest {

    private val service = RecordingSearchService()
    private val repository = createRemoteSearchRepository(service)

    @Test
    fun `성공하면 총계를 담은 Result를 돌려준다`() = runTest {
        service.enqueueHit(42)

        val result = repository.getProductListByCursor("", SearchQuery())

        assertEquals(42L, result.getOrThrow().totalCount)
    }

    @Test
    fun `네트워크 오류는 던지지 않고 실패 Result로 돌려준다`() = runTest {
        val error = IOException("가짜 네트워크 오류")
        service.enqueueFailure(error)

        val result = repository.getProductListByCursor("", SearchQuery())

        assertTrue(result.isFailure)
        assertSame(error, result.exceptionOrNull())
    }

    @Test
    fun `취소는 실패 Result로 삼키지 않고 그대로 던진다`() = runTest {
        val cancellation = CancellationException("취소")
        service.enqueueFailure(cancellation)

        try {
            repository.getProductListByCursor("", SearchQuery())
            fail("CancellationException이 던져져야 한다")
        } catch (e: CancellationException) {
            assertSame(cancellation, e)
        }
    }
}

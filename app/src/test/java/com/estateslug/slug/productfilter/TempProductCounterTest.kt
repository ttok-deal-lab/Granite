package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.data.network.search.VerificationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 임시 개수 — 기존 두 VM의 fetchTempCount·fetchTempCountFromTotal·clearTempQuery와 같은 순서·타이밍인지 고정한다.
 * 카운터는 runTest의 backgroundScope에서 돌린다(테스트 끝에 남은 잡은 자동 취소).
 * advanceUntilIdle은 backgroundScope의 지연 작업을 기다리지 않으므로 [advanceAll]로 시간을 넉넉히 넘긴다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TempProductCounterTest {

    private val queryA = SearchQuery(keyword = "a")
    private val queryB = SearchQuery(keyword = "b")
    private val queryC = SearchQuery(verificationStatus = VerificationStatus.VERIFIED)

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

    private fun TestScope.counter(fetch: FakeFetch, scope: CoroutineScope = backgroundScope) =
        TempProductCounter(scope = scope, fetchTotalCount = fetch::invoke)

    @Test
    fun `생성자는 코루틴을 시작하지 않고 초기값은 0·false다`() = runTest {
        val fetch = FakeFetch()
        val counter = counter(fetch)

        advanceAll()

        assertTrue(fetch.calls.isEmpty())
        assertEquals(0L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `request는 바로 loading을 켜고 300ms 지연 뒤에야 조회한다`() = runTest {
        val fetch = FakeFetch(defaultCount = 42L)
        val counter = counter(fetch)

        counter.request(queryA)
        runCurrent()
        assertTrue(counter.isLoading.value)
        assertTrue(fetch.calls.isEmpty())

        advanceTimeBy(299)
        runCurrent()
        assertTrue(fetch.calls.isEmpty())
        assertEquals(0L, counter.count.value)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(queryA), fetch.calls)
        assertEquals(42L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `지연 안에 연속 request하면 마지막 쿼리 하나만 나간다`() = runTest {
        val fetch = FakeFetch()
        val counter = counter(fetch)

        counter.request(queryA)
        runCurrent()
        advanceTimeBy(100)
        counter.request(queryB)
        runCurrent()
        advanceTimeBy(100)
        counter.request(queryC)
        advanceAll()

        assertEquals(listOf(queryC), fetch.calls)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `조회가 실패하면 count는 그대로이고 loading만 꺼진다`() = runTest {
        val fetch = FakeFetch()
        val counter = counter(fetch)
        counter.setCount(13L)
        fetch.responses += Result.failure(IllegalStateException("boom"))

        counter.request(queryA)
        advanceAll()

        assertEquals(listOf(queryA), fetch.calls)
        assertEquals(13L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `delayMillis를 바꾸면 그 시간만큼 기다린다`() = runTest {
        val fetch = FakeFetch()
        val counter = TempProductCounter(
            scope = backgroundScope,
            fetchTotalCount = fetch::invoke,
            delayMillis = 50L,
        )

        counter.request(queryA)
        advanceTimeBy(49)
        runCurrent()
        assertTrue(fetch.calls.isEmpty())

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(queryA), fetch.calls)
    }

    @Test
    fun `setCount는 즉시 반영된다`() = runTest {
        val counter = counter(FakeFetch())

        counter.setCount(99L)

        assertEquals(99L, counter.count.value)
    }

    @Test
    fun `postCount는 launch 안에서 provider를 읽는다`() = runTest {
        val counter = counter(FakeFetch())
        var total = 10L

        counter.postCount { total }
        // 실행 전에 값이 바뀌면 바뀐 값이 들어간다 — 호출 시점이 아니라 launch 안에서 읽기 때문
        total = 20L
        assertEquals(0L, counter.count.value)

        runCurrent()
        assertEquals(20L, counter.count.value)
    }

    @Test
    fun `clear는 잡을 취소하고 loading을 바로 끄며 count는 launch 안에서 0으로 만든다`() = runTest {
        val fetch = FakeFetch()
        val counter = counter(fetch)
        counter.setCount(5L)
        counter.request(queryA)
        runCurrent()
        assertTrue(counter.isLoading.value)

        counter.clear()
        assertFalse(counter.isLoading.value)
        assertEquals(5L, counter.count.value)

        advanceAll()
        assertEquals(0L, counter.count.value)
        assertTrue(fetch.calls.isEmpty())
    }
}

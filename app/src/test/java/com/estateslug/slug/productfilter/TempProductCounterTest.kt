package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.data.network.search.VerificationStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 임시 개수 — 조회 순서·타이밍과, 버려진 조회가 개수·스피너를 건드리지 않는지를 고정한다.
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

    /**
     * 응답을 테스트가 직접 풀어 주는 가짜 개수 조회. 취소돼도 응답이 올 때까지 기다렸다가 돌려준다 —
     * 취소 예외를 삼키고 늦게 결과를 돌려주는 저장소(runCatching)를 흉내 낸다
     */
    private class GatedFetch {
        val calls = mutableListOf<SearchQuery>()
        private val gates = mutableMapOf<SearchQuery, CompletableDeferred<Result<Long>>>()

        private fun gate(query: SearchQuery) = gates.getOrPut(query) { CompletableDeferred() }

        suspend fun invoke(query: SearchQuery): Result<Long> {
            calls += query
            return withContext(NonCancellable) { gate(query).await() }
        }

        fun respond(query: SearchQuery, result: Result<Long>) {
            gate(query).complete(result)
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
    fun `임시 선택을 바꾼 뒤에는 setCount를 무시하고, 시트를 닫으면 다시 반영한다`() = runTest {
        val fetch = FakeFetch(defaultCount = 7L)
        val counter = counter(fetch)

        counter.request(queryA)
        advanceAll()
        assertEquals(7L, counter.count.value)

        // 필터 확정 뒤 목록 재조회의 총계가 늦게 와도 시트의 임시 개수를 덮어쓰지 않는다
        counter.setCount(42L)
        assertEquals(7L, counter.count.value)

        counter.cancel()
        counter.setCount(42L)
        assertEquals(42L, counter.count.value)
    }

    @Test
    fun `시트를 새로 열면(postCount) 임시 선택 표시가 꺼져 setCount가 다시 반영된다`() = runTest {
        val counter = counter(FakeFetch(defaultCount = 7L))

        counter.request(queryA)
        advanceAll()
        counter.postCount { 30L }
        runCurrent()
        assertEquals(30L, counter.count.value)

        counter.setCount(42L)
        assertEquals(42L, counter.count.value)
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
    fun `cancel은 지연 중인 조회를 버리고 loading을 바로 끄며 count는 그대로 둔다`() = runTest {
        val fetch = FakeFetch()
        val counter = counter(fetch)
        counter.setCount(5L)
        counter.request(queryA)
        runCurrent()
        assertTrue(counter.isLoading.value)

        counter.cancel()
        assertFalse(counter.isLoading.value)

        advanceAll()
        assertEquals(5L, counter.count.value)
        assertTrue(fetch.calls.isEmpty())
    }

    @Test
    fun `조회 도중 새 request가 오면 앞 조회의 늦은 응답은 개수도 스피너도 건드리지 않는다`() = runTest {
        val fetch = GatedFetch()
        val counter = TempProductCounter(scope = backgroundScope, fetchTotalCount = fetch::invoke)
        counter.setCount(5L)

        counter.request(queryA)
        advanceTimeBy(301)
        runCurrent()
        assertEquals(listOf(queryA), fetch.calls)

        // A 응답을 기다리는 중에 B를 요청한다
        counter.request(queryB)
        advanceTimeBy(301)
        runCurrent()
        assertEquals(listOf(queryA, queryB), fetch.calls)

        // 버려진 A의 응답이 늦게 도착해도 B가 끝나기 전까지 스피너는 켜져 있고 개수는 그대로다
        fetch.respond(queryA, Result.success(111L))
        runCurrent()
        assertTrue(counter.isLoading.value)
        assertEquals(5L, counter.count.value)

        fetch.respond(queryB, Result.success(222L))
        runCurrent()
        assertEquals(222L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `조회 도중 cancel하면 늦은 응답은 개수를 바꾸지 않는다`() = runTest {
        val fetch = GatedFetch()
        val counter = TempProductCounter(scope = backgroundScope, fetchTotalCount = fetch::invoke)
        counter.setCount(5L)

        counter.request(queryA)
        advanceTimeBy(301)
        runCurrent()
        assertEquals(listOf(queryA), fetch.calls)

        counter.cancel()
        assertFalse(counter.isLoading.value)

        fetch.respond(queryA, Result.success(111L))
        advanceAll()
        assertEquals(5L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `postCount는 진행 중인 조회를 버리고 총계를 넣는다`() = runTest {
        val fetch = GatedFetch()
        val counter = TempProductCounter(scope = backgroundScope, fetchTotalCount = fetch::invoke)

        counter.request(queryA)
        advanceTimeBy(301)
        runCurrent()
        assertTrue(counter.isLoading.value)

        // 다른 시트를 열었다 — 앞 시트의 조회는 버리고 목록 총계로 맞춘다
        counter.postCount { 77L }
        assertFalse(counter.isLoading.value)
        runCurrent()
        assertEquals(77L, counter.count.value)

        fetch.respond(queryA, Result.success(111L))
        advanceAll()
        assertEquals(77L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }

    @Test
    fun `cancel 뒤에도 다시 request할 수 있다`() = runTest {
        val fetch = FakeFetch(defaultCount = 9L)
        val counter = counter(fetch)

        counter.request(queryA)
        runCurrent()
        counter.cancel()
        counter.request(queryB)
        advanceAll()

        assertEquals(listOf(queryB), fetch.calls)
        assertEquals(9L, counter.count.value)
        assertFalse(counter.isLoading.value)
    }
}

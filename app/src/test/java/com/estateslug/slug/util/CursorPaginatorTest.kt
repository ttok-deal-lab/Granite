package com.estateslug.slug.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * 커서 목록 — 취소가 오류 상태로 바뀌지 않는지, 목록을 갈아끼운 뒤 옛 목록의 페이지가 이어 붙지 않는지(F33)를 고정한다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CursorPaginatorTest {

    /**
     * 커서마다 응답을 테스트가 풀어 주는 가짜 조회. 같은 커서의 두 번째 요청은 [next]로 새 게이트를 받는다.
     * [ignoreCancellation]이면 취소돼도 응답이 올 때까지 기다렸다가 돌려준다(취소를 삼키는 runCatching 흉내)
     */
    private class GatedPages(private val ignoreCancellation: Boolean = false) {
        val calls = mutableListOf<String?>()
        private val gates = ArrayDeque<CompletableDeferred<CursorPage<String>>>()

        fun next(): CompletableDeferred<CursorPage<String>> = CompletableDeferred<CursorPage<String>>().also { gates.addLast(it) }

        suspend fun fetch(cursor: String?): CursorPage<String> {
            calls += cursor
            val gate = gates.removeFirst()
            return if (ignoreCancellation) withContext(NonCancellable) { gate.await() } else gate.await()
        }
    }

    private fun page(vararg items: String, next: String? = null) =
        CursorPage(items = items.toList(), nextCursor = next, totalCount = items.size.toLong())

    private fun paginator(
        pages: GatedPages,
        state: MutableStateFlow<CursorPaginationState<String>> = MutableStateFlow(CursorPaginationState()),
        itemKey: ((String) -> Any)? = null,
    ) = CursorPaginator(state = state, fetchPage = pages::fetch, itemKey = itemKey)

    /** a1(다음 커서 c1)을 불러 둔 상태 */
    private fun TestScope.loaded(
        pages: GatedPages,
        state: MutableStateFlow<CursorPaginationState<String>>,
        paginator: CursorPaginator<String>,
    ) {
        pages.next().complete(page("a1", next = "c1"))
        launch { paginator.loadInitial() }
        runCurrent()
        assertEquals(listOf("a1"), state.value.items)
    }

    @Test
    fun `loadInitial이 조회 중에 취소되면 오류 상태를 쓰지 않는다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)

        pages.next()
        val job = launch { paginator.loadInitial() }
        runCurrent()
        job.cancel()
        runCurrent()

        assertTrue(job.isCancelled)
        assertNull(state.value.error)
        assertFalse(state.value.isInitialError)
    }

    @Test
    fun `조회 함수가 취소를 삼키고 값을 돌려줘도 취소된 loadInitial은 상태를 쓰지 않는다`() = runTest {
        val pages = GatedPages(ignoreCancellation = true)
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)

        val gate = pages.next()
        val job = launch { paginator.loadInitial() }
        runCurrent()
        job.cancel()
        gate.complete(page("stale"))
        runCurrent()

        assertTrue(job.isCancelled)
        assertEquals(emptyList<String>(), state.value.items)
        assertNull(state.value.error)
    }

    @Test
    fun `loadMore가 취소되면 오류 없이 더 불러오는 중만 끈다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)
        loaded(pages, state, paginator)

        pages.next()
        val job = launch { paginator.loadMore() }
        runCurrent()
        assertTrue(state.value.isLoadingMore)

        job.cancel()
        runCurrent()

        assertNull(state.value.error)
        assertFalse(state.value.isLoadingMore)
        assertEquals(listOf("a1"), state.value.items)
    }

    @Test
    fun `refresh가 조회 중에 취소되면 오류 없이 새로고침 중만 끄고 목록은 둔다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)
        loaded(pages, state, paginator)

        pages.next()
        val job = launch { paginator.refresh() }
        runCurrent()
        assertTrue(state.value.isRefreshing)

        job.cancel()
        runCurrent()

        assertTrue(job.isCancelled)
        assertFalse(state.value.isRefreshing)
        assertNull(state.value.error)
        assertEquals(listOf("a1"), state.value.items)
    }

    @Test
    fun `조회 함수가 취소를 삼키고 값을 돌려줘도 취소된 refresh는 새로고침 중만 끄고 목록을 바꾸지 않는다`() = runTest {
        val pages = GatedPages(ignoreCancellation = true)
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)
        loaded(pages, state, paginator)

        val gate = pages.next()
        val job = launch { paginator.refresh() }
        runCurrent()
        job.cancel()
        gate.complete(page("stale"))
        runCurrent()

        assertTrue(job.isCancelled)
        assertFalse(state.value.isRefreshing)
        assertNull(state.value.error)
        assertEquals(listOf("a1"), state.value.items)
    }

    @Test
    fun `loadInitial 조회 중에 목록을 다시 갈아끼우면 응답을 버리고 실패가 아닌 밀려남으로 알린다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)

        val gate = pages.next()
        var result: LoadResult? = null
        launch { result = paginator.loadInitial() }
        runCurrent()
        // 새 검색어 확정처럼 다음 조회 전에 로딩 상태로 바꾼다
        paginator.showInitialLoading()
        gate.complete(page("stale"))
        runCurrent()

        assertEquals(LoadResult.SUPERSEDED, result)
        assertTrue(state.value.isInitialLoading)
        assertEquals(emptyList<String>(), state.value.items)
        assertNull(state.value.error)
    }

    @Test
    fun `loadInitial이 실패한 뒤 밀려났으면 오류 상태를 쓰지 않고 밀려남으로 알린다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)

        val gate = pages.next()
        var result: LoadResult? = null
        launch { result = paginator.loadInitial() }
        runCurrent()
        paginator.showInitialLoading()
        gate.completeExceptionally(IOException("가짜 네트워크 오류"))
        runCurrent()

        assertEquals(LoadResult.SUPERSEDED, result)
        assertTrue(state.value.isInitialLoading)
        assertNull(state.value.error)
    }

    @Test
    fun `조회 실패는 여전히 오류 상태로 남긴다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)
        val error = IOException("가짜 네트워크 오류")

        pages.next().completeExceptionally(error)
        var result: LoadResult? = null
        launch { result = paginator.loadInitial() }
        runCurrent()

        assertEquals(LoadResult.FAILED, result)
        assertTrue(state.value.isInitialError)
        // await는 스택 복원을 위해 예외를 복사해 던질 수 있어 같은 인스턴스가 아니라 종류·메시지로 본다
        assertTrue(state.value.error is IOException)
        assertEquals(error.message, state.value.error?.message)
    }

    @Test
    fun `loadMore 응답이 오기 전에 loadInitial이 새 목록을 받으면 옛 페이지를 붙이지 않는다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)
        loaded(pages, state, paginator)

        val oldMore = pages.next()
        launch { paginator.loadMore() }
        runCurrent()

        pages.next().complete(page("b1", next = "d1"))
        launch { paginator.loadInitial() }
        runCurrent()
        assertEquals(listOf("b1"), state.value.items)

        oldMore.complete(page("a2"))
        runCurrent()

        assertEquals(listOf("b1"), state.value.items)
        assertEquals("d1", state.value.nextCursor)
        assertFalse(state.value.isLoadingMore)

        // 새 목록에서는 다시 더 불러올 수 있다
        pages.next().complete(page("b2"))
        launch { paginator.loadMore() }
        runCurrent()
        assertEquals(listOf("b1", "b2"), state.value.items)
        assertEquals(listOf(null, "c1", null, "d1"), pages.calls)
    }

    @Test
    fun `loadMore 응답이 loadInitial 로딩 중에 와도 버린다`() = runTest {
        val pages = GatedPages()
        val state = MutableStateFlow(CursorPaginationState<String>())
        val paginator = paginator(pages, state)
        loaded(pages, state, paginator)

        val oldMore = pages.next()
        launch { paginator.loadMore() }
        runCurrent()
        val newFirst = pages.next()
        launch { paginator.loadInitial() }
        runCurrent()

        oldMore.complete(page("a2"))
        runCurrent()
        assertTrue(state.value.isInitialLoading)
        assertEquals(emptyList<String>(), state.value.items)

        newFirst.complete(page("b1"))
        runCurrent()
        assertEquals(listOf("b1"), state.value.items)
        assertFalse(state.value.isLoadingMore)
    }

    @Test
    fun `관심 목록처럼 refresh가 내용을 바꾸면 진행 중이던 loadMore 페이지는 버리고 더 불러오는 중도 남지 않는다`() =
        runTest {
            val pages = GatedPages()
            val state = MutableStateFlow(CursorPaginationState<String>())
            val paginator = paginator(pages, state, itemKey = { it })
            loaded(pages, state, paginator)

            val oldMore = pages.next()
            launch { paginator.loadMore() }
            runCurrent()

            pages.next().complete(page("new", "a1", next = "c9"))
            var refreshed: LoadResult? = null
            launch { refreshed = paginator.refresh() }
            runCurrent()
            assertEquals(LoadResult.LOADED, refreshed)
            assertEquals(listOf("new", "a1"), state.value.items)

            oldMore.complete(page("a2"))
            runCurrent()

            assertEquals(listOf("new", "a1"), state.value.items)
            assertEquals("c9", state.value.nextCursor)
            assertFalse(state.value.isLoadingMore)
            assertFalse(state.value.isRefreshing)
        }

    @Test
    fun `refresh 내용이 같으면 목록을 그대로 두므로 진행 중이던 loadMore가 이어 붙고 더 불러오는 중을 끈다`() =
        runTest {
            val pages = GatedPages()
            val state = MutableStateFlow(CursorPaginationState<String>())
            val paginator = paginator(pages, state, itemKey = { it })
            loaded(pages, state, paginator)

            val more = pages.next()
            launch { paginator.loadMore() }
            runCurrent()

            pages.next().complete(page("a1", next = "c1"))
            launch { paginator.refresh() }
            runCurrent()
            // 같은 내용이라 기존 상태를 둔다 — 더 불러오는 중도 그대로
            assertTrue(state.value.isLoadingMore)

            more.complete(page("a2"))
            runCurrent()

            assertEquals(listOf("a1", "a2"), state.value.items)
            assertFalse(state.value.isLoadingMore)
            assertFalse(state.value.isRefreshing)
        }
}

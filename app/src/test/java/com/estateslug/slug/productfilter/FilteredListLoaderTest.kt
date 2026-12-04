package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.data.network.search.VerificationStatus
import com.estateslug.slug.util.CursorPage
import com.estateslug.slug.util.CursorPaginationState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * 홈·검색 VM에서 옮겨 온 목록 조회·개수 반영 — 계획서 2-5절 "그대로 옮겨야 하는 동작" 1~6을 하나씩 고정한다.
 * 1 조회 순서(밀려나면 아무것도 안 냄, LOADED일 때만 배너, 끝에 시트 임시 개수) · 2 시작 때 개수를 비우지 않음 ·
 * 3 다음 페이지는 지금 목록의 쿼리로 · 4 수집 시작 시점(start 전 조회 없음, 검색 확정 순서) · 5 수집기 하나 · 6 생성자 부작용 없음.
 * 실제 [ProductFilterController]와 묶어 VM과 같은 배선으로 돌린다(currentTotalCount = { loader.numberOfProduct.value }).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FilteredListLoaderTest {

    private val base = SearchQuery(keyword = "강남")

    /** 호출 횟수를 세는 baseQuery */
    private class FakeBase(private val query: SearchQuery) {
        var calls = 0
        fun invoke(): SearchQuery {
            calls++
            return query
        }
    }

    /**
     * (커서, 쿼리)를 기록하는 가짜 페이지 조회. [gates]에 넣어 둔 응답이 있으면 테스트가 풀어 줄 때까지 기다리고,
     * 없으면 [nextPage]를 바로 돌려준다
     */
    private class FakePages {
        val calls = mutableListOf<Pair<String?, SearchQuery>>()
        val gates = ArrayDeque<CompletableDeferred<CursorPage<String>>>()
        var nextPage: CursorPage<String> = page(total = 5L)

        fun gate(): CompletableDeferred<CursorPage<String>> = CompletableDeferred<CursorPage<String>>().also { gates.addLast(it) }

        suspend fun fetch(cursor: String?, query: SearchQuery): CursorPage<String> {
            calls += cursor to query
            return gates.removeFirstOrNull()?.await() ?: nextPage
        }
    }

    private class Fixture(
        val controller: ProductFilterController,
        val loader: FilteredListLoader<String>,
        val state: MutableStateFlow<CursorPaginationState<String>>,
        val pages: FakePages,
        val base: FakeBase,
    )

    /** VM과 같은 선언 순서: 목록 상태 → 컨트롤러 → 목록 조회 */
    private fun TestScope.fixture(
        scope: CoroutineScope = backgroundScope,
        tempCount: Long = 99L,
    ): Fixture {
        val state = MutableStateFlow(CursorPaginationState<String>())
        val pages = FakePages()
        val fakeBase = FakeBase(base)
        lateinit var loader: FilteredListLoader<String>
        val controller = ProductFilterController(
            scope = scope,
            initialQuery = SearchQuery(),
            baseQuery = fakeBase::invoke,
            fetchCount = { Result.success(tempCount) },
            currentTotalCount = { loader.numberOfProduct.value },
        )
        loader = FilteredListLoader(scope = scope, filter = controller, state = state, fetchPage = pages::fetch)
        return Fixture(controller, loader, state, pages, fakeBase)
    }

    private fun TestScope.advanceAll() {
        advanceTimeBy(10_000)
        runCurrent()
    }

    /** start 뒤 재시도 신호로 총계 [total]인 목록을 불러 둔다 */
    private fun TestScope.loaded(f: Fixture, total: Long = 5L, next: String? = null) {
        f.pages.nextPage = page(total = total, next = next)
        f.loader.start()
        f.loader.retry()
        advanceAll()
        assertEquals(total, f.loader.numberOfProduct.value)
    }

    // --- 6. 생성 ---

    @Test
    fun `생성 중 코루틴을 시작하지 않고 baseQuery도 부르지 않는다`() = runTest {
        val job = Job()
        val scope = CoroutineScope(job + StandardTestDispatcher(testScheduler))

        val f = fixture(scope = scope)

        assertEquals(0, job.children.count())
        assertEquals(0, f.base.calls)
        assertEquals(0L, f.loader.numberOfProduct.value)
        assertTrue(f.loader.hasProducts.value)
        scope.cancel()
    }

    // --- 4. 수집 시작 시점 ---

    @Test
    fun `start 전에는 필터를 바꾸거나 재시도해도 목록을 부르지 않는다`() = runTest {
        val f = fixture()

        f.controller.changeVerifiedSelected()
        f.loader.retry()
        advanceAll()

        assertTrue(f.pages.calls.isEmpty())
    }

    @Test
    fun `검색 확정 순서(refresh·로딩·재시도 신호 뒤 start)는 바로 한 번만 부르고 debounce 뒤에도 다시 부르지 않는다`() = runTest {
        val f = fixture()

        f.controller.refresh()
        f.loader.showInitialLoading()
        f.controller.reloadNow()
        f.loader.start()
        runCurrent()

        assertEquals(listOf<Pair<String?, SearchQuery>>(null to base), f.pages.calls)
        advanceAll()
        assertEquals(1, f.pages.calls.size)
        assertEquals(5L, f.loader.numberOfProduct.value)
    }

    // --- 5. 수집기 하나 ---

    @Test
    fun `start를 두 번 불러도 수집기는 하나라 필터 변경 한 번에 한 번만 부른다`() = runTest {
        val f = fixture()
        f.loader.start()
        f.loader.start()
        advanceAll()
        f.pages.calls.clear()

        f.controller.changeVerifiedSelected()
        advanceAll()

        assertEquals(1, f.pages.calls.size)
        assertEquals(VerificationStatus.VERIFIED, f.pages.calls.single().second.verificationStatus)
    }

    @Test
    fun `retry는 쿼리가 그대로여도 같은 수집기로 다시 부른다`() = runTest {
        val f = fixture()
        loaded(f)
        f.pages.calls.clear()

        f.loader.retry()
        advanceAll()

        assertEquals(1, f.pages.calls.size)
    }

    // --- 1. 조회 순서와 개수 반영 ---

    @Test
    fun `조회가 끝나면 상품 수·배너·시트 임시 개수에 총계를 반영하고 시트를 열면 그 총계를 복사한다`() = runTest {
        val f = fixture(tempCount = 99L)

        loaded(f, total = 5L)

        assertEquals(5L, f.loader.numberOfProduct.value)
        assertTrue(f.loader.hasProducts.value)
        assertEquals(5L, f.controller.tempProductSize.value)

        // 임시 선택으로 바뀐 개수를 시트를 다시 열 때 목록 총계로 되돌린다(currentTotalCount 배선)
        f.controller.updateTempBuildingFilter(listOf(BuildingFilterType.APARTMENT))
        advanceAll()
        assertEquals(99L, f.controller.tempProductSize.value)
        f.controller.fetchTempCountFromTotal()
        runCurrent()
        assertEquals(5L, f.controller.tempProductSize.value)
    }

    @Test
    fun `총계가 0이면 배너를 숨긴다`() = runTest {
        val f = fixture()

        loaded(f, total = 0L)

        assertFalse(f.loader.hasProducts.value)
    }

    @Test
    fun `실패하면 상품 수는 오류 상태의 0이 되지만 배너는 직전 값을 둔다`() = runTest {
        val f = fixture()
        loaded(f, total = 5L)
        val failing = f.pages.gate()

        f.loader.retry()
        runCurrent()
        failing.completeExceptionally(IOException("network"))
        advanceAll()

        assertTrue(f.state.value.isInitialError)
        assertEquals(0L, f.loader.numberOfProduct.value)
        assertTrue(f.loader.hasProducts.value)
        assertEquals(0L, f.controller.tempProductSize.value)
    }

    @Test
    fun `밀려난 조회는 상품 수·배너·시트 임시 개수를 건드리지 않는다`() = runTest {
        val f = fixture()
        loaded(f, total = 5L)
        val late = f.pages.gate()

        f.loader.retry()
        runCurrent()
        // 조회 중에 목록을 갈아끼운다(검색 확정의 showInitialLoading) — 늦게 온 응답은 버린다
        f.loader.showInitialLoading()
        late.complete(page(total = 0L))
        runCurrent()

        assertTrue(f.state.value.isInitialLoading)
        assertEquals(5L, f.loader.numberOfProduct.value)
        assertTrue(f.loader.hasProducts.value)
        assertEquals(5L, f.controller.tempProductSize.value)
    }

    // --- 2. 시작 때 개수를 비우지 않는다 ---

    @Test
    fun `다시 부르는 동안 상품 수는 직전 총계를 유지한다`() = runTest {
        val f = fixture()
        loaded(f, total = 5L)
        val pending = f.pages.gate()

        f.controller.changeVerifiedSelected()
        advanceAll()

        assertTrue(f.state.value.isInitialLoading)
        assertEquals(5L, f.loader.numberOfProduct.value)
        pending.complete(page(total = 3L))
        runCurrent()
        assertEquals(3L, f.loader.numberOfProduct.value)
    }

    // --- 3. 다음 페이지 쿼리 ---

    @Test
    fun `다음 페이지는 확정 쿼리가 아니라 지금 목록을 불러온 쿼리로 부른다`() = runTest {
        val f = fixture()
        loaded(f, total = 5L, next = "c1")
        val listed = f.pages.calls.last().second
        f.pages.calls.clear()

        // 확정 쿼리는 바로 바뀌지만 재조회는 250ms 뒤다 — 그 사이 스크롤
        f.controller.changeVerifiedSelected()
        f.loader.loadMore()
        runCurrent()

        assertEquals(listOf<Pair<String?, SearchQuery>>("c1" to listed), f.pages.calls)
        assertEquals(VerificationStatus.VERIFIED, f.controller.appliedQuery.value.verificationStatus)
    }

    private companion object {
        fun page(total: Long, next: String? = null) =
            CursorPage(items = List(total.coerceAtMost(3L).toInt()) { "item$it" }, nextCursor = next, totalCount = total)
    }
}

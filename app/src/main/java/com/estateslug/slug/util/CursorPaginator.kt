package com.estateslug.slug.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * 첫 페이지 조회(loadInitial·refresh)의 결과. 밀려남을 실패와 나눈다 — 밀려난 조회는 목록 상태를 쓰지 않으므로
 * 호출자가 그 시점의 상태(뒤 조회의 로딩 상태 등)를 결과로 읽어 개수를 내보내면 안 된다
 */
enum class LoadResult {
    /** 목록을 받아 상태에 썼다 */
    LOADED,

    /** 조회가 실패해 오류 상태를 썼다 */
    FAILED,

    /** 뒤에 시작한 조회가 목록을 갈아끼워 이 응답은 버렸다 — 상태를 건드리지 않았다 */
    SUPERSEDED,
}

data class CursorPage<T>(
    val items: List<T>,
    val nextCursor: String?,
    val totalCount: Long = 0L,
)

/**
 * 커서 기반 목록 상태. 호출은 한 스레드(메인)에서 한다고 본다.
 *
 * 취소: 조회 중 호출한 코루틴이 취소되면 오류 상태를 쓰지 않고 취소를 그대로 던진다. 조회 함수가 취소를 삼키고
 * 값을 돌려줘도(runCatching 등) 상태를 쓰기 직전에 취소를 다시 확인한다.
 * 세대: 목록을 갈아끼울 때(loadInitial, 내용이 바뀐 refresh)만 [generation]을 올린다. 조회를 시작할 때의 세대와
 * 응답이 왔을 때의 세대가 다르면 그 응답은 옛 목록의 것이라 버린다 — 진행 중이던 loadMore가 새 목록에 옛 쿼리의
 * 페이지를 이어 붙이지 않게 한다. 버릴 때는 상태를 건드리지 않는다(isLoadingMore 등은 목록을 갈아끼운 쪽이 이미 새로 썼다)
 */
class CursorPaginator<T>(
    private val state: MutableStateFlow<CursorPaginationState<T>>,
    private val fetchPage: suspend (cursor: String?) -> CursorPage<T>,
    private val itemKey: ((T) -> Any)? = null,
) {
    private var generation = 0

    /**
     * 목록을 비우고 첫 페이지 로딩 상태(스켈레톤)로 바꾼다 — 목록을 갈아끼우므로 세대를 올린다.
     * [loadInitial]이 처음에 부르고, 조회를 곧 시작할 호출자가 그 사이 빈 화면을 그리지 않게 먼저 부를 수도 있다
     */
    fun showInitialLoading() {
        generation++
        state.value = CursorPaginationState(isInitialLoading = true)
    }

    /** @return 조회 결과 — 호출자가 실패 시 재시도 플래그를 유지하고, 밀려났으면 아무것도 반영하지 않게 한다 */
    suspend fun loadInitial(): LoadResult {
        showInitialLoading()
        val started = generation
        return try {
            val page = fetchPage(null)
            currentCoroutineContext().ensureActive()
            if (started != generation) return LoadResult.SUPERSEDED
            state.update {
                CursorPaginationState(
                    items = page.items,
                    nextCursor = page.nextCursor,
                    hasMore = page.nextCursor != null,
                    totalCount = page.totalCount,
                )
            }
            LoadResult.LOADED
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            if (started != generation) return LoadResult.SUPERSEDED
            state.update { CursorPaginationState(error = e) }
            LoadResult.FAILED
        }
    }

    /** @return 조회 결과([loadInitial]과 같다) */
    suspend fun refresh(): LoadResult {
        if (state.value.items.isEmpty()) {
            return loadInitial()
        }
        val started = generation
        state.update { it.copy(isRefreshing = true) }
        return try {
            val page = fetchPage(null)
            currentCoroutineContext().ensureActive()
            if (started != generation) return LoadResult.SUPERSEDED
            var replaced = false
            state.update {
                val isSame = if (itemKey != null) {
                    it.items.map(itemKey) == page.items.map(itemKey)
                } else {
                    it.hasSameData(page)
                }
                replaced = !isSame
                if (isSame) {
                    it.copy(isRefreshing = false, error = null)
                } else {
                    CursorPaginationState(
                        items = page.items,
                        nextCursor = page.nextCursor,
                        hasMore = page.nextCursor != null,
                        totalCount = page.totalCount,
                    )
                }
            }
            // 내용이 같으면 목록을 그대로 두므로 진행 중인 loadMore도 그대로 유효하다 — 세대를 올리지 않는다
            if (replaced) generation++
            LoadResult.LOADED
        } catch (e: Exception) {
            if (e is CancellationException && !currentCoroutineContext().isActive) {
                // 취소는 오류가 아니다 — 같은 목록이면 '새로고침 중'만 끄고 취소를 이어 던진다(안 끄면 표시가 남는다)
                if (started == generation) state.update { it.copy(isRefreshing = false) }
                throw e
            }
            if (started != generation) return LoadResult.SUPERSEDED
            state.update { it.copy(isRefreshing = false, error = e) }
            LoadResult.FAILED
        }
    }

    suspend fun loadMore() {
        val current = state.value
        if (current.isLoadingMore || current.isInitialLoading || !current.hasMore) return

        val started = generation
        state.update { it.copy(isLoadingMore = true) }
        try {
            val page = fetchPage(current.nextCursor)
            currentCoroutineContext().ensureActive()
            // 그사이 목록이 바뀌었다 — 옛 목록의 다음 페이지는 버린다
            if (started != generation) return
            state.update {
                it.copy(
                    items = it.items + page.items,
                    nextCursor = page.nextCursor,
                    isLoadingMore = false,
                    hasMore = page.nextCursor != null,
                    totalCount = page.totalCount,
                    error = null,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException && !currentCoroutineContext().isActive) {
                // 취소는 오류가 아니다 — 같은 목록이면 '더 불러오는 중'만 끄고 취소를 이어 던진다
                if (started == generation) state.update { it.copy(isLoadingMore = false) }
                throw e
            }
            if (started != generation) return
            state.update { it.copy(isLoadingMore = false, error = e) }
        }
    }

    fun prependItem(item: T) {
        state.update {
            it.copy(
                items = listOf(item) + it.items,
                totalCount = it.totalCount + 1,
            )
        }
    }

    fun removeItem(predicate: (T) -> Boolean) {
        state.update {
            val filtered = it.items.filterNot(predicate)
            it.copy(
                items = filtered,
                totalCount = (it.totalCount - (it.items.size - filtered.size)).coerceAtLeast(0L),
            )
        }
    }

    /**
     * 호출한 코루틴이 취소됐으면 취소를 그대로 던진다. 코루틴이 살아 있는데 올라온 CancellationException은
     * 다른 오류처럼 오류 상태로 둔다(RemoteSearchRepository와 같은 규칙)
     */
    private suspend fun rethrowIfCancelled(e: Exception) {
        if (e is CancellationException) currentCoroutineContext().ensureActive()
    }
}

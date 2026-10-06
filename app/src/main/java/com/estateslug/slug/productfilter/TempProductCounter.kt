package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 바텀시트 'N개 매물보기' 임시 개수. 리팩터 동안은 기존 두 VM의 동작을 한 줄씩 옮긴 것(레이스 F20 포함).
 * 생성자는 코루틴을 시작하지 않는다 — 잡은 [request]·[postCount]·[clear]에서만 띄운다.
 */
class TempProductCounter(
    private val scope: CoroutineScope,
    /** 개수 조회 — { q -> remoteSearchRepository.getProductListByCursor("", q).map { it.totalCount } } */
    private val fetchTotalCount: suspend (SearchQuery) -> Result<Long>,
    private val delayMillis: Long = DEFAULT_DELAY_MILLIS,
) {
    private val _count: MutableStateFlow<Long> = MutableStateFlow(0L)
    val count: StateFlow<Long> = _count.asStateFlow()

    private val _isLoading: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var job: Job? = null

    /**
     * 이전 잡 취소 → loading=true → delay → onSuccess일 때만 갱신 → loading=false.
     * 취소된 잡이 fetch 도중 끝나면 loading=false가 새 잡보다 먼저 올 수 있다(F20, 별도 fix에서 수정)
     */
    fun request(query: SearchQuery) {
        job?.cancel()
        job = scope.launch {
            _isLoading.value = true
            delay(delayMillis)
            fetchTotalCount(query)
                .onSuccess { _count.value = it }
            _isLoading.value = false
        }
    }

    /** 목록 첫 페이지 로드 뒤 확정 총계 반영(기존 `_tempProductSize.emit(totalCount)`) */
    fun setCount(value: Long) {
        _count.value = value
    }

    /** 시트를 열 때 총계 복사(기존 fetchTempCountFromTotal: launch 안에서 값을 읽는 순서 유지) */
    fun postCount(provider: () -> Long) {
        scope.launch { _count.value = provider() }
    }

    /** 기존 clearTempQuery(호출처 0건, F20 fix에서 연결) */
    fun clear() {
        job?.cancel()
        _isLoading.value = false
        scope.launch { _count.value = 0L }
    }

    companion object {
        const val DEFAULT_DELAY_MILLIS: Long = 300L
    }
}

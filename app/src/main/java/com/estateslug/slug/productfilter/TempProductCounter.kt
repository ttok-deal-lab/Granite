package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 바텀시트 'N개 매물보기' 임시 개수. 조회는 한 번에 하나만 살아 있다 — 새 [request]·[postCount]·[cancel]이
 * 앞선 조회를 버리고, 버려진 조회는 응답이 늦게 와도 개수·스피너를 건드리지 않는다.
 * 생성자는 코루틴을 시작하지 않는다 — 잡은 [request]·[postCount]에서만 띄운다.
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
     * 시트에서 임시 선택을 한 번이라도 바꿨는지. 켜져 있는 동안은 [setCount]를 무시한다 — 필터를 확정한 뒤
     * 목록 재조회가 끝나는 시점에 이미 다른 시트를 열어 임시 선택을 바꿨다면, 늦게 온 목록 총계가 그 개수를 덮어쓴다.
     * 시트를 닫거나([cancel]) 새로 열 때([postCount]) 끈다
     */
    private var isDraftActive = false

    /** 이전 잡 취소 → loading=true → delay → onSuccess일 때만 갱신 → loading=false */
    fun request(query: SearchQuery) {
        isDraftActive = true
        job?.cancel()
        job = scope.launch {
            _isLoading.value = true
            delay(delayMillis)
            val result = fetchTotalCount(query)
            // 조회 도중 취소됐으면 여기서 끝낸다. 취소를 모르고 돌아온 응답이
            // 새 조회의 개수를 덮어쓰거나 스피너를 먼저 끄지 않게 한다
            ensureActive()
            result.onSuccess { _count.value = it }
            _isLoading.value = false
        }
    }

    /** 목록 첫 페이지 로드 뒤 확정 총계 반영(기존 `_tempProductSize.emit(totalCount)`). 임시 선택 중이면 무시한다 */
    fun setCount(value: Long) {
        if (isDraftActive) return
        _count.value = value
    }

    /**
     * 시트를 열 때 총계 복사. 앞 시트에서 남은 조회는 버리고 임시 선택 표시도 끈다([cancel]).
     * 값은 launch 안에서 읽는다(기존 fetchTempCountFromTotal의 순서 유지)
     */
    fun postCount(provider: () -> Long) {
        cancel()
        scope.launch { _count.value = provider() }
    }

    /** 진행 중인 조회를 버리고 스피너를 끈다. 개수는 그대로 둔다 — 시트가 닫힐 때 부른다 */
    fun cancel() {
        isDraftActive = false
        job?.cancel()
        job = null
        _isLoading.value = false
    }

    companion object {
        const val DEFAULT_DELAY_MILLIS: Long = 300L
    }
}

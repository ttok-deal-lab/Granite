package com.estateslug.slug.testutil

import com.estateslug.slug.data.network.search.Region
import com.estateslug.slug.data.network.search.SearchResponseDTO
import com.estateslug.slug.data.network.search.SearchService
import com.estateslug.slug.data.network.search.Sort
import kotlinx.coroutines.CompletableDeferred
import java.io.IOException

/**
 * [SearchService] 손 가짜. search() 인자 11개를 서버로 나가는 모양(문자열) 그대로 기록하고,
 * 큐에 넣어 둔 응답·예외를 차례로 돌려준다. 큐가 비면 [DEFAULT_HIT_COUNT]건 응답.
 *
 * 저장소(RemoteSearchRepository)는 실제 인스턴스를 쓰고 이 서비스만 바꿔 끼운다 —
 * kotlin.Result 반환 함수를 mockk로 스텁하면 value class 맹글링 때문에 깨진다(FavoriteStateStoreTest 참고).
 * 응답은 일시 중단 없이 바로 돌려주므로 요청 시각은 호출한 코루틴이 재개된 가상 시각과 같다([enqueueGate]로 넣은 요청만 예외).
 */
class RecordingSearchService : SearchService {

    /**
     * 서버로 나가는 쿼리 파라미터 값 그대로. 인자 값만 기록하므로 쿼리 이름(@Query)은 여기서 보이지 않는다 —
     * 이름은 SearchServiceQueryNameTest가 고정한다
     */
    data class SearchCall(
        val keyword: String,
        val region: Region?,
        val district: String,
        val buildType: String,
        val auctionFailCount: String,
        val verificationStatus: String,
        val minimumPrice: Long?,
        val maximumPrice: Long?,
        val nextCursor: String?,
        val soldOutStatus: String,
        val sort: Sort?,
    )

    private val _calls = mutableListOf<SearchCall>()
    val calls: List<SearchCall> get() = _calls.toList()

    private val _autoCompleteCalls = mutableListOf<String>()
    val autoCompleteCalls: List<String> get() = _autoCompleteCalls.toList()

    private val replies = ArrayDeque<suspend () -> SearchResponseDTO>()
    private val autoCompleteReplies = ArrayDeque<suspend () -> List<String>>()

    fun enqueue(response: SearchResponseDTO) {
        replies.addLast { response }
    }

    fun enqueueHit(count: Long) = enqueue(hitResponse(count))

    fun enqueueFailure(error: Exception = IOException("가짜 네트워크 오류")) {
        replies.addLast { throw error }
    }

    /**
     * 응답을 테스트가 풀어 줄 때까지 기다리는 요청을 넣는다(진행 중인 요청 흉내).
     * 기다리는 동안 호출한 코루틴이 취소되면 Retrofit suspend 함수처럼 CancellationException으로 끝난다
     */
    fun enqueueGate(): CompletableDeferred<SearchResponseDTO> {
        val gate = CompletableDeferred<SearchResponseDTO>()
        replies.addLast { gate.await() }
        return gate
    }

    /** 자동완성 응답을 넣는다. 큐가 비면 빈 목록 */
    fun enqueueAutoComplete(results: List<String>) {
        autoCompleteReplies.addLast { results }
    }

    /** 응답을 테스트가 풀어 줄 때까지 기다리는 자동완성 요청([enqueueGate]와 같은 방식) */
    fun enqueueAutoCompleteGate(): CompletableDeferred<List<String>> {
        val gate = CompletableDeferred<List<String>>()
        autoCompleteReplies.addLast { gate.await() }
        return gate
    }

    /** 지금까지 기록한 search 호출을 비운다(큐에 넣어 둔 응답은 그대로) */
    fun clearCalls() {
        _calls.clear()
    }

    override suspend fun search(
        keyword: String,
        region: Region?,
        district: String,
        buildType: String,
        auctionFailCount: String,
        verificationStatus: String,
        minimumPrice: Long?,
        maximumPrice: Long?,
        nextCursor: String?,
        soldOutStatus: String,
        sort: Sort?,
    ): SearchResponseDTO {
        _calls += SearchCall(
            keyword = keyword,
            region = region,
            district = district,
            buildType = buildType,
            auctionFailCount = auctionFailCount,
            verificationStatus = verificationStatus,
            minimumPrice = minimumPrice,
            maximumPrice = maximumPrice,
            nextCursor = nextCursor,
            soldOutStatus = soldOutStatus,
            sort = sort,
        )
        val reply = replies.removeFirstOrNull() ?: return hitResponse(DEFAULT_HIT_COUNT)
        return reply()
    }

    override suspend fun searchAutoComplete(keyword: String): List<String> {
        _autoCompleteCalls += keyword
        val reply = autoCompleteReplies.removeFirstOrNull() ?: return emptyList()
        return reply()
    }

    companion object {
        const val DEFAULT_HIT_COUNT = 100L
    }
}

package com.estateslug.slug.data.network.search

import com.estateslug.slug.domain.search.SearchResultPage
import com.estateslug.slug.domain.user.GetFavoriteStatusUseCase
import com.estateslug.slug.util.CursorPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

class RemoteSearchRepository @Inject constructor(
    private val searchService: SearchService,
    private val getFavoriteStatusUseCase: GetFavoriteStatusUseCase,
) {

    /**
     * 호출한 코루틴이 취소됐으면 실패 결과로 바꾸지 않고 취소를 그대로 던진다 — 삼키면 취소된 호출자가
     * 실패 처리(onFailure)를 끝까지 돌려 새 요청의 상태를 덮어쓴다(바텀시트 임시 개수, 검색 사전 확인).
     * 코루틴이 살아 있는데 올라온 CancellationException은 다른 오류처럼 실패 결과로 돌려준다
     */
    suspend fun getProductListByCursor(
        nextCursor: String?,
        query: SearchQuery
    ): Result<SearchResultPage> =
        runCatching {
            searchService.search(
                keyword = query.keyword,
                region = query.region,
                district = query.district,
                buildType = query.buildType.joinToString(",") {it.name},
                auctionFailCount = query.auctionFailCount.joinToString(",") {it.name},
                verificationStatus = query.verificationStatus.name,
                soldOutStatus = query.soldOutStatus.name,
                minimumPrice = query.minimumPrice,
                maximumPrice = query.maximumPrice,
                nextCursor = if (nextCursor.isNullOrBlank()) "unknown" else nextCursor,
                sort = query.sort,
            ).toDomain()
        }.onFailure { if (it is CancellationException) currentCoroutineContext().ensureActive() }

    /** 취소 처리는 [getProductListByCursor]와 같다 — 삼키면 취소된 앞 요청의 onFailure가 자동완성 목록을 비운다 */
    suspend fun searchAutoComplete(keyword: String): Result<List<String>> =
        runCatching { searchService.searchAutoComplete(keyword) }
            .onFailure { if (it is CancellationException) currentCoroutineContext().ensureActive() }

    suspend fun getProductListByCursorWithFavorites(
        nextCursor: String?,
        query: SearchQuery
    ): CursorPage<com.estateslug.slug.domain.search.AuctionSearchItem> {
        val result = searchService.search(
            keyword = query.keyword,
            region = query.region,
            district = query.district,
            buildType = query.buildType.joinToString(",") { it.name },
            auctionFailCount = query.auctionFailCount.joinToString(",") { it.name },
            verificationStatus = query.verificationStatus.name,
            soldOutStatus = query.soldOutStatus.name,
            minimumPrice = query.minimumPrice,
            maximumPrice = query.maximumPrice,
            nextCursor = if (nextCursor.isNullOrBlank()) "unknown" else nextCursor,
            sort = query.sort,
        )

        val domainItems = result.auctionItemResponses.map { it.toDomain() }

        val ids = domainItems.map { it.id }
        val favoriteMap = getFavoriteStatusUseCase(ids).getOrElse { emptyMap() }

        val itemsWithFavorite = domainItems.map { item ->
            item.copy(isFavorite = favoriteMap[item.id] ?: false)
        }

        val nextKey = if (result.nextCursor == "unknown") null else result.nextCursor

        return CursorPage(
            items = itemsWithFavorite,
            nextCursor = nextKey,
            totalCount = result.searchHitCount,
        )
    }
}
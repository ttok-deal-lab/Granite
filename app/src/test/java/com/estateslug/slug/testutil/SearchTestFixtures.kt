package com.estateslug.slug.testutil

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.estateslug.slug.data.favorite.FavoriteErrorNotifier
import com.estateslug.slug.data.favorite.FavoriteStateStore
import com.estateslug.slug.data.local.search.RecentSearchRepository
import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.search.AuctionItemResponseDTO
import com.estateslug.slug.data.network.search.RemoteSearchRepository
import com.estateslug.slug.data.network.search.SearchResponseDTO
import com.estateslug.slug.data.network.search.SearchService
import com.estateslug.slug.data.network.user.RemoteUserDataRepository
import com.estateslug.slug.domain.user.GetFavoriteStatusUseCase
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/** 메모리 DataStore. 사용자 ID가 없으면 관심 조회(GetFavoriteStatusUseCase)가 실패해 빈 맵이 된다 */
class FakePreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        state.value = transform(state.value)
        return state.value
    }
}

/** 최근 검색어 저장소 가짜. 추가하면 맨 앞에 두고 중복은 지운다 */
class FakeRecentSearchRepository(initial: List<String> = emptyList()) : RecentSearchRepository {
    val keywords = MutableStateFlow(initial)

    override fun getRecentSearchKeywords(): Flow<List<String>> = keywords

    override suspend fun addRecentSearch(keyword: String) {
        keywords.value = listOf(keyword) + (keywords.value - keyword)
    }

    override suspend fun removeRecentSearch(keyword: String) {
        keywords.value = keywords.value - keyword
    }

    override suspend fun clearRecentSearches() {
        keywords.value = emptyList()
    }
}

class RecordingFavoriteErrorNotifier : FavoriteErrorNotifier {
    var failureCount = 0
        private set

    override suspend fun notifyFavoriteActionFailed() {
        failureCount++
    }
}

/**
 * 실제 RemoteSearchRepository. 네트워크는 [service]만 가짜다.
 * 관심 조회용 로컬 저장소에는 사용자 ID가 없어서 관심 맵이 비고, 원격 mock은 불리지 않는다.
 */
fun createRemoteSearchRepository(service: SearchService): RemoteSearchRepository =
    RemoteSearchRepository(
        searchService = service,
        getFavoriteStatusUseCase = GetFavoriteStatusUseCase(
            localUserDataRepository = LocalUserDataRepository(FakePreferencesDataStore()),
            remoteUserDataRepository = RemoteUserDataRepository(mockk(), mockk()),
        ),
    )

/** 실제 FavoriteStateStore. 쓰기 잡은 테스트 스케줄러에서 돈다(FavoriteStateStoreTest의 createStore와 같은 형태) */
fun TestScope.createFavoriteStateStore(
    localUserDataRepository: LocalUserDataRepository = LocalUserDataRepository(FakePreferencesDataStore()),
    remoteUserDataRepository: RemoteUserDataRepository = RemoteUserDataRepository(mockk(), mockk()),
    errorNotifier: FavoriteErrorNotifier = RecordingFavoriteErrorNotifier(),
): FavoriteStateStore = FavoriteStateStore(
    appScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
    errorNotifier = errorNotifier,
    remoteUserDataRepository = remoteUserDataRepository,
    localUserDataRepository = localUserDataRepository,
)

/** 총계만 있는 응답(목록 비어 있음, 다음 페이지 없음) */
fun hitResponse(count: Long): SearchResponseDTO =
    SearchResponseDTO(searchHitCount = count, auctionItemResponses = emptyList(), nextCursor = null)

fun pageResponse(count: Long, items: List<AuctionItemResponseDTO>): SearchResponseDTO =
    SearchResponseDTO(searchHitCount = count, auctionItemResponses = items, nextCursor = null)

fun itemResponse(id: String, zzimCount: Long = 0L): AuctionItemResponseDTO =
    AuctionItemResponseDTO(
        id = id,
        caseNumber = "2026타경$id",
        salesAddress = "서울특별시 강남구 대치동",
        salesBuildingName = "테스트 아파트",
        salesCategories = listOf("APARTMENT"),
        salesDateTime = "2026-12-01 10:00:00",
        appraisalPrice = 100_000_000L,
        salesPicture = null,
        failBidCount = 0L,
        zzimCount = zzimCount,
        registerDate = "2026-10-01",
        verified = false,
        soldOut = false,
    )

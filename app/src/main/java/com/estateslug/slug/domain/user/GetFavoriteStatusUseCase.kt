package com.estateslug.slug.domain.user

import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.user.RemoteUserDataRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

class GetFavoriteStatusUseCase @Inject constructor(
    private val localUserDataRepository: LocalUserDataRepository,
    private val remoteUserDataRepository: RemoteUserDataRepository
) {

    /**
     * 여러 아이템의 즐겨찾기 상태 조회
     * @param ids 조회할 아이템 ID 리스트
     * @return Result<Map<String, Boolean>> - 성공 시 (itemId to isFavorite) 맵, 실패 시 Error
     */
    suspend operator fun invoke(ids: List<String>): Result<Map<String, Boolean>> = runCatching {
        val userId = localUserDataRepository.getUserId().getOrNull()
            ?: throw IllegalStateException("User not logged in")

        val statuses = remoteUserDataRepository
            .getFavoriteStatusMap(userId, ids)
            .getOrElse { emptyList() }
        // 원격 저장소도 runCatching이라 취소를 실패로 바꿔 돌려준다 — 여기서 다시 확인한다
        currentCoroutineContext().ensureActive()
        statuses.associate { it.productId to it.isFavorite }
    }.rethrowIfCancelled()

    /**
     * 단일 아이템의 즐겨찾기 상태 조회
     * @param id 조회할 아이템 ID
     * @return Result<Boolean> - 성공 시 즐겨찾기 여부, 실패 시 Error
     */
    suspend operator fun invoke(id: String): Result<Boolean> = runCatching {
        invoke(listOf(id))
            .getOrThrow()
            .getOrDefault(id, false)
    }.rethrowIfCancelled()

    /**
     * 호출한 코루틴이 취소됐으면 실패 결과로 바꾸지 않고 취소를 그대로 던진다 — 호출자가 getOrElse로 빈 맵을 받아
     * 취소된 조회의 결과를 계속 쓰지 않게 한다(RemoteSearchRepository와 같은 규칙)
     */
    private suspend fun <T> Result<T>.rethrowIfCancelled(): Result<T> =
        onFailure { if (it is CancellationException) currentCoroutineContext().ensureActive() }
}
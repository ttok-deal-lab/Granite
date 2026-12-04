package com.estateslug.slug.data.network.search

import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.user.RemoteUserDataRepository
import com.estateslug.slug.data.network.user.UserPrivateService
import com.estateslug.slug.domain.user.GetFavoriteStatusUseCase
import com.estateslug.slug.testutil.FakePreferencesDataStore
import com.estateslug.slug.testutil.RecordingSearchService
import com.estateslug.slug.testutil.createRemoteSearchRepository
import com.estateslug.slug.testutil.itemResponse
import com.estateslug.slug.testutil.pageResponse
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** getProductListByCursor·searchAutoComplete·관심 상태 조회의 결과 포장 — 실패는 Result로 돌려주되, 호출한 코루틴이 취소됐으면 취소로 끝낸다 */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoteSearchRepositoryTest {

    private val service = RecordingSearchService()
    private val repository = createRemoteSearchRepository(service)

    @Test
    fun `성공하면 총계를 담은 Result를 돌려준다`() = runTest {
        service.enqueueHit(42)

        val result = repository.getProductListByCursor("", SearchQuery())

        assertEquals(42L, result.getOrThrow().totalCount)
    }

    @Test
    fun `네트워크 오류는 던지지 않고 실패 Result로 돌려준다`() = runTest {
        val error = IOException("가짜 네트워크 오류")
        service.enqueueFailure(error)

        val result = repository.getProductListByCursor("", SearchQuery())

        assertTrue(result.isFailure)
        assertSame(error, result.exceptionOrNull())
    }

    @Test
    fun `호출한 코루틴이 취소되면 실패 Result를 돌려주지 않고 거기서 끝난다`() = runTest {
        service.enqueueGate()
        var returned = false
        val job = launch {
            repository.getProductListByCursor("", SearchQuery())
            // 취소를 실패 Result로 바꿔 돌려주면 이 줄이 실행된다
            returned = true
        }
        runCurrent()
        assertEquals(1, service.calls.size)

        job.cancel()
        advanceUntilIdle()

        assertTrue(job.isCancelled)
        assertFalse(returned)
    }

    @Test
    fun `자동완성도 호출한 코루틴이 취소되면 실패 Result를 돌려주지 않고 거기서 끝난다`() = runTest {
        service.enqueueAutoCompleteGate()
        var returned = false
        val job = launch {
            repository.searchAutoComplete("강남")
            returned = true
        }
        runCurrent()
        assertEquals(listOf("강남"), service.autoCompleteCalls)

        job.cancel()
        advanceUntilIdle()

        assertTrue(job.isCancelled)
        assertFalse(returned)
    }

    @Test
    fun `관심 상태 조회 중에 취소되면 빈 관심 맵으로 목록을 돌려주지 않고 거기서 끝난다(F33)`() = runTest {
        val local = LocalUserDataRepository(FakePreferencesDataStore())
        local.setUserId("user-1")
        val privateService = mockk<UserPrivateService>()
        coEvery { privateService.getFavoriteStatusByIds(any(), any()) } coAnswers { awaitCancellation() }
        val repository = RemoteSearchRepository(
            searchService = service,
            getFavoriteStatusUseCase = GetFavoriteStatusUseCase(
                localUserDataRepository = local,
                remoteUserDataRepository = RemoteUserDataRepository(mockk(), privateService),
            ),
        )
        service.enqueue(pageResponse(count = 1, items = listOf(itemResponse("a1"))))
        var returned = false
        val job = launch {
            repository.getProductListByCursorWithFavorites("", SearchQuery())
            // 관심 조회의 취소를 실패로 삼켜 빈 맵으로 이어 가면 이 줄이 실행된다
            returned = true
        }
        runCurrent()
        assertEquals(1, service.calls.size)

        job.cancel()
        advanceUntilIdle()

        assertTrue(job.isCancelled)
        assertFalse(returned)
    }

    @Test
    fun `코루틴이 살아 있는데 올라온 CancellationException은 실패 Result로 돌려준다`() = runTest {
        val stray = CancellationException("취소되지 않았는데 올라온 예외")
        service.enqueueFailure(stray)

        val result = repository.getProductListByCursor("", SearchQuery())

        assertTrue(result.isFailure)
        assertSame(stray, result.exceptionOrNull())
    }
}

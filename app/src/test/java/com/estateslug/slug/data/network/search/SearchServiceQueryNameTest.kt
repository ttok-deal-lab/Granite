package com.estateslug.slug.data.network.search

import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.http.Query

/**
 * 서버로 나가는 쿼리 이름을 고정한다. RecordingSearchService는 인자 값만 기록해서 이름이 틀려도 다른 테스트는 통과한다 —
 * 실제로 "varificationStatus"(오타)로 보내는 동안 서버가 인증 필터를 무시했다(F34).
 */
class SearchServiceQueryNameTest {

    @Test
    fun `search의 쿼리 이름은 서버 명세 그대로다 - 인증 여부는 verificationStatus`() {
        val method = SearchService::class.java.declaredMethods.single { it.name == "search" }

        // suspend 함수의 마지막 인자(Continuation)는 애너테이션이 없어 빠진다
        val queryNames = method.parameterAnnotations.mapNotNull { annotations ->
            annotations.filterIsInstance<Query>().singleOrNull()?.value
        }

        assertEquals(
            listOf(
                "keyword",
                "region",
                "district",
                "buildType",
                "auctionFailCount",
                "verificationStatus",
                "minimumPrice",
                "maximumPrice",
                "nextCursor",
                "soldOutStatus",
                "sort",
            ),
            queryNames,
        )
    }
}

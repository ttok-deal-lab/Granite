package com.estateslug.slug.data.network.search

/**
 * 매물 목록·개수 조회 조건.
 * 기본값(keyword "unknown", district "unkwon" 오타 포함)은 서버가 받는 값 그대로 둔다(서버 확인 전까지 변경 금지).
 */
data class SearchQuery(
    val keyword: String = "unknown",
    val region: Region = Region.ALL,
    val district: String = "unkwon",
    val buildType: List<BuildType> = listOf(BuildType.ALL),
    val auctionFailCount: List<AuctionFailCount> = listOf(
        AuctionFailCount.ALL
    ),
    val verificationStatus: VerificationStatus = VerificationStatus.ALL,
    val minimumPrice: Long = -1,
    val maximumPrice: Long = -1,
    val soldOutStatus: SoldOutStatus = SoldOutStatus.ALL,
    val sort: Sort = Sort.LATEST_REGISTERED,
)

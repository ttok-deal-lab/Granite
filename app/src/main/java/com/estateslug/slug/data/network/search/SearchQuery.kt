package com.estateslug.slug.data.network.search

/**
 * 매물 목록·개수 조회 조건.
 * 기본값은 현재 서버로 보내는 값을 그대로 둔다(keyword "unknown", district "unkwon" 오타 포함). 서버가 이 값을
 * 어떻게 해석하는지 확인하기 전까지 바꾸지 않는다.
 */
data class SearchQuery(
    val keyword: String = "unknown",
    val region: Region = Region.ALL,
    val district: String = "unkwon",
    val buildType: List<BuildType> = listOf(BuildType.ALL),
    val auctionFailCount: List<AuctionFailCount> = listOf(AuctionFailCount.ALL),
    val verificationStatus: VerificationStatus = VerificationStatus.ALL,
    val minimumPrice: Long = -1,
    val maximumPrice: Long = -1,
    val soldOutStatus: SoldOutStatus = SoldOutStatus.ALL,
    val sort: Sort = Sort.LATEST_REGISTERED,
)

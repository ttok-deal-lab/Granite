package com.estateslug.slug.data.network.search

/**
 * 매물 목록·개수 조회 조건.
 * 기본값은 현재 서버로 보내는 값을 그대로 둔다(keyword "unknown", district "unkwon" 오타 포함).
 * dev 서버에서 district "unkwon"·"unknown"·"ALL"·빈 값이 모두 같은 결과를 돌려줌을 확인했다(F10) — 값은 그대로 둔다.
 * 인증 여부는 쿼리 이름이 "verificationStatus"여야 서버가 읽는다. 예전 이름 "varificationStatus"(오타)는
 * 서버가 무시해서 VERIFIED로 보내도 전체(ALL)와 같은 결과였다(F34, dev 서버 확인).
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

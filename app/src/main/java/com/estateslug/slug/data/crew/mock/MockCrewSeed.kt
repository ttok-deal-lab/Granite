package com.estateslug.slug.data.crew.mock

import com.estateslug.slug.data.crew.mock.MockCrewRepository.Companion.at
import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewAuthor
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewLeader
import com.estateslug.slug.domain.crew.CrewPeriod
import com.estateslug.slug.domain.crew.CrewPlace
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRegion
import com.estateslug.slug.domain.crew.CrewReply
import com.estateslug.slug.domain.crew.CrewReport
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewReview
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderReport
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * mock 저장소의 처음 상태. 문구 일부는 Figma 시안(1686:3393, 1822:14886)의 예시를 그대로 썼다.
 * 인물·크루는 모두 가상이다.
 */
internal class MockCrewSeed(private val today: LocalDate, private val now: LocalDateTime) {

    private val allItems = CrewAnalysisItem.entries.toList()

    private val jamsil = CrewLeader("leader-jamsil", "잠실 발품러", "아파트 투자 10년 차 · 공인중개사")
    private val gwanak = CrewLeader("leader-gwanak", "관악 재개발 연구소", "재개발·재건축 전문 공인중개사")
    private val sillim = CrewLeader("leader-sillim", "신림 부동산 스터디", "역세권 소형 아파트 투자자")
    private val mapo = CrewLeader("leader-mapo", "마포 시세 읽는 사람", "시세 분석 크루장")

    fun crews(): List<Crew> = listOf(
        crew(
            id = "crew-jamsil",
            title = "발품으로 1억 버는 서울 경기 아파트 임장 모임",
            introduction = "임장 구하시나요? 전문가와 함께 해요\n임장으로 아파트 구해 1억 버는게 목표입니다\n벌써 10회차입니다. 얼른 참가하세요~",
            region = CrewRegion("서울", "송파구"),
            place = CrewPlace("서울 송파구 올림픽로 265", "잠실역 2번 출구", 37.5133, 127.1001),
            meetingAt = at(today.plusDays(12), 10),
            period = CrewPeriod(today.minusDays(6), today.plusDays(4)),
            capacity = 10, participants = 5, fee = 20_000, items = allItems,
            leader = jamsil, status = CrewStatus.RECRUITING, commentCount = 2,
        ),
        crew(
            id = RACE_CREW_ID,
            title = "을지로 오피스 상권 임장 — 마지막 한 자리",
            introduction = "퇴근 후 을지로 오피스 상권을 함께 걸어요.\n점심·저녁 유동 인구 차이를 직접 세어 봅니다.",
            region = CrewRegion("서울", "중구"),
            place = CrewPlace("서울 중구 을지로 100", "을지로3가역 5번 출구", 37.5663, 126.9913),
            meetingAt = at(today.plusDays(7), 18, 30),
            period = CrewPeriod(today.minusDays(4), today.plusDays(2)),
            capacity = 10, participants = 9, fee = 20_000, items = listOf(CrewAnalysisItem.COMMERCIAL),
            leader = jamsil, status = CrewStatus.RECRUITING,
        ),
        crew(
            id = "crew-bongcheon-redev",
            title = "관악구 봉천동 재개발 구역 임장",
            introduction = "봉천동 재개발 구역의 사업 단계와 주변 시세를 함께 봅니다.",
            region = CrewRegion("서울", "관악구"),
            place = CrewPlace("서울 관악구 관악로 1", "서울대입구역 3번 출구", 37.4812, 126.9527),
            meetingAt = at(today.plusDays(9), 14),
            period = CrewPeriod(today.minusDays(3), today.plusDays(5)),
            capacity = 8, participants = 2, fee = 30_000,
            items = listOf(CrewAnalysisItem.COMMERCIAL, CrewAnalysisItem.PRICE),
            leader = gwanak, status = CrewStatus.RECRUITING,
        ),
        crew(
            id = "crew-sillim",
            title = "신림선 역세권 소형 아파트 임장",
            introduction = "신림선 개통 뒤 달라진 역세권 소형 아파트를 둘러봅니다.",
            region = CrewRegion("서울", "관악구"),
            place = CrewPlace("서울 관악구 신림로 330", "신림역 4번 출구", 37.4842, 126.9297),
            meetingAt = at(today.plusDays(10), 10, 30),
            period = CrewPeriod(today.minusDays(7), today.plusDays(3)),
            capacity = 10, participants = 6, fee = 15_000,
            items = listOf(CrewAnalysisItem.INFRA, CrewAnalysisItem.PRICE, CrewAnalysisItem.SCHOOL),
            leader = sillim, status = CrewStatus.RECRUITING, myRole = CrewRole.MEMBER, commentCount = 1,
        ),
        crew(
            id = "crew-seongsu",
            title = "성수동 카페거리 상권 분석 크루",
            introduction = "성수동 카페거리의 임대료와 공실을 함께 확인합니다.",
            region = CrewRegion("서울", "성동구"),
            place = CrewPlace("서울 성동구 아차산로 100", "성수역 3번 출구", 37.5446, 127.0557),
            meetingAt = at(today.plusDays(5), 11),
            period = CrewPeriod(today.minusDays(10), today.minusDays(1)),
            capacity = 10, participants = 10, fee = 20_000, items = listOf(CrewAnalysisItem.COMMERCIAL),
            leader = mapo, status = CrewStatus.CLOSED,
        ),
        crew(
            id = "crew-ahyeon",
            title = "마포 아현 뉴타운 시세 분석 임장",
            introduction = "아현 뉴타운 대장 단지의 시세 흐름을 현장에서 확인해요.",
            region = CrewRegion("서울", "마포구"),
            place = CrewPlace("서울 마포구 신촌로 270", "아현역 1번 출구", 37.5573, 126.9560),
            meetingAt = at(today.plusDays(18), 10),
            period = CrewPeriod(today.plusDays(2), today.plusDays(9)),
            capacity = 12, participants = 0, fee = 25_000,
            items = listOf(CrewAnalysisItem.PRICE, CrewAnalysisItem.SCHOOL),
            leader = mapo, status = CrewStatus.UPCOMING, alarmCount = 12,
        ),
        crew(
            id = "crew-bundang",
            title = "분당 학군지 아파트 임장",
            introduction = "수내·서현 학원가와 학군지 아파트를 함께 걸어요.",
            region = CrewRegion("경기", "성남시 분당구"),
            place = CrewPlace("경기 성남시 분당구 황새울로 360", "서현역 3번 출구", 37.3850, 127.1234),
            meetingAt = at(today.plusDays(20), 10),
            period = CrewPeriod(today.plusDays(3), today.plusDays(10)),
            capacity = 10, participants = 0, fee = 20_000,
            items = listOf(CrewAnalysisItem.SCHOOL, CrewAnalysisItem.INFRA),
            leader = sillim, status = CrewStatus.UPCOMING, isAlarmOn = true, alarmCount = 7,
        ),
        crew(
            id = FINISHED_CREW_ID,
            title = "관악구 봉천동 일대 임장",
            introduction = "봉천동 일대 구축 아파트와 역세권을 함께 둘러봤어요.",
            region = CrewRegion("서울", "관악구"),
            place = CrewPlace("서울 관악구 봉천로 400", "봉천역 2번 출구", 37.4825, 126.9416),
            meetingAt = at(today.minusDays(7), 10),
            period = CrewPeriod(today.minusDays(20), today.minusDays(10)),
            capacity = 10, participants = 8, fee = 20_000, items = allItems,
            leader = gwanak, status = CrewStatus.FINISHED, myRole = CrewRole.MEMBER,
        ),
        crew(
            id = PURCHASED_CREW_ID,
            title = "노량진 뉴타운 임장",
            introduction = "노량진 뉴타운 구역별 진행 상황을 함께 봤어요.",
            region = CrewRegion("서울", "동작구"),
            place = CrewPlace("서울 동작구 노량진로 100", "노량진역 1번 출구", 37.5139, 126.9424),
            meetingAt = at(today.minusDays(14), 10),
            period = CrewPeriod(today.minusDays(30), today.minusDays(17)),
            capacity = 8, participants = 8, fee = 20_000,
            items = listOf(CrewAnalysisItem.PRICE, CrewAnalysisItem.INFRA),
            leader = jamsil, status = CrewStatus.FINISHED, myRole = CrewRole.MEMBER,
        ),
    )

    fun comments(): Map<String, List<CrewComment>> {
        val jamsilLeader = CrewAuthor(jamsil.id, jamsil.name, CrewRole.LEADER)
        val sillimLeader = CrewAuthor(sillim.id, sillim.name, CrewRole.LEADER)
        return mapOf(
            "crew-jamsil" to listOf(
                CrewComment(
                    id = "cm-1",
                    author = CrewAuthor("user-slug", "민달팽이", CrewRole.MEMBER),
                    content = "안녕하세요 초보자인데 잘 부탁드립니다!",
                    createdAt = now.minusMinutes(2),
                    replies = listOf(CrewReply("rp-1", jamsilLeader, "잘부탁드립니다 ☺️", now.minusMinutes(1))),
                ),
                CrewComment(
                    id = "cm-2",
                    author = CrewAuthor("user-hong", "홍길동입니다", CrewRole.GUEST),
                    content = "상권분석은 필요없는데 그 부분 진행하실 때 잠깐 빠져도되나요? 돈은 그대로 냈습니다",
                    createdAt = now.minusMinutes(2),
                    replies = listOf(CrewReply("rp-2", jamsilLeader, "넵 상관없습니다~", now.minusMinutes(1))),
                ),
            ),
            "crew-sillim" to listOf(
                CrewComment(
                    id = "cm-3",
                    author = CrewAuthor("user-kim", "역세권러버", CrewRole.MEMBER),
                    content = "주차가 가능한가요?",
                    createdAt = now.minusHours(3),
                    replies = listOf(CrewReply("rp-3", sillimLeader, "대중교통 이용을 권해요!", now.minusHours(2))),
                ),
            ),
        )
    }

    fun boards(crews: List<Crew>): Map<String, CrewReportBoard> {
        val base = crews.associate { it.id to emptyBoard(it.id) }
        val gwanakLeader = CrewAuthor(gwanak.id, gwanak.name, CrewRole.LEADER)
        val finished = emptyBoard(FINISHED_CREW_ID).copy(
            leaderReport = publishedLeaderReport("봉천동 임장보고서(크루장).pdf", likes = 12, purchased = false),
            memberReports = listOf(
                CrewReport(
                    id = "rpt-slug", owner = CrewAuthor("user-slug", "민달팽이", CrewRole.MEMBER),
                    fileName = "봉천동 임장보고서.pdf", isPublic = true, likeCount = 4, isLiked = false,
                    uploadedAt = now.minusDays(5),
                    feedback = CrewReply("fb-1", gwanakLeader, "아주 잘 작성하셨습니다!", now.minusDays(4)),
                ),
                CrewReport(
                    id = "rpt-hong", owner = CrewAuthor("user-hong", "홍길동입니다", CrewRole.MEMBER),
                    fileName = "봉천동 임장보고서.pdf", isPublic = true, likeCount = 1, isLiked = false,
                    uploadedAt = now.minusDays(5),
                    feedback = CrewReply(
                        "fb-2", gwanakLeader, "이런저런 부분이 조금 더 보완이 필요할 것 같아요", now.minusDays(4),
                    ),
                ),
            ),
        )
        val purchased = emptyBoard(PURCHASED_CREW_ID).copy(
            leaderReport = publishedLeaderReport("노량진 뉴타운 임장보고서(크루장).pdf", likes = 21, purchased = true),
            myReport = CrewReport(
                id = "rpt-me", owner = CrewAuthor(MockCrewRepository.ME_ID, MockCrewRepository.ME_NAME, CrewRole.MEMBER),
                fileName = "노량진 임장보고서.pdf", isPublic = true, likeCount = 3, isLiked = false,
                uploadedAt = now.minusDays(10), feedback = null,
            ),
        )
        return base + (FINISHED_CREW_ID to finished) + (PURCHASED_CREW_ID to purchased)
    }

    fun reviews(): Map<String, List<CrewReview>> = mapOf(
        PURCHASED_CREW_ID to listOf(
            CrewReview(
                "rv-1", CrewAuthor("user-slug", "민달팽이", CrewRole.MEMBER), ReviewSatisfaction.GOOD,
                "구역별로 설명을 들으니 이해가 쉬웠어요.", now.minusDays(12),
            ),
            CrewReview(
                "rv-2", CrewAuthor("user-hong", "홍길동입니다", CrewRole.MEMBER), ReviewSatisfaction.NORMAL,
                "코스가 조금 길었지만 알찼습니다.", now.minusDays(12),
            ),
        ),
    )

    fun emptyBoard(crewId: String) = CrewReportBoard(
        crewId = crewId,
        templateFileName = "임장보고서_템플릿.docx",
        leaderReport = LeaderReport(
            status = LeaderReportStatus.WRITING, fileName = null, price = LEADER_REPORT_PRICE,
            memberPrice = memberPrice(LEADER_REPORT_PRICE), isPurchased = false, likeCount = 0, isLiked = false,
        ),
        myReport = null,
        memberReports = emptyList(),
    )

    private fun publishedLeaderReport(fileName: String, likes: Int, purchased: Boolean) = LeaderReport(
        status = LeaderReportStatus.PUBLISHED, fileName = fileName, price = LEADER_REPORT_PRICE,
        memberPrice = memberPrice(LEADER_REPORT_PRICE), isPurchased = purchased, likeCount = likes, isLiked = false,
    )

    private fun memberPrice(price: Int) = price * (100 - CrewPolicy.MEMBER_REPORT_DISCOUNT_PERCENT) / 100

    private fun crew(
        id: String,
        title: String,
        introduction: String,
        region: CrewRegion,
        place: CrewPlace,
        meetingAt: LocalDateTime,
        period: CrewPeriod,
        capacity: Int,
        participants: Int,
        fee: Int,
        items: List<CrewAnalysisItem>,
        leader: CrewLeader,
        status: CrewStatus,
        myRole: CrewRole = CrewRole.GUEST,
        isAlarmOn: Boolean = false,
        alarmCount: Int = 0,
        commentCount: Int = 0,
    ) = Crew(
        id = id, title = title, introduction = introduction, region = region, place = place,
        meetingAt = meetingAt, recruitPeriod = period, capacity = capacity, participantCount = participants,
        fee = fee, analysisItems = items, analysisNotes = items.associateWith { NOTES.getValue(it) },
        leader = leader, status = status, myRole = myRole, isAlarmOn = isAlarmOn, alarmCount = alarmCount,
        commentCount = commentCount,
        meetingEndAt = meetingAt.plusHours(MEETING_HOURS),
        operationNotice = NOTICE,
        propertyIds = properties.take(2).map { it.id },
    )

    companion object {
        const val RACE_CREW_ID = "crew-euljiro"
        const val FINISHED_CREW_ID = "crew-bongcheon"
        const val PURCHASED_CREW_ID = "crew-noryangjin"
        const val LEADER_REPORT_PRICE = 12_000
        private const val MEETING_HOURS = 3L
        private const val NOTICE = "편한 운동화와 물을 챙겨 주세요. 비가 오면 우산을 준비해 주세요."

        /** 대상 매물로 고를 관심 매물 mock. 실제로는 관심 매물 API를 쓴다 */
        val properties = listOf(
            CrewProperty("9001", "잠실 리센츠", "서울 송파구 올림픽로 135"),
            CrewProperty("9002", "봉천 두산아파트", "서울 관악구 봉천로 400"),
            CrewProperty("9003", "신림 푸르지오", "서울 관악구 신림로 330"),
            CrewProperty("9004", "성수 트리마제", "서울 성동구 왕십리로 16"),
            CrewProperty("9005", "아현 래미안푸르지오", "서울 마포구 마포대로 195"),
        )

        private val NOTES = mapOf(
            CrewAnalysisItem.COMMERCIAL to "역 출구부터 대로변 1층 상가의 업종과 공실을 함께 세어 봅니다.",
            CrewAnalysisItem.INFRA to "마트·병원·공원까지 걸어서 가는 시간을 재 봅니다.",
            CrewAnalysisItem.PRICE to "최근 실거래가와 호가 차이를 단지별로 비교합니다.",
            CrewAnalysisItem.SCHOOL to "배정 초등학교와 학원가 동선을 확인합니다.",
        )

        /** 주소 검색·좌표 변환 mock 결과. 실제로는 카카오 로컬 API를 쓴다 */
        val addresses = listOf(
            AddressResult("서울 송파구 올림픽로 265", "서울 송파구 잠실동 179", 37.5133, 127.1001),
            AddressResult("서울 관악구 관악로 1", "서울 관악구 신림동 56-1", 37.4812, 126.9527),
            AddressResult("서울 관악구 봉천로 400", "서울 관악구 봉천동 1718", 37.4825, 126.9416),
            AddressResult("서울 관악구 신림로 330", "서울 관악구 신림동 1433-38", 37.4842, 126.9297),
            AddressResult("서울 성동구 아차산로 100", "서울 성동구 성수동2가 289-10", 37.5446, 127.0557),
            AddressResult("서울 마포구 신촌로 270", "서울 마포구 아현동 613", 37.5573, 126.9560),
            AddressResult("서울 중구 을지로 100", "서울 중구 을지로2가 199-38", 37.5663, 126.9913),
            AddressResult("서울 동작구 노량진로 100", "서울 동작구 노량진동 13-8", 37.5139, 126.9424),
            AddressResult("서울 서대문구 연희로2길 76", "서울 서대문구 창천동 376", 37.5591, 126.9366),
            AddressResult("경기 성남시 분당구 황새울로 360", "경기 성남시 분당구 서현동 263", 37.3850, 127.1234),
            AddressResult("경기 성남시 분당구 판교역로 235", "경기 성남시 분당구 삼평동 681", 37.4020, 127.1086),
            AddressResult("제주 제주시 첨단로 242", "제주 제주시 영평동 2181", 33.4507, 126.5707),
        )
    }
}

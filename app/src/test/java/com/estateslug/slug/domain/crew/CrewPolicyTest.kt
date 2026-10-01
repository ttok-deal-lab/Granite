package com.estateslug.slug.domain.crew

import com.estateslug.slug.data.crew.mock.MockCrewSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CrewPolicyTest {

    private val today = LocalDate.of(2026, 9, 29)
    private val base = MockCrewSeed(today, LocalDateTime.of(2026, 9, 29, 10, 0)).crews().first { it.id == "crew-jamsil" }

    @Test
    fun `성사 기준은 정원의 50퍼센트 올림`() {
        assertEquals(5, base.copy(capacity = 10).successThreshold)
        assertEquals(5, base.copy(capacity = 9).successThreshold)
        assertEquals(1, base.copy(capacity = 2).successThreshold)
        assertTrue(base.copy(capacity = 10, participantCount = 5).isSuccessReached)
        assertFalse(base.copy(capacity = 10, participantCount = 4).isSuccessReached)
    }

    @Test
    fun `서버가 성사 인원을 주면 그 값을 쓴다`() {
        assertEquals(3, base.copy(capacity = 10, requiredParticipants = 3).successThreshold)
        assertTrue(base.copy(capacity = 10, requiredParticipants = 3, participantCount = 3).isSuccessReached)
    }

    @Test
    fun `작성 중에는 모두, 모집을 시작한 뒤에는 일정만 고친다`() {
        val leader = base.copy(myRole = CrewRole.LEADER)
        assertEquals(CrewEditScope.FULL, CrewPolicy.editScope(leader.copy(status = CrewStatus.DRAFT), today))
        assertEquals(CrewEditScope.SCHEDULE, CrewPolicy.editScope(leader.copy(status = CrewStatus.RECRUITING), today))
        assertEquals(CrewEditScope.SCHEDULE, CrewPolicy.editScope(leader.copy(status = CrewStatus.CLOSED), today))
        assertEquals(CrewEditScope.NONE, CrewPolicy.editScope(leader.copy(status = CrewStatus.FINISHED), today))
        assertEquals(CrewEditScope.NONE, CrewPolicy.editScope(base.copy(status = CrewStatus.DRAFT), today))
    }

    @Test
    fun `카드가 보이는 모집 3일 전부터는 모집예정 크루를 수정할 수 없다`() {
        val upcoming = base.copy(status = CrewStatus.UPCOMING, myRole = CrewRole.LEADER)
        assertEquals(CrewEditScope.FULL, CrewPolicy.editScope(upcoming.withStart(today.plusDays(4)), today))
        assertEquals(CrewEditScope.NONE, CrewPolicy.editScope(upcoming.withStart(today.plusDays(3)), today))
    }

    @Test
    fun `모집 마감일은 3일 뒤부터 29일 뒤까지, 임장 전날까지 고른다`() {
        assertEquals(today.plusDays(3)..today.plusDays(29), CrewPolicy.recruitEndRange(today, null))
        assertEquals(today.plusDays(3)..today.plusDays(9), CrewPolicy.recruitEndRange(today, today.plusDays(10)))
        // 임장이 4일 뒤면 마감은 3일 뒤 하루뿐, 3일 뒤면 고를 날이 없다
        assertEquals(today.plusDays(3)..today.plusDays(3), CrewPolicy.recruitEndRange(today, today.plusDays(4)))
        assertNull(CrewPolicy.recruitEndRange(today, today.plusDays(3)))
    }

    @Test
    fun `임장 날짜는 모집 마감 다음 날부터 고른다`() {
        assertEquals(today.plusDays(4), CrewPolicy.firstMeetingDate(today, null))
        assertEquals(today.plusDays(11), CrewPolicy.firstMeetingDate(today, today.plusDays(10)))
        // 오래된 마감일이 남아 있어도 가장 이른 마감일보다 앞서지 않는다
        assertEquals(today.plusDays(4), CrewPolicy.firstMeetingDate(today, today.minusDays(1)))
    }

    @Test
    fun `모집 시작은 대상 매물이 있고 마감일이 범위 안일 때만`() {
        val draft = base.copy(
            status = CrewStatus.DRAFT,
            myRole = CrewRole.LEADER,
            meetingAt = today.plusDays(20).atTime(10, 0),
            recruitPeriod = CrewPeriod(null, today.plusDays(5)),
            propertyIds = listOf("1"),
        )
        assertTrue(CrewPolicy.canPublish(draft, today))
        assertFalse(CrewPolicy.canPublish(draft.copy(propertyIds = emptyList()), today))
        assertFalse(CrewPolicy.canPublish(draft.copy(recruitPeriod = CrewPeriod(null, today.plusDays(2))), today))
        assertFalse(CrewPolicy.canPublish(draft.copy(status = CrewStatus.RECRUITING), today))
        assertFalse(CrewPolicy.canPublish(draft.copy(myRole = CrewRole.GUEST), today))
    }

    @Test
    fun `임장 완료는 성사된 크루의 임장 날부터`() {
        val closed = base.copy(status = CrewStatus.CLOSED, myRole = CrewRole.LEADER)
        assertTrue(CrewPolicy.canComplete(closed.copy(meetingAt = today.atTime(10, 0)), today))
        assertFalse(CrewPolicy.canComplete(closed.copy(meetingAt = today.plusDays(1).atTime(10, 0)), today))
        assertFalse(CrewPolicy.canComplete(closed.copy(status = CrewStatus.RECRUITING, meetingAt = today.atTime(10, 0)), today))
    }

    @Test
    fun `모집예정 크루는 모집 3일 전부터 목록에 보인다`() {
        val upcoming = base.copy(status = CrewStatus.UPCOMING)
        assertTrue(CrewPolicy.isListed(upcoming.withStart(today.plusDays(3)), today))
        assertFalse(CrewPolicy.isListed(upcoming.withStart(today.plusDays(4)), today))
        assertTrue(CrewPolicy.isListed(base.copy(status = CrewStatus.RECRUITING), today))
    }

    @Test
    fun `참가 취소는 크루원이 임장 3일 전까지만 할 수 있다`() {
        val member = base.copy(myRole = CrewRole.MEMBER, status = CrewStatus.RECRUITING)
        assertTrue(CrewPolicy.canCancelParticipation(member.copy(meetingAt = today.plusDays(3).atTime(10, 0)), today))
        assertFalse(CrewPolicy.canCancelParticipation(member.copy(meetingAt = today.plusDays(2).atTime(10, 0)), today))
        assertFalse(CrewPolicy.canCancelParticipation(member.copy(myRole = CrewRole.GUEST), today))
        assertFalse(CrewPolicy.canCancelParticipation(member.copy(status = CrewStatus.FINISHED), today))
    }

    @Test
    fun `만들 때 상태는 모집 시작일로 정한다`() {
        assertEquals(CrewStatus.UPCOMING, CrewPolicy.statusFor(CrewPeriod(today.plusDays(1), today.plusDays(5)), today))
        assertEquals(CrewStatus.RECRUITING, CrewPolicy.statusFor(CrewPeriod(today, today.plusDays(5)), today))
        assertEquals(CrewStatus.RECRUITING, CrewPolicy.statusFor(CrewPeriod(null, today.plusDays(5)), today))
    }

    @Test
    fun `크루장 댓글에는 대댓글이 없고 나머지 댓글에는 크루장만 단다`() {
        val now = LocalDateTime.of(2026, 9, 29, 10, 0)
        val memberComment = CrewComment("c", CrewAuthor("u", "크루원", CrewRole.MEMBER), "질문", now, emptyList())
        val leaderComment = memberComment.copy(author = CrewAuthor("l", "크루장", CrewRole.LEADER))
        assertTrue(memberComment.canReply(CrewRole.LEADER))
        assertFalse(memberComment.canReply(CrewRole.MEMBER))
        assertFalse(memberComment.canReply(CrewRole.GUEST))
        assertFalse(leaderComment.canReply(CrewRole.LEADER))
    }

    @Test
    fun `보고서는 임장이 끝난 뒤에만 올린다`() {
        assertTrue(CrewPolicy.canUploadReport(base.copy(status = CrewStatus.FINISHED)))
        assertFalse(CrewPolicy.canUploadReport(base.copy(status = CrewStatus.CLOSED)))
        assertFalse(CrewPolicy.canUploadReport(base.copy(status = CrewStatus.RECRUITING)))
    }

    @Test
    fun `마감된 크루는 모집기간 안에서만 참가 취소 뒤 다시 모집한다`() {
        val closed = base.copy(status = CrewStatus.CLOSED, recruitPeriod = CrewPeriod(today.minusDays(5), today))
        assertEquals(CrewStatus.RECRUITING, CrewPolicy.statusAfterCancel(closed, today))
        assertEquals(CrewStatus.CLOSED, CrewPolicy.statusAfterCancel(closed, today.plusDays(1)))
        assertEquals(CrewStatus.RECRUITING, CrewPolicy.statusAfterCancel(base.copy(status = CrewStatus.RECRUITING), today))
    }

    private fun Crew.withStart(start: LocalDate) = copy(recruitPeriod = CrewPeriod(start, start.plusDays(5)))
}

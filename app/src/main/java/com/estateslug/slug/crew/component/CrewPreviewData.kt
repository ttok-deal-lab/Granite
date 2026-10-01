package com.estateslug.slug.crew.component

import com.estateslug.slug.data.crew.mock.MockCrewSeed
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewReportBoard
import java.time.LocalDate
import java.time.LocalDateTime

/** Compose Preview용 예시 데이터. mock 저장소의 처음 상태를 그대로 쓴다 */
internal object CrewPreviewData {
    private fun seed(today: LocalDate = LocalDate.now()) = MockCrewSeed(today, LocalDateTime.now())

    fun crews(today: LocalDate = LocalDate.now()): List<Crew> = seed(today).crews()

    fun crew(id: String = "crew-jamsil"): Crew = crews().first { it.id == id }

    fun comments(id: String = "crew-jamsil"): List<CrewComment> = seed().comments()[id].orEmpty()

    fun board(id: String = MockCrewSeed.FINISHED_CREW_ID): CrewReportBoard =
        seed().let { it.boards(it.crews())[id] ?: it.emptyBoard(id) }
}

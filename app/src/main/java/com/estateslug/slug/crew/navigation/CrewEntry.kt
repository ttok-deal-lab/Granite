package com.estateslug.slug.crew.navigation

import android.content.Context
import android.content.Intent
import com.estateslug.slug.crew.CrewActivity

/**
 * 탭 홈(메인 NavHost)에서 [CrewActivity]로 들어가는 입구. 나머지 크루 흐름(상세·신청·만들기·결제·보고서)은
 * 설정·검색처럼 별도 Activity의 NavHost에서 돈다 — 펼친 폴더블에서 메인의 매물 상세 페인 옆에 폼이 놓이지 않게.
 */
sealed interface CrewEntry {
    data class Detail(val crewId: String) : CrewEntry
    data object LeaderIntro : CrewEntry
    data object Create : CrewEntry
    data class ReportDetail(val crewId: String, val reportId: String) : CrewEntry

    fun toIntent(context: Context): Intent = Intent(context, CrewActivity::class.java).apply {
        when (val entry = this@CrewEntry) {
            is Detail -> {
                putExtra(EXTRA_ENTRY, KIND_DETAIL)
                putExtra(EXTRA_CREW_ID, entry.crewId)
            }

            LeaderIntro -> putExtra(EXTRA_ENTRY, KIND_LEADER_INTRO)
            Create -> putExtra(EXTRA_ENTRY, KIND_CREATE)
            is ReportDetail -> {
                putExtra(EXTRA_ENTRY, KIND_REPORT_DETAIL)
                putExtra(EXTRA_CREW_ID, entry.crewId)
                putExtra(EXTRA_REPORT_ID, entry.reportId)
            }
        }
    }

    companion object {
        private const val EXTRA_ENTRY = "crew_entry"
        private const val EXTRA_CREW_ID = "crew_id"
        private const val EXTRA_REPORT_ID = "report_id"
        private const val KIND_DETAIL = "detail"
        private const val KIND_LEADER_INTRO = "leader_intro"
        private const val KIND_CREATE = "create"
        private const val KIND_REPORT_DETAIL = "report_detail"

        fun from(intent: Intent?): CrewEntry {
            val crewId = intent?.getStringExtra(EXTRA_CREW_ID).orEmpty()
            return when (intent?.getStringExtra(EXTRA_ENTRY)) {
                KIND_LEADER_INTRO -> LeaderIntro
                KIND_CREATE -> Create
                KIND_REPORT_DETAIL -> ReportDetail(crewId, intent?.getStringExtra(EXTRA_REPORT_ID).orEmpty())
                else -> Detail(crewId)
            }
        }
    }
}

fun startCrewActivity(context: Context, entry: CrewEntry) {
    context.startActivity(entry.toIntent(context))
}

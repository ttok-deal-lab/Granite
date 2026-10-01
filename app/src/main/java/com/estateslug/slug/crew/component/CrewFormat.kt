package com.estateslug.slug.crew.component

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.estateslug.slug.R
import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewStatus
import java.text.NumberFormat
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale

/** 크루 화면의 숫자·날짜 표기. 형식 문자열은 strings_crew_common.xml에 둔다 */
object CrewFormat {
    private val numberFormat: NumberFormat = NumberFormat.getNumberInstance(Locale.KOREA)

    fun number(value: Int): String = numberFormat.format(value)

    @Composable
    fun won(amount: Int): String = stringResource(R.string.crew_won, number(amount))

    @Composable
    fun pattern(@StringRes patternRes: Int): DateTimeFormatter {
        val pattern = stringResource(patternRes)
        return remember(pattern) { DateTimeFormatter.ofPattern(pattern, Locale.KOREAN) }
    }

    @Composable
    fun format(value: TemporalAccessor, @StringRes patternRes: Int): String = pattern(patternRes).format(value)

    /** 댓글 시각: 방금 / n분 전 / n시간 전 / n일 전 / 일주일이 넘으면 날짜. 서버 시각이 한국 시각이라 지금도 서울 시각으로 잰다 */
    @Composable
    fun relative(time: LocalDateTime, now: LocalDateTime = LocalDateTime.now(CrewPolicy.ZONE)): String {
        val gap = Duration.between(time, now)
        return when {
            gap.toMinutes() < 1 -> stringResource(R.string.crew_time_just_now)
            gap.toHours() < 1 -> stringResource(R.string.crew_time_minutes, gap.toMinutes().toInt())
            gap.toDays() < 1 -> stringResource(R.string.crew_time_hours, gap.toHours().toInt())
            gap.toDays() < 7 -> stringResource(R.string.crew_time_days, gap.toDays().toInt())
            else -> format(time, R.string.crew_pattern_date_full)
        }
    }
}

@StringRes
fun CrewStatus.labelRes(): Int = when (this) {
    CrewStatus.DRAFT -> R.string.crew_status_draft
    CrewStatus.UPCOMING -> R.string.crew_status_upcoming
    CrewStatus.RECRUITING -> R.string.crew_status_recruiting
    CrewStatus.CLOSED -> R.string.crew_status_closed
    CrewStatus.FAILED -> R.string.crew_status_failed
    CrewStatus.CANCELED -> R.string.crew_status_canceled
    CrewStatus.FINISHED -> R.string.crew_status_finished
}

@StringRes
fun CrewAnalysisItem.labelRes(): Int = when (this) {
    CrewAnalysisItem.COMMERCIAL -> R.string.crew_analysis_commercial
    CrewAnalysisItem.INFRA -> R.string.crew_analysis_infra
    CrewAnalysisItem.PRICE -> R.string.crew_analysis_price
    CrewAnalysisItem.SCHOOL -> R.string.crew_analysis_school
}

/** 저장소 오류를 화면 문구로 바꾼다. 업무 오류가 아니면 일반 문구 */
@StringRes
fun Throwable.messageRes(): Int = when ((this as? CrewException)?.reason) {
    CrewException.Reason.NOT_FOUND -> R.string.crew_error_not_found
    CrewException.Reason.NOT_RECRUITING -> R.string.crew_error_not_recruiting
    CrewException.Reason.SEAT_TAKEN -> R.string.crew_error_seat_taken
    CrewException.Reason.ALREADY_JOINED -> R.string.crew_error_already_joined
    CrewException.Reason.NOT_ALLOWED -> R.string.crew_error_not_allowed
    CrewException.Reason.EDIT_LOCKED -> R.string.crew_error_edit_locked
    CrewException.Reason.CANCEL_LOCKED -> R.string.crew_error_cancel_locked
    CrewException.Reason.SCHEDULE_CONFLICT -> R.string.crew_error_schedule_conflict
    CrewException.Reason.PUBLISH_INVALID -> R.string.crew_error_publish_invalid
    CrewException.Reason.ALREADY_UPLOADED -> R.string.crew_error_already_uploaded
    CrewException.Reason.ALREADY_WRITTEN -> R.string.crew_error_already_written
    CrewException.Reason.FILE_TOO_LARGE -> R.string.crew_error_file_too_large
    CrewException.Reason.UNSUPPORTED_FILE -> R.string.crew_error_unsupported_file
    CrewException.Reason.PAYMENT_FAILED -> R.string.crew_error_payment_failed
    CrewException.Reason.NOT_PURCHASED -> R.string.crew_error_not_purchased
    CrewException.Reason.ALREADY_PURCHASED -> R.string.crew_error_already_purchased
    CrewException.Reason.TEMPLATE_NOT_READY -> R.string.crew_error_template_not_ready
    CrewException.Reason.UNSUPPORTED -> R.string.crew_error_unsupported
    null -> R.string.crew_error_generic
}

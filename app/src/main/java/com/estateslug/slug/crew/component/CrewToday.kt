package com.estateslug.slug.crew.component

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** 오늘 날짜. 자정이 지나면 다음 날을 다시 내보낸다 — 화면을 켜 둔 채 날이 바뀌어도 D-day가 하루 어긋나지 않게 */
fun Clock.todayFlow(): Flow<LocalDate> = flow {
    while (true) {
        val now = LocalDateTime.now(this@todayFlow)
        emit(now.toLocalDate())
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
        delay(Duration.between(now, nextMidnight).toMillis() + 1)
    }
}

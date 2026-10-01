package com.estateslug.slug.crew.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * 이 화면이 맨 위(RESUMED)일 때만 동작을 실행하는 가드.
 *
 * 전환 애니메이션(약 0.7초) 동안 나가는 화면의 버튼은 계속 눌린다. 그래서 [확인]을 빠르게 두 번 누르면 두 번 뒤로 가
 * Activity까지 닫혔다. 사람이 누른 이동에만 쓴다. 결제·생성 완료 같은 알림 처리에는 쓰지 않는다 — 앱이 뒤에 있을 때
 * 도착한 알림을 버리면 안 되기 때문이다.
 */
internal class ResumedGuard(private val owner: LifecycleOwner) {
    operator fun invoke(action: () -> Unit) {
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) action()
    }
}

/** 지금 화면(NavBackStackEntry)의 생명주기에 묶인 [ResumedGuard] */
@Composable
internal fun rememberResumedGuard(): ResumedGuard {
    val owner = LocalLifecycleOwner.current
    return remember(owner) { ResumedGuard(owner) }
}

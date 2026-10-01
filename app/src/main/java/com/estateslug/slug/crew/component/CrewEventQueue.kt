package com.estateslug.slug.crew.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext

/**
 * 화면이 한 번만 처리할 알림(완료·이동·안내) 통로.
 *
 * `MutableSharedFlow.tryEmit`은 받는 쪽이 없으면 값을 버린다. 결제(1.5초)·생성 요청 중에 회전·접기로 화면이 다시
 * 만들어지면 완료 알림이 사라져, 결제는 됐는데 결제 화면에 남는 일이 생겼다. 채널에 모아 두면 다시 붙은 화면이 받는다.
 * 화면에서는 [CollectCrewEvents]로 받는다.
 */
class CrewEventQueue<T> {
    private val channel = Channel<T>(Channel.BUFFERED)

    /** 알림마다 한 수집자에게 한 번만 간다 */
    val events: Flow<T> = channel.receiveAsFlow()

    fun send(event: T) {
        channel.trySend(event)
    }
}

/**
 * [events]를 화면에서 받는다. 보내는 쪽(ViewModel, Main)과 같은 턴에 바로 처리하도록 `Main.immediate`에서 모은다 —
 * 채널이 값을 넘긴 뒤 처리하기 전에 화면이 사라져 알림을 잃는 틈을 없앤다.
 */
@Composable
fun <T> CollectCrewEvents(events: Flow<T>, onEvent: (T) -> Unit) {
    val latestOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(events) {
        withContext(Dispatchers.Main.immediate) {
            events.collect { latestOnEvent(it) }
        }
    }
}

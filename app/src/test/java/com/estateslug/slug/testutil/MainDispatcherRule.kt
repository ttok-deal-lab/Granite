package com.estateslug.slug.testutil

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * viewModelScope(Dispatchers.Main.immediate)를 테스트 스케줄러에 묶는다.
 * `runTest(rule.dispatcher)`로 같은 스케줄러를 쓰면 debounce·delay를 advanceTimeBy로 진행할 수 있다.
 *
 * Unconfined가 아니라 StandardTestDispatcher를 쓴다 — launch가 즉시 실행되면
 * "생성 직후 요청 0건" 같은 순서·타이밍을 단언할 수 없다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

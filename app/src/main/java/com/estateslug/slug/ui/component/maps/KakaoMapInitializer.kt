package com.estateslug.slug.ui.component.maps

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.kakao.vectormap.KakaoMapSdk

/**
 * 카카오맵 SDK 초기화. 네이티브 라이브러리(libK3fAndroid.so)는 ABI 분할 APK에만 들어 있어서,
 * Play 밖에서 base APK만 설치하면 초기화가 예외를 던진다(Crashlytics ff117726, 11/05 에뮬레이터).
 * Application.onCreate에서 그대로 던지면 앱이 시작마다 죽으므로 실패를 기록만 하고 지도만 끈다.
 */
object KakaoMapInitializer {
    // 초기화 성공 여부 — false면 SlugMap이 지도 대신 안내 칸을 그린다
    var isReady: Boolean = false
        private set

    fun init(context: Context, appKey: String) {
        isReady = runCatching { KakaoMapSdk.init(context, appKey) }
            .onFailure { Firebase.crashlytics.recordException(it) }
            .isSuccess
    }
}

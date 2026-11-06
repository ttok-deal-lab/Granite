package com.estateslug.slug.firebase

import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics

/**
 * Crashlytics 사용자 ID는 서버 사용자 번호만 쓴다 — 이메일은 콘솔을 보는 모든 사람에게 보이므로 넣지 않는다.
 * Crashlytics는 사용자 ID를 앱 실행마다 새로 받으므로 로그인·자동 로그인 양쪽에서 [set]하고,
 * 세션 경계(로그아웃·탈퇴·세션 만료)에서 [clear]해 다음 계정의 크래시에 이전 사용자가 남지 않게 한다.
 */
object CrashlyticsUser {
    fun set(userId: String) = Firebase.crashlytics.setUserId(userId)

    fun clear() = Firebase.crashlytics.setUserId("")
}

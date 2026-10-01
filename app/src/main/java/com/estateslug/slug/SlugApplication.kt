package com.estateslug.slug

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.kakao.sdk.common.KakaoSdk
import com.kakao.vectormap.KakaoMapSdk
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.data.favorite.FavoriteStateStore
import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.data.network.AuthEventBus
import com.estateslug.slug.login.LogInActivity
import com.estateslug.slug.permission.PermissionRequestActivity
import com.estateslug.slug.ui.theme.ThemeModeManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import javax.inject.Inject

@HiltAndroidApp
class SlugApplication : Application() {

    @Inject
    lateinit var authEventBus: AuthEventBus

    @Inject
    lateinit var localUserDataRepository: LocalUserDataRepository

    @Inject
    lateinit var favoriteStateStore: FavoriteStateStore

    /** 세션 만료 때만 쓴다 — 앱 시작 때 크루 저장소·네트워크를 미리 만들지 않게 늦게 받는다 */
    @Inject
    lateinit var crewRepository: dagger.Lazy<CrewRepository>

    @Inject
    lateinit var themeModeManager: ThemeModeManager

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var currentActivityRef: WeakReference<Activity> = WeakReference(null)
    private var isHandlingExpiry = false

    override fun onCreate() {
        super.onCreate()
        //Kakao login init
        KakaoSdk.init(this, BuildConfig.KAKAO_APP_KEY)
        //Kakao maps init
        KakaoMapSdk.init(this, BuildConfig.KAKAO_APP_KEY)

        registerActivityLifecycleCallbacks(activityCallbacks)
        observeSessionExpired()
        // 설정의 화면 테마를 시스템의 앱 단위 야간 모드와 맞춘다(보통은 이미 같아 아무 일도 하지 않음)
        themeModeManager.syncSystemOnStart()
    }

    private val activityCallbacks = object : ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            currentActivityRef = WeakReference(activity)
        }

        override fun onActivityPaused(activity: Activity) {
            if (currentActivityRef.get() === activity) {
                currentActivityRef = WeakReference(null)
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private fun observeSessionExpired() {
        appScope.launch {
            authEventBus.events.collect {
                handleSessionExpired()
            }
        }
    }

    private suspend fun handleSessionExpired() {
        if (isHandlingExpiry) return
        isHandlingExpiry = true

        withContext(Dispatchers.IO) {
            localUserDataRepository.removeAllData()
        }
        favoriteStateStore.clear() // 세션 경계 — 다음 계정 관심 오버레이 오염 방지
        crewRepository.get().clear() // 세션 경계 — 다음 계정에 앞 계정의 크루가 보이지 않게

        val activity = currentActivityRef.get()
        Toast.makeText(
            activity ?: this,
            "세션이 만료되었습니다. 다시 로그인해주세요.",
            Toast.LENGTH_LONG,
        ).show()

        // 권한 인트로 화면이 떠 있으면 리다이렉트 생략 — 확인 시 아래의 로그인 화면으로 자연 복귀
        if (activity !is LogInActivity && activity !is PermissionRequestActivity) {
            val intent = Intent(this, LogInActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            activity?.finish()
        }

        delay(RESET_GUARD_DELAY_MS)
        isHandlingExpiry = false
    }

    companion object {
        private const val RESET_GUARD_DELAY_MS = 2000L
    }
}

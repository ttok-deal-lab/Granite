package com.estateslug.slug.crew

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.estateslug.slug.crew.navigation.CrewEntry
import com.estateslug.slug.crew.navigation.CrewNavHost
import com.estateslug.slug.main.rememberInnerCameraSafePadding
import com.estateslug.slug.ui.theme.SlugTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * 임장크루 하위 흐름(상세·크루장 신청·크루 만들기·결제·보고서·후기)을 담는 Activity. 설정·검색과 같은 구성:
 * edge-to-edge + 시스템 바·좌우 컷아웃·삼성 폴더블 카메라 여백 + 키보드 인셋.
 */
@AndroidEntryPoint
class CrewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val entry = CrewEntry.from(intent)
        setContent {
            SlugTheme {
                CrewActivityContent(entry = entry, onFinish = ::finish)
            }
        }
    }
}

@Composable
private fun CrewActivityContent(entry: CrewEntry, onFinish: () -> Unit) {
    val navController = rememberNavController()
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(rememberInnerCameraSafePadding()),
        contentWindowInsets = WindowInsets(0),
        containerColor = SlugTheme.colors.neutralInverted,
    ) { innerPadding ->
        CrewNavHost(
            navController = navController,
            entry = entry,
            onFinish = onFinish,
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .imePadding(),
        )
    }
}

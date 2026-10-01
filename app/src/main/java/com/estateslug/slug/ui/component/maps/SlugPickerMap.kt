package com.estateslug.slug.ui.component.maps

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.estateslug.slug.R
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraUpdateFactory
import kotlin.math.abs

/**
 * 가운데 핀을 두고 지도를 움직여 위치를 고르는 지도(임장크루 모임장소, 시안 1631:14712).
 * 핀은 지도 라벨이 아니라 화면 가운데에 고정된 이미지다 — 지도가 움직여도 핀 끝이 늘 지도 중심을 가리킨다.
 * 좌표→주소 변환은 호출부가 [onMoveEnd]에서 한다.
 *
 * @param latitude 지도 중심. 바깥에서 바뀌면(예: 이미 고른 주소로 시작) 카메라를 그 자리로 옮긴다.
 *   지도가 준비되면 이 위치로 [onMoveEnd]를 한 번 부른다
 */
@Composable
fun SlugPickerMap(
    latitude: Double,
    longitude: Double,
    onMoveStart: () -> Unit,
    onMoveEnd: (latitude: Double, longitude: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mapView = remember { MapView(context) }
    var readyMap by remember { mutableStateOf<KakaoMap?>(null) }
    val latestMoveStart by rememberUpdatedState(onMoveStart)
    val latestMoveEnd by rememberUpdatedState(onMoveEnd)
    val latestLatitude by rememberUpdatedState(latitude)
    val latestLongitude by rememberUpdatedState(longitude)

    // 컴포지션을 떠날 때 지도 엔진을 직접 해제한다(SlugMap과 같은 이유)
    DisposableEffect(mapView) {
        onDispose { mapView.finish() }
    }

    // 중심이 바깥에서 바뀌면 카메라를 옮긴다. 사용자가 끌어서 생긴 변경은 카메라가 이미 그 자리라 건너뛴다
    LaunchedEffect(readyMap, latitude, longitude) {
        val map = readyMap ?: return@LaunchedEffect
        val current = map.cameraPosition?.position
        if (current == null || abs(current.latitude - latitude) > SAME_POSITION || abs(current.longitude - longitude) > SAME_POSITION) {
            map.moveCamera(CameraUpdateFactory.newCenterPosition(LatLng.from(latitude, longitude)))
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = {
                mapView.apply {
                    start(
                        object : MapLifeCycleCallback() {
                            override fun onMapDestroy() = Unit
                            override fun onMapError(exception: Exception?) = Unit
                        },
                        object : KakaoMapReadyCallback() {
                            override fun onMapReady(kakaoMap: KakaoMap) {
                                kakaoMap.setOnCameraMoveStartListener { _, _ -> latestMoveStart() }
                                kakaoMap.setOnCameraMoveEndListener { _, position, _ ->
                                    latestMoveEnd(position.position.latitude, position.position.longitude)
                                }
                                readyMap = kakaoMap
                                latestMoveEnd(latestLatitude, latestLongitude)
                            }

                            override fun getPosition(): LatLng = LatLng.from(latestLatitude, latestLongitude)
                        },
                    )
                }
            },
        )
        Image(
            painter = painterResource(R.drawable.ic_map_maker),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.Center)
                .size(PIN_SIZE)
                // 핀 끝(아래 가운데)이 지도 중심에 오도록 반 높이만큼 올린다
                .offset(y = -PIN_SIZE / 2),
        )
    }
}

private val PIN_SIZE = 40.dp

/** 같은 자리로 보는 좌표 차(약 1m). 카메라가 돌려주는 좌표의 소수점 오차로 다시 옮기지 않게 한다 */
private const val SAME_POSITION = 0.00001

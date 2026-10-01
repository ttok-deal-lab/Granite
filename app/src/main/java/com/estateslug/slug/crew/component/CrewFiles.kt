package com.estateslug.slug.crew.component

import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.estateslug.slug.R
import com.estateslug.slug.domain.crew.CrewDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** 임장보고서로 받을 문서 형식. 서버 정책이 없어 흔한 문서·이미지 형식을 받는다(사양 7절 질문) */
val CrewReportMimeTypes = arrayOf(
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/x-hwp",
    "application/haansofthwp",
    "image/*",
)

/** 문서 선택기가 돌려준 Uri의 표시 이름. 못 읽으면 Uri 마지막 조각 */
fun Context.displayName(uri: Uri): String =
    runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

/**
 * 내려받은 파일을 알리고, 보고서 형식(문서·이미지)이면 연다. 볼 앱이 없거나 앱 전용 폴더에 저장했으면(Android 9) 알림만 한다.
 * 다른 사람이 올린 파일이라 서버가 준 다른 형식(실행 파일 등)은 열지 않는다.
 */
fun Context.showCrewDownload(download: CrewDownload) {
    Toast.makeText(this, getString(R.string.crew_download_done, download.displayName), Toast.LENGTH_SHORT).show()
    val uri = download.uri?.let(Uri::parse) ?: return
    val type = contentResolver.getType(uri) ?: return
    if (!isCrewReportType(type)) return
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { startActivity(intent) }
}

/** [CrewReportMimeTypes]에 드는 형식인가. 별표로 끝나는 항목은 그 종류 전부(이미지 전부 등) */
private fun isCrewReportType(type: String): Boolean = CrewReportMimeTypes.any { allowed ->
    if (allowed.endsWith("/*")) type.startsWith(allowed.removeSuffix("*")) else type.equals(allowed, ignoreCase = true)
}

/** 템플릿 주소 등 밖의 링크를 브라우저로 연다. 열 앱이 없으면 알린다 */
fun Context.openCrewLink(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(this, getString(R.string.crew_error_generic), Toast.LENGTH_SHORT).show() }
}

/** 사진 선택기로 고른 이미지의 작은 미리보기. 짧은 변이 [sizePx]가 되게 줄여 읽는다 */
@Composable
fun rememberUriThumbnail(uri: Uri?, sizePx: Int): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = uri?.let { source ->
            withContext(Dispatchers.IO) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
                        val shortSide = min(info.size.width, info.size.height).coerceAtLeast(1)
                        val scale = sizePx.toFloat() / shortSide
                        if (scale < 1f) {
                            decoder.setTargetSize(
                                max(1, (info.size.width * scale).toInt()),
                                max(1, (info.size.height * scale).toInt()),
                            )
                        }
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    return bitmap
}

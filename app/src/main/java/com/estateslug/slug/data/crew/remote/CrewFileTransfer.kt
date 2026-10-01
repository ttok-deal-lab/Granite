package com.estateslug.slug.data.crew.remote

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

/** 보고서·포트폴리오 파일 올리기와 받은 파일 저장 */
@Singleton
class CrewFileTransfer @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * 문서 선택기가 준 파일을 multipart 부분으로 만든다. 형식·크기 조회는 클라우드 문서면 느릴 수 있어 IO에서 한다.
     * 본문은 보낼 때 스트림으로 읽어 파일을 메모리에 올리지 않는다. 디버그 로그가 파일을 통째로 읽지 않게 하는 것은
     * 요청에 붙이는 [com.estateslug.slug.data.network.SkipBodyLogging] 태그다 — 부분의 one-shot 표시는 multipart 전체에
     * 전해지지 않는다.
     */
    suspend fun formPart(partName: String, file: CrewFile): MultipartBody.Part = withContext(Dispatchers.IO) {
        val uri = Uri.parse(file.uri)
        val resolver = context.contentResolver
        val mediaType = (resolver.getType(uri) ?: mimeTypeOf(file.name))?.toMediaTypeOrNull()
        val length = sizeOf(uri) ?: -1L
        val body = object : RequestBody() {
            override fun contentType(): MediaType? = mediaType

            override fun contentLength(): Long = length

            override fun isOneShot(): Boolean = true

            override fun writeTo(sink: BufferedSink) {
                val input = resolver.openInputStream(uri) ?: throw FileNotFoundException(file.name)
                input.source().use { sink.writeAll(it) }
            }
        }
        MultipartBody.Part.createFormData(partName, file.name, body)
    }

    /** 문서 제공자가 알려 주는 크기. 모르면 null(길이 없이 보낸다) */
    private fun sizeOf(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst() && column >= 0 && !cursor.isNull(column)) cursor.getLong(column) else null
        }
    }.getOrNull()?.takeIf { it >= 0 }

    /**
     * 받은 파일을 다운로드 폴더에 쓴다. Android 10 이상은 MediaStore의 공용 다운로드(권한 불필요)에 쓰고 열 수 있는 Uri를 준다.
     * Android 9는 공용 폴더에 쓰려면 저장소 권한이 필요해 앱 전용 다운로드 폴더에 쓴다(Uri 없음).
     */
    suspend fun saveDownload(body: ResponseBody, fileName: String): CrewDownload = withContext(Dispatchers.IO) {
        val name = safeFileName(fileName)
        val mimeType = body.contentType()?.let { "${it.type}/${it.subtype}" }
            ?.takeUnless { it == OCTET_STREAM }
            ?: mimeTypeOf(name)
        body.use {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveToMediaStore(it, name, mimeType) else saveToAppFolder(it, name)
        }
    }

    private fun saveToMediaStore(body: ResponseBody, name: String, mimeType: String?): CrewDownload {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            mimeType?.let { put(MediaStore.MediaColumns.MIME_TYPE, it) }
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("다운로드 항목을 만들 수 없음")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("다운로드 파일을 열 수 없음")
            output.use { out -> body.byteStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return CrewDownload(displayName = name, uri = uri.toString())
    }

    private fun saveToAppFolder(body: ResponseBody, name: String): CrewDownload {
        val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(context.filesDir, DOWNLOAD_FOLDER)
        folder.mkdirs()
        val target = uniqueFile(folder, name)
        target.outputStream().use { out -> body.byteStream().use { it.copyTo(out) } }
        return CrewDownload(displayName = target.name, uri = null)
    }

    /** 같은 이름이 있으면 "이름 (1).pdf"처럼 번호를 붙인다 */
    private fun uniqueFile(folder: File, name: String): File {
        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var candidate = File(folder, name)
        var index = 1
        while (candidate.exists()) {
            candidate = File(folder, "$base ($index)$extension")
            index++
        }
        return candidate
    }

    companion object {
        private const val OCTET_STREAM = "application/octet-stream"
        private const val DOWNLOAD_FOLDER = "crew_downloads"

        /** Content-Disposition의 파일 이름. RFC 5987(filename*=UTF-8'')을 먼저 본다 */
        fun fileNameFromDisposition(header: String?): String? {
            if (header.isNullOrBlank()) return null
            val parts = header.split(';').map(String::trim)
            parts.firstOrNull { it.startsWith("filename*=", ignoreCase = true) }?.let { part ->
                val value = part.substringAfter('=').trim().trim('"')
                val encoded = value.substringAfter("''", value)
                runCatching { URLDecoder.decode(encoded, Charsets.UTF_8.name()) }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return it }
            }
            return parts.firstOrNull { it.startsWith("filename=", ignoreCase = true) }
                ?.substringAfter('=')?.trim()?.trim('"')
                ?.takeIf { it.isNotBlank() }
        }

        /** 경로 구분자 등 파일 이름에 쓸 수 없는 글자를 뺀다 */
        fun safeFileName(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim().ifEmpty { "report" }

        private fun mimeTypeOf(name: String): String? =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
    }
}

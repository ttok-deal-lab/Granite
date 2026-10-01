package com.estateslug.slug.data.network

import android.os.Build
import com.estateslug.slug.BuildConfig
import com.estateslug.slug.data.local.user.LocalUserDataRepository
import com.estateslug.slug.domain.user.SlugToken
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import android.util.Log
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class WithAccessToken

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class WithOutAccessToken

/**
 * 토큰을 붙이되 403을 세션 만료로 보지 않는 클라이언트. 임장크루 API는 403을 "권한 없음"(남의 작성 중 크루,
 * 참가자 전용 보고서 등) 업무 오류로 쓴다 — 기본 클라이언트처럼 403에 로그아웃하면 권한 없는 화면 하나로 세션이 끝난다.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class WithAccessTokenForbiddenAsError

/**
 * 요청 태그. 붙이면 디버그 로그에 본문 대신 머리만 남긴다 — 내려받는 파일을 로그 때문에 통째로 메모리에 올리지 않게.
 * Retrofit에서는 `@Tag` 인자로 넘긴다.
 */
object SkipBodyLogging

@Module
@InstallIn(SingletonComponent::class)
internal object RetrofitModule {

    @Singleton
    @Provides
    @WithAccessToken
    fun provideOkHttpClientWithAccessToken(
        localUserDataRepository: LocalUserDataRepository,
        authEventBus: AuthEventBus,
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(interceptor = getLoggingInterceptor())
            .addInterceptor { chain ->
                interceptorForTokenAndError(
                    chain,
                    localUserDataRepository::getUserSlugToken,
                    localUserDataRepository::setUserAccessToken,
                    authEventBus::notifySessionExpired,
                )
            }
            .retryOnConnectionFailure(false)
            .build()
    }

    /**
     * 기존 토큰 클라이언트에서 가지를 쳐 연결 풀을 같이 쓰고, 인터셉터만 바꿔 단다. 디스패처는 따로 둔다 —
     * 크루 상세처럼 한 번에 여러 건을 보낼 때 앱의 다른 요청과 호스트당 동시 요청 수(5)를 나눠 쓰지 않게.
     */
    @Singleton
    @Provides
    @WithAccessTokenForbiddenAsError
    fun provideOkHttpClientForbiddenAsError(
        @WithAccessToken base: OkHttpClient,
        localUserDataRepository: LocalUserDataRepository,
        authEventBus: AuthEventBus,
    ): OkHttpClient {
        return base.newBuilder()
            .dispatcher(Dispatcher())
            .apply { interceptors().clear() }
            .addInterceptor(interceptor = getLoggingInterceptorSkippingTaggedBodies())
            .addInterceptor { chain ->
                interceptorForTokenAndError(
                    chain,
                    localUserDataRepository::getUserSlugToken,
                    localUserDataRepository::setUserAccessToken,
                    authEventBus::notifySessionExpired,
                    sessionExpiredCodes = UNAUTHORIZED_ONLY,
                )
            }
            .retryOnConnectionFailure(false)
            .build()
    }

    @Singleton
    @Provides
    @WithOutAccessToken
    fun provideOkHttpClientWithOutAccessToken(): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(interceptor = getLoggingInterceptor())
            .retryOnConnectionFailure(false)
            .build()
    }

    private fun getLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor().apply {
            if (BuildConfig.DEBUG)
                setLevel(HttpLoggingInterceptor.Level.BODY)
            // 서버가 응답 머리로 새 토큰을 내려줄 때 로그에 남기지 않는다
            redactHeader("Authorization")
        }

    /** [SkipBodyLogging] 태그가 붙은 요청은 머리만, 나머지는 본문까지 남긴다 */
    private fun getLoggingInterceptorSkippingTaggedBodies(): Interceptor {
        val bodyLogger = getLoggingInterceptor()
        val headerLogger = HttpLoggingInterceptor().apply {
            if (BuildConfig.DEBUG)
                setLevel(HttpLoggingInterceptor.Level.HEADERS)
            redactHeader("Authorization")
        }
        return Interceptor { chain ->
            if (chain.request().tag(SkipBodyLogging::class.java) != null) {
                headerLogger.intercept(chain)
            } else {
                bodyLogger.intercept(chain)
            }
        }
    }

    private fun interceptorForTokenAndError(
        chain: Interceptor.Chain,
        getToken: suspend () -> Result<SlugToken>,
        saveAccessToken: suspend (String) -> Result<Unit>,
        onSessionExpired: () -> Unit,
        sessionExpiredCodes: Set<Int> = SESSION_EXPIRED_CODES,
    ): Response {
//        chain.request().logByNetworkModel(networkConfigModel = networkConfigModel)
        val userToken = runBlocking { getToken().getOrNull() }//TODO 수정되어야함

        //check TokenValidate
//        val validationResult = validateToken(networkConfigModel)

//        if (validationResult.isFailure) {
//            val exception = validationResult.exceptionOrNull()
//            if (exception is TokenValidationException) {
//                return Response.Builder()
//                    .code(401)  // Unauthorized
//                    .message(exception.message ?: "Token validation failed")
//                    .protocol(Protocol.HTTP_1_1)
//                    .request(chain.request())
//                    .body(
//                        (exception.message ?: "Token validation failed").toResponseBody(
//                            "application/json".toMediaTypeOrNull()
//                        )
//                    )
//                    .build()
//            }
//        }

        if (userToken == null) {
            return Response.Builder()
                .code(401)  // Unauthorized
                .message("Token Not Exist")
                .protocol(Protocol.HTTP_1_1)
                .request(chain.request())
                .body(
                    ("Token validation failed").toResponseBody(
                        "application/json".toMediaTypeOrNull()
                    )
                )
                .build()
        }

        //Add Access
        val originalPath = chain.request().url.encodedPath
        var currentResponse = responseWithAccess(chain, userToken.accessToken)

        // 서버가 응답 헤더에 새 토큰을 내려주면 로컬에 갱신
        currentResponse.header("Authorization")?.let { newAuth ->
            val newToken = newAuth
                .removePrefix("Bearer ").removePrefix("bearer ")
                .trim()
            if (newToken.isNotEmpty() && newToken != userToken.accessToken) {
                CoroutineScope(Dispatchers.IO).launch {
                    saveAccessToken(newToken)
                        .onFailure { Log.e("RetrofitModule", "토큰 갱신 저장 실패", it) }
                }
            }
        }

        // Successful Response
        if (currentResponse.isSuccessful) {
            return currentResponse
//            return loggingAndLoggedResponse(
//                response = currentResponse,
//                log = networkConfigModel::setNetWorkLogByFireBase
//            )
        }

        // 인증 만료(기본 401/403, 임장크루는 401만) — 세션 만료 이벤트 발행
        if (currentResponse.code in sessionExpiredCodes) {
            onSessionExpired()
        }

        // proceed ERROR
        return responseByError(
            currentResponse = currentResponse,
            chain = chain,
            originalPath = originalPath
        )
    }

    private fun loggingAndLoggedResponse(response: Response, log: (String) -> Unit): Response {
        val responseBodyBytes = getResponseBody(response)

        // 로깅
        log(
            StringBuilder()
                .append("method : ${response.request.method}   ")
                .append("resultCode : ${response.code} ")
                .append("  url : ${response.request.url}")
                .toString()
        )
        log(String(responseBodyBytes))


        // 새로운 ResponseBody 생성
        val newResponseBody =
            responseBodyBytes.toResponseBody(response.body?.contentType())

        // 새로운 Response 객체 반환
        return response.newBuilder()
            .body(newResponseBody)
            .build()
    }

    private fun getResponseBody(response: Response): ByteArray {
        val bodyResult = kotlin.runCatching { response.body?.bytes() }
        if (bodyResult.isSuccess) {
            return bodyResult.getOrNull() ?: EMPTY_BODY
        }
        //Only Failed Results
        val exception: Throwable = bodyResult.exceptionOrNull() ?: return ERROR_UNKNOWN_NULL_BODY
        return "${exception::class.java.simpleName} : ${exception.message}".toByteArray()
    }


    private fun responseByError(
        currentResponse: Response,
        chain: Interceptor.Chain,
        originalPath: String? = null
    ): Response {

        val errorBodyStr = currentResponse.body?.string()
        val errorCode = currentResponse.code
        val errorPath = currentResponse.request.url.encodedPath
        val errorMessage = StringBuilder().apply {
            append("errorCode  = $errorCode \n")
            if (errorPath != originalPath && !originalPath.isNullOrEmpty())
                append("originalPath = ${originalPath}\n")
            append("currentPath = ${errorPath}\n")
            append("errorBody = ${errorBodyStr}\n")
        }.toString()
        // Create error Response
        val errorResponseBody = errorMessage
            .toResponseBody("application/json".toMediaTypeOrNull())

        return Response.Builder()
            .code(errorCode)
            .message(errorMessage)
            .body(errorResponseBody)
            .protocol(currentResponse.protocol)
            .request(chain.request())
            .build()
    }

    private val SESSION_EXPIRED_CODES = setOf(401, 403)
    private val UNAUTHORIZED_ONLY = setOf(401)

    private val EMPTY_BODY = "EMPTY BODY".toByteArray()
    private val ERROR_UNKNOWN_NULL_BODY = "ERROR BUT UNKNOWN IS NULL".toByteArray()


    //토큰 및 Agent
    private fun responseWithAccess(
        chain: Interceptor.Chain,
        token: String
    ): Response {
        val accessTokenAddedOriginalRequest = chain.request()
            .newBuilder()
            .setUserAgent()
            .setAccessToken(token)
            .build()
        return chain.proceed(accessTokenAddedOriginalRequest)
    }

    private fun Request.Builder.setAccessToken(accessToken: String) = removeHeader("Authorization")
        .addHeader("Authorization", "Bearer $accessToken")


    private fun Request.Builder.setUserAgent() = removeHeader("User-Agent")
        .addHeader("User-Agent", getUserAgent())


    private fun getUserAgent(): String {
        val appName = if (BuildConfig.DEBUG) "Granite-DEV" else "Granite"
        val applicationId = BuildConfig.APPLICATION_ID
        val versionName = BuildConfig.VERSION_NAME
        val deviceModel = Build.MODEL
        val versionCode = BuildConfig.VERSION_CODE
        val osVersion = Build.VERSION.RELEASE

        return "${appName}/${versionName} " +
                " (package:${applicationId}; " +
                "build:${versionCode}; " +
                "Android ${osVersion}; " +
                "Model:$deviceModel; ) " +
                "Retrofit2"
    }

    @Singleton
    @Provides
    fun provideGsonConverterFactory(): GsonConverterFactory = GsonConverterFactory.create()

}
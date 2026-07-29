package com.example.filemanageragent.data.remote

import com.example.filemanageragent.BuildConfig
import com.example.filemanageragent.data.security.SecureSessionStore
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

data class NetworkGraph(
    val api: FileMateApiService,
    val client: OkHttpClient,
    val gson: Gson,
    val baseUrl: String,
)

object NetworkModule {
    fun create(sessionStore: SecureSessionStore): NetworkGraph {
        val baseUrl = BuildConfig.FILEMATE_API_BASE_URL.ensureTrailingSlash()
        val gson = GsonBuilder().create()
        val publicClient = baseClient().build()
        val publicApi = retrofit(baseUrl, gson, publicClient).create(FileMateApiService::class.java)
        val authenticatedClient = baseClient()
            .addInterceptor(AccessTokenInterceptor(sessionStore))
            .authenticator(RefreshTokenAuthenticator(sessionStore, publicApi))
            .build()
        return NetworkGraph(
            api = retrofit(baseUrl, gson, authenticatedClient).create(FileMateApiService::class.java),
            client = authenticatedClient,
            gson = gson,
            baseUrl = baseUrl,
        )
    }

    private fun baseClient() = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)

    private fun retrofit(baseUrl: String, gson: Gson, client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

    private fun String.ensureTrailingSlash(): String = if (endsWith('/')) this else "$this/"
}

private class AccessTokenInterceptor(
    private val sessionStore: SecureSessionStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = sessionStore.accessToken()
        val request = if (
            token.isNullOrBlank() ||
            chain.request().header("Authorization") != null ||
            chain.request().url.encodedPath.isAnonymousAuthPath()
        ) {
            chain.request()
        } else {
            chain.request().newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        }
        return chain.proceed(request)
    }
}

private class RefreshTokenAuthenticator(
    private val sessionStore: SecureSessionStore,
    private val publicApi: FileMateApiService,
) : Authenticator {
    // 后端会轮换 Refresh Token。所有 401 必须串行进入刷新区，
    // 否则并发刷新会让旧 Token 被判定为重放并撤销整个 Token family。
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        // 原请求最多自动重试一次，并且登录、访客登录、刷新接口自身绝不触发刷新，
        // 避免凭证错误时形成无限 401 循环。
        if (
            response.retryCount() >= 2 ||
            response.request.url.encodedPath.isAnonymousAuthPath()
        ) {
            return null
        }
        val failedToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.trim()
        return synchronized(refreshLock) {
            val latest = sessionStore.read() ?: return@synchronized null
            // 等待锁期间如果其他请求已经完成刷新，直接复用它保存的新 Access Token，
            // 不再重复调用 refresh 接口。
            if (latest.accessToken != failedToken && latest.accessToken.isNotBlank()) {
                return@synchronized response.request.withBearer(latest.accessToken)
            }
            if (latest.refreshTokenExpiresAtMillis <= System.currentTimeMillis()) {
                sessionStore.clear()
                return@synchronized null
            }
            val refreshed = runCatching {
                runBlocking {
                    publicApi.refreshToken(RefreshTokenRequest(latest.refreshToken))
                }
            }.getOrNull()
            val tokens = refreshed?.takeIf { it.code == "OK" }?.data
            if (tokens == null) {
                // Refresh Token 失效、过期或疑似重放后必须清空本地会话，
                // 后续界面通过 sessionFlow 回到未登录状态。
                sessionStore.clear()
                null
            } else {
                // Access Token 与轮换后的 Refresh Token 必须作为一组原子保存。
                sessionStore.save(tokens)
                response.request.withBearer(tokens.accessToken)
            }
        }
    }

    private fun Response.retryCount(): Int {
        var count = 1
        var current = priorResponse
        while (current != null) {
            count++
            current = current.priorResponse
        }
        return count
    }

    private fun Request.withBearer(token: String): Request =
        newBuilder().header("Authorization", "Bearer $token").build()
}

private fun String.isAnonymousAuthPath(): Boolean =
    endsWith("/auth/login") ||
        endsWith("/auth/guest-session") ||
        endsWith("/auth/refresh")

class ApiException(
    val statusCode: Int?,
    val apiCode: String?,
    val requestId: String?,
    override val message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

suspend fun <T> apiResult(block: suspend () -> ApiEnvelope<T>): Result<T> = runCatching {
    val envelope = block()
    if (envelope.code != "OK") {
        throw ApiException(
            statusCode = null,
            apiCode = envelope.code,
            requestId = envelope.requestId,
            message = envelope.message.ifBlank { "后端请求失败" },
        )
    }
    envelope.data ?: throw ApiException(
        statusCode = null,
        apiCode = envelope.code,
        requestId = envelope.requestId,
        message = "后端响应缺少 data",
    )
}.recoverCatching { throw it.toApiException() }

suspend fun apiUnitResult(block: suspend () -> ApiEnvelope<Unit>): Result<Unit> = runCatching {
    val envelope = block()
    if (envelope.code != "OK") {
        throw ApiException(
            statusCode = null,
            apiCode = envelope.code,
            requestId = envelope.requestId,
            message = envelope.message.ifBlank { "后端请求失败" },
        )
    }
}.recoverCatching { throw it.toApiException() }

private fun Throwable.toApiException(): Throwable {
    if (this is ApiException) return this
    if (this is HttpException) {
        val body = response()?.errorBody()?.string()
        val envelope = body
            ?.takeIf { it.isNotBlank() }
            ?.let { raw ->
                runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
            }
        val apiCode = envelope
            ?.get("code")
            ?.takeUnless { it.isJsonNull }
            ?.asString
        val requestId = envelope
            ?.get("requestId")
            ?.takeUnless { it.isJsonNull }
            ?.asString
        val apiMessage = envelope
            ?.get("message")
            ?.takeUnless { it.isJsonNull }
            ?.asString
            ?.takeIf { it.isNotBlank() }
        return ApiException(
            statusCode = code(),
            apiCode = apiCode,
            requestId = requestId,
            message = apiMessage ?: "请求失败（HTTP ${code()}）：${message()}",
            cause = this,
        )
    }
    return this
}

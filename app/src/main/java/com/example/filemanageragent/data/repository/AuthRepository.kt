package com.example.filemanageragent.data.repository

import com.example.filemanageragent.data.remote.FileMateApiService
import com.example.filemanageragent.data.remote.GuestSessionRequest
import com.example.filemanageragent.data.remote.LoginRequest
import com.example.filemanageragent.data.remote.PrincipalDto
import com.example.filemanageragent.data.remote.PrincipalType
import com.example.filemanageragent.data.remote.RefreshTokenRequest
import com.example.filemanageragent.data.remote.apiResult
import com.example.filemanageragent.data.remote.apiUnitResult
import com.example.filemanageragent.data.security.SecureSessionStore
import com.example.filemanageragent.data.security.StoredSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AuthSession(
    val accessToken: String,
    val displayName: String,
    val principalType: PrincipalType,
    val principalId: Long?,
    val usesServerAiKey: Boolean,
)

interface AuthRepository {
    val sessionFlow: Flow<AuthSession?>

    fun currentSession(): AuthSession?
    suspend fun login(username: String, password: String): Result<AuthSession>
    suspend fun createGuestSession(): Result<AuthSession>
    suspend fun ensureSession(): Result<AuthSession>
    suspend fun refreshSession(): Result<AuthSession>
    suspend fun logout(): Result<Unit>
    suspend fun getCurrentPrincipal(): Result<PrincipalDto>
}

class BackendAuthRepository(
    private val api: FileMateApiService,
    private val sessionStore: SecureSessionStore,
) : AuthRepository {
    private val sessionMutex = Mutex()

    override val sessionFlow: Flow<AuthSession?> =
        sessionStore.sessionFlow.map { it?.toAuthSession() }

    override fun currentSession(): AuthSession? = sessionStore.read()?.toAuthSession()

    override suspend fun login(username: String, password: String): Result<AuthSession> =
        apiResult {
            api.login(
                LoginRequest(
                    username = username,
                    password = password,
                    installationId = sessionStore.installationId,
                    deviceName = sessionStore.deviceName,
                )
            )
        }.map { sessionStore.save(it).toAuthSession() }

    override suspend fun createGuestSession(): Result<AuthSession> = sessionMutex.withLock {
        currentSession()?.let { return@withLock Result.success(it) }
        apiResult {
            api.createGuestSession(
                GuestSessionRequest(
                    installationId = sessionStore.installationId,
                    deviceName = sessionStore.deviceName,
                )
            )
        }.map { sessionStore.save(it).toAuthSession() }
    }

    override suspend fun ensureSession(): Result<AuthSession> =
        currentSession()?.let { Result.success(it) } ?: createGuestSession()

    override suspend fun refreshSession(): Result<AuthSession> {
        val refreshToken = sessionStore.read()?.refreshToken
            ?: return Result.failure(IllegalStateException("当前没有可刷新的登录会话"))
        return apiResult { api.refreshToken(RefreshTokenRequest(refreshToken)) }
            .map { sessionStore.save(it).toAuthSession() }
    }

    override suspend fun logout(): Result<Unit> {
        val refreshToken = sessionStore.read()?.refreshToken ?: return Result.success(Unit)
        val result = apiUnitResult { api.logout(RefreshTokenRequest(refreshToken)) }
        sessionStore.clear()
        return result
    }

    override suspend fun getCurrentPrincipal(): Result<PrincipalDto> =
        apiResult { api.getCurrentPrincipal() }

    private fun StoredSession.toAuthSession() = AuthSession(
        accessToken = accessToken,
        displayName = displayName,
        principalType = principalType,
        principalId = principalId,
        usesServerAiKey = usesServerAiKey,
    )
}

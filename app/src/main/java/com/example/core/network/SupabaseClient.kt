package com.example.core.network

import android.util.Base64
import com.example.core.config.PreferencesManager
import com.example.core.config.SupabaseConfig
import com.example.core.model.AuthRefreshRequest
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class SupabaseClient(private val prefs: PreferencesManager) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val refreshMutex = Mutex()

    private fun responseCount(response: Response): Int {
        var result = 1
        var prior = response.priorResponse
        while (prior != null) {
            result++
            prior = prior.priorResponse
        }
        return result
    }

    private fun isJwtExpiringSoon(jwt: String): Boolean {
        if (jwt.isBlank()) return true
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return false
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val exp = JSONObject(String(payloadBytes, Charsets.UTF_8)).optLong("exp", 0L)
            if (exp <= 0L) false else (System.currentTimeMillis() / 1000L) >= (exp - 120L)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureValidAccessToken(forceRefresh: Boolean = false, failedToken: String? = null): Boolean {
        if (!SupabaseConfig.isConfigured) return false
        return refreshMutex.withLock {
            val current = prefs.current()
            if (current.userId.isBlank()) return@withLock false
            if (failedToken != null && current.accessToken.isNotBlank() && current.accessToken != failedToken) {
                return@withLock true
            }
            if (!forceRefresh && current.accessToken.isNotBlank() && !isJwtExpiringSoon(current.accessToken)) {
                return@withLock true
            }
            val refreshTok = current.refreshToken
            if (refreshTok.isBlank()) {
                return@withLock current.accessToken.isNotBlank()
            }
            return@withLock try {
                val resp = anonAuthApi.refreshToken(AuthRefreshRequest(refreshTok))
                val body = resp.body()
                val newAccess = body?.accessToken
                if (resp.isSuccessful && !newAccess.isNullOrBlank()) {
                    val newRefresh = body.refreshToken?.takeIf { it.isNotBlank() } ?: refreshTok
                    val uid = body.user?.id?.takeIf { it.isNotBlank() } ?: current.userId
                    prefs.saveSession(newAccess, newRefresh, uid, current.phone)
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private val authHeaderInterceptor = Interceptor { chain ->
        val original = chain.request()
        val token = runBlocking { prefs.current().accessToken }
        val builder = original.newBuilder()
            .header("apikey", SupabaseConfig.anonKey)
        if (original.header("Content-Type") == null) {
            builder.header("Content-Type", "application/json")
        }
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer $token")
        } else if (SupabaseConfig.anonKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${SupabaseConfig.anonKey}")
        }
        chain.proceed(builder.build())
    }

    private val tokenAuthenticator = Authenticator { _, response ->
        val path = response.request.url.encodedPath
        if (path.contains("/auth/v1/token") || path.contains("/auth/v1/signup") || path.contains("/auth/v1/logout")) {
            return@Authenticator null
        }
        if (responseCount(response) >= 2) {
            return@Authenticator null
        }
        val failedToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != SupabaseConfig.anonKey }
            ?: return@Authenticator null

        val refreshed = runBlocking {
            ensureValidAccessToken(forceRefresh = true, failedToken = failedToken)
        }
        if (!refreshed) return@Authenticator null
        val updatedToken = runBlocking { prefs.current().accessToken }
        if (updatedToken.isBlank()) return@Authenticator null

        response.request.newBuilder()
            .header("Authorization", "Bearer $updatedToken")
            .build()
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .addInterceptor(authHeaderInterceptor)
        .authenticator(tokenAuthenticator)
        .addInterceptor(loggingInterceptor)
        .build()

    private val anonAuthClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .header("apikey", SupabaseConfig.anonKey)
                .header("Content-Type", "application/json")
            if (SupabaseConfig.anonKey.isNotBlank()) {
                builder.header("Authorization", "Bearer ${SupabaseConfig.anonKey}")
            }
            chain.proceed(builder.build())
        }
        .addInterceptor(loggingInterceptor)
        .build()

    private fun buildRetrofit(client: OkHttpClient = okHttpClient): Retrofit {
        val baseUrl = if (SupabaseConfig.url.startsWith("https://")) {
            "${SupabaseConfig.url}/"
        } else {
            "https://unconfigured.supabase.co/"
        }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    val authApi: SupabaseAuthApi
        get() = buildRetrofit(okHttpClient).create(SupabaseAuthApi::class.java)

    val anonAuthApi: SupabaseAuthApi
        get() = buildRetrofit(anonAuthClient).create(SupabaseAuthApi::class.java)

    val restApi: SupabaseRestApi
        get() = buildRetrofit(okHttpClient).create(SupabaseRestApi::class.java)

    fun publicStorageUrl(bucket: String, path: String): String {
        return "${SupabaseConfig.url}/storage/v1/object/public/$bucket/$path"
    }
}


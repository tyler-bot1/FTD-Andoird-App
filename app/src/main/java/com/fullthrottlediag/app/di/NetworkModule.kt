package com.fullthrottlediag.app.di

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.FtdShopApiService
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.security.TokenStore
import com.fullthrottlediag.app.core.net.RetryInterceptor
import com.fullthrottlediag.app.core.net.SuperAdminShopScopeInterceptor
import com.fullthrottlediag.app.core.telemetry.ApiInstrumentInterceptor
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import com.fullthrottlediag.app.core.net.FallbackDns
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient         = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        tokenStore: TokenStore,
        lazyAuth: dagger.Lazy<com.fullthrottlediag.app.core.repository.AuthRepository>,
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                    else                   HttpLoggingInterceptor.Level.HEADERS
        }

        val tokenAuthenticator = object : Authenticator {
            override fun authenticate(route: Route?, response: Response): Request? {
                val path = response.request.url.encodedPath
                val isAuthPath = path.contains("/auth/login") ||
                    path.contains("/auth/refresh") ||
                    path.contains("/auth/google")
                if (isAuthPath) return null

                // In mock/debug mode the token is fake — skip refresh and logout so the
                // app stays usable. API calls will fail gracefully via FtdResult.Error.
                if (MockObdConfig.enabled) {
                    Timber.tag("Auth").d("MOCK mode — 401 on $path, skipping logout")
                    return null
                }

                // Don't retry if we already tried refreshing for this call chain
                if (response.request.header("X-Retry-After-Refresh") != null) {
                    Timber.tag("Auth").w("401 on $path after refresh — logging out")
                    lazyAuth.get().logout()
                    return null
                }

                Timber.tag("Auth").i("401 on $path — attempting token refresh")
                val refreshed = runBlocking { lazyAuth.get().refresh() }
                if (!refreshed) {
                    Timber.tag("Auth").w("token refresh failed — logging out")
                    lazyAuth.get().logout()
                    return null
                }

                val newToken = tokenStore.getToken() ?: return null
                Timber.tag("Auth").i("token refreshed, retrying $path")
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $newToken")
                    .header("X-Retry-After-Refresh", "1")
                    .build()
            }
        }

        return OkHttpClient.Builder()
            .dns(FallbackDns)
            .addInterceptor { chain ->
                val token = tokenStore.getToken()
                val request = if (token != null) {
                    chain.request().newBuilder()
                        .addHeader("Authorization", "Bearer $token")
                        .build()
                } else {
                    chain.request()
                }
                chain.proceed(request)
            }
            .authenticator(tokenAuthenticator)
            .addInterceptor(RetryInterceptor())
            .addInterceptor(ApiInstrumentInterceptor())
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * A dedicated OkHttpClient for SSE (Server-Sent Events) streaming.
     *
     * HttpLoggingInterceptor.Level.BODY buffers the entire response body before
     * returning it to the application, which completely breaks SSE streaming —
     * all tokens arrive at once after the stream ends instead of token-by-token.
     * This client uses Level.HEADERS only so the response body is read live off
     * the socket. Read timeout is also extended to 5 minutes to accommodate
     * long-running LLM responses.
     */
    @Provides
    @Singleton
    @Named("sse")
    fun provideSseOkHttpClient(tokenStore: TokenStore): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS
                    else                   HttpLoggingInterceptor.Level.NONE
        }
        return OkHttpClient.Builder()
            .dns(FallbackDns)
            .addInterceptor { chain ->
                val token = tokenStore.getToken()
                val request = if (token != null) {
                    chain.request().newBuilder()
                        .addHeader("Authorization", "Bearer $token")
                        .build()
                } else {
                    chain.request()
                }
                chain.proceed(request)
            }
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL.trimEnd('/') + "/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideApiService(retrofit: Retrofit): FtdApiService =
        retrofit.create(FtdApiService::class.java)

    @Provides
    @Singleton
    @Named("shop_client")
    fun provideShopOkHttpClient(
        client: OkHttpClient,
        lazyAuth: dagger.Lazy<com.fullthrottlediag.app.core.repository.AuthRepository>,
    ): OkHttpClient =
        client.newBuilder()
            .addInterceptor(SuperAdminShopScopeInterceptor(lazyAuth))
            .build()

    @Provides
    @Singleton
    @Named("shop")
    fun provideShopRetrofit(@Named("shop_client") client: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.SHOP_API_BASE_URL.trimEnd('/') + "/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideShopApiService(@Named("shop") retrofit: Retrofit): FtdShopApiService =
        retrofit.create(FtdShopApiService::class.java)
}

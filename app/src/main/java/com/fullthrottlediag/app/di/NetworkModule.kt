package com.fullthrottlediag.app.di

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.security.TokenStore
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
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import timber.log.Timber
import java.util.concurrent.TimeUnit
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
                    else                   HttpLoggingInterceptor.Level.NONE
        }

        val tokenAuthenticator = object : Authenticator {
            override fun authenticate(route: Route?, response: Response): Request? {
                val path = response.request.url.encodedPath
                val isAuthPath = path.contains("/auth/login") ||
                    path.contains("/auth/refresh") ||
                    path.contains("/auth/google")
                if (isAuthPath) return null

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
            .addInterceptor(ApiInstrumentInterceptor())
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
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
}

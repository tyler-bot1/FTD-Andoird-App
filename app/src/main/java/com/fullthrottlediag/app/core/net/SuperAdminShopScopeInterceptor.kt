package com.fullthrottlediag.app.core.net

import com.fullthrottlediag.app.core.repository.AuthRepository
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber

/**
 * Automatically appends `?shopId=<id>` to every shop API request when the
 * authenticated user is a super_admin and no shopId is already present.
 *
 * The backend refuses to run unscoped queries for super_admin — it requires
 * an explicit shopId in the query string or request body. Injecting it at
 * the HTTP layer means no per-endpoint or per-ViewModel changes are needed.
 *
 * Uses [dagger.Lazy] to avoid a circular dependency since [AuthRepository]
 * itself depends on the OkHttpClient (via Retrofit).
 */
class SuperAdminShopScopeInterceptor(
    private val lazyAuth: dagger.Lazy<AuthRepository>,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url

        // Only inject when the URL doesn't already carry a shopId
        if (url.queryParameter("shopId") != null) {
            return chain.proceed(request)
        }

        val user = lazyAuth.get().currentUser.value
        val shopId = user?.shopId
        if (user == null || !user.isSuperAdmin || shopId == null) {
            return chain.proceed(request)
        }

        Timber.tag("ShopScope").d("super_admin — injecting shopId=$shopId on ${url.encodedPath}")
        val newUrl = url.newBuilder()
            .addQueryParameter("shopId", shopId.toString())
            .build()
        return chain.proceed(request.newBuilder().url(newUrl).build())
    }
}

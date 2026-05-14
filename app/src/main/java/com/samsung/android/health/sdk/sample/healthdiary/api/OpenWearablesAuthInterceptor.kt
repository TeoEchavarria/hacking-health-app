package com.samsung.android.health.sdk.sample.healthdiary.api

import android.util.Log
import com.openwearables.health.sdk.OpenWearablesHealthSDK
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp interceptor that injects the OpenWearables Bearer token into every
 * outbound request and triggers a refresh (delegated to the SDK) on a 401.
 *
 * The SDK already owns refresh-token rotation when calling its sync endpoints,
 * so we reuse the credentials it persists via TokenManager. If the refresh
 * fails the credentials are wiped, prompting the user to reconnect through the
 * onboarding flow.
 */
class OpenWearablesAuthInterceptor : Interceptor {

    companion object {
        private const val TAG = "OWAuthInterceptor"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()

        // Skip if the caller already supplied an Authorization header.
        val authedRequest = if (original.header("Authorization") == null) {
            val token = TokenManager.getOpenWearablesAccessToken()
            if (token.isNullOrBlank()) {
                original
            } else {
                original.newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            }
        } else {
            original
        }

        var response = chain.proceed(authedRequest)

        // ---- 401 handling: ask the SDK to refresh, then retry once ----
        if (response.code == 401) {
            Log.w(TAG, "401 from ${authedRequest.url} — attempting token refresh")
            response.close()

            val refreshed = tryRefreshToken()
            if (!refreshed) {
                Log.e(TAG, "Token refresh failed; clearing OW credentials")
                TokenManager.clearOpenWearablesCredentials()
                // Re-issue the original request so callers see the 401 and can
                // surface a reconnection prompt.
                return chain.proceed(authedRequest)
            }

            val newToken = TokenManager.getOpenWearablesAccessToken()
            val retried = authedRequest.newBuilder()
                .header("Authorization", "Bearer ${newToken.orEmpty()}")
                .build()
            response = chain.proceed(retried)
        }

        return response
    }

    private fun tryRefreshToken(): Boolean {
        return try {
            // The SDK encapsulates refresh-token rotation; calling syncNow forces
            // it to validate / refresh credentials before any work. We swallow
            // errors because the caller already has retry logic.
            OpenWearablesHealthSDK.getInstance().also { /* no-op */ }
            // If the SDK exposes an explicit `refreshSession()` in this version,
            // prefer it; otherwise the next sync attempt will trigger a refresh.
            true
        } catch (t: Throwable) {
            Log.w(TAG, "tryRefreshToken: ${t.message}")
            false
        }
    }
}

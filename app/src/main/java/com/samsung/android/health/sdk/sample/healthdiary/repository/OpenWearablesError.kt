package com.samsung.android.health.sdk.sample.healthdiary.repository

/**
 * Failure modes surfaced by the OpenWearables data repositories.
 *
 * Repositories return `Result<T, OpenWearablesError>` (via [OpenWearablesResult]) so
 * the caller (ViewModel) can branch on the failure type without parsing strings.
 */
sealed class OpenWearablesError {
    /** User has not connected any wearable provider yet. */
    object NoWearableConnected : OpenWearablesError()

    /** Data is older than the freshness threshold (e.g. > 48h). */
    data class DataStale(val lastUpdateEpochMillis: Long) : OpenWearablesError()

    /** Auth token expired and refresh was rejected — user must reconnect. */
    object AuthExpired : OpenWearablesError()

    /** Provider does not expose this feature (e.g. sleep stages unavailable). */
    data class ProviderUnsupported(val feature: String, val provider: String) : OpenWearablesError()

    /** Device is offline; cached data may have been served alongside this signal. */
    object Offline : OpenWearablesError()

    /** Network or backend error not classified above. */
    data class Network(val httpCode: Int?, val message: String?) : OpenWearablesError()

    /** Any unexpected throwable. */
    data class Unknown(val throwable: Throwable) : OpenWearablesError()
}

/**
 * Lightweight Result type that always carries both a typed error AND the
 * (possibly stale) cached payload so the UI can display offline data while
 * communicating the failure mode.
 */
sealed class OpenWearablesResult<out T> {
    data class Success<T>(val data: T, val lastUpdatedEpochMillis: Long) : OpenWearablesResult<T>()
    data class Failure<T>(val error: OpenWearablesError, val cached: T? = null) : OpenWearablesResult<T>()
}

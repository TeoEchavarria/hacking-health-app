package com.samsung.android.health.sdk.sample.healthdiary.config

/**
 * Central feature flags for the v1 scope reduction.
 *
 * v1 focuses on remote elderly care via phone + voice + talking BP cuff. Features
 * that are out of scope for v1 but will return later are gated here instead of
 * being deleted, so the build stays green and re-enabling is a one-line change
 * (flip the constant to `true`).
 *
 * Contract for anything gated here: it must remain compilable while disabled. The
 * disabled branch only hides UI and skips starting services/workers — the
 * underlying code (DAOs, repositories, view models, manifest-declared services)
 * stays in place and simply goes inert.
 */
object FeatureFlags {

    /**
     * Watch / Wear OS integration in the phone app: paired-watch data reception,
     * connection monitoring, pairing onboarding, and the "from the watch" biometric
     * sections. Disabled for v1 (no watch emitting). Manifest wearable services stay
     * declared but inert; their programmatic starts are gated by this flag.
     */
    const val FEATURE_WEARABLE = false

    /**
     * Shared / live location (caregiver sees the patient's location): the Vitals map
     * preview card, the full shared-map screen, and the location-sync foreground
     * service. Half-built; hidden for v1.
     */
    const val FEATURE_LOCATION_SHARE = false

    /**
     * Document handling: uploading medical files (PDF) and generating/exporting
     * patient reports (PDF, e.g. the blood-pressure history export). Kept in the
     * code but hidden for v1.
     */
    const val FEATURE_DOCUMENTS = false
}

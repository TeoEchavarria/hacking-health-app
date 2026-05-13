package com.samsung.android.health.sdk.sample.healthdiary.api.models

import com.google.gson.annotations.SerializedName

/**
 * Request to update the user's current location.
 */
data class LocationUpdateRequest(
    @SerializedName("latitude")
    val latitude: Double,
    
    @SerializedName("longitude")
    val longitude: Double,
    
    @SerializedName("accuracy")
    val accuracy: Float? = null,
    
    @SerializedName("timestamp")
    val timestamp: Long? = null
)

/**
 * Response after updating location.
 */
data class LocationUpdateResponse(
    @SerializedName("success")
    val success: Boolean,
    
    @SerializedName("updatedAt")
    val updatedAt: Long
)

/**
 * Request to toggle location sharing.
 */
data class SharingToggleRequest(
    @SerializedName("sharingEnabled")
    val sharingEnabled: Boolean
)

/**
 * Response containing sharing status.
 */
data class SharingStatusResponse(
    @SerializedName("sharingEnabled")
    val sharingEnabled: Boolean
)

/**
 * Location data for a user (legacy format).
 */
data class LocationData(
    @SerializedName("userId")
    val userId: String,
    
    @SerializedName("userName")
    val userName: String,
    
    @SerializedName("latitude")
    val latitude: Double,
    
    @SerializedName("longitude")
    val longitude: Double,
    
    @SerializedName("accuracy")
    val accuracy: Float? = null,
    
    @SerializedName("updatedAt")
    val updatedAt: Long
)

/**
 * Response containing paired user's location (legacy format).
 */
data class PairedLocationResponse(
    @SerializedName("found")
    val found: Boolean,
    
    @SerializedName("location")
    val location: LocationData? = null,
    
    @SerializedName("message")
    val message: String? = null
)

/**
 * Response containing location history.
 */
data class LocationHistoryResponse(
    @SerializedName("userId")
    val userId: String,
    
    @SerializedName("locations")
    val locations: List<LocationData>
)


// =============================================================================
// New models for self + partner location response
// =============================================================================

/**
 * GPS coordinates with accuracy and timestamp.
 */
data class LocationCoordinates(
    @SerializedName("latitude")
    val latitude: Double,
    
    @SerializedName("longitude")
    val longitude: Double,
    
    @SerializedName("accuracy")
    val accuracy: Float? = null,
    
    @SerializedName("updatedAt")
    val updatedAt: Long? = null
)

/**
 * User location info for map display.
 */
data class UserLocationInfo(
    @SerializedName("name")
    val name: String,
    
    @SerializedName("avatar")
    val avatar: String? = null,
    
    @SerializedName("role")
    val role: String,  // "patient" or "caregiver"
    
    @SerializedName("location")
    val location: LocationCoordinates? = null,
    
    @SerializedName("sharingEnabled")
    val sharingEnabled: Boolean = true
)

/**
 * Partner location info with stale detection.
 */
data class PartnerLocationInfo(
    @SerializedName("name")
    val name: String,
    
    @SerializedName("avatar")
    val avatar: String? = null,
    
    @SerializedName("role")
    val role: String,  // "patient" or "caregiver"
    
    @SerializedName("location")
    val location: LocationCoordinates? = null,
    
    @SerializedName("locationStale")
    val locationStale: Boolean = false,
    
    @SerializedName("lastSeenAt")
    val lastSeenAt: Long? = null,
    
    @SerializedName("sharingEnabled")
    val sharingEnabled: Boolean = true,
    
    @SerializedName("sharingDisabledMessage")
    val sharingDisabledMessage: String? = null
)

/**
 * Response containing both self and partner location info.
 * 
 * This is the new response format for GET /api/location/paired that includes:
 * - self: Current user's name, avatar, role, and location
 * - partner: Paired user's info with locationStale flag
 * - hasRelation: Whether an active pairing exists
 * - message: Optional explanation message
 */
data class RelationLocationsResponse(
    @SerializedName("self")
    val self: UserLocationInfo? = null,
    
    @SerializedName("partner")
    val partner: PartnerLocationInfo? = null,
    
    @SerializedName("hasRelation")
    val hasRelation: Boolean = false,
    
    @SerializedName("message")
    val message: String? = null
)

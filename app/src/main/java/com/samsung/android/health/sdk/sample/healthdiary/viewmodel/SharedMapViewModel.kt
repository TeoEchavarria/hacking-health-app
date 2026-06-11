package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.location.Location
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PartnerLocationInfo
import com.samsung.android.health.sdk.sample.healthdiary.api.models.UserLocationInfo
import com.samsung.android.health.sdk.sample.healthdiary.components.MapMarker
import com.samsung.android.health.sdk.sample.healthdiary.repository.LocationShareRepository
import com.samsung.android.health.sdk.sample.healthdiary.service.LocationSyncService
import com.samsung.android.health.sdk.sample.healthdiary.utils.LocationProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * UI State for the shared map screen.
 * 
 * Handles multiple states:
 * - Loading: Initial data fetch
 * - No Relation: User has no active pairing
 * - Partner Sharing Disabled: Partner turned off location sharing
 * - Location Stale: Partner's location is > 15 minutes old
 * - Normal: Both locations available and fresh
 */
data class SharedMapUiState(
    val isLoading: Boolean = true,
    val myLocation: Location? = null,
    val selfInfo: UserLocationInfo? = null,
    val partnerInfo: PartnerLocationInfo? = null,
    val hasRelation: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,  // For no-relation or sharing-disabled messages
    val isSharingEnabled: Boolean = true,
    val isLocationSyncRunning: Boolean = false,
    val lastUpdateTime: Long = 0
) {
    // Computed properties for UI states
    val showNoRelationMessage: Boolean get() = !hasRelation && !isLoading
    val showPartnerSharingDisabled: Boolean get() = 
        hasRelation && partnerInfo?.sharingEnabled == false && !isLoading
    val showLocationStaleWarning: Boolean get() = 
        hasRelation && partnerInfo?.locationStale == true && partnerInfo?.location != null
    val partnerName: String? get() = partnerInfo?.name
    val myRole: String get() = selfInfo?.role ?: "patient"
    val partnerRole: String get() = partnerInfo?.role ?: "patient"
    
    /**
     * Get the time ago string for partner's location.
     */
    fun getPartnerLocationTimeAgo(): String? {
        val lastSeenAt = partnerInfo?.lastSeenAt ?: return null
        return getTimeAgo(lastSeenAt)
    }
    
    /**
     * Get markers for the map with role-based icons.
     * 
     * - Patient (person being cared for): Red marker with heart
     * - Caregiver: Blue marker with shield
     * - Stale patient location: Orange marker with warning
     */
    fun getMarkers(): List<MapMarker> {
        val markers = mutableListOf<MapMarker>()
        
        // Add my location marker
        myLocation?.let { location ->
            markers.add(
                MapMarker(
                    id = "me",
                    latitude = location.latitude,
                    longitude = location.longitude,
                    title = selfInfo?.name ?: "Mi ubicación",
                    snippet = "Tú estás aquí",
                    role = myRole,
                    isCurrentUser = true,
                    isStale = false
                )
            )
        }
        
        // Add partner location marker (if available and sharing enabled)
        if (partnerInfo?.sharingEnabled == true && partnerInfo?.location != null) {
            val loc = partnerInfo!!.location!!
            markers.add(
                MapMarker(
                    id = "partner",
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    title = partnerInfo!!.name,
                    snippet = "Última actualización: ${getTimeAgo(loc.updatedAt ?: 0)}",
                    role = partnerRole,
                    isCurrentUser = false,
                    isStale = partnerInfo!!.locationStale
                )
            )
        }
        
        return markers
    }
    
    private fun getTimeAgo(timestamp: Long): String {
        if (timestamp == 0L) return "Desconocido"
        
        val now = System.currentTimeMillis()
        val diff = now - timestamp
        
        return when {
            diff < 60_000 -> "hace un momento"
            diff < 3600_000 -> "hace ${diff / 60_000} min"
            diff < 86400_000 -> "hace ${diff / 3600_000} horas"
            else -> "hace más de un día"
        }
    }
}

/**
 * ViewModel for the shared map screen.
 *
 * Manages:
 * - Current user's GPS location (from LocationProvider)
 * - Self and partner location info (from API via polling)
 * - Location stale detection
 * - Location sharing toggle
 * - Location sync service control
 */
class SharedMapViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "SharedMapViewModel"
        private const val POLLING_INTERVAL_MS = 30_000L  // 30 seconds
    }

    private val context = application.applicationContext
    private val locationProvider = LocationProvider(context)
    private val locationRepository = LocationShareRepository(context)

    private val _uiState = MutableStateFlow(SharedMapUiState())
    val uiState: StateFlow<SharedMapUiState> = _uiState.asStateFlow()

    private var locationUpdateJob: Job? = null
    private var pollingJob: Job? = null

    init {
        checkSharingStatus()
        checkSyncServiceStatus()
    }

    /**
     * Start tracking locations (both local GPS and paired user via API).
     */
    fun startTracking() {
        Log.i(TAG, "Starting location tracking")
        
        startLocalLocationUpdates()
        startPairedLocationPolling()
    }

    /**
     * Stop tracking locations.
     */
    fun stopTracking() {
        Log.i(TAG, "Stopping location tracking")
        
        locationUpdateJob?.cancel()
        pollingJob?.cancel()
    }

    /**
     * Toggle location sharing preference.
     */
    fun toggleSharing(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            
            locationRepository.toggleSharing(enabled)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSharingEnabled = response.sharingEnabled
                    )
                    
                    // Start/stop sync service based on sharing preference
                    if (response.sharingEnabled) {
                        startLocationSyncService()
                    } else {
                        stopLocationSyncService()
                    }
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message
                    )
                }
        }
    }

    /**
     * Center map on current user's location.
     */
    fun centerOnMyLocation() {
        viewModelScope.launch {
            try {
                val location = locationProvider.getCurrentLocation()
                _uiState.value = _uiState.value.copy(myLocation = location)
            } catch (e: Exception) {
                Log.e(TAG, "Error getting current location", e)
            }
        }
    }

    /**
     * Refresh paired user's location immediately.
     */
    fun refreshPairedLocation() {
        viewModelScope.launch {
            fetchPairedLocation()
        }
    }

    /**
     * Clear any displayed error message.
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    /**
     * Start the location sync service (foreground service).
     */
    fun startLocationSyncService() {
        // Shared-location sync is gated behind FEATURE_LOCATION_SHARE for v1.
        if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_LOCATION_SHARE &&
            locationProvider.hasLocationPermission()) {
            LocationSyncService.start(context)
            _uiState.value = _uiState.value.copy(isLocationSyncRunning = true)
        }
    }

    /**
     * Stop the location sync service.
     */
    fun stopLocationSyncService() {
        LocationSyncService.stop(context)
        _uiState.value = _uiState.value.copy(isLocationSyncRunning = false)
    }

    private fun startLocalLocationUpdates() {
        locationUpdateJob?.cancel()
        
        locationUpdateJob = viewModelScope.launch {
            // First, try to get last known location quickly
            locationProvider.getLastLocation()?.let { lastLocation ->
                _uiState.value = _uiState.value.copy(
                    myLocation = lastLocation,
                    isLoading = false
                )
            }
            
            // Then start continuous updates for active viewing
            locationProvider.startActiveLocationUpdates()
                .catch { e ->
                    Log.e(TAG, "Error in location updates", e)
                    _uiState.value = _uiState.value.copy(
                        errorMessage = "Error obteniendo ubicación: ${e.message}"
                    )
                }
                .collectLatest { location ->
                    _uiState.value = _uiState.value.copy(
                        myLocation = location,
                        isLoading = false
                    )
                }
        }
    }

    private fun startPairedLocationPolling() {
        pollingJob?.cancel()
        
        pollingJob = viewModelScope.launch {
            while (true) {
                fetchPairedLocation()
                delay(POLLING_INTERVAL_MS)
            }
        }
    }

    private suspend fun fetchPairedLocation() {
        locationRepository.getPairedLocation()
            .onSuccess { response ->
                _uiState.value = _uiState.value.copy(
                    selfInfo = response.self,
                    partnerInfo = response.partner,
                    hasRelation = response.hasRelation,
                    statusMessage = response.message,
                    lastUpdateTime = System.currentTimeMillis(),
                    isLoading = false
                )
                
                if (response.hasRelation) {
                    Log.d(TAG, "Relation found. Partner: ${response.partner?.name}")
                    if (response.partner?.locationStale == true) {
                        Log.d(TAG, "Partner location is stale")
                    }
                    if (response.partner?.sharingEnabled == false) {
                        Log.d(TAG, "Partner has sharing disabled: ${response.partner?.sharingDisabledMessage}")
                    }
                } else {
                    Log.d(TAG, "No active relation: ${response.message}")
                }
            }
            .onFailure { error ->
                Log.e(TAG, "Error fetching paired location: ${error.message}")
                // Don't show error for polling failures, just log them
            }
    }

    private fun checkSharingStatus() {
        viewModelScope.launch {
            locationRepository.getSharingStatus()
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        isSharingEnabled = response.sharingEnabled
                    )
                }
                .onFailure { error ->
                    Log.e(TAG, "Error checking sharing status: ${error.message}")
                }
        }
    }

    private fun checkSyncServiceStatus() {
        val isRunning = LocationSyncService.isRunning(context)
        _uiState.value = _uiState.value.copy(isLocationSyncRunning = isRunning)
    }

    override fun onCleared() {
        super.onCleared()
        stopTracking()
    }
}

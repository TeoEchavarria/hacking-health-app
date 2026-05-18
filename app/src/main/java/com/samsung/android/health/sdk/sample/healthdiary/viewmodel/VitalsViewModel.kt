package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEvent
import com.samsung.android.health.sdk.sample.healthdiary.api.models.EventSeverity
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PatientAlert
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.UserRole
import com.samsung.android.health.sdk.sample.healthdiary.data.room.AppDatabase
import com.samsung.android.health.sdk.sample.healthdiary.data.room.entity.PairingEntity
import com.samsung.android.health.sdk.sample.healthdiary.model.*
import com.samsung.android.health.sdk.sample.healthdiary.repository.BiometricEventRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.PatientDataRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.NotificationRepository
import com.samsung.android.health.sdk.sample.healthdiary.utils.VitalsNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Linked patient info for caregiver mode.
 */
data class LinkedPatient(
    val patientId: String,
    val patientName: String,
    val pairingId: String
)

/**
 * UI State for the new Vitals screen (Notifications & Monitoring).
 */
data class VitalsUiState(
    val currentAlert: HealthAlert? = null,
    val lastLocation: LocationData? = null,
    val notifications: List<Notification> = emptyList(),
    val biometricEvents: List<BiometricEvent> = emptyList(),
    val unreadEventsCount: Int = 0,
    val isLoading: Boolean = false,
    val showAllEvents: Boolean = false,
    val hasMoreEvents: Boolean = false,
    val currentEventsPage: Int = 1,
    
    // Caregiver mode fields
    val isCaregiverMode: Boolean = false,
    val linkedPatients: List<LinkedPatient> = emptyList(),
    val selectedPatient: LinkedPatient? = null,
    val patientAlerts: List<PatientAlert> = emptyList(),
    val errorMessage: String? = null,
    val lastRefreshTime: Long = 0
)

/**
 * ViewModel for the NEW Vitals screen.
 * 
 * Responsibilities:
 * - Manage health notifications
 * - Track GPS location
 * - Display day summary
 * - Show urgent alerts
 * - **Caregiver mode**: Fetch and display linked patient data
 * 
 * Note: Biometric data is now in BiometricsViewModel
 */
class VitalsViewModel(private val context: Context) : ViewModel() {
    
    companion object {
        private const val TAG = "VitalsViewModel"
        private const val POLLING_INTERVAL_MS = 60_000L // 60 seconds
        private const val PREFS_NAME = "vitals_notif_prefs"
        private const val KEY_LAST_NOTIFIED_TS = "last_notified_event_ts"
        private const val NEW_EVENT_WINDOW_MS = 10 * 60 * 1000L // 10 minutes
    }
    
    private val _uiState = MutableStateFlow(VitalsUiState())
    val uiState: StateFlow<VitalsUiState> = _uiState.asStateFlow()
    
    private val patientDataRepository = PatientDataRepository(context)
    private val notificationRepository = NotificationRepository(context)
    private val biometricEventRepository = BiometricEventRepository(context)
    private val pairingDao = AppDatabase.getDatabase(context).pairingDao()
    
    private var pollingJob: Job? = null
    
    init {
        loadInitialData()
        observeLinkedPatients()
    }
    
    /**
     * Observe linked patients from local database.
     * Automatically updates when pairings change.
     */
    private fun observeLinkedPatients() {
        viewModelScope.launch {
            val userRole = UserRole.getFromPreferences(context)
            val isCaregiver = userRole == UserRole.CAREGIVER
            
            _uiState.update { it.copy(isCaregiverMode = isCaregiver) }
            
            if (isCaregiver) {
                pairingDao.getCaregiverPatients().collect { pairings ->
                    val linkedPatients = pairings.mapNotNull { pairing ->
                        if (pairing.patientId != null && pairing.patientName != null) {
                            LinkedPatient(
                                patientId = pairing.patientId,
                                patientName = pairing.patientName,
                                pairingId = pairing.pairingId
                            )
                        } else null
                    }
                    
                    _uiState.update { state ->
                        state.copy(
                            linkedPatients = linkedPatients,
                            // Auto-select first patient if none selected
                            selectedPatient = state.selectedPatient 
                                ?: linkedPatients.firstOrNull()
                        )
                    }
                    
                    // Start polling if we have a selected patient
                    _uiState.value.selectedPatient?.let {
                        startPollingPatientData()
                    }
                    
                    Log.d(TAG, "Linked patients updated: ${linkedPatients.size} patients")
                }
            }
        }
    }
    
    /**
     * Select a patient to view (for caregivers with multiple linked patients).
     */
    fun selectPatient(patient: LinkedPatient) {
        _uiState.update { it.copy(selectedPatient = patient) }
        refreshPatientData()
    }
    
    /**
     * Start periodic polling for patient data.
     */
    private fun startPollingPatientData() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (true) {
                refreshPatientData()
                delay(POLLING_INTERVAL_MS)
            }
        }
    }
    
    /**
     * Stop polling (called when leaving the screen).
     */
    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }
    
    /**
     * Manually refresh patient data.
     */
    fun refreshPatientData() {
        val patient = _uiState.value.selectedPatient ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            
            try {
                // Fetch alerts from API
                val alertsResult = patientDataRepository.getPatientAlerts(
                    patientId = patient.patientId,
                    limit = 20
                )
                
                alertsResult.fold(
                    onSuccess = { response ->
                        val mostUrgentAlert = response.alerts
                            .filter { it.severity == "urgent" || it.severity == "high" }
                            .maxByOrNull { it.createdAt }
                        
                        _uiState.update { state ->
                            state.copy(
                                patientAlerts = response.alerts,
                                currentAlert = mostUrgentAlert?.let { alert ->
                                    HealthAlert(
                                        title = alert.title,
                                        description = alert.body,
                                        timestamp = alert.createdAt,
                                        metricType = alert.type
                                    )
                                },
                                isLoading = false,
                                lastRefreshTime = System.currentTimeMillis()
                            )
                        }
                        Log.d(TAG, "Fetched ${response.alerts.size} alerts for patient ${patient.patientId}")
                    },
                    onFailure = { error ->
                        Log.e(TAG, "Failed to fetch patient alerts: ${error.message}")
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = error.message
                            )
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing patient data", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }
    
    /**
     * Clear error message.
     */
    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
    
    /**
     * Load initial data: biometric events, notifications, location
     */
    private fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            val isCaregiverMode = _uiState.value.isCaregiverMode
            
            try {
                // Fetch biometric events from API (primary source for Vitals notifications)
                val eventsResult = biometricEventRepository.getEvents(limit = 20, page = 1, isCaregiverMode = isCaregiverMode)
                val biometricEvents = eventsResult.fold(
                    onSuccess = { response ->
                        biometricEventRepository.mapToEvents(response, isCaregiverMode)
                            .filter { it.severity == EventSeverity.WARNING || it.severity == EventSeverity.CRITICAL }
                    },
                    onFailure = { error ->
                        Log.w(TAG, "Failed to fetch biometric events: ${error.message}")
                        emptyList()
                    }
                )
                val hasMore = eventsResult.getOrNull()?.hasMore ?: false
                
                // Fetch unread count
                val unreadCount = biometricEventRepository.getUnreadCount().getOrElse { 0 }
                
                // Find most urgent biometric event as current alert
                val urgentEvent = biometricEvents
                    .filter { it.severity == EventSeverity.CRITICAL || it.severity == EventSeverity.WARNING }
                    .filter { !it.isRead }
                    .maxByOrNull { it.recordedAt }
                
                val currentAlert = urgentEvent?.let { event ->
                    HealthAlert(
                        title = when (event.severity) {
                            EventSeverity.CRITICAL -> "⚠️ Alerta Crítica"
                            EventSeverity.WARNING -> "⚠️ Advertencia"
                            else -> "Notificación"
                        },
                        description = if (isCaregiverMode && event.patientName != null) {
                            "${event.patientName}: ${event.message}"
                        } else {
                            event.message
                        },
                        timestamp = event.recordedAt,
                        metricType = event.type.name.lowercase()
                    )
                }
                
                // Also fetch legacy notifications for backwards compatibility
                val notificationsResult = notificationRepository.getNotifications()
                val notifications = notificationsResult.getOrElse { 
                    Log.w(TAG, "Failed to fetch notifications from API, using empty list: ${it.message}")
                    emptyList()
                }
                
                // Mock location (Medellin, Colombia) - TODO: Implement real location tracking
                val mockLocation = LocationData(
                    latitude = 6.2442,
                    longitude = -75.5812,
                    address = "Medellín, Colombia",
                    timestamp = System.currentTimeMillis() - 120_000, // 2 minutes ago
                    accuracy = 10f
                )
                
                _uiState.update { state ->
                    state.copy(
                        currentAlert = currentAlert,
                        lastLocation = mockLocation,
                        notifications = notifications,
                        biometricEvents = biometricEvents,
                        unreadEventsCount = unreadCount,
                        hasMoreEvents = hasMore,
                        currentEventsPage = 1,
                        isLoading = false
                    )
                }
                
                // Fire OS notifications for new unread events
                postOsNotificationsForNewEvents(biometricEvents)
                
                Log.d(TAG, "Initial data loaded: ${biometricEvents.size} biometric events, ${notifications.size} notifications")
                
            } catch (e: Exception) {
                Log.e(TAG, "Error loading initial data", e)
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }
    
    /**
     * Dismiss the current alert
     */
    fun dismissAlert() {
        _uiState.update { it.copy(currentAlert = null) }
    }
    
    /**
     * Mark notification as read (updates both UI and API)
     */
    fun markNotificationAsRead(notificationId: String) {
        // Update UI immediately for responsiveness
        _uiState.update { state ->
            state.copy(
                notifications = state.notifications.map { notification ->
                    if (notification.id == notificationId) {
                        notification.copy(isRead = true)
                    } else {
                        notification
                    }
                }
            )
        }
        
        // Sync with API in background
        viewModelScope.launch {
            val result = notificationRepository.markAsRead(notificationId)
            if (result.isFailure) {
                Log.w(TAG, "Failed to sync notification read status to API: ${result.exceptionOrNull()?.message}")
                // Note: Not reverting UI since user action was intentional
            }
        }
    }
    
    /**
     * Refresh notifications from API
     */
    fun refreshNotifications() {
        viewModelScope.launch {
            try {
                val result = notificationRepository.getNotifications()
                result.onSuccess { notifications ->
                    _uiState.update { state ->
                        state.copy(notifications = notifications)
                    }
                    Log.d(TAG, "Notifications refreshed: ${notifications.size} notifications")
                }.onFailure { error ->
                    Log.e(TAG, "Failed to refresh notifications: ${error.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing notifications", e)
            }
        }
    }
    
    /**
     * Refresh biometric events from API.
     * Called on pull-to-refresh in Vitals screen.
     */
    fun refreshBiometricEvents() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            val isCaregiverMode = _uiState.value.isCaregiverMode
            
            try {
                val eventsResult = biometricEventRepository.getEvents(limit = 20, page = 1, isCaregiverMode = isCaregiverMode)
                eventsResult.fold(
                    onSuccess = { response ->
                        val biometricEvents = biometricEventRepository.mapToEvents(response, isCaregiverMode)
                            .filter { it.severity == EventSeverity.WARNING || it.severity == EventSeverity.CRITICAL }
                        
                        // Find most urgent event for alert banner
                        val urgentEvent = biometricEvents
                            .filter { it.severity == EventSeverity.CRITICAL || it.severity == EventSeverity.WARNING }
                            .filter { !it.isRead }
                            .maxByOrNull { it.recordedAt }
                        
                        val currentAlert = urgentEvent?.let { event ->
                            HealthAlert(
                                title = when (event.severity) {
                                    EventSeverity.CRITICAL -> "⚠️ Alerta Crítica"
                                    EventSeverity.WARNING -> "⚠️ Advertencia"
                                    else -> "Notificación"
                                },
                                description = if (isCaregiverMode && event.patientName != null) {
                                    "${event.patientName}: ${event.message}"
                                } else {
                                    event.message
                                },
                                timestamp = event.recordedAt,
                                metricType = event.type.name.lowercase()
                            )
                        }
                        
                        _uiState.update { state ->
                            state.copy(
                                biometricEvents = biometricEvents,
                                currentAlert = currentAlert ?: state.currentAlert,
                                hasMoreEvents = response.hasMore,
                                currentEventsPage = 1,
                                showAllEvents = false,
                                isLoading = false,
                                lastRefreshTime = System.currentTimeMillis()
                            )
                        }
                        postOsNotificationsForNewEvents(biometricEvents)
                        Log.d(TAG, "Biometric events refreshed: ${biometricEvents.size} events")
                    },
                    onFailure = { error ->
                        Log.e(TAG, "Failed to refresh biometric events: ${error.message}")
                        _uiState.update { it.copy(isLoading = false, errorMessage = error.message) }
                    }
                )
                
                // Also refresh unread count
                val unreadCount = biometricEventRepository.getUnreadCount().getOrElse { 0 }
                _uiState.update { it.copy(unreadEventsCount = unreadCount) }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing biometric events", e)
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }
    
    /**
     * Show all currently loaded events or load the next page if all are already visible.
     * First tap: expands to show all fetched events (up to page limit).
     * Subsequent taps: loads next page from API and appends.
     */
    fun showMoreEvents() {
        val state = _uiState.value
        if (!state.showAllEvents) {
            _uiState.update { it.copy(showAllEvents = true) }
        } else if (state.hasMoreEvents) {
            loadMoreEvents()
        }
    }
    
    private fun loadMoreEvents() {
        val state = _uiState.value
        val nextPage = state.currentEventsPage + 1
        viewModelScope.launch {
            val isCaregiverMode = state.isCaregiverMode
            val result = biometricEventRepository.getEvents(limit = 20, page = nextPage, isCaregiverMode = isCaregiverMode)
            result.onSuccess { response ->
                val moreEvents = biometricEventRepository.mapToEvents(response, isCaregiverMode)
                    .filter { it.severity == EventSeverity.WARNING || it.severity == EventSeverity.CRITICAL }
                _uiState.update { s ->
                    s.copy(
                        biometricEvents = s.biometricEvents + moreEvents,
                        hasMoreEvents = response.hasMore,
                        currentEventsPage = nextPage
                    )
                }
                Log.d(TAG, "Loaded page $nextPage: ${moreEvents.size} more events")
            }.onFailure { error ->
                Log.e(TAG, "Failed to load more events: ${error.message}")
            }
        }
    }
    
    /**
     * Fire an OS notification for each unread biometric event that arrived
     * within the last [NEW_EVENT_WINDOW_MS] and hasn't been notified yet.
     * Uses SharedPreferences to track the highest already-notified event timestamp.
     */
    private fun postOsNotificationsForNewEvents(events: List<BiometricEvent>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val lastNotifiedTs = prefs.getLong(KEY_LAST_NOTIFIED_TS, 0L)
        val cutoff = System.currentTimeMillis() - NEW_EVENT_WINDOW_MS
        
        val newEvents = events.filter { !it.isRead && it.recordedAt > lastNotifiedTs && it.recordedAt > cutoff }
        
        var maxTs = lastNotifiedTs
        newEvents.forEach { event ->
            val severity = if (event.severity == EventSeverity.CRITICAL) "critical" else "warning"
            val title = when (event.severity) {
                EventSeverity.CRITICAL -> "⚠️ Alerta Crítica de Salud"
                EventSeverity.WARNING -> "⚠️ Advertencia de Salud"
                else -> "Notificación de Salud"
            }
            VitalsNotificationHelper.showLocalAnomalyNotification(context, title, event.message, severity)
            if (event.recordedAt > maxTs) maxTs = event.recordedAt
        }
        
        if (maxTs > lastNotifiedTs) {
            prefs.edit().putLong(KEY_LAST_NOTIFIED_TS, maxTs).apply()
        }
        
        if (newEvents.isNotEmpty()) {
            Log.i(TAG, "Posted ${newEvents.size} OS notifications for new events")
        }
    }
    
    /**
     * Refresh location data
     */
    fun refreshLocation() {
        viewModelScope.launch {
            try {
                // TODO: Implement actual GPS location fetch
                Log.d(TAG, "Location refresh requested")
                
                // For now, just update timestamp
                _uiState.update { state ->
                    state.lastLocation?.let { location ->
                        state.copy(
                            lastLocation = location.copy(
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    } ?: state
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing location", e)
            }
        }
    }
    
    /**
     * Load more notifications (pagination)
     */
    fun loadMoreNotifications() {
        viewModelScope.launch {
            try {
                // TODO: Implement pagination from database
                Log.d(TAG, "Load more notifications requested")
                
            } catch (e: Exception) {
                Log.e(TAG, "Error loading more notifications", e)
            }
        }
    }
}

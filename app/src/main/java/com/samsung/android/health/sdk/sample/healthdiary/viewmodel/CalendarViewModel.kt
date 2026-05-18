package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricsHistoryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricHistoryItem
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PatientHealthSummaryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.HeartRateSummary
import com.samsung.android.health.sdk.sample.healthdiary.api.models.StepsSummary
import com.samsung.android.health.sdk.sample.healthdiary.api.models.SleepSummary
import com.samsung.android.health.sdk.sample.healthdiary.api.models.Medication
import com.samsung.android.health.sdk.sample.healthdiary.api.models.MedicationWithTakes
import com.samsung.android.health.sdk.sample.healthdiary.api.models.CalendarEvent
import com.samsung.android.health.sdk.sample.healthdiary.api.models.MonthlyReportResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.FullUserProfileResponse
import com.samsung.android.health.sdk.sample.healthdiary.data.repository.WatchHealthIngestionRepository
import com.samsung.android.health.sdk.sample.healthdiary.data.room.AppDatabase
import com.samsung.android.health.sdk.sample.healthdiary.data.room.entity.BloodPressureReadingEntity
import com.samsung.android.health.sdk.sample.healthdiary.health.classification.BloodPressureClassification
import com.samsung.android.health.sdk.sample.healthdiary.repository.PatientDataRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.UserRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * UI state for calendar biometric analysis.
 */
data class BiometricAnalysisUiState(
    val isLoading: Boolean = true,
    val healthSummary: PatientHealthSummaryResponse? = null,
    val patientName: String? = null,
    val role: String = "none",  // "caregiver", "patient", or "none"
    val error: String? = null,
    val lastUpdatedText: String = "Cargando...",
    // Blood Pressure data
    val hasBPReadings: Boolean = false,
    val latestBPReading: BloodPressureReadingEntity? = null,
    val bpClassificationLabel: String? = null,
    // Biometrics History (for caregivers viewing full patient history)
    val biometricsHistory: BiometricsHistoryResponse? = null,
    val isLoadingHistory: Boolean = false,
    val historyError: String? = null
)

/**
 * UI state for medications.
 */
data class MedicationsUiState(
    val isLoading: Boolean = true,
    val medications: List<MedicationWithTakes> = emptyList(),
    val error: String? = null,
    val userRole: String = "none",  // "caregiver", "patient", or "none"
    val isEditable: Boolean = true  // false for caregivers viewing patient's medications
)

/**
 * UI state for calendar.
 */
data class CalendarUiState(
    val currentYear: Int = LocalDate.now().year,
    val currentMonth: Int = LocalDate.now().monthValue,
    val currentDay: Int = LocalDate.now().dayOfMonth,
    val monthName: String = "",
    val daysInMonth: Int = 0,
    val startDayOffset: Int = 0, // 0 = Monday, 6 = Sunday
    val calendarEvents: Map<Int, CalendarEventStatus> = emptyMap(),
    val monthlyReport: MonthlyReportResponse? = null
)

/**
 * Status of events for a calendar day.
 */
data class CalendarEventStatus(
    val hasMedication: Boolean = false,
    val medicationsTaken: Int = 0,
    val totalMedications: Int = 0,
    val hasAppointment: Boolean = false // Future: integrate appointments
)

/**
 * ViewModel for Calendar screen biometric analysis.
 * 
 * Loads health summary based on user role:
 * - Caregiver: Fetches health summary for their primary patient
 * - Patient: Fetches their own health summary
 * - None: Shows empty state
 * 
 * Also manages medications and calendar events.
 */
class CalendarViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CalendarViewModel"
    }

    private val userRepository = UserRepository(application.applicationContext)
    private val patientDataRepository = PatientDataRepository(application.applicationContext)
    private val watchHealthRepository = WatchHealthIngestionRepository(application.applicationContext)
    private val medicationRepository = MedicationRepository(application.applicationContext)
    
    // Blood pressure DAO for observing BP readings
    private val bloodPressureDao by lazy {
        AppDatabase.getDatabase(application.applicationContext).bloodPressureReadingDao()
    }

    private val _biometricState = MutableStateFlow(BiometricAnalysisUiState())
    val biometricState: StateFlow<BiometricAnalysisUiState> = _biometricState.asStateFlow()

    private val _medicationsState = MutableStateFlow(MedicationsUiState())
    val medicationsState: StateFlow<MedicationsUiState> = _medicationsState.asStateFlow()
    
    // Store current patient ID for caregiver mode
    private var currentPatientId: String? = null
    private var currentUserRole: String = "none"

    // Cached profile to avoid duplicate /user/profile/full requests fired by
    // the multiple init-time loaders and sensor Flow observers. The mutex
    // serializes the first concurrent miss so we issue a single network call.
    private var cachedProfile: FullUserProfileResponse? = null
    private val profileMutex = Mutex()

    private suspend fun getCachedProfile(): Result<FullUserProfileResponse> {
        cachedProfile?.let { return Result.success(it) }
        return profileMutex.withLock {
            cachedProfile?.let { return@withLock Result.success(it) }
            val result = userRepository.getFullProfile()
            result.getOrNull()?.let { cachedProfile = it }
            result
        }
    }

    private val _calendarState = MutableStateFlow(CalendarUiState())
    val calendarState: StateFlow<CalendarUiState> = _calendarState.asStateFlow()

    init {
        loadBiometricData()
        observeLocalHealthData()
        observeBloodPressureReadings()
        loadMedications()
        initializeCalendar()
    }

    /**
     * Initialize calendar with current month.
     */
    private fun initializeCalendar() {
        val now = LocalDate.now()
        updateCalendarMonth(now.year, now.monthValue)
    }

    /**
     * Update calendar to a specific month.
     */
    fun updateCalendarMonth(year: Int, month: Int) {
        val yearMonth = YearMonth.of(year, month)
        val firstDayOfMonth = yearMonth.atDay(1)
        
        // Get the day of week (1 = Monday, 7 = Sunday) and convert to offset (0-6)
        val startDayOffset = firstDayOfMonth.dayOfWeek.value - 1
        
        val monthName = yearMonth.month.getDisplayName(TextStyle.FULL, Locale("es", "ES"))
            .replaceFirstChar { it.uppercase() }
        
        _calendarState.value = _calendarState.value.copy(
            currentYear = year,
            currentMonth = month,
            currentDay = if (year == LocalDate.now().year && month == LocalDate.now().monthValue) {
                LocalDate.now().dayOfMonth
            } else {
                -1 // No current day highlight for other months
            },
            monthName = "$monthName $year",
            daysInMonth = yearMonth.lengthOfMonth(),
            startDayOffset = startDayOffset
        )
        
        // Load calendar events for this month
        loadCalendarEvents(year, month)
    }

    /**
     * Navigate to previous month.
     */
    fun previousMonth() {
        val current = _calendarState.value
        val yearMonth = YearMonth.of(current.currentYear, current.currentMonth).minusMonths(1)
        updateCalendarMonth(yearMonth.year, yearMonth.monthValue)
    }

    /**
     * Navigate to next month.
     */
    fun nextMonth() {
        val current = _calendarState.value
        val yearMonth = YearMonth.of(current.currentYear, current.currentMonth).plusMonths(1)
        updateCalendarMonth(yearMonth.year, yearMonth.monthValue)
    }

    /**
     * Load calendar events from API.
     * Uses currentPatientId if set (caregiver viewing patient's calendar).
     */
    private fun loadCalendarEvents(year: Int, month: Int) {
        viewModelScope.launch {
            val result = medicationRepository.getCalendarEvents(year, month, currentPatientId)
            
            result.fold(
                onSuccess = { events ->
                    val eventsMap = events.associate { event ->
                        val day = event.date.split("-").last().toIntOrNull() ?: 0
                        day to CalendarEventStatus(
                            hasMedication = event.hasMedication,
                            medicationsTaken = event.medicationsTaken,
                            totalMedications = event.totalMedications
                        )
                    }
                    
                    _calendarState.value = _calendarState.value.copy(
                        calendarEvents = eventsMap
                    )
                    
                    Log.i(TAG, "Loaded ${events.size} calendar events for $year-$month")
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to load calendar events: ${error.message}")
                }
            )
            
            // Also load monthly report
            val reportResult = medicationRepository.getMonthlyReport(year, month, currentPatientId)
            reportResult.fold(
                onSuccess = { report ->
                    _calendarState.value = _calendarState.value.copy(
                        monthlyReport = report
                    )
                    Log.i(TAG, "Monthly adherence: ${report.overallAdherence}%")
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to load monthly report: ${error.message}")
                }
            )
        }
    }

    /**
     * Load medications with today's status.
     * 
     * For caregivers: loads patient's medications (read-only)
     * For patients: loads own medications (editable)
     */
    fun loadMedications() {
        viewModelScope.launch {
            _medicationsState.value = MedicationsUiState(isLoading = true)
            
            // First, get user profile to determine role
            val profileResult = getCachedProfile()
            
            profileResult.fold(
                onSuccess = { profile ->
                    currentUserRole = profile.role ?: "none"
                    
                    when (profile.role) {
                        "caregiver" -> {
                            // Load patient's medications (read-only)
                            val patientId = profile.getPrimaryPatientId()
                            if (patientId != null) {
                                currentPatientId = patientId
                                loadMedicationsForUser(patientId, isEditable = false, role = "caregiver")
                            } else {
                                _medicationsState.value = MedicationsUiState(
                                    isLoading = false,
                                    userRole = "caregiver",
                                    isEditable = false,
                                    error = "No tienes pacientes vinculados"
                                )
                            }
                        }
                        else -> {
                            // Patient or none: load own medications (editable)
                            currentPatientId = null
                            loadMedicationsForUser(null, isEditable = true, role = profile.role ?: "none")
                        }
                    }
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to load profile: ${error.message}")
                    // Fallback: load own medications
                    loadMedicationsForUser(null, isEditable = true, role = "none")
                }
            )
        }
    }
    
    /**
     * Internal helper to load medications for a user.
     */
    private suspend fun loadMedicationsForUser(patientId: String?, isEditable: Boolean, role: String) {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val result = medicationRepository.getMedicationsWithTodayStatus(today, patientId)
        
        result.fold(
            onSuccess = { medications ->
                _medicationsState.value = MedicationsUiState(
                    isLoading = false,
                    medications = medications,
                    userRole = role,
                    isEditable = isEditable
                )
                Log.i(TAG, "Loaded ${medications.size} medications for ${patientId ?: "self"}, editable=$isEditable")
            },
            onFailure = { error ->
                _medicationsState.value = MedicationsUiState(
                    isLoading = false,
                    error = error.message,
                    userRole = role,
                    isEditable = isEditable
                )
                Log.e(TAG, "Failed to load medications: ${error.message}")
            }
        )
    }
    
    // State for day medication history sheet
    private val _dayMedicationsState = MutableStateFlow(MedicationsUiState())
    val dayMedicationsState: StateFlow<MedicationsUiState> = _dayMedicationsState.asStateFlow()
    
    /**
     * Load medications for a specific date (for history view).
     * 
     * @param dateStr Date in YYYY-MM-DD format
     */
    fun loadMedicationsForDate(dateStr: String) {
        viewModelScope.launch {
            _dayMedicationsState.value = MedicationsUiState(isLoading = true)
            
            val result = medicationRepository.getMedicationsWithTodayStatus(dateStr, currentPatientId)
            
            result.fold(
                onSuccess = { medications ->
                    _dayMedicationsState.value = MedicationsUiState(
                        isLoading = false,
                        medications = medications,
                        userRole = currentUserRole,
                        isEditable = _medicationsState.value.isEditable
                    )
                    Log.i(TAG, "Loaded ${medications.size} medications for date $dateStr")
                },
                onFailure = { error ->
                    _dayMedicationsState.value = MedicationsUiState(
                        isLoading = false,
                        error = error.message,
                        userRole = currentUserRole,
                        isEditable = _medicationsState.value.isEditable
                    )
                    Log.e(TAG, "Failed to load medications for date: ${error.message}")
                }
            )
        }
    }
    
    /**
     * Mark a medication as taken for a specific date.
     */
    fun takeMedicationForDate(medicationId: String, dateStr: String) {
        viewModelScope.launch {
            // For now, only allow marking for today
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            if (dateStr != today) {
                Log.w(TAG, "Cannot mark medication for past/future date")
                return@launch
            }
            
            val result = medicationRepository.takeMedication(medicationId)
            result.fold(
                onSuccess = {
                    loadMedicationsForDate(dateStr)
                    loadMedications()
                    val current = _calendarState.value
                    loadCalendarEvents(current.currentYear, current.currentMonth)
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to mark medication as taken: ${error.message}")
                }
            )
        }
    }
    
    /**
     * Unmark a medication as taken for a specific date.
     */
    fun untakeMedicationForDate(medicationId: String, dateStr: String) {
        viewModelScope.launch {
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            if (dateStr != today) {
                Log.w(TAG, "Cannot unmark medication for past date")
                return@launch
            }
            
            val result = medicationRepository.untakeMedication(medicationId, dateStr)
            result.fold(
                onSuccess = {
                    loadMedicationsForDate(dateStr)
                    loadMedications()
                    val current = _calendarState.value
                    loadCalendarEvents(current.currentYear, current.currentMonth)
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to unmark medication: ${error.message}")
                }
            )
        }
    }

    /**
     * Mark a medication as taken.
     *
     * If [scheduledTime] is provided, the take is associated with that
     * specific slot so the card for that slot can hide independently while
     * the other slots remain actionable.
     */
    fun takeMedication(medicationId: String, scheduledTime: String? = null) {
        viewModelScope.launch {
            val result = medicationRepository.takeMedication(
                medicationId = medicationId,
                scheduledTime = scheduledTime
            )

            result.fold(
                onSuccess = {
                    Log.i(
                        TAG,
                        "Medication $medicationId marked as taken" +
                            (scheduledTime?.let { " (slot $it)" } ?: "")
                    )
                    // Refresh medications list
                    loadMedications()
                    // Refresh calendar events
                    val current = _calendarState.value
                    loadCalendarEvents(current.currentYear, current.currentMonth)
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to mark medication as taken: ${error.message}")
                }
            )
        }
    }

    /**
     * Remove medication take.
     */
    fun untakeMedication(medicationId: String, scheduledTime: String? = null) {
        viewModelScope.launch {
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val result = medicationRepository.untakeMedication(
                medicationId = medicationId,
                date = today,
                scheduledTime = scheduledTime
            )

            result.fold(
                onSuccess = {
                    Log.i(
                        TAG,
                        "Medication $medicationId unmarked" +
                            (scheduledTime?.let { " (slot $it)" } ?: "")
                    )
                    // Refresh medications list
                    loadMedications()
                    // Refresh calendar events
                    val current = _calendarState.value
                    loadCalendarEvents(current.currentYear, current.currentMonth)
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to unmark medication: ${error.message}")
                }
            )
        }
    }

    /**
     * Permanently delete a medication reminder.
     * Triggered from the swipe-to-dismiss gesture on the calendar list.
     */
    fun deleteMedication(medicationId: String) {
        viewModelScope.launch {
            val result = medicationRepository.deleteMedication(medicationId)
            result.fold(
                onSuccess = {
                    Log.i(TAG, "Medication $medicationId deleted")
                    loadMedications()
                    val current = _calendarState.value
                    loadCalendarEvents(current.currentYear, current.currentMonth)
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to delete medication: ${error.message}")
                }
            )
        }
    }

    /**
     * Observe local health data changes for real-time updates (patients only).
     */
    private fun observeLocalHealthData() {
        // Observe heart rate changes
        viewModelScope.launch {
            watchHealthRepository.getLatestHeartRateFlow().collect { hrEntity ->
                // Only refresh if current role is patient and data changed
                val currentState = _biometricState.value
                if (currentState.role == "patient" && hrEntity != null) {
                    Log.i(TAG, "Heart rate updated: ${hrEntity.bpm} BPM - refreshing display")
                    // Refresh the local data to update UI
                    val profile = getCachedProfile().getOrNull()
                    if (profile != null) {
                        loadLocalHealthSummary(profile.id, profile.role ?: "patient")
                    }
                }
            }
        }
        
        // Observe steps changes
        viewModelScope.launch {
            val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            watchHealthRepository.getTodayStepsFlow(today).collect { stepsEntity ->
                val currentState = _biometricState.value
                if (currentState.role == "patient" && stepsEntity != null) {
                    Log.i(TAG, "Steps updated: ${stepsEntity.steps} - refreshing display")
                    val profile = getCachedProfile().getOrNull()
                    if (profile != null) {
                        loadLocalHealthSummary(profile.id, profile.role ?: "patient")
                    }
                }
            }
        }
    }

    /**
     * Observe blood pressure readings from local Room DB.
     * Updates BiometricAnalysisUiState with BP data when readings exist.
     */
    private fun observeBloodPressureReadings() {
        viewModelScope.launch {
            // Get user profile first to get userId
            val profileResult = getCachedProfile()
            val userId = profileResult.getOrNull()?.id
            if (userId == null) {
                Log.w(TAG, "No user ID available for BP observation")
                return@launch
            }
            
            bloodPressureDao.getReadingsForUser(userId).collect { readings ->
                val hasBP = readings.isNotEmpty()
                val latestReading = readings.firstOrNull() // Already ordered DESC by timestamp
                
                val classificationLabel = latestReading?.let { reading ->
                    val classification = BloodPressureClassification.classifyBloodPressure(reading.systolic, reading.diastolic)
                    when (classification.stage) {
                        "normal" -> "Normal"
                        "elevated" -> "Elevada"
                        "hypertension_stage_1" -> "Hipertensión 1"
                        "hypertension_stage_2" -> "Hipertensión 2"
                        "hypertensive_crisis" -> "Crisis"
                        else -> "Normal"
                    }
                }
                
                Log.i(TAG, "BP readings observed: count=${readings.size}, latest=${latestReading?.systolic}/${latestReading?.diastolic}")
                
                _biometricState.value = _biometricState.value.copy(
                    hasBPReadings = hasBP,
                    latestBPReading = latestReading,
                    bpClassificationLabel = classificationLabel
                )
            }
        }
    }

    /**
     * Refresh biometric data.
     */
    fun refreshBiometricData() {
        loadBiometricData()
    }

    /**
     * Load biometric data based on user role.
     */
    private fun loadBiometricData() {
        viewModelScope.launch {
            _biometricState.value = BiometricAnalysisUiState(isLoading = true)
            
            // First, get user profile to determine role
            val profileResult = getCachedProfile()
            
            profileResult.fold(
                onSuccess = { profile ->
                    Log.i(TAG, "Profile loaded: role=${profile.role}")
                    
                    when (profile.role) {
                        "caregiver" -> {
                            // Get primary patient's health summary
                            val primaryPatientId = profile.getPrimaryPatientId()
                            if (primaryPatientId != null) {
                                loadPatientHealthSummary(primaryPatientId, profile.role)
                            } else {
                                _biometricState.value = BiometricAnalysisUiState(
                                    isLoading = false,
                                    role = profile.role,
                                    error = "No tienes pacientes vinculados"
                                )
                            }
                        }
                        "patient" -> {
                            // Get own health summary from LOCAL database (real-time watch data)
                            loadLocalHealthSummary(profile.id, profile.role)
                        }
                        else -> {
                            // No role set - show own health data from LOCAL database (real-time watch data)
                            Log.i(TAG, "No role set, showing own health data from local DB for user ${profile.id}")
                            loadLocalHealthSummary(profile.id, profile.role ?: "none")
                        }
                    }
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to load profile: ${error.message}")
                    _biometricState.value = BiometricAnalysisUiState(
                        isLoading = false,
                        error = error.message
                    )
                }
            )
        }
    }

    /**
     * Load health summary from LOCAL database (for patients viewing their own data).
     * This provides real-time data directly from the watch without API round-trip.
     */
    private suspend fun loadLocalHealthSummary(patientId: String, role: String) {
        try {
            val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            Log.i(TAG, "📊 [LOCAL_DATA] Loading health summary for date: $today, role: $role, patientId: $patientId")
            
            // Read from local Room DB
            val latestHR = watchHealthRepository.getLatestHeartRate()
            val todaySteps = watchHealthRepository.getTodaySteps(today)
            val todaySleep = watchHealthRepository.getTodaySleep(today)
            val dailySummary = watchHealthRepository.getDailySummary(today)
            
            // Detailed diagnostic logging
            Log.i(TAG, "📊 [LOCAL_DATA] Query Results:")
            Log.i(TAG, "📊 [LOCAL_DATA]   - latestHR: ${latestHR?.bpm ?: "NULL"} bpm (ts: ${latestHR?.measurementTimestamp ?: "N/A"})")
            Log.i(TAG, "📊 [LOCAL_DATA]   - todaySteps: ${todaySteps ?: "NULL"}")
            Log.i(TAG, "📊 [LOCAL_DATA]   - todaySleep: ${todaySleep ?: "NULL"} min")
            Log.i(TAG, "📊 [LOCAL_DATA]   - dailySummary: ${if (dailySummary != null) "EXISTS (avgHR=${dailySummary.avgHeartRate}, steps=${dailySummary.steps})" else "NULL"}")
            
            // Convert to PatientHealthSummaryResponse format
            val summary = PatientHealthSummaryResponse(
                patientId = patientId,
                heartRate = if (latestHR != null) {
                    // Use aggregated values from daily summary if available, otherwise use latest reading
                    val avgHr = dailySummary?.avgHeartRate ?: latestHR.bpm
                    val minHr = dailySummary?.minHeartRate ?: latestHR.bpm
                    val maxHr = dailySummary?.maxHeartRate ?: latestHR.bpm
                    Log.i(TAG, "📊 [LOCAL_DATA] Creating HeartRateSummary: avg=$avgHr, min=$minHr, max=$maxHr, available=true")
                    
                    HeartRateSummary(
                        available = true,
                        average = avgHr,
                        min = minHr,
                        max = maxHr,
                        lastReading = latestHR.bpm,
                        lastReadingTime = latestHR.measurementTimestamp
                    )
                } else {
                    Log.w(TAG, "📊 [LOCAL_DATA] No heart rate data found - HeartRateSummary will be unavailable")
                    HeartRateSummary()
                },
                steps = if (todaySteps != null) {
                    StepsSummary(
                        available = true,
                        total = todaySteps,
                        lastUpdated = System.currentTimeMillis()
                    )
                } else {
                    StepsSummary()
                },
                sleep = if (todaySleep != null) {
                    SleepSummary(
                        available = true,
                        totalMinutes = todaySleep,
                        lastUpdated = System.currentTimeMillis()
                    )
                } else {
                    SleepSummary()
                },
                dataAvailable = latestHR != null || todaySteps != null || todaySleep != null,
                lastSync = latestHR?.measurementTimestamp ?: System.currentTimeMillis()
            )
            
            val lastUpdatedText = if (summary.lastSync != null) {
                formatLastUpdated(summary.lastSync)
            } else {
                "Sin sincronizar"
            }
            
            Log.i(TAG, "📊 [LOCAL_DATA] Final summary - dataAvailable=${summary.dataAvailable}, hasHeartRate=${summary.hasHeartRate()}, hasSteps=${summary.hasSteps()}, hasSleep=${summary.hasSleep()}")
            Log.i(TAG, "📊 [LOCAL_DATA] Updating UI state with role=$role, lastUpdated=$lastUpdatedText")
            
            _biometricState.value = BiometricAnalysisUiState(
                isLoading = false,
                healthSummary = summary,
                patientName = null,
                role = role,
                error = null,
                lastUpdatedText = lastUpdatedText,
                isLoadingHistory = true  // Will load MongoDB history next
            )
            
            // Also load MongoDB historical data so patient can see their 30-day trends
            loadBiometricsHistory(patientId)
        } catch (e: Exception) {
            Log.e(TAG, "📊 [LOCAL_DATA] ERROR loading local health summary", e)
            _biometricState.value = BiometricAnalysisUiState(
                isLoading = false,
                role = role,
                error = "Error al cargar datos locales: ${e.message}"
            )
        }
    }

    /**
     * Load health summary for a specific patient from API (for caregivers viewing patient data).
     * Also loads full biometrics history (30 days) for comprehensive view.
     */
    private suspend fun loadPatientHealthSummary(patientId: String, role: String) {
        val result = patientDataRepository.getPatientHealthSummary(patientId)
        
        result.fold(
            onSuccess = { summary ->
                Log.i(TAG, "Health summary loaded for patient $patientId: dataAvailable=${summary.dataAvailable}")
                
                val lastUpdatedText = if (summary.lastSync != null) {
                    formatLastUpdated(summary.lastSync)
                } else {
                    "Sin sincronizar"
                }
                
                _biometricState.value = BiometricAnalysisUiState(
                    isLoading = false,
                    healthSummary = summary,
                    patientName = summary.patientName,
                    role = role,
                    error = null,
                    lastUpdatedText = lastUpdatedText,
                    isLoadingHistory = true  // Will load history next
                )
                
                // Also load full biometrics history for caregivers
                loadBiometricsHistory(patientId)
            },
            onFailure = { error ->
                Log.e(TAG, "Failed to load health summary: ${error.message}")
                _biometricState.value = BiometricAnalysisUiState(
                    isLoading = false,
                    role = role,
                    error = error.message
                )
            }
        )
    }
    
    /**
     * Load full biometrics history for a patient (used by caregivers).
     * Fetches 30 days of heart rate, steps, and sleep data.
     */
    private suspend fun loadBiometricsHistory(patientId: String) {
        val result = patientDataRepository.getBiometricsHistory(
            patientId = patientId,
            limit = 100,
            days = 30
        )
        
        result.fold(
            onSuccess = { history ->
                Log.i(TAG, "Biometrics history loaded for patient $patientId: ${history.count} records, isEmpty=${history.isEmpty}")
                _biometricState.value = _biometricState.value.copy(
                    biometricsHistory = history,
                    isLoadingHistory = false,
                    historyError = null
                )
            },
            onFailure = { error ->
                Log.e(TAG, "Failed to load biometrics history: ${error.message}")
                _biometricState.value = _biometricState.value.copy(
                    isLoadingHistory = false,
                    historyError = error.message
                )
            }
        )
    }
    
    /**
     * Refresh biometrics history (can be called from UI).
     */
    fun refreshBiometricsHistory() {
        val patientId = currentPatientId ?: return
        viewModelScope.launch {
            _biometricState.value = _biometricState.value.copy(isLoadingHistory = true)
            loadBiometricsHistory(patientId)
        }
    }

    /**
     * Format last updated timestamp to human-readable text.
     */
    private fun formatLastUpdated(timestampMs: Long): String {
        val now = System.currentTimeMillis()
        val diffMs = now - timestampMs
        val diffMinutes = diffMs / (1000 * 60)
        val diffHours = diffMs / (1000 * 60 * 60)
        val diffDays = diffMs / (1000 * 60 * 60 * 24)
        
        return when {
            diffMinutes < 1 -> "Justo ahora"
            diffMinutes < 60 -> "Hace $diffMinutes min"
            diffHours < 24 -> "Hace $diffHours h"
            diffDays < 7 -> "Hace $diffDays días"
            else -> "Hace más de una semana"
        }
    }
}

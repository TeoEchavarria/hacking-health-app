package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.FullUserProfileResponse
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.UserRole
import com.samsung.android.health.sdk.sample.healthdiary.data.room.AppDatabase
import com.samsung.android.health.sdk.sample.healthdiary.repository.AuthRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.LogoutResult
import com.samsung.android.health.sdk.sample.healthdiary.repository.UserRepository
import com.samsung.android.health.sdk.sample.healthdiary.utils.SessionInitializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Connection information for linked family members.
 */
data class ConnectionInfo(
    val userId: String,
    val name: String,
    val relationship: String,
    val profilePicture: String? = null,
    val isActive: Boolean = true
)

/**
 * UI state for profile screen.
 */
data class ProfileUiState(
    val userProfile: UserProfile = UserProfile(),
    val connections: List<ConnectionInfo> = emptyList(),
    val role: String = "none",  // "caregiver", "patient", or "none"
    val isLoading: Boolean = false,
    val error: String? = null
)

/**
 * States for the logout process.
 */
sealed class LogoutState {
    object Idle : LogoutState()
    object Loading : LogoutState()
    object Success : LogoutState()
    data class Error(val message: String) : LogoutState()
}

/**
 * States for the irreversible account + data deletion process.
 */
sealed class DeleteAccountState {
    object Idle : DeleteAccountState()
    object Loading : DeleteAccountState()
    object Success : DeleteAccountState()
    data class Error(val message: String) : DeleteAccountState()
}

/**
 * ViewModel for user profile and logout functionality.
 */
class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "ProfileViewModel"
    }

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository(application.applicationContext)

    private val _profileUiState = MutableStateFlow(ProfileUiState(isLoading = true))
    val profileUiState: StateFlow<ProfileUiState> = _profileUiState.asStateFlow()

    private val _logoutState = MutableStateFlow<LogoutState>(LogoutState.Idle)
    val logoutState: StateFlow<LogoutState> = _logoutState.asStateFlow()

    private val _deleteAccountState = MutableStateFlow<DeleteAccountState>(DeleteAccountState.Idle)
    val deleteAccountState: StateFlow<DeleteAccountState> = _deleteAccountState.asStateFlow()

    init {
        // Start with cached data if available (immediate display)
        loadCachedConnectionsIfAvailable()
        // Then load fresh data from API
        loadProfile()
    }
    
    /**
     * Load cached connections from SessionInitializer for immediate display.
     * This provides a better UX while the API call is in progress.
     */
    private fun loadCachedConnectionsIfAvailable() {
        if (SessionInitializer.areRelationshipsLoaded()) {
            val cachedRelationships = SessionInitializer.getActiveRelationships()
            if (cachedRelationships.isNotEmpty()) {
                val cachedConnections = cachedRelationships.map { pairing ->
                    val relationship = when (pairing.role) {
                        "caregiver" -> "Persona a Cuidar"  // User is caregiver, other is patient
                        "patient" -> "Cuidador"  // User is patient, other is caregiver
                        else -> "Conexión"
                    }
                    ConnectionInfo(
                        userId = pairing.otherUserId,
                        name = pairing.otherUserName,
                        relationship = relationship,
                        profilePicture = pairing.otherUserProfilePicture,
                        isActive = true
                    )
                }
                val cachedRole = SessionInitializer.getUserRole()
                _profileUiState.value = _profileUiState.value.copy(
                    connections = cachedConnections,
                    role = cachedRole
                )
                Log.d(TAG, "Loaded ${cachedConnections.size} cached connections, role=$cachedRole")
            }
        }
    }

    /**
     * Refresh the profile data.
     */
    fun refreshProfile() {
        loadProfile()
    }

    /**
     * Initiate logout process.
     * 
     * @param context Application context for OAuth sign-out
     */
    fun logout(context: Context) {
        viewModelScope.launch {
            _logoutState.value = LogoutState.Loading

            when (val result = authRepository.logout(context)) {
                is LogoutResult.Success -> {
                    _logoutState.value = LogoutState.Success
                }
                is LogoutResult.Error -> {
                    _logoutState.value = LogoutState.Error(result.message)
                }
            }
        }
    }

    /**
     * Reset logout state to idle.
     */
    fun resetState() {
        _logoutState.value = LogoutState.Idle
    }

    /**
     * Permanently delete the user's account and all their data on the backend,
     * then wipe ALL local state (token, session, Google sign-in, Room) so
     * nothing of the deleted account remains. On success the screen routes to
     * the login screen.
     */
    fun deleteAccount(context: Context) {
        viewModelScope.launch {
            _deleteAccountState.value = DeleteAccountState.Loading

            userRepository.deleteAccount().fold(
                onSuccess = {
                    // logout() clears token/session/Google and tolerates the now
                    // invalid (401) backend revoke; then wipe the local database.
                    authRepository.logout(context)
                    try {
                        withContext(Dispatchers.IO) {
                            AppDatabase.getDatabase(context).clearAllTables()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to clear local database after deletion", e)
                    }
                    _deleteAccountState.value = DeleteAccountState.Success
                },
                onFailure = { error ->
                    Log.e(TAG, "Account deletion failed: ${error.message}")
                    _deleteAccountState.value =
                        DeleteAccountState.Error(error.message ?: "No se pudo eliminar la cuenta")
                }
            )
        }
    }

    /**
     * Reset account-deletion state to idle.
     */
    fun resetDeleteState() {
        _deleteAccountState.value = DeleteAccountState.Idle
    }

    /**
     * Load user profile from API.
     */
    private fun loadProfile() {
        viewModelScope.launch {
            _profileUiState.value = _profileUiState.value.copy(isLoading = true, error = null)
            
            val result = userRepository.getFullProfile()
            
            result.fold(
                onSuccess = { fullProfile ->
                    Log.i(TAG, "Profile loaded: ${fullProfile.name}, role=${fullProfile.role}")
                    
                    // Convert API response to UI models
                    val userProfile = convertToUserProfile(fullProfile)
                    val connections = convertToConnections(fullProfile)
                    
                    _profileUiState.value = ProfileUiState(
                        userProfile = userProfile,
                        connections = connections,
                        role = fullProfile.role,
                        isLoading = false,
                        error = null
                    )
                },
                onFailure = { error ->
                    Log.e(TAG, "Failed to load profile: ${error.message}")
                    _profileUiState.value = _profileUiState.value.copy(
                        isLoading = false,
                        error = error.message
                    )
                }
            )
        }
    }

    /**
     * Convert API response to UserProfile UI model.
     */
    private fun convertToUserProfile(fullProfile: FullUserProfileResponse): UserProfile {
        val role = when (fullProfile.role) {
            "caregiver" -> UserRole.CAREGIVER
            "patient" -> UserRole.PATIENT
            else -> UserRole.PATIENT
        }
        
        return UserProfile(
            name = fullProfile.name ?: "Usuario",
            email = fullProfile.email ?: "",
            age = 0,  // Not available from API yet
            gender = "",  // Not available from API yet
            height = 0,  // Not available from API yet
            weight = 0,  // Not available from API yet
            role = role,
            avatarUrl = fullProfile.profilePicture
        )
    }

    /**
     * Convert API connections to ConnectionInfo list.
     */
    private fun convertToConnections(fullProfile: FullUserProfileResponse): List<ConnectionInfo> {
        return fullProfile.connections.map { conn ->
            val relationship = when (conn.role) {
                "patient" -> "Persona a Cuidar"
                "caregiver" -> "Cuidador"
                else -> "Conexión"
            }
            
            ConnectionInfo(
                userId = conn.userId,
                name = conn.name,
                relationship = relationship,
                profilePicture = conn.profilePicture,
                isActive = true
            )
        }
    }
}

package com.samsung.android.health.sdk.sample.healthdiary.utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
import com.samsung.android.health.sdk.sample.healthdiary.api.models.MyPairingInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SessionInitializer handles loading and caching user relationship data after login.
 * 
 * This ensures the caregiver-patient relationship persists across app restarts
 * and is immediately available after re-login without requiring manual reconnection.
 * 
 * Usage:
 * 1. Call [initialize] during app startup (after TokenManager.initialize)
 * 2. Call [loadRelationships] after successful login or token validation
 * 3. Read relationship state via [getActiveRelationships] or [hasActiveRelationship]
 */
object SessionInitializer {
    private const val TAG = "SessionInitializer"
    private const val PREFS_NAME = "session_prefs"
    private const val KEY_RELATIONSHIPS = "active_relationships"
    private const val KEY_RELATIONSHIPS_LOADED = "relationships_loaded"
    private const val KEY_USER_ROLE = "user_role"
    private const val KEY_LAST_LOAD_TIME = "last_relationship_load"
    
    @Volatile
    private var prefs: SharedPreferences? = null
    private val lock = Any()
    private val gson = Gson()
    
    /**
     * Initialize the SessionInitializer with application context.
     * Must be called before any other methods.
     */
    fun initialize(context: Context) {
        if (prefs == null) {
            synchronized(lock) {
                if (prefs == null) {
                    prefs = context.applicationContext.getSharedPreferences(
                        PREFS_NAME, 
                        Context.MODE_PRIVATE
                    )
                    Log.d(TAG, "SessionInitializer initialized")
                }
            }
        }
    }
    
    /**
     * Load relationships from the backend API.
     * 
     * This should be called:
     * - After successful login (including OAuth)
     * - On app startup after token validation
     * - NOT on every screen navigation
     * 
     * @return true if relationships were loaded successfully, false otherwise
     */
    suspend fun loadRelationships(): Boolean = withContext(Dispatchers.IO) {
        val token = TokenManager.getToken()
        if (token.isNullOrBlank()) {
            Log.w(TAG, "Cannot load relationships: no auth token")
            return@withContext false
        }
        
        try {
            Log.d(TAG, "Loading relationships from API...")
            val response = RetrofitClient.pairingApiService.getMyPairings("Bearer $token")
            
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    // Save relationships to local storage
                    saveRelationships(body.pairings)
                    
                    // Determine primary role based on relationships
                    val role = determineUserRole(body.pairings)
                    saveUserRole(role)
                    
                    Log.i(TAG, "Loaded ${body.count} relationships, role=$role")
                    return@withContext true
                } else {
                    Log.w(TAG, "Empty response body from /api/pairing/me")
                    // Empty response is valid - user has no relationships
                    saveRelationships(emptyList())
                    saveUserRole("none")
                    return@withContext true
                }
            } else {
                Log.e(TAG, "Failed to load relationships: ${response.code()} ${response.message()}")
                return@withContext false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading relationships", e)
            return@withContext false
        }
    }
    
    /**
     * Save relationships to local preferences.
     */
    private fun saveRelationships(relationships: List<MyPairingInfo>) {
        val json = gson.toJson(relationships)
        prefs?.edit()
            ?.putString(KEY_RELATIONSHIPS, json)
            ?.putBoolean(KEY_RELATIONSHIPS_LOADED, true)
            ?.putLong(KEY_LAST_LOAD_TIME, System.currentTimeMillis())
            ?.apply()
    }
    
    /**
     * Save the determined user role.
     */
    private fun saveUserRole(role: String) {
        prefs?.edit()?.putString(KEY_USER_ROLE, role)?.apply()
    }
    
    /**
     * Determine user's primary role based on their relationships.
     * 
     * Priority: caregiver > patient > none
     * (If user has both roles, caregiver takes precedence)
     */
    private fun determineUserRole(relationships: List<MyPairingInfo>): String {
        return when {
            relationships.any { it.role == "caregiver" } -> "caregiver"
            relationships.any { it.role == "patient" } -> "patient"
            else -> "none"
        }
    }
    
    /**
     * Get cached active relationships.
     * 
     * @return List of active relationships, or empty list if none/not loaded
     */
    fun getActiveRelationships(): List<MyPairingInfo> {
        val json = prefs?.getString(KEY_RELATIONSHIPS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<MyPairingInfo>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing cached relationships", e)
            emptyList()
        }
    }
    
    /**
     * Check if user has any active relationships.
     */
    fun hasActiveRelationship(): Boolean {
        return getActiveRelationships().isNotEmpty()
    }
    
    /**
     * Check if relationships have been loaded (even if empty).
     */
    fun areRelationshipsLoaded(): Boolean {
        return prefs?.getBoolean(KEY_RELATIONSHIPS_LOADED, false) ?: false
    }
    
    /**
     * Get the user's cached role.
     * 
     * @return "caregiver", "patient", or "none"
     */
    fun getUserRole(): String {
        return prefs?.getString(KEY_USER_ROLE, "none") ?: "none"
    }
    
    /**
     * Get timestamp of last successful relationship load.
     */
    fun getLastLoadTime(): Long {
        return prefs?.getLong(KEY_LAST_LOAD_TIME, 0L) ?: 0L
    }
    
    /**
     * Clear all session data (call on logout).
     */
    fun clearSession() {
        prefs?.edit()
            ?.remove(KEY_RELATIONSHIPS)
            ?.remove(KEY_RELATIONSHIPS_LOADED)
            ?.remove(KEY_USER_ROLE)
            ?.remove(KEY_LAST_LOAD_TIME)
            ?.apply()
        Log.d(TAG, "Session data cleared")
    }
    
    /**
     * Check if relationships should be refreshed (e.g., stale data).
     * 
     * @param maxAgeMs Maximum age in milliseconds before data is considered stale
     * @return true if relationships should be refreshed
     */
    fun shouldRefreshRelationships(maxAgeMs: Long = 5 * 60 * 1000): Boolean {
        val lastLoad = getLastLoadTime()
        if (lastLoad == 0L) return true
        return System.currentTimeMillis() - lastLoad > maxAgeMs
    }
}

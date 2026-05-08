package com.samsung.android.health.sdk.sample.healthdiary.utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Secure token manager for authentication tokens.
 * 
 * Supports both JWT tokens (with built-in expiry claims) and
 * legacy tokens (with stored expiry timestamps).
 */
object TokenManager {
    private const val TAG = "TokenManager"
    private const val PREFS_NAME = "auth_prefs"
    private const val KEY_TOKEN = "access_token"
    private const val KEY_REFRESH = "refresh_token"
    private const val KEY_EXPIRY = "token_expiry"
    private const val KEY_AUTH_METHOD = "auth_method"
    private const val KEY_LAST_ACTIVITY = "last_activity_timestamp"
    private const val MASTER_KEY_ALIAS = "_androidx_security_crypto_encrypted_prefs_key_"
    
    // Session inactivity threshold (30 days in milliseconds)
    private const val SESSION_INACTIVITY_THRESHOLD_DAYS = 30L
    
    // Auth method constants
    const val AUTH_METHOD_PASSWORD = "password"
    const val AUTH_METHOD_OAUTH = "oauth"
    
    @Volatile
    private var encryptedPrefs: SharedPreferences? = null
    private val lock = Any()
    
    fun initialize(context: Context) {
        if (encryptedPrefs == null) {
            synchronized(lock) {
                if (encryptedPrefs == null) {
                    try {
                        val masterKey = MasterKey.Builder(context.applicationContext)
                            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                            .build()
                        
                        encryptedPrefs = EncryptedSharedPreferences.create(
                            context.applicationContext,
                            PREFS_NAME,
                            masterKey,
                            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                        )
                    } catch (e: Exception) {
                        // Fallback to regular SharedPreferences if encryption fails
                        encryptedPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    }
                }
            }
        }
    }
    
    /**
     * Save authentication info from legacy login response.
     */
    fun saveAuthInfo(token: String, refreshToken: String, expiry: String) {
        encryptedPrefs?.edit()
            ?.putString(KEY_TOKEN, token)
            ?.putString(KEY_REFRESH, refreshToken)
            ?.putString(KEY_EXPIRY, expiry)
            ?.putString(KEY_AUTH_METHOD, AUTH_METHOD_PASSWORD)
            ?.putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis())
            ?.apply()
        Log.d(TAG, "saveAuthInfo: tokens saved with lastActivity timestamp")
    }
    
    /**
     * Save authentication info from OAuth response.
     * Extracts expiry from JWT token if available.
     */
    fun saveOAuthTokens(accessToken: String, refreshToken: String, expiresIn: Int) {
        // Try to extract expiry from JWT, otherwise calculate from expiresIn
        val expiry = getJwtExpiry(accessToken) 
            ?: LocalDateTime.now().plusSeconds(expiresIn.toLong())
        
        encryptedPrefs?.edit()
            ?.putString(KEY_TOKEN, accessToken)
            ?.putString(KEY_REFRESH, refreshToken)
            ?.putString(KEY_EXPIRY, expiry.toString())
            ?.putString(KEY_AUTH_METHOD, AUTH_METHOD_OAUTH)
            ?.putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis())
            ?.apply()
        Log.d(TAG, "saveOAuthTokens: tokens saved with lastActivity timestamp, expiry=$expiry")
    }
    
    fun saveToken(token: String) {
        encryptedPrefs?.edit()?.putString(KEY_TOKEN, token)?.apply()
    }
    
    fun getToken(): String? {
        return encryptedPrefs?.getString(KEY_TOKEN, null)
    }

    fun getRefreshToken(): String? {
        return encryptedPrefs?.getString(KEY_REFRESH, null)
    }
    
    fun getAuthMethod(): String? {
        return encryptedPrefs?.getString(KEY_AUTH_METHOD, null)
    }
    
    fun clearToken() {
        encryptedPrefs?.edit()
            ?.remove(KEY_TOKEN)
            ?.remove(KEY_REFRESH)
            ?.remove(KEY_EXPIRY)
            ?.remove(KEY_AUTH_METHOD)
            ?.remove(KEY_LAST_ACTIVITY)
            // Also clear OpenWearables credentials
            ?.remove(KEY_OW_USER_ID)
            ?.remove(KEY_OW_ACCESS_TOKEN)
            ?.remove(KEY_OW_REFRESH_TOKEN)
            ?.apply()
        Log.d(TAG, "clearToken: all auth data cleared")
    }
    
    fun hasToken(): Boolean {
        return !getToken().isNullOrBlank()
    }

    /**
     * Check if the current token is expired.
     * 
     * For JWT tokens, reads the exp claim directly.
     * For legacy tokens, uses the stored expiry timestamp.
     */
    fun isTokenExpired(bufferMinutes: Long = 0): Boolean {
        val token = getToken() ?: return true
        
        // Try JWT expiry first
        val jwtExpiry = getJwtExpiry(token)
        if (jwtExpiry != null) {
            val now = LocalDateTime.now()
            return now.plusMinutes(bufferMinutes).isAfter(jwtExpiry)
        }
        
        // Fall back to stored expiry
        val expiryStr = encryptedPrefs?.getString(KEY_EXPIRY, null) ?: return true
        return try {
            val expiry = LocalDateTime.parse(expiryStr)
            val now = LocalDateTime.now()
            now.plusMinutes(bufferMinutes).isAfter(expiry)
        } catch (e: Exception) {
            true
        }
    }
    
    /**
     * Decode JWT payload without verification.
     * 
     * WARNING: This does NOT verify the signature.
     * Use only for reading non-sensitive claims like expiry.
     */
    fun decodeJwtPayload(jwt: String): JSONObject? {
        return try {
            val parts = jwt.split(".")
            if (parts.size != 3) return null
            
            // JWT payload is base64url encoded
            val payload = String(
                Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP),
                Charsets.UTF_8
            )
            JSONObject(payload)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get expiry time from JWT exp claim.
     */
    fun getJwtExpiry(jwt: String): LocalDateTime? {
        return try {
            val payload = decodeJwtPayload(jwt) ?: return null
            if (!payload.has("exp")) return null
            
            val expTimestamp = payload.getLong("exp")
            val instant = Instant.ofEpochSecond(expTimestamp)
            LocalDateTime.ofInstant(instant, ZoneId.systemDefault())
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get user ID from JWT sub claim.
     */
    fun getUserIdFromToken(): String? {
        val token = getToken() ?: return null
        return try {
            val payload = decodeJwtPayload(token) ?: return null
            payload.optString("sub", null)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get email from JWT email claim.
     */
    fun getEmailFromToken(): String? {
        val token = getToken() ?: return null
        return try {
            val payload = decodeJwtPayload(token) ?: return null
            payload.optString("email", null)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get scopes from JWT scopes claim.
     */
    fun getScopesFromToken(): List<String> {
        val token = getToken() ?: return emptyList()
        return try {
            val payload = decodeJwtPayload(token) ?: return emptyList()
            val scopesArray = payload.optJSONArray("scopes") ?: return emptyList()
            
            (0 until scopesArray.length()).map { scopesArray.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    // ==========================================================================
    // OpenWearables Credentials
    // ==========================================================================
    
    private const val KEY_OW_USER_ID = "ow_user_id"
    private const val KEY_OW_ACCESS_TOKEN = "ow_access_token"
    private const val KEY_OW_REFRESH_TOKEN = "ow_refresh_token"
    
    /**
     * Save OpenWearables credentials received from login.
     */
    fun saveOpenWearablesCredentials(
        userId: String?,
        accessToken: String?,
        refreshToken: String?
    ) {
        Log.d(TAG, "[OW Creds] saveOpenWearablesCredentials called")
        Log.d(TAG, "[OW Creds] userId: ${userId?.take(20) ?: "NULL"}")
        Log.d(TAG, "[OW Creds] accessToken length: ${accessToken?.length ?: 0}")
        Log.d(TAG, "[OW Creds] refreshToken length: ${refreshToken?.length ?: 0}")
        
        if (userId.isNullOrBlank() || accessToken.isNullOrBlank()) {
            Log.w(TAG, "[OW Creds] ⚠ Skipping save - userId or accessToken is null/blank")
            return
        }
        
        encryptedPrefs?.edit()
            ?.putString(KEY_OW_USER_ID, userId)
            ?.putString(KEY_OW_ACCESS_TOKEN, accessToken)
            ?.putString(KEY_OW_REFRESH_TOKEN, refreshToken)
            ?.apply()
        
        Log.i(TAG, "[OW Creds] ✓ OpenWearables credentials saved successfully")
    }
    
    /**
     * Get OpenWearables user ID.
     */
    fun getOpenWearablesUserId(): String? {
        return encryptedPrefs?.getString(KEY_OW_USER_ID, null)
    }
    
    /**
     * Get OpenWearables access token.
     */
    fun getOpenWearablesAccessToken(): String? {
        return encryptedPrefs?.getString(KEY_OW_ACCESS_TOKEN, null)
    }
    
    /**
     * Get OpenWearables refresh token.
     */
    fun getOpenWearablesRefreshToken(): String? {
        return encryptedPrefs?.getString(KEY_OW_REFRESH_TOKEN, null)
    }
    
    /**
     * Check if OpenWearables credentials exist.
     */
    fun hasOpenWearablesCredentials(): Boolean {
        val userId = getOpenWearablesUserId()
        val token = getOpenWearablesAccessToken()
        val hasCredentials = !userId.isNullOrBlank() && !token.isNullOrBlank()
        Log.d(TAG, "[OW Creds] hasOpenWearablesCredentials check:")
        Log.d(TAG, "[OW Creds]   userId present: ${!userId.isNullOrBlank()}")
        Log.d(TAG, "[OW Creds]   token present: ${!token.isNullOrBlank()}")
        Log.d(TAG, "[OW Creds]   result: $hasCredentials")
        return hasCredentials
    }
    
    /**
     * Clear OpenWearables credentials.
     */
    fun clearOpenWearablesCredentials() {
        encryptedPrefs?.edit()
            ?.remove(KEY_OW_USER_ID)
            ?.remove(KEY_OW_ACCESS_TOKEN)
            ?.remove(KEY_OW_REFRESH_TOKEN)
            ?.apply()
    }
    
    // ==========================================================================
    // Session Activity Tracking (Sliding Session)
    // ==========================================================================
    
    /**
     * Update the last activity timestamp.
     * Call this when user performs authenticated actions or token is refreshed.
     */
    fun updateLastActivity() {
        encryptedPrefs?.edit()
            ?.putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis())
            ?.apply()
        Log.d(TAG, "updateLastActivity: timestamp updated")
    }
    
    /**
     * Get the last activity timestamp.
     */
    fun getLastActivityTimestamp(): Long? {
        val timestamp = encryptedPrefs?.getLong(KEY_LAST_ACTIVITY, 0L) ?: 0L
        return if (timestamp > 0) timestamp else null
    }
    
    /**
     * Check if the session has been inactive for longer than the specified days.
     * Used for sliding session expiration (30 days of inactivity = must re-login).
     */
    fun isSessionInactiveFor(days: Long = SESSION_INACTIVITY_THRESHOLD_DAYS): Boolean {
        val lastActivity = getLastActivityTimestamp() ?: return true
        val inactivityThreshold = days * 24 * 60 * 60 * 1000L // Convert days to milliseconds
        val timeSinceLastActivity = System.currentTimeMillis() - lastActivity
        val isInactive = timeSinceLastActivity > inactivityThreshold
        
        if (isInactive) {
            Log.w(TAG, "Session inactive for ${timeSinceLastActivity / (24 * 60 * 60 * 1000)} days (threshold: $days days)")
        }
        
        return isInactive
    }
    
    /**
     * Check if session should be considered expired.
     * Returns true if:
     * - No token exists
     * - Token is expired AND no refresh token available
     * - Session has been inactive for 30+ days
     */
    fun isSessionExpired(): Boolean {
        // No token at all
        if (!hasToken()) {
            Log.d(TAG, "isSessionExpired: no token")
            return true
        }
        
        // Check for inactivity (30 days sliding session)
        if (isSessionInactiveFor()) {
            Log.d(TAG, "isSessionExpired: inactive for 30+ days")
            return true
        }
        
        // Token expired and no refresh token available
        if (isTokenExpired() && getRefreshToken().isNullOrBlank()) {
            Log.d(TAG, "isSessionExpired: token expired and no refresh token")
            return true
        }
        
        return false
    }
}





/*
 * Copyright (C) 2024 Samsung Electronics Co., Ltd. All rights reserved
 */
package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
import com.samsung.android.health.sdk.sample.healthdiary.repository.AuthRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.SyncRepository
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.AuthViewModel
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore

class HealthViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    
    companion object {
        private const val TAG = "[HTK]HealthViewModelFactory"
    }
    
    private fun getHealthDataStore(): HealthDataStore {
        return try {
            Log.d(TAG, "Initializing HealthDataStore...")
            val store = HealthDataService.getStore(context)
            Log.i(TAG, "HealthDataStore initialized successfully")
            store
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing HealthDataStore: ${e.message}", e)
            Log.e(TAG, "Stack trace: ${e.stackTraceToString()}")
            throw RuntimeException("Error initializing Samsung Health SDK: ${e.message}. " +
                    "Make sure Samsung Health is installed and updated.", e)
        }
    }
    
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = try {
        when (modelClass) {
            SyncViewModel::class.java -> {
                Log.d(TAG, "Creando SyncViewModel")
                // Initialize TokenManager and RetrofitClient if not already done
                TokenManager.initialize(context)
                SyncViewModel(SyncRepository())
            }

            AuthViewModel::class.java -> {
                Log.d(TAG, "Creando AuthViewModel")
                // Initialize TokenManager and RetrofitClient if not already done
                TokenManager.initialize(context)
                AuthViewModel(AuthRepository())
            }

            BloodPressureVoiceViewModel::class.java -> {
                Log.d(TAG, "Creando BloodPressureVoiceViewModel")
                // Initialize TokenManager to ensure secure token access
                TokenManager.initialize(context)
                BloodPressureVoiceViewModel(context.applicationContext as android.app.Application)
            }

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Error creating ViewModel ${modelClass.simpleName}: ${e.message}", e)
        throw e
    } as T
}

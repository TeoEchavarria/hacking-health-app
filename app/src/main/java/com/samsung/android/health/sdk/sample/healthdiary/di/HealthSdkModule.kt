package com.samsung.android.health.sdk.sample.healthdiary.di

import android.content.Context
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that provides Samsung Health SDK dependencies.
 * 
 * This module centralizes the creation of HealthDataStore instance,
 * which is required by ViewModels that interact with Samsung Health data.
 * 
 * REPLACES: Manual instantiation via HealthDataService.getStore() in HealthViewModelFactory
 */
@Module
@InstallIn(SingletonComponent::class)
object HealthSdkModule {

    /**
     * Provides a singleton instance of HealthDataStore.
     * 
     * HealthDataStore is the main interface for accessing Samsung Health data.
     * It handles permissions, reads/writes health records, and manages data aggregation.
     * 
     * @param context Application context injected by Hilt
     * @return HealthDataStore instance initialized with app context
     */
    @Provides
    @Singleton
    fun provideHealthDataStore(
        @ApplicationContext context: Context
    ): HealthDataStore {
        return HealthDataService.getStore(context)
    }
}

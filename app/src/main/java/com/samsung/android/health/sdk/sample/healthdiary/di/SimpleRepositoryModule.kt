package com.samsung.android.health.sdk.sample.healthdiary.di

import android.content.Context
import com.samsung.android.health.sdk.sample.healthdiary.data.repository.DeviceRepository
import com.samsung.android.health.sdk.sample.healthdiary.data.repository.WatchHealthIngestionRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.PairingRepository
import com.samsung.android.health.sdk.sample.healthdiary.repository.TrackingRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Simple Repository Module for Hilt DI.
 * 
 * Provides repository instances with ONLY context dependencies.
 * Each repository handles its own internal DAO/Service creation.
 * 
 * This is the SIMPLE pattern - repositories are self-contained and
 * only need context to function.
 */
@Module
@InstallIn(SingletonComponent::class)
object SimpleRepositoryModule {
    
    /**
     * Provides DeviceRepository as singleton.
     * Manages paired watch devices.
     */
    @Provides
    @Singleton
    fun provideDeviceRepository(
        @ApplicationContext context: Context
    ): DeviceRepository {
        return DeviceRepository(context)
    }
    
    /**
     * Provides PairingRepository as singleton.
     * Handles family pairing/linking operations.
     */
    @Provides
    @Singleton
    fun providePairingRepository(
        @ApplicationContext context: Context
    ): PairingRepository {
        return PairingRepository(context)
    }
    
    /**
     * Provides TrackingRepository as singleton.
     * Manages location tracking data.
     */
    @Provides
    @Singleton
    fun provideTrackingRepository(
        @ApplicationContext context: Context
    ): TrackingRepository {
        return TrackingRepository(context)
    }
    
    /**
     * Provides WatchHealthIngestionRepository as singleton.
     * Handles health data from watch (steps, heart rate, sleep).
     */
    @Provides
    @Singleton
    fun provideWatchHealthIngestionRepository(
        @ApplicationContext context: Context
    ): WatchHealthIngestionRepository {
        return WatchHealthIngestionRepository(context)
    }
}

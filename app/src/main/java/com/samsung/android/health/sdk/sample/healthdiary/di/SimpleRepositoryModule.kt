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
 * Repository DI Module - Simple pattern.
 * 
 * All repositories are self-contained and only need Context.
 */
@Module
@InstallIn(SingletonComponent::class)
object SimpleRepositoryModule {
    
    @Provides @Singleton
    fun provideDeviceRepository(@ApplicationContext context: Context) = 
        DeviceRepository(context)
    
    @Provides @Singleton
    fun providePairingRepository(@ApplicationContext context: Context) = 
        PairingRepository(context)
    
    @Provides @Singleton
    fun provideTrackingRepository(@ApplicationContext context: Context) = 
        TrackingRepository(context)
    
    @Provides @Singleton
    fun provideWatchHealthIngestionRepository(@ApplicationContext context: Context) = 
        WatchHealthIngestionRepository(context)
}

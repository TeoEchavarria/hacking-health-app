package com.samsung.android.health.sdk.sample.healthdiary.di

import android.content.Context
import androidx.room.Room
import com.samsung.android.health.sdk.sample.healthdiary.data.room.AppDatabase
import com.samsung.android.health.sdk.sample.healthdiary.data.room.SensorDataDao
import com.samsung.android.health.sdk.sample.healthdiary.data.room.dao.*
import com.samsung.android.health.sdk.sample.healthdiary.workout.data.RoutineDao
import com.samsung.android.health.sdk.sample.healthdiary.workout.data.WorkoutSessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for database dependencies.
 * 
 * Provides Room database and all DAOs following Dependency Injection principles.
 * Replaces the legacy AppDatabase.getInstance() singleton pattern.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "health_diary_database"
        )
            .fallbackToDestructiveMigration() // Or add proper migrations
            .build()
    }

    // =========================================
    // DAOs
    // =========================================

    @Provides
    @Singleton
    fun provideSensorDataDao(database: AppDatabase): SensorDataDao =
        database.sensorDataDao()

    @Provides
    @Singleton
    fun provideSensorBatchDao(database: AppDatabase): SensorBatchDao =
        database.sensorBatchDao()

    @Provides
    @Singleton
    fun provideUploadLogDao(database: AppDatabase): UploadLogDao =
        database.uploadLogDao()

    @Provides
    @Singleton
    fun provideMedicalDocumentDao(database: AppDatabase): MedicalDocumentDao =
        database.medicalDocumentDao()

    @Provides
    @Singleton
    fun provideTxAgentQueryDao(database: AppDatabase): TxAgentQueryDao =
        database.txAgentQueryDao()

    @Provides
    @Singleton
    fun provideTxAgentResponseDao(database: AppDatabase): TxAgentResponseDao =
        database.txAgentResponseDao()

    @Provides
    @Singleton
    fun provideRoutineDao(database: AppDatabase): RoutineDao =
        database.routineDao()

    @Provides
    @Singleton
    fun provideWorkoutSessionDao(database: AppDatabase): WorkoutSessionDao =
        database.workoutSessionDao()

    @Provides
    @Singleton
    fun provideHabitDao(database: AppDatabase): HabitDao =
        database.habitDao()

    @Provides
    @Singleton
    fun provideHabitReminderTimeDao(database: AppDatabase): HabitReminderTimeDao =
        database.habitReminderTimeDao()

    @Provides
    @Singleton
    fun provideWatchHealthDao(database: AppDatabase): WatchHealthDao =
        database.watchHealthDao()

    @Provides
    @Singleton
    fun providePairedDeviceDao(database: AppDatabase): PairedDeviceDao =
        database.pairedDeviceDao()

    @Provides
    @Singleton
    fun provideLocationDao(database: AppDatabase): LocationDao =
        database.locationDao()

    @Provides
    @Singleton
    fun providePairingDao(database: AppDatabase): PairingDao =
        database.pairingDao()

    @Provides
    @Singleton
    fun provideBloodPressureReadingDao(database: AppDatabase): BloodPressureReadingDao =
        database.bloodPressureReadingDao()
}

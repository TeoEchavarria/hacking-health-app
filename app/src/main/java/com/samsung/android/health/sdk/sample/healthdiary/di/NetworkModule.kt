package com.samsung.android.health.sdk.sample.healthdiary.di

import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.samsung.android.health.sdk.sample.healthdiary.api.*
import com.samsung.android.health.sdk.sample.healthdiary.config.DeviceConfig
import com.samsung.android.health.sdk.sample.healthdiary.update.data.api.GitHubReleaseApi
import com.samsung.android.health.sdk.sample.healthdiary.update.data.api.UpdateApi
import com.samsung.android.health.sdk.sample.healthdiary.utils.TelemetryLogger
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import okio.Buffer
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Hilt module for network dependencies.
 * 
 * Provides Retrofit instances and API services following Dependency Injection principles.
 * Replaces the legacy RetrofitClient singleton object.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // Qualifiers for different Retrofit instances
    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class MainRetrofit

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class OmhRetrofit

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class GitHubRetrofit

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class OpenWearablesRetrofit

    // =========================================
    // GSON
    // =========================================

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder()
        .setLenient()
        .create()

    // =========================================
    // INTERCEPTORS
    // =========================================

    @Provides
    @Singleton
    fun provideContentTypeInterceptor(): Interceptor = Interceptor { chain ->
        val originalRequest = chain.request()
        val newRequest = originalRequest.newBuilder()
            .header(ApiConstants.HEADER_CONTENT_TYPE, ApiConstants.CONTENT_TYPE_JSON)
            .build()
        chain.proceed(newRequest)
    }

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
        
        return HttpLoggingInterceptor { message ->
            val timestamp = dateFormat.format(Date())
            Log.d("API_REQUEST", "[$timestamp] $message")
        }.apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
    }

    @Provides
    @Singleton
    fun provideCustomLoggingInterceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        val requestStartTime = System.currentTimeMillis()
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        
        // Log request details
        Log.i("API_REQUEST", "═══════════════════════════════════════════════════════════")
        Log.i("API_REQUEST", "[$timestamp] ${request.method} ${request.url}")
        TelemetryLogger.log("API", "Request", "${request.method} ${request.url}")
        
        Log.i("API_REQUEST", "Request Headers:")
        request.headers.forEach { header ->
            val headerValue = if (header.first.equals("Authorization", ignoreCase = true)) {
                // Hide part of token for security
                val token = header.second
                if (token.startsWith("Bearer ")) {
                    val tokenValue = token.substring(7)
                    if (tokenValue.length > 10) {
                        "Bearer ${tokenValue.take(6)}...${tokenValue.takeLast(4)}"
                    } else {
                        "Bearer ***"
                    }
                } else {
                    header.second
                }
            } else {
                header.second
            }
            Log.i("API_REQUEST", "  ${header.first}: $headerValue")
        }
        
        // Log request body if present
        val requestBody = request.body
        if (requestBody != null) {
            try {
                val buffer = Buffer()
                requestBody.writeTo(buffer)
                val bodyString = buffer.readUtf8()
                if (bodyString.isNotEmpty()) {
                    Log.i("API_REQUEST", "Request Body:")
                    // Try to format JSON
                    try {
                        val jsonElement: JsonElement = JsonParser.parseString(bodyString)
                        val formattedJson = GsonBuilder().setPrettyPrinting().create().toJson(jsonElement)
                        formattedJson.lines().forEach { line ->
                            Log.i("API_REQUEST", "  $line")
                        }
                    } catch (e: Exception) {
                        // Not JSON or invalid, log as-is
                        bodyString.lines().forEach { line ->
                            Log.i("API_REQUEST", "  $line")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("API_REQUEST", "Error reading request body: ${e.message}")
            }
        }
        
        // Execute request
        val response = try {
            chain.proceed(request)
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - requestStartTime
            Log.e("API_REQUEST", "Request failed after ${elapsed}ms: ${e.message}")
            TelemetryLogger.log("API", "Error", "${request.method} ${request.url}: ${e.message}")
            throw e
        }
        
        // Log response
        val elapsed = System.currentTimeMillis() - requestStartTime
        val responseTimestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        Log.i("API_REQUEST", "[$responseTimestamp] Response: ${response.code} (${elapsed}ms)")
        TelemetryLogger.log("API", "Response", "${response.code} in ${elapsed}ms")
        Log.i("API_REQUEST", "Response Headers:")
        response.headers.forEach { header ->
            Log.i("API_REQUEST", "  ${header.first}: ${header.second}")
        }
        
        Log.i("API_REQUEST", "═══════════════════════════════════════════════════════════")
        response
    }

    // =========================================
    // OK HTTP CLIENT
    // =========================================

    @Provides
    @Singleton
    fun provideOkHttpClient(
        contentTypeInterceptor: Interceptor,
        customLoggingInterceptor: Interceptor
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(contentTypeInterceptor)
        .addInterceptor(customLoggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    // =========================================
    // RETROFIT INSTANCES
    // =========================================

    @Provides
    @Singleton
    @MainRetrofit
    fun provideMainRetrofit(
        okHttpClient: OkHttpClient,
        gson: Gson
    ): Retrofit = Retrofit.Builder()
        .baseUrl(DeviceConfig.getApiBaseUrl())
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    @Provides
    @Singleton
    @OmhRetrofit
    fun provideOmhRetrofit(
        okHttpClient: OkHttpClient
    ): Retrofit {
        val omhJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
        }
        
        return Retrofit.Builder()
            .baseUrl(DeviceConfig.getApiBaseUrl())
            .client(okHttpClient)
            .addConverterFactory(omhJson.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    @GitHubRetrofit
    fun provideGitHubRetrofit(gson: Gson): Retrofit {
        val githubOkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .build()
                chain.proceed(request)
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        
        return Retrofit.Builder()
            .baseUrl(GitHubReleaseApi.BASE_URL)
            .client(githubOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    // =========================================
    // API SERVICES
    // =========================================

    @Provides
    @Singleton
    fun provideSyncApiService(@MainRetrofit retrofit: Retrofit): SyncApiService =
        retrofit.create(SyncApiService::class.java)

    @Provides
    @Singleton
    fun provideAuthApiService(@MainRetrofit retrofit: Retrofit): AuthApiService =
        retrofit.create(AuthApiService::class.java)

    @Provides
    @Singleton
    fun provideOmhSyncApiService(@OmhRetrofit retrofit: Retrofit): OmhSyncApiService =
        retrofit.create(OmhSyncApiService::class.java)

    @Provides
    @Singleton
    fun provideUpdateApi(@MainRetrofit retrofit: Retrofit): UpdateApi =
        retrofit.create(UpdateApi::class.java)

    @Provides
    @Singleton
    fun providePairingApiService(@MainRetrofit retrofit: Retrofit): PairingApiService =
        retrofit.create(PairingApiService::class.java)

    @Provides
    @Singleton
    fun providePatientHealthApiService(@MainRetrofit retrofit: Retrofit): PatientHealthApiService =
        retrofit.create(PatientHealthApiService::class.java)

    @Provides
    @Singleton
    fun provideUserApiService(@MainRetrofit retrofit: Retrofit): UserApiService =
        retrofit.create(UserApiService::class.java)

    @Provides
    @Singleton
    fun provideHealthMetricsApiService(@MainRetrofit retrofit: Retrofit): HealthMetricsApiService =
        retrofit.create(HealthMetricsApiService::class.java)

    @Provides
    @Singleton
    fun provideMedicationApiService(@MainRetrofit retrofit: Retrofit): MedicationApiService =
        retrofit.create(MedicationApiService::class.java)

    // =========================================
    // OPEN WEARABLES READ API
    // =========================================

    /**
     * Dedicated Retrofit instance for the OpenWearables unified read API.
     *
     * We build the OkHttp client inline (instead of injecting the shared
     * `Interceptor` providers) because the module exposes two unqualified
     * `@Provides Interceptor` bindings — injecting `Interceptor` by type
     * would trip Dagger's `[DuplicateBindings]` check.
     */
    @Provides
    @Singleton
    @OpenWearablesRetrofit
    fun provideOpenWearablesRetrofit(gson: Gson): Retrofit {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val r = chain.request().newBuilder()
                    .header(ApiConstants.HEADER_CONTENT_TYPE, ApiConstants.CONTENT_TYPE_JSON)
                    .build()
                chain.proceed(r)
            }
            .addInterceptor(OpenWearablesAuthInterceptor())
            .addInterceptor(HttpLoggingInterceptor { msg ->
                Log.d("OW_API", msg)
            }.apply { level = HttpLoggingInterceptor.Level.BASIC })
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl("https://hh-openwearables.fly.dev/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    @Provides
    @Singleton
    fun provideOpenWearablesApiService(
        @OpenWearablesRetrofit retrofit: Retrofit
    ): OpenWearablesApiService = retrofit.create(OpenWearablesApiService::class.java)

    @Provides
    @Singleton
    fun provideNotificationApiService(@MainRetrofit retrofit: Retrofit): NotificationApiService =
        retrofit.create(NotificationApiService::class.java)

    @Provides
    @Singleton
    fun provideLocationApiService(@MainRetrofit retrofit: Retrofit): LocationApiService =
        retrofit.create(LocationApiService::class.java)

    @Provides
    @Singleton
    fun provideDrawingApiService(@MainRetrofit retrofit: Retrofit): DrawingApiService =
        retrofit.create(DrawingApiService::class.java)

    @Provides
    @Singleton
    fun provideBloodPressureApiService(@MainRetrofit retrofit: Retrofit): BloodPressureApiService =
        retrofit.create(BloodPressureApiService::class.java)

    @Provides
    @Singleton
    fun provideBiometricEventApiService(@MainRetrofit retrofit: Retrofit): BiometricEventApiService =
        retrofit.create(BiometricEventApiService::class.java)

    @Provides
    @Singleton
    fun provideGitHubReleaseApi(@GitHubRetrofit retrofit: Retrofit): GitHubReleaseApi =
        retrofit.create(GitHubReleaseApi::class.java)
}

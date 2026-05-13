# Hilt DI Migration Guide - Mobile App

## ✅ COMPLETADO

### 1. Network Module (`NetworkModule.kt`)
**Ubicación:** `app/src/main/java/com/samsung/android/health/sdk/sample/healthdiary/di/NetworkModule.kt`

**Qué provee:**
- ✅ OkHttpClient con interceptors de logging
- ✅ 3 instancias de Retrofit:
  - `@MainRetrofit` - API principal (DeviceConfig base URL)
  - `@OmhRetrofit` - OMH sync (Kotlinx Serialization)
  - `@GitHubRetrofit` - GitHub releases API
- ✅ 15 API Services inyectables:
  - `SyncApiService`
  - `AuthApiService`
  - `OmhSyncApiService`
  - `UpdateApi`
  - `PairingApiService`
  - `PatientHealthApiService`
  - `UserApiService`
  - `HealthMetricsApiService`
  - `MedicationApiService`
  - `NotificationApiService`
  - `LocationApiService`
  - `DrawingApiService`
  - `BloodPressureApiService`
  - `BiometricEventApiService`
  - `GitHubReleaseApi`

**Reemplaza:** `RetrofitClient` object (248 líneas)

### 2. Database Module (`DatabaseModule.kt`)
**Ubicación:** `app/src/main/java/com/samsung/android/health/sdk/sample/healthdiary/di/DatabaseModule.kt`

**Qué provee:**
- ✅ `AppDatabase` (Room)
- ✅ 15 DAOs inyectables:
  - `SensorDataDao`
  - `SensorBatchDao`
  - `UploadLogDao`
  - `MedicalDocumentDao`
  - `TxAgentQueryDao`
  - `TxAgentResponseDao`
  - `RoutineDao`
  - `WorkoutSessionDao`
  - `HabitDao`
  - `HabitReminderTimeDao`
  - `WatchHealthDao`
  - `PairedDeviceDao`
  - `LocationDao`
  - `PairingDao`
  - `BloodPressureReadingDao`

**Reemplaza:** `AppDatabase.getInstance()` singleton pattern

### 3. Health SDK Module (`HealthSdkModule.kt`)
**Ubicación:** `app/src/main/java/com/samsung/android/health/sdk/sample/healthdiary/di/HealthSdkModule.kt`

**Qué provee:**
- ✅ `HealthDataStore` (Samsung Health SDK)

**Reemplaza:** Manual instantiation via `HealthDataService.getStore()` in `HealthViewModelFactory`

### 4. ViewModels migrados (3/20+) ✅

#### ✅ StepViewModel + StepActivity
- Migrado a `@HiltViewModel` con `@Inject constructor`
- `StepActivity` usa `@AndroidEntryPoint` y `by viewModels()`
- ✅ Compilación exitosa

#### ✅ HeartRateViewModel + HeartRateActivity
- Migrado a `@HiltViewModel` con `@Inject constructor`
- `HeartRateActivity` usa `@AndroidEntryPoint` y `by viewModels()`
- ✅ Compilación exitosa

#### ✅ SleepViewModel + SleepActivity
- Migrado a `@HiltViewModel` con `@Inject constructor`
- `SleepActivity` usa `@AndroidEntryPoint` y `by viewModels()`
- ✅ Compilación exitosa

---

## 📋 TODO: ViewModel Migration

### Cómo migrar un ViewModel a @HiltViewModel

#### ANTES (usando Factory):
```kotlin
class MyViewModel(
    private val dataStore: HealthDataStore
) : ViewModel() {
    // ViewModel logic
}

// En Activity/Fragment:
val viewModel: MyViewModel by viewModels {
    HealthViewModelFactory(requireContext())
}
```

#### DESPUÉS (usando Hilt):
```kotlin
@HiltViewModel
class MyViewModel @Inject constructor(
    private val dataStore: HealthDataStore
) : ViewModel() {
    // ViewModel logic
}

// En Activity/Fragment:
@AndroidEntryPoint
class MyActivity : ComponentActivity() {
    private val viewModel: MyViewModel by viewModels()
}
```

### ViewModels que necesitan migración (20+):
1. `OpenWearablesViewModel`
2. `BiometricsViewModel`
3. `TxAgentViewModel`
4. `HomeViewModel`
5. `DeviceHomeViewModel`
6. `OmhSyncViewModel`
7. `AuthViewModel` ⚠️ Usa `AuthRepository` que depende de RetrofitClient
8. `UpdateFoodViewModel`
9. `BloodPressureHistoryViewModel`
10. `LogsViewModel`
11. `SyncViewModel` ⚠️ Usa `SyncRepository` que depende de RetrofitClient
12. `HeartRateViewModel`
13. `SleepHistoryViewModel`
14. `TrackingViewModel`
15. `StepViewModel`
16. `HealthDashboardViewModel`
17. `ProfileViewModel`
18. `WorkoutPlayerViewModel`
19. `CalendarViewModel`
20. Y más...

### Orden de migración recomendado:

#### FASE 1: ViewModels sin dependencias de API
- `StepViewModel`
- `HeartRateViewModel`
- `SleepViewModel`
- `CalendarViewModel`

#### FASE 2: Migrar Repositories que usan RetrofitClient
1. Crear `RepositoryModule.kt` 
2. Migrar `AuthRepository` a inyectar `AuthApiService`
3. Migrar `SyncRepository` a inyectar `SyncApiService`
4. Agregar `@Provides` para repositories en el módulo

#### FASE 3: ViewModels que usan Repositories
- `AuthViewModel`
- `SyncViewModel`
- `BiometricsViewModel`
- Etc.

#### FASE 4: Cleanup
1. ❌ Eliminar `RetrofitClient` object
2. ❌ Eliminar `HealthViewModelFactory`
3. ❌ Eliminar llamadas a `AppDatabase.getInstance()`

---

## 📝 Ejemplo completo de migración

### 1. ViewModel simple (sin Repository)

```kotlin
// ANTES
class StepViewModel(
    private val healthDataStore: HealthDataStore
) : ViewModel() {
    // ...
}

// DESPUÉS
@HiltViewModel
class StepViewModel @Inject constructor(
    private val healthDataStore: HealthDataStore
) : ViewModel() {
    // ...
}
```

### 2. ViewModel con API Service

```kotlin
// ANTES
class BiometricsViewModel : ViewModel() {
    private val apiService = RetrofitClient.healthMetricsApiService
    // ...
}

// DESPUÉS
@HiltViewModel
class BiometricsViewModel @Inject constructor(
    private val healthMetricsApiService: HealthMetricsApiService
) : ViewModel() {
    // ...
}
```

### 3. ViewModel con Room DAO

```kotlin
// ANTES
class SyncViewModel : ViewModel() {
    private val dao = AppDatabase.getInstance(context).sensorBatchDao()
    // ...
}

// DESPUÉS
@HiltViewModel
class SyncViewModel @Inject constructor(
    private val sensorBatchDao: SensorBatchDao
) : ViewModel() {
    // ...
}
```

---

## ⚠️ NOTAS IMPORTANTES

1. **HealthDataStore:** Esta clase es del Samsung Health SDK y requiere Context. Para inyectarla:
   ```kotlin
   @Module
   @InstallIn(SingletonComponent::class)
   object HealthSdkModule {
       @Provides
       @Singleton
       fun provideHealthDataStore(@ApplicationContext context: Context): HealthDataStore {
           return HealthDataService.getStore(context)
       }
   }
   ```

2. **Repositories:** Si un Repository depende de RetrofitClient, debe ser refactorizado:
   - Inyectar el API Service específico en lugar de usar `RetrofitClient.apiService`
   - Agregar `@Inject constructor` al Repository
   - Proveer el Repository en `RepositoryModule` si es necesario

3. **Activities y Fragments:** Deben ser anotados con `@AndroidEntryPoint`:
   ```kotlin
   @AndroidEntryPoint
   class MainActivity : ComponentActivity() { }
   
   @AndroidEntryPoint
   class HomeFragment : Fragment() { }
   ```

4. **Testing:** Los ViewModels con Hilt son más fáciles de testear:
   ```kotlin
   @Test
   fun testViewModel() {
       val mockApiService = mockk<HealthMetricsApiService>()
       val viewModel = BiometricsViewModel(mockApiService)
       // test logic
   }
   ```

---

## 🎯 BENEFICIOS OBTENIDOS

✅ **Eliminación de singletons manuales**
- No más `RetrofitClient.apiService`
- No más `AppDatabase.getInstance(context)`

✅ **Dependency Injection automática**
- Hilt maneja todo el lifecycle
- No más Factory patterns manuales

✅ **Testabilidad mejorada**
- Fácil mockear dependencias
- No necesita context real en tests

✅ **Código más limpio**
- Dependencias explícitas en constructor
- Menor acoplamiento

✅ **Mejor performance**
- Singletons gestionados por Hilt
- Lazy initialization donde sea necesario

---

## 📚 REFERENCIAS

- [Hilt Documentation](https://developer.android.com/training/dependency-injection/hilt-android)
- [Migrating to Hilt](https://developer.android.com/training/dependency-injection/hilt-migration)
- [Testing with Hilt](https://developer.android.com/training/dependency-injection/hilt-testing)

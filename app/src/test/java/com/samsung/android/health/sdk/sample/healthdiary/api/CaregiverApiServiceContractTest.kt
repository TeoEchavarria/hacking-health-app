package com.samsung.android.health.sdk.sample.healthdiary.api

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.util.concurrent.TimeUnit

/**
 * Integration contract tests between the Android client and the
 * /caregiver/... endpoints exposed by hacking-health-api.
 *
 * These tests use MockWebServer to play API responses (sourced from the
 * actual FastAPI route shapes in src/domains/caregiver/routes.py) and
 * validate that:
 *   - Retrofit can deserialize each successful response into the typed
 *     models (CaregiverHistoryModels.kt).
 *   - The client sends the expected paths, query params, and Authorization
 *     header that the API requires.
 *   - The client surfaces 401 / 403 / 404 correctly (security contract).
 */
class CaregiverApiServiceContractTest {

    private lateinit var server: MockWebServer
    private lateinit var api: CaregiverApiService

    private val authHeader = "Bearer test-jwt-with-role-caregiver"
    private val patientId = "507f1f77bcf86cd799439012"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(CaregiverApiService::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    // -------------------------------------------------------------------------
    // GET /caregiver/patients
    // -------------------------------------------------------------------------
    @Test
    fun `listMyPatients parses real API response shape`() = runTest {
        val body = """
            {
              "patients": [
                {
                  "patient_id": "$patientId",
                  "name": "Carmen",
                  "profile_picture": "https://example.com/avatar.png",
                  "pairing_id": "60a000000000000000000001",
                  "activated_at": 1747500000000
                }
              ],
              "count": 1
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(HTTP_OK).setBody(body))

        val resp = api.listMyPatients(authHeader)

        assertThat(resp.isSuccessful).isTrue()
        val data = resp.body()!!
        assertThat(data.count).isEqualTo(1)
        assertThat(data.patients).hasSize(1)
        with(data.patients.first()) {
            assertThat(patientId).isEqualTo(this@CaregiverApiServiceContractTest.patientId)
            assertThat(name).isEqualTo("Carmen")
            assertThat(profilePicture).isEqualTo("https://example.com/avatar.png")
            assertThat(activatedAt).isEqualTo(1747500000000L)
        }
    }

    @Test
    fun `listMyPatients sends correct path and Authorization header`() = runTest {
        server.enqueue(MockResponse().setResponseCode(HTTP_OK)
            .setBody("""{"patients":[],"count":0}"""))

        api.listMyPatients(authHeader)

        val req = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertThat(req.method).isEqualTo("GET")
        assertThat(req.path).isEqualTo("/caregiver/patients")
        assertThat(req.getHeader("Authorization")).isEqualTo(authHeader)
    }

    // -------------------------------------------------------------------------
    // GET /caregiver/patients/{id}/history/bp
    // -------------------------------------------------------------------------
    @Test
    fun `getBpHistory parses readings and patient projection`() = runTest {
        val body = """
            {
              "patient": {
                "patient_id": "$patientId",
                "name": "Carmen",
                "profile_picture": null
              },
              "readings": [
                {
                  "systolic": 138,
                  "diastolic": 89,
                  "pulse": 72,
                  "timestamp": "2026-05-18T09:00:00+00:00",
                  "date": "2026-05-18",
                  "source": "watch",
                  "stage": "elevated"
                },
                {
                  "systolic": 121,
                  "diastolic": 78,
                  "pulse": 70,
                  "timestamp": "2026-05-17T09:00:00+00:00",
                  "date": "2026-05-17",
                  "source": "voice",
                  "stage": "normal"
                }
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(HTTP_OK).setBody(body))

        val resp = api.getBpHistory(authHeader, patientId, limit = 30)

        assertThat(resp.isSuccessful).isTrue()
        val data = resp.body()!!
        assertThat(data.patient.patientId).isEqualTo(patientId)
        assertThat(data.readings).hasSize(2)
        assertThat(data.readings[0].systolic).isEqualTo(138)
        assertThat(data.readings[0].stage).isEqualTo("elevated")
        assertThat(data.readings[1].source).isEqualTo("voice")
    }

    @Test
    fun `getBpHistory sends date_from date_to and limit query params`() = runTest {
        server.enqueue(MockResponse().setResponseCode(HTTP_OK)
            .setBody("""{"patient":{"patient_id":"$patientId"},"readings":[]}"""))

        api.getBpHistory(
            authorization = authHeader,
            patientId = patientId,
            dateFrom = "2026-05-01",
            dateTo = "2026-05-18",
            limit = 50,
        )

        val req = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertThat(req.path).isEqualTo(
            "/caregiver/patients/$patientId/history/bp?date_from=2026-05-01&date_to=2026-05-18&limit=50"
        )
    }

    // -------------------------------------------------------------------------
    // GET /caregiver/patients/{id}/history/steps
    // -------------------------------------------------------------------------
    @Test
    fun `getStepsHistory parses records`() = runTest {
        val body = """
            {
              "patient": {"patient_id": "$patientId", "name": "Carmen"},
              "user_id": "$patientId",
              "type": "steps",
              "records": [
                {"date": "2026-05-18", "value": 8742, "timestamp": 1747555200000, "source": "watch"},
                {"date": "2026-05-17", "value": 6210, "timestamp": 1747468800000, "source": "watch"}
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(HTTP_OK).setBody(body))

        val resp = api.getStepsHistory(authHeader, patientId)

        assertThat(resp.isSuccessful).isTrue()
        val data = resp.body()!!
        assertThat(data.type).isEqualTo("steps")
        assertThat(data.records).hasSize(2)
        assertThat(data.records[0].value).isEqualTo(8742)
    }

    // -------------------------------------------------------------------------
    // GET /caregiver/patients/{id}/history/sleep
    // -------------------------------------------------------------------------
    @Test
    fun `getSleepHistory parses records with total_hours convenience field`() = runTest {
        val body = """
            {
              "patient": {"patient_id": "$patientId", "name": "Carmen"},
              "user_id": "$patientId",
              "type": "sleep",
              "records": [
                {"date": "2026-05-18", "value": 432, "total_minutes": 432, "total_hours": 7.2, "source": "watch"}
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(HTTP_OK).setBody(body))

        val resp = api.getSleepHistory(authHeader, patientId)

        assertThat(resp.isSuccessful).isTrue()
        val r = resp.body()!!.records.first()
        assertThat(r.totalMinutes).isEqualTo(432)
        assertThat(r.totalHours).isEqualTo(7.2)
    }

    // -------------------------------------------------------------------------
    // GET /caregiver/patients/{id}/history/summary
    // -------------------------------------------------------------------------
    @Test
    fun `getSummary parses 30-day aggregated response`() = runTest {
        val body = """
            {
              "patient": {"patient_id": "$patientId", "name": "Carmen"},
              "user_id": "$patientId",
              "window": {"from": "2026-04-19", "to": "2026-05-19", "days": 30},
              "blood_pressure": {
                "avg_systolic": 128.4,
                "avg_diastolic": 82.1,
                "readings_count": 21
              },
              "steps": {
                "total": 215420,
                "daily_average": 7180,
                "days_with_data": 30
              },
              "sleep": {
                "avg_minutes": 418.5,
                "avg_hours": 6.97,
                "days_with_data": 28
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(HTTP_OK).setBody(body))

        val resp = api.getSummary(authHeader, patientId)

        assertThat(resp.isSuccessful).isTrue()
        val data = resp.body()!!
        assertThat(data.window.days).isEqualTo(30)
        assertThat(data.bloodPressure.avgSystolic).isEqualTo(128.4)
        assertThat(data.bloodPressure.readingsCount).isEqualTo(21)
        assertThat(data.steps.total).isEqualTo(215420)
        assertThat(data.sleep.avgHours).isEqualTo(6.97)
    }

    // -------------------------------------------------------------------------
    // Security contract: error codes
    // -------------------------------------------------------------------------
    @Test
    fun `caregiver without active pairing receives 403`() = runTest {
        server.enqueue(MockResponse().setResponseCode(HTTP_FORBIDDEN)
            .setBody("""{"detail":"No tienes acceso a este paciente"}"""))

        val resp = api.getBpHistory(authHeader, patientId)

        assertThat(resp.isSuccessful).isFalse()
        assertThat(resp.code()).isEqualTo(403)
    }

    @Test
    fun `unknown patient id returns 404`() = runTest {
        server.enqueue(MockResponse().setResponseCode(HTTP_NOT_FOUND)
            .setBody("""{"detail":"Paciente no encontrado"}"""))

        val resp = api.getStepsHistory(authHeader, patientId)

        assertThat(resp.isSuccessful).isFalse()
        assertThat(resp.code()).isEqualTo(404)
    }

    @Test
    fun `missing or invalid token returns 401`() = runTest {
        server.enqueue(MockResponse().setResponseCode(HTTP_UNAUTHORIZED)
            .setBody("""{"detail":"Invalid or expired token"}"""))

        val resp = api.listMyPatients("Bearer not.a.valid.jwt")

        assertThat(resp.isSuccessful).isFalse()
        assertThat(resp.code()).isEqualTo(401)
    }

    // -------------------------------------------------------------------------
    // Privacy contract: response must not leak PII
    // -------------------------------------------------------------------------
    @Test
    fun `patients list response shape excludes email and password`() = runTest {
        // The API explicitly projects only safe fields. If a future change adds
        // email/password to the JSON, Gson would silently ignore it because the
        // DTO doesn't model those fields. This test pins the safe shape: any
        // extra JSON keys must not be modelled.
        val patientFields = com.samsung.android.health.sdk.sample.healthdiary.api.models
            .CaregiverPatientSummary::class.java.declaredFields.map { it.name }

        assertThat(patientFields).containsNoneOf("email", "password", "token", "fcmToken")
    }
}

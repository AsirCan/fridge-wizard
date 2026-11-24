package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/** [ApiErrorMapper] 426 ve 503 kill switch eşleme testleri (issue #237). */
class ApiErrorMapperTest {

    private val mapper = ApiErrorMapper(Json { ignoreUnknownKeys = true })

    private fun errorResponse(code: Int, body: String): Response<Unit> =
        Response.error(code, body.toResponseBody("application/json".toMediaType()))

    @Test
    fun `426 UPGRADE_REQUIRED UpdateRequired hatasina eslenir`() {
        val response = errorResponse(
            426,
            """{"error":{"code":"UPGRADE_REQUIRED","message":"Please update the app."}}""",
        )

        assertEquals(AppError.UpdateRequired, mapper.map(response))
    }

    @Test
    fun `kodsuz veya farkli kodlu 426 ara vekilden gelebilecegi icin Unknown hatasina eslenir`() {
        assertTrue(mapper.map(errorResponse(426, "")) is AppError.Unknown)
        assertTrue(mapper.map(errorResponse(426, "{bozuk")) is AppError.Unknown)
        assertTrue(
            mapper.map(
                errorResponse(426, """{"error":{"code":"OTHER_CODE","message":"Upgrade"}}"""),
            ) is AppError.Unknown,
        )
    }

    @Test
    fun `503 FEATURE_DISABLED FeatureTemporarilyUnavailable hatasina eslenir`() {
        val response = errorResponse(
            503,
            """{"error":{"code":"FEATURE_DISABLED","message":"This feature is temporarily disabled."}}""",
        )

        assertEquals(AppError.FeatureTemporarilyUnavailable, mapper.map(response))
    }

    @Test
    fun `kodsuz veya baska kodlu 503 mevcut Unknown davranisini korur`() {
        assertTrue(mapper.map(errorResponse(503, "")) is AppError.Unknown)
        assertTrue(
            mapper.map(
                errorResponse(503, """{"error":{"code":"MAINTENANCE","message":"busy"}}"""),
            ) is AppError.Unknown,
        )
    }
}

package com.fridgewizard.app.data.remote

import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AuthHeaderInterceptor
import com.fridgewizard.app.data.remote.auth.AuthTokenResponseDto
import com.fridgewizard.app.di.NetworkModule
import com.fridgewizard.app.domain.update.UpdateRequiredState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [AppVersionInterceptor] ve `NetworkModule` istemci kurulumu testleri (issue #237).
 *
 * `X-App-Version` başlığının hem ana istemciden (shared-key ve integrity-token
 * modları) hem de `AuthTokenService` istemcisinden giden isteklerde bulunduğunu,
 * `AuthHeaderInterceptor`'dan önce eklendiğini ve 426 `UPGRADE_REQUIRED`
 * yanıtının bellek içi [UpdateRequiredState]'i tüketmeden (`peekBody`)
 * tetiklediğini doğrular.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppVersionInterceptorTest {

    private lateinit var server: MockWebServer
    private lateinit var updateRequiredState: UpdateRequiredState
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        updateRequiredState = UpdateRequiredState()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun interceptor(versionCode: Int = 42) = AppVersionInterceptor(
        versionCode = versionCode,
        updateRequiredState = updateRequiredState,
        json = json,
    )

    private fun tokenManager() = AccessTokenManager(
        integrityTokenProvider = { "butunluk" },
        authApi = { AuthTokenResponseDto("erisim-1", 900) },
        clock = { 0L },
    )

    private fun executeGet(client: OkHttpClient, path: String = "/api/v1/recipes/generate") =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute()

    @Test
    fun `auth istemcisi her istege X-App-Version basligi ekler`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val client = NetworkModule.buildAuthOkHttpClient(interceptor(versionCode = 7))

        executeGet(client, "/api/v1/auth/token").use { assertEquals(200, it.code) }

        val recorded = server.takeRequest()
        assertEquals("7", recorded.headers[AppVersionInterceptor.HEADER_APP_VERSION])
        assertEquals(listOf("7"), recorded.headers.values(AppVersionInterceptor.HEADER_APP_VERSION))
    }

    @Test
    fun `ana istemci shared-key dalinda X-App-Version ve X-API-Key basliklarini gonderir`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val client = NetworkModule.buildMainOkHttpClient(
            tokenManager = tokenManager(),
            appVersionInterceptor = interceptor(versionCode = 12),
            authMode = "shared-key",
            qaMockApiKey = "dev-mock-key",
        )

        executeGet(client).use { assertEquals(200, it.code) }

        val recorded = server.takeRequest()
        assertEquals("12", recorded.headers[AppVersionInterceptor.HEADER_APP_VERSION])
        assertEquals("dev-mock-key", recorded.headers["X-API-Key"])
    }

    @Test
    fun `ana istemci integrity-token dalinda AppVersionInterceptor AuthHeaderInterceptordan once eklenir`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val versionInterceptor = interceptor(versionCode = 15)
        val client = NetworkModule.buildMainOkHttpClient(
            tokenManager = tokenManager(),
            appVersionInterceptor = versionInterceptor,
            authMode = "integrity-token",
            qaMockApiKey = "",
        )

        val versionIndex = client.interceptors.indexOf(versionInterceptor)
        val authIndex = client.interceptors.indexOfFirst { it is AuthHeaderInterceptor }
        assertTrue("AppVersionInterceptor listede olmalı", versionIndex >= 0)
        assertTrue("AuthHeaderInterceptor listede olmalı", authIndex >= 0)
        assertTrue("AppVersionInterceptor AuthHeaderInterceptor'dan önce gelmeli", versionIndex < authIndex)

        executeGet(client).use { assertEquals(200, it.code) }

        val recorded = server.takeRequest()
        assertEquals("15", recorded.headers[AppVersionInterceptor.HEADER_APP_VERSION])
        assertEquals("Bearer erisim-1", recorded.headers["Authorization"])
    }

    @Test
    fun `426 UPGRADE_REQUIRED olayi tetikler ve yanit govdesi tuketilmeden kalir`() = runTest {
        val body = """{"error":{"code":"UPGRADE_REQUIRED","message":"Please update."}}"""
        server.enqueue(MockResponse(code = 426, body = body))
        val client = NetworkModule.buildAuthOkHttpClient(interceptor())
        val events = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            updateRequiredState.events.collect { events.add(it) }
        }

        executeGet(client).use { response ->
            assertEquals(426, response.code)
            assertEquals("peekBody asıl gövdeyi tüketmemeli", body, response.body.string())
        }

        assertTrue(updateRequiredState.isUpdateRequired.value)
        assertEquals(1, events.size)
        collector.cancel()
    }

    @Test
    fun `durum zaten true iken gelen yeni 426 olayi yeniden yayilir`() = runTest {
        val body = """{"error":{"code":"UPGRADE_REQUIRED","message":"Please update."}}"""
        server.enqueue(MockResponse(code = 426, body = body))
        server.enqueue(MockResponse(code = 426, body = body))
        val client = NetworkModule.buildAuthOkHttpClient(interceptor())
        val events = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            updateRequiredState.events.collect { events.add(it) }
        }

        executeGet(client).use { assertEquals(426, it.code) }
        assertTrue(updateRequiredState.isUpdateRequired.value)
        assertEquals(1, events.size)

        executeGet(client).use { assertEquals(426, it.code) }
        assertTrue(updateRequiredState.isUpdateRequired.value)
        assertEquals("durum true iken ikinci 426 yeni olay yaymalı", 2, events.size)

        updateRequiredState.clear()
        assertFalse(updateRequiredState.isUpdateRequired.value)
        collector.cancel()
    }

    @Test
    fun `200 yaniti guncelleme durumunu tetiklemez`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"ok":true}"""))
        val client = NetworkModule.buildAuthOkHttpClient(interceptor())
        val events = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            updateRequiredState.events.collect { events.add(it) }
        }

        executeGet(client).use { assertEquals(200, it.code) }

        assertFalse(updateRequiredState.isUpdateRequired.value)
        assertTrue(events.isEmpty())
        collector.cancel()
    }

    @Test
    fun `farkli kodlu bos veya bozuk 426 govdeleri durumu tetiklemez`() = runTest {
        val payloads = listOf(
            """{"error":{"code":"OTHER_CODE","message":"other"}}""",
            "",
            "{bozuk json",
            """{"message":"error zarfi yok"}""",
        )
        payloads.forEach { payload ->
            server.enqueue(MockResponse(code = 426, body = payload))
        }
        val client = NetworkModule.buildAuthOkHttpClient(interceptor())
        val events = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            updateRequiredState.events.collect { events.add(it) }
        }

        repeat(payloads.size) {
            executeGet(client).use { assertEquals(426, it.code) }
        }

        assertFalse(updateRequiredState.isUpdateRequired.value)
        assertTrue(events.isEmpty())
        collector.cancel()
    }
}

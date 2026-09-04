package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Play Integrity kararının değerlendirilmesi (ADR-0006 Karar 4, ADR-0008).
 *
 * Google'a gerçek çağrı yapılmaz; API'nin sözleşmesi MockEngine ile taklit
 * edilir. Böylece **karar mantığı** — paket adı eşleşmesi, yeniden oynatma
 * penceresi, uygulama ve cihaz kararları — hesap gerektirmeden test edilir.
 */
class PlayIntegrityVerifierTest {

    private val packageName = "com.fridgewizard.app"
    private val now = Instant.parse("2026-08-08T12:00:00Z")

    private fun verifier(
        responseBody: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): PlayIntegrityVerifier {
        val engine = MockEngine {
            if (status == HttpStatusCode.OK) {
                respond(
                    content = responseBody,
                    status = status,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else {
                respondError(status)
            }
        }
        return PlayIntegrityVerifier(
            packageName = packageName,
            accessTokenProvider = { "sahte-erisim-belirteci" },
            client = HttpClient(engine),
            clock = { now },
        )
    }

    private fun payload(
        pkg: String = packageName,
        timestampMillis: Long = now.toEpochMilli(),
        appVerdict: String = "PLAY_RECOGNIZED",
        deviceVerdicts: List<String> = listOf("MEETS_DEVICE_INTEGRITY"),
    ): String = """
        {
          "tokenPayloadExternal": {
            "requestDetails": {
              "requestPackageName": "$pkg",
              "timestampMillis": "$timestampMillis"
            },
            "appIntegrity": { "appRecognitionVerdict": "$appVerdict" },
            "deviceIntegrity": {
              "deviceRecognitionVerdict": [${deviceVerdicts.joinToString(",") { "\"$it\"" }}]
            }
          }
        }
    """.trimIndent()

    @Test
    fun `gecerli karar cihaz kimligi uretir`() = runTest {
        val device = verifier(payload()).verify("bütünlük-belirteci")

        assertTrue("cihaz kimliği boş olmamalı", device.deviceId.isNotBlank())
    }

    /** Aynı belirteç aynı kotaya düşmeli; kota davranışı buna bağlı. */
    @Test
    fun `ayni belirtec ayni cihaz kimligini uretir`() = runTest {
        val first = verifier(payload()).verify("bütünlük-belirteci")
        val second = verifier(payload()).verify("bütünlük-belirteci")

        assertEquals(first.deviceId, second.deviceId)
    }

    @Test
    fun `bos belirtec reddedilir`() = runTest {
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload()).verify("") },
        )
    }

    /** Başka uygulama için üretilmiş belirteç bize sunulamaz. */
    @Test
    fun `paket adi uyusmazsa reddedilir`() = runTest {
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload(pkg = "com.baska.uygulama")).verify("belirtec") },
        )
    }

    @Test
    fun `uygulama taninmazsa reddedilir`() = runTest {
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload(appVerdict = "UNRECOGNIZED_VERSION")).verify("belirtec") },
        )
    }

    @Test
    fun `cihaz butunlugu saglanmazsa reddedilir`() = runTest {
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload(deviceVerdicts = listOf("MEETS_BASIC_INTEGRITY"))).verify("belirtec") },
        )
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload(deviceVerdicts = emptyList())).verify("belirtec") },
        )
    }

    /** Eski belirtecin yeniden oynatılması engellenmelidir. */
    @Test
    fun `pencere disindaki belirtec reddedilir`() = runTest {
        val tooOld = now.minus(Duration.ofMinutes(30)).toEpochMilli()
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload(timestampMillis = tooOld)).verify("belirtec") },
        )

        // Gelecekten gelen zaman damgası da kabul edilmez.
        val future = now.plus(Duration.ofMinutes(5)).toEpochMilli()
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier(payload(timestampMillis = future)).verify("belirtec") },
        )
    }

    @Test
    fun `karar govdesi eksikse reddedilir`() = runTest {
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier("""{"baska":"alan"}""").verify("belirtec") },
        )
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier("gecersiz-json").verify("belirtec") },
        )
    }

    @Test
    fun `google hatasi butunluk reddi olarak doner`() = runTest {
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier("", HttpStatusCode.BadRequest).verify("belirtec") },
        )
    }

    /**
     * Ağ hatası "cihaz sahte" demek değildir; ayrı kodla dönmeli ki istemci
     * yeniden denesin ve kullanıcı yanlış bilgilendirilmesin.
     */
    @Test
    fun `ag hatasi upstream timeout olarak doner`() = runTest {
        val engine = MockEngine { throw java.io.IOException("ağ koptu") }
        val verifier = PlayIntegrityVerifier(
            packageName = packageName,
            accessTokenProvider = { "belirtec" },
            client = HttpClient(engine),
            clock = { now },
        )

        assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, codeOf { verifier.verify("belirtec") })
    }

    /**
     * Cihaz kimliği **bütünlük belirtecinin** özetidir ve Play Integrity her
     * çağrıda farklı bir belirteç döndürür (issue #146).
     *
     * Bu test bir kusuru düzeltmiyor, **bugünkü davranışı sabitliyor**: kimlik
     * aynı cihazda bile takas başına değişir. Kısa pencereli kota için sorun
     * değil — anahtar 900 sn yaşar, pencere 60 sn — ama günlük/aylık bir kota
     * bu kimliğe dayanamaz. ADR-0008 Karar 5: Play Integrity kalıcı bir
     * tanımlayıcı vermiyor ve bu bilinçli bir gizlilik tasarımı. Uzun pencereli
     * kota bu yüzden hesaba bağlandı (ADR-0022).
     *
     * Kusurun aylarca fark edilmemesinin sebebi böyle bir testin olmamasıydı.
     */
    @Test
    fun `ardisik takaslarda ayni cihaz farkli kimlik uretir`() = runTest {
        val verifier = verifier(payload())

        // Aynı cihaz, aynı olumlu karar; yalnız belirteç farklı.
        val first = verifier.verify("play-integrity-belirteci-1")
        val second = verifier.verify("play-integrity-belirteci-2")

        assertNotEquals(
            "Cihaz kimliği belirtecin özeti; takas başına değişmesi beklenen davranıştır",
            first.deviceId,
            second.deviceId,
        )
    }

    private suspend fun codeOf(block: suspend () -> Unit): String {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("ApiException bekleniyordu, gelen: $error", error is ApiException)
        return (error as ApiException).code
    }
}

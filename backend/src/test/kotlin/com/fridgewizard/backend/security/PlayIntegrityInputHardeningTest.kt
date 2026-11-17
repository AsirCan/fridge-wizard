package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Play Integrity girişinin ucuz biçim denetimi (denetim bulgusu K6).
 *
 * Denetim olmadan her çöp istek Google'a giderdi ve Play Integrity kotasından
 * (günlük varsayılan 10 000) yerdi; yani geçersiz belirteç göndermenin bedeli
 * bizdeydi. Burada kanıtlanan şey yalnız "reddedildi" değil, **hiç HTTP
 * isteği yapılmadığıdır** — aksi halde ret kararı faturayı düşürmezdi.
 *
 * İkinci konu gövde kurulumu: belirteç elle bir JSON dizesine gömülseydi
 * `"` içeren bir değer yeni alan ekleyebilirdi (JSON enjeksiyonu). Gövde
 * `buildJsonObject` ile kurulduğu için belirteç her zaman tek bir JSON dizesi
 * olarak kaçışlanır.
 */
class PlayIntegrityInputHardeningTest {

    private val packageName = "com.fridgewizard.app"
    private val now = Instant.parse("2026-08-08T12:00:00Z")

    private val json = Json { ignoreUnknownKeys = true }

    /** MockEngine'e ulaşan her isteğin gövdesi; boyutu aynı zamanda istek sayısıdır. */
    private val recordedBodies = mutableListOf<String>()

    /**
     * Google'ın olumlu kararını taklit eder: gerçek çağrı yapılmaz, yalnız
     * tel biçimi ve karar değerlendirmesi sınanır.
     */
    private fun payload(): String = """
        {
          "tokenPayloadExternal": {
            "requestDetails": {
              "requestPackageName": "$packageName",
              "timestampMillis": "${now.toEpochMilli()}"
            },
            "appIntegrity": { "appRecognitionVerdict": "PLAY_RECOGNIZED" },
            "deviceIntegrity": {
              "deviceRecognitionVerdict": ["MEETS_DEVICE_INTEGRITY"]
            }
          }
        }
    """.trimIndent()

    private fun verifier(): PlayIntegrityVerifier {
        val engine = MockEngine { request ->
            // Gövde `TextContent` (ya da başka bir bayt içeriği) olabilir; her
            // iki biçimde de tel üzerine giden metni yakalarız.
            recordedBodies += (request.body as? OutgoingContent.ByteArrayContent)
                ?.bytes()
                ?.decodeToString()
                .orEmpty()
            respond(
                content = payload(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return PlayIntegrityVerifier(
            packageName = packageName,
            accessTokenProvider = { "sahte-erisim-belirteci" },
            client = HttpClient(engine),
            clock = { now },
        )
    }

    private suspend fun codeOf(block: suspend () -> Unit): String {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("ApiException bekleniyordu, gelen: $error", error is ApiException)
        return (error as ApiException).code
    }

    /**
     * Tırnak, belirteç alfabesinde yok. Denetimden geçseydi gövdeye elle
     * gömülen değer olarak yeni JSON alanı açabilirdi; reddedilmeli ve Google'a
     * hiç gidilmemeli.
     */
    @Test
    fun `tirnak iceren belirtec google'a gitmeden reddedilir`() = runTest {
        val malicious = "abc\",\"x\":\"y"

        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier().verify(malicious) },
        )
        assertTrue("Hiç HTTP isteği yapılmamalı, gelen: ${recordedBodies.size}", recordedBodies.isEmpty())
    }

    /**
     * Gerçek belirteçler birkaç KB; 16 384 karakter sınırı yalnız çöpü keser.
     * Aşırı uzun bir değer, ağ ve bellek maliyetini sınırsız kılardı.
     */
    @Test
    fun `asiri uzun belirtec google'a gitmeden reddedilir`() = runTest {
        val tooLong = "a".repeat(16_385)

        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            codeOf { verifier().verify(tooLong) },
        )
        assertTrue("Hiç HTTP isteği yapılmamalı, gelen: ${recordedBodies.size}", recordedBodies.isEmpty())
    }

    /**
     * Geçerli biçimdeki belirteç **tek** istekte ve gövdesi bozulmadan
     * gönderilmeli. Gövdenin tek anahtarı `integrityToken` olmalı: fazladan
     * bir anahtar, enjeksiyonun sessizce geri döndüğünün işaretidir.
     */
    @Test
    fun `gecerli belirtec tek istekte tam govdeyle gonderilir`() = runTest {
        val token = "eyJhbGciOi.abc-def_ghi.jkl"

        val device = verifier().verify(token)

        assertTrue("Olumlu kararda cihaz kimliği üretilmeli", device.deviceId.isNotBlank())
        assertEquals("Tam olarak bir HTTP isteği beklenir", 1, recordedBodies.size)

        val body = json.parseToJsonElement(recordedBodies.single()).jsonObject
        assertEquals("Gövde yalnız integrityToken taşımalı", setOf("integrityToken"), body.keys)
        assertEquals("Belirteç birebir korunmalı", token, body["integrityToken"]!!.jsonPrimitive.content)
    }
}

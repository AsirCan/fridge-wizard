package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.coroutines.cancellation.CancellationException
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Google Play Integrity API ile gerçek bütünlük doğrulaması (ADR-0006 Karar 4).
 *
 * Hosting'e özgü SDK **kullanılmaz** (ADR-0006 Karar 5 kısıtı): erişim belirteci
 * servis hesabı anahtarıyla JVM kriptosu kullanılarak üretilir ve API çağrısı
 * modülün zaten bağımlı olduğu Ktor istemcisiyle yapılır. Böylece dağıtım
 * kararı hâlâ açık kalabiliyor.
 *
 * **Cihaz kimliği hakkında:** Play Integrity kararı kalıcı bir cihaz
 * tanımlayıcısı içermez (bilinçli bir gizlilik tasarımıdır). Bu yüzden kota
 * anahtarı belirteçten türetilen opak bir özettir; asıl kota koruması
 * üretilen erişim belirtecinin kısa ömrü ve adres başına sınırdır.
 */
class PlayIntegrityVerifier(
    private val packageName: String,
    private val accessTokenProvider: AccessTokenProvider,
    private val client: HttpClient,
    private val maxTokenAge: Duration = DEFAULT_MAX_TOKEN_AGE,
    private val clock: () -> Instant = Instant::now,
    private val endpointBaseUrl: String = PLAY_INTEGRITY_BASE_URL,
) : IntegrityVerifier {

    private val logger = LoggerFactory.getLogger(PlayIntegrityVerifier::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun verify(integrityToken: String): VerifiedDevice {
        if (integrityToken.isBlank()) {
            throw ApiException(ApiErrorCode.INTEGRITY_VERIFICATION_FAILED, "Integrity token is required.")
        }
        // Google'a gitmeden önce ucuz biçim denetimi (denetim bulgusu K6).
        // Belirteç base64url bölümlerinden oluşur; başka karakter ya da aşırı
        // uzunluk taşıyan bir değer belirteç değildir. Denetlenmeden
        // gönderilseydi her çöp istek Play Integrity kotasından (günlük
        // varsayılan 10 000) yerdi.
        if (integrityToken.length > MAX_TOKEN_CHARS || !TOKEN_CHARS.matches(integrityToken)) {
            reject("belirteç biçimi geçersiz")
        }

        val response = try {
            client.post("$endpointBaseUrl/v1/$packageName:decodeIntegrityToken") {
                header("Authorization", "Bearer ${accessTokenProvider.accessToken()}")
                contentType(ContentType.Application.Json)
                // Gövde serileştiriciyle kuruluyor: değer dizeye elle gömülseydi
                // `"` içeren bir girdi JSON'a alan ekleyebilirdi (K6).
                setBody(buildJsonObject { put("integrityToken", integrityToken) }.toString())
            }
        } catch (cancellation: CancellationException) {
            // İstemci koptuysa iptal yukarı taşınır; "doğrulama geçici olarak
            // yapılamıyor" diye yanıtlanacak bir istek kalmadı.
            throw cancellation
        } catch (cause: Exception) {
            // Ağ hatası "cihaz sahte" demek değildir; ayrı kodla döner ki
            // istemci yeniden denesin, kullanıcı yanlış bilgilendirilmesin.
            logger.warn("Play Integrity çağrısı başarısız: {}", cause::class.simpleName)
            throw ApiException(
                ApiErrorCode.UPSTREAM_TIMEOUT,
                "Integrity verification is temporarily unavailable.",
            )
        }

        if (response.status != HttpStatusCode.OK) {
            logger.warn("Play Integrity beklenmeyen durum: {}", response.status.value)
            throw ApiException(
                ApiErrorCode.INTEGRITY_VERIFICATION_FAILED,
                "Integrity token could not be verified.",
            )
        }

        val payload = parsePayload(response.bodyAsText())
        assertVerdictAcceptable(payload)
        val requestNonce = (payload["requestDetails"]?.jsonObject?.get("nonce") as? JsonPrimitive)
            ?.contentOrNull()
        return VerifiedDevice(
            deviceId = opaqueDeviceId(integrityToken),
            requestNonce = requestNonce,
        )
    }

    private fun parsePayload(body: String): JsonObject {
        val root = try {
            json.parseToJsonElement(body).jsonObject
        } catch (_: Exception) {
            throw ApiException(ApiErrorCode.INTEGRITY_VERIFICATION_FAILED, "Malformed integrity response.")
        }
        return root["tokenPayloadExternal"]?.jsonObject
            ?: throw ApiException(
                ApiErrorCode.INTEGRITY_VERIFICATION_FAILED,
                "Integrity response is missing the verdict.",
            )
    }

    /**
     * Kararı değerlendirir. Üç kontrolün üçü de zorunludur; biri bile
     * eksikse istek reddedilir.
     */
    private fun assertVerdictAcceptable(payload: JsonObject) {
        val requestDetails = payload["requestDetails"]?.jsonObject
        val requestPackage = requestDetails?.get("requestPackageName")?.jsonPrimitive?.contentOrNull()
        if (requestPackage != packageName) {
            // Başka bir uygulama için üretilmiş belirteç bize sunulamaz.
            reject("paket adı uyuşmuyor")
        }

        val timestampMillis = requestDetails["timestampMillis"]?.jsonPrimitive?.contentOrNull()?.toLongOrNull()
        if (timestampMillis == null) {
            reject("zaman damgası yok")
        } else {
            val age = Duration.between(Instant.ofEpochMilli(timestampMillis), clock())
            // Eski belirtecin yeniden oynatılmasını engeller.
            if (age > maxTokenAge || age.isNegative) reject("belirteç penceresi dışında")
        }

        val appVerdict = payload["appIntegrity"]?.jsonObject
            ?.get("appRecognitionVerdict")?.jsonPrimitive?.contentOrNull()
        if (appVerdict != PLAY_RECOGNIZED) {
            reject("uygulama tanınmadı")
        }

        val deviceVerdicts = payload["deviceIntegrity"]?.jsonObject
            ?.get("deviceRecognitionVerdict")?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull() }
            .orEmpty()
        if (MEETS_DEVICE_INTEGRITY !in deviceVerdicts) {
            reject("cihaz bütünlüğü sağlanmadı")
        }
    }

    /** Reddin **nedeni** yalnız sunucu logunda kalır; istemciye genel mesaj gider. */
    private fun reject(reason: String): Nothing {
        logger.info("Bütünlük reddi: {}", reason)
        throw ApiException(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED,
            "Integrity verification failed.",
        )
    }

    private fun opaqueDeviceId(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest).take(DEVICE_ID_LENGTH)
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
        if (this is kotlinx.serialization.json.JsonNull) null else content

    companion object {
        const val PLAY_INTEGRITY_BASE_URL = "https://playintegrity.googleapis.com"
        private const val PLAY_RECOGNIZED = "PLAY_RECOGNIZED"
        private const val MEETS_DEVICE_INTEGRITY = "MEETS_DEVICE_INTEGRITY"
        private const val DEVICE_ID_LENGTH = 22

        /** Gerçek belirteçler birkaç KB; bu sınır cömert ve yalnız çöpü keser. */
        private const val MAX_TOKEN_CHARS = 16 * 1024
        private val TOKEN_CHARS = Regex("[A-Za-z0-9_.=-]+")

        /** Belirtecin kabul edildiği en büyük yaş — yeniden oynatma penceresi. */
        val DEFAULT_MAX_TOKEN_AGE: Duration = Duration.ofMinutes(10)
    }
}

package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory
import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Google'ın ID token imzalama anahtarlarını (JWKS) sağlar (issue #103, ADR-0021).
 *
 * Google istemci kütüphanesi **eklenmedi**: ADR-0006 Karar 5 `:backend` modülünün
 * hosting'e özgü bağımlılık taşımamasını şart koşuyor ve ADR-0008 Karar 2 aynı
 * gerekçeyle kendi belirtecimizi kütüphanesiz üretiyor. Burada yapılan iş de
 * aynı: JWK'daki modül/üs çiftinden JVM'in `KeyFactory`'siyle bir açık anahtar
 * kurmak.
 *
 * Anahtarlar Google tarafından düzenli olarak döndürülür; bu yüzden `kid` ile
 * aranır ve yanıtın `Cache-Control: max-age` değerine uyularak önbelleklenir.
 */
class GoogleJwksProvider(
    private val client: HttpClient,
    private val jwksUrl: String = GOOGLE_JWKS_URL,
    private val clock: () -> Instant = Instant::now,
    private val minRefetchInterval: Duration = DEFAULT_MIN_REFETCH_INTERVAL,
) {

    private val logger = LoggerFactory.getLogger(GoogleJwksProvider::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    /** Eşzamanlı doğrulamalar tek çekmede birleşir; N istek N kez indirmez. */
    private val mutex = Mutex()

    private var cached: CachedKeys? = null

    /**
     * Yalnız **zorunlu** (bilinmeyen `kid` yüzünden yapılan) çekmelerin zamanı.
     *
     * Süre dolduğu için yapılan olağan çekmeler buraya yazılmaz: onların hızını
     * `max-age` zaten sınırlıyor ve ikisini aynı alanda saymak, önbellek
     * dolduktan hemen sonra gelen gerçek bir anahtar rotasyonunu beş dakika
     * boyunca görünmez yapardı.
     */
    private var lastForcedRefetchAt: Instant? = null

    /** Anahtarı döner; `kid` Google'da da yoksa null. */
    suspend fun keyFor(kid: String): RSAPublicKey? = mutex.withLock {
        val now = clock()
        val current = cached

        if (current != null && now.isBefore(current.expiresAt)) {
            current.keys[kid]?.let { return@withLock it }

            // Önbellek taze ama `kid` yok: Google anahtar döndürmüş olabilir.
            // Yeniden çekmek doğru — ama **her** bilinmeyen `kid` bir istek
            // tetikleseydi, rastgele `kid` üreten biri bizi Google'a
            // yönlendirilmiş bir yük üretecine çevirirdi. Zorunlu yeniden
            // çekmeler arasına en az [minRefetchInterval] konur.
            val last = lastForcedRefetchAt
            if (last != null && now.isBefore(last.plus(minRefetchInterval))) {
                logger.debug("Bilinmeyen kid ve yeniden çekme penceresi kapalı.")
                return@withLock null
            }
            // Pencere, isteğin **başında** işaretlenir: çağrı başarısız olsa
            // bile kapanmalı, yoksa ulaşılamayan bir JWKS ucu yeniden deneme
            // fırtınası doğurur.
            lastForcedRefetchAt = now
        }

        fetch(now)
        cached?.keys?.get(kid)
    }

    private suspend fun fetch(now: Instant) {
        val response = try {
            client.get(jwksUrl)
        } catch (cause: Exception) {
            // Ağ hatası "bu token sahte" demek değildir. PlayIntegrityVerifier
            // ile aynı ayrım: istemci yeniden denemeli, kullanıcı "hesabınız
            // reddedildi" diye yanlış bilgilendirilmemeli.
            logger.warn("JWKS çekilemedi: {}", cause::class.simpleName)
            throw ApiException(
                ApiErrorCode.UPSTREAM_TIMEOUT,
                "Google signing keys are temporarily unavailable.",
            )
        }

        if (response.status != HttpStatusCode.OK) {
            logger.warn("JWKS beklenmeyen durum: {}", response.status.value)
            throw ApiException(
                ApiErrorCode.UPSTREAM_TIMEOUT,
                "Google signing keys are temporarily unavailable.",
            )
        }

        val keys = parseKeys(response.bodyAsText())
        val maxAge = maxAgeSeconds(response.headers[HttpHeaders.CacheControl])
        cached = CachedKeys(keys = keys, expiresAt = now.plusSeconds(maxAge))
    }

    private fun parseKeys(body: String): Map<String, RSAPublicKey> {
        val root = try {
            json.parseToJsonElement(body).jsonObject
        } catch (_: Exception) {
            logger.warn("JWKS gövdesi ayrıştırılamadı.")
            throw ApiException(
                ApiErrorCode.UPSTREAM_TIMEOUT,
                "Google signing keys could not be parsed.",
            )
        }

        val entries = root["keys"]?.jsonArray ?: return emptyMap()
        return buildMap {
            for (element in entries) {
                val jwk = element.jsonObject
                // İmza dışı ve RSA dışı anahtarlar alınmaz: RS256 doğrulaması
                // için kullanılamazlar ve haritada yer tutmaları yalnız
                // yanlış eşleşme riskidir.
                if (jwk["kty"]?.jsonPrimitive?.contentOrNull() != "RSA") continue
                // `use` ve `alg` isteğe bağlı alanlardır: yoksa eleme yapılmaz,
                // varsa beklenen değeri tutmak zorundadır.
                val use = jwk["use"]?.jsonPrimitive?.contentOrNull()
                if (use != null && use != "sig") continue
                val alg = jwk["alg"]?.jsonPrimitive?.contentOrNull()
                if (alg != null && alg != RS256) continue

                val kid = jwk["kid"]?.jsonPrimitive?.contentOrNull() ?: continue
                val modulus = jwk["n"]?.jsonPrimitive?.contentOrNull() ?: continue
                val exponent = jwk["e"]?.jsonPrimitive?.contentOrNull() ?: continue

                val key = try {
                    buildKey(modulus, exponent)
                } catch (cause: Exception) {
                    logger.warn("JWK anahtarı kurulamadı (kid={}): {}", kid, cause::class.simpleName)
                    continue
                }
                put(kid, key)
            }
        }
    }

    private fun buildKey(modulusB64: String, exponentB64: String): RSAPublicKey {
        val decoder = Base64.getUrlDecoder()
        // İşaret parametresi **1 olmak zorunda**: `BigInteger(bytes)` iki
        // tümleyenli okur ve ilk bayt 0x80'den büyükse sayıyı negatif yapar.
        // O durumda anahtar sessizce yanlış kurulur ve doğrulama hep başarısız
        // olurdu — teşhisi çok pahalı bir hata sınıfı.
        val modulus = BigInteger(1, decoder.decode(modulusB64))
        val exponent = BigInteger(1, decoder.decode(exponentB64))
        val spec = RSAPublicKeySpec(modulus, exponent)
        return KeyFactory.getInstance("RSA").generatePublic(spec) as RSAPublicKey
    }

    private fun maxAgeSeconds(cacheControl: String?): Long {
        val parsed = cacheControl?.let { MAX_AGE_PATTERN.find(it)?.groupValues?.get(1)?.toLongOrNull() }
        return parsed?.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS) ?: DEFAULT_TTL_SECONDS
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
        if (this is kotlinx.serialization.json.JsonNull) null else content

    private data class CachedKeys(val keys: Map<String, RSAPublicKey>, val expiresAt: Instant)

    companion object {
        const val GOOGLE_JWKS_URL = "https://www.googleapis.com/oauth2/v3/certs"
        const val RS256 = "RS256"

        /** `Cache-Control` yoksa makul bir orta yol; Google tipik olarak saatler verir. */
        private const val DEFAULT_TTL_SECONDS = 3600L

        /**
         * Sunucunun verdiği süre sınırlanır: 0 (ya da saçma bir değer) her
         * doğrulamada yeniden indirme, çok büyük bir değer ise döndürülmüş
         * anahtarı günlerce elde tutma anlamına gelirdi.
         */
        private const val MIN_TTL_SECONDS = 60L
        private const val MAX_TTL_SECONDS = 24 * 3600L

        private val DEFAULT_MIN_REFETCH_INTERVAL: Duration = Duration.ofMinutes(5)
        private val MAX_AGE_PATTERN = Regex("""max-age\s*=\s*(\d+)""", RegexOption.IGNORE_CASE)
    }
}

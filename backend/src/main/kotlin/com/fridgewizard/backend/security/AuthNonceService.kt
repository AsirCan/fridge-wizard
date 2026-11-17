package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.redis.RedisClient
import com.fridgewizard.backend.redis.RedisReply
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Giriş ve bütünlük akışlarının tekrar (replay) korumasını sağlayan nonce
 * (issue #103, ADR-0021; denetim bulgusu K6).
 *
 * Nonce sunucudan alınır; giriş akışında ID token'ın `nonce` talebine,
 * bütünlük akışında Play Integrity kararının `requestDetails.nonce` alanına
 * bağlanır. Böylece ele geçirilmiş bir belirtecin kalan ömrü boyunca tekrar
 * tekrar kullanılması engellenir.
 *
 * **Durum tutulmaz.** Bellek içi bir nonce deposu, çok örnekli dağıtımda A
 * örneğinin verdiği nonce'u B örneğinin tanımaması demektir; akış rastgele
 * başarısız olur ve teşhisi pahalıdır. Nonce'un kendisi imzalıdır, yani her
 * örnek onu paylaşılan durum olmadan doğrulayabilir.
 */
class AuthNonceService(
    authTokenSecret: String,
    private val timeToLive: Duration = DEFAULT_TTL,
    private val clock: () -> Instant = Instant::now,
    private val random: SecureRandom = SecureRandom(),
    private val singleUseStore: NonceSingleUseStore? = null,
    /**
     * Anahtar türetiminde kullanılan alan ayrımı etiketi (denetim bulgusu K6).
     *
     * Aynı `AUTH_TOKEN_SECRET` kullanılsa bile giriş nonce'ları (`fw-nonce-v1`)
     * ile Play Integrity nonce'ları (`fw-integrity-nonce-v1`) birbirinin yerine
     * geçemez.
     */
    domain: String = DOMAIN,
) {

    private val logger = LoggerFactory.getLogger(AuthNonceService::class.java)

    /**
     * Nonce anahtarı `AUTH_TOKEN_SECRET`'ten **alan ayrımıyla** türetilir.
     *
     * Yeni bir zorunlu ortam değişkeni eklemek, yeni bir yanlış yapılandırma
     * yolu açmak demekti. Aynı sırrı iki amaçla doğrudan kullanmak da doğru
     * değil: türetme, nonce imzalarının erişim belirteci imzalarıyla ya da
     * farklı akışların nonce'larının birbiriyle karışmamasını sağlıyor.
     */
    private val key: SecretKeySpec = SecretKeySpec(
        hmac(SecretKeySpec(authTokenSecret.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM), domain),
        HMAC_ALGORITHM,
    )

    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    init {
        require(authTokenSecret.length >= AccessTokenService.MIN_SECRET_LENGTH) {
            "AUTH_TOKEN_SECRET en az ${AccessTokenService.MIN_SECRET_LENGTH} karakter olmalıdır."
        }
        require(!timeToLive.isNegative && !timeToLive.isZero) { "Nonce ömrü pozitif olmalıdır." }
        require(domain.isNotBlank()) { "Nonce alanı (domain) boş olmamalıdır." }
    }

    fun issue(): IssuedNonce {
        val bytes = ByteArray(RANDOM_BYTES).also(random::nextBytes)
        val expiresAt = clock().plus(timeToLive)
        val body = "${encoder.encodeToString(bytes)}.${expiresAt.epochSecond}"
        val signature = encoder.encodeToString(hmac(key, body))
        return IssuedNonce(value = "$body.$signature", expiresInSeconds = timeToLive.seconds)
    }

    /**
     * Nonce'u doğrular ve — tek kullanımlık katman etkinse — tüketir.
     *
     * @throws ApiException `GOOGLE_NONCE_INVALID`
     */
    suspend fun consume(nonce: String?) {
        if (nonce.isNullOrBlank()) throw invalid("Nonce is required.")

        val parts = nonce.split('.')
        if (parts.size != EXPECTED_PART_COUNT) throw invalid("Malformed nonce.")
        val (randomPart, expiryPart, signaturePart) = parts

        val expected = hmac(key, "$randomPart.$expiryPart")
        val provided = try {
            decoder.decode(signaturePart)
        } catch (_: IllegalArgumentException) {
            throw invalid("Malformed nonce signature.")
        }
        // Sabit süreli karşılaştırma: imza doğrulaması zamanlama sızdırmamalı.
        if (!MessageDigest.isEqual(expected, provided)) throw invalid("Nonce signature is not valid.")

        val expiresAt = expiryPart.toLongOrNull() ?: throw invalid("Malformed nonce expiry.")
        if (expiresAt <= clock().epochSecond) throw invalid("Nonce has expired.")

        consumeOnce(nonce)
    }

    /**
     * Tek kullanımlık katman.
     *
     * İmzalı nonce doğası gereği tek kullanımlık **değildir**: ömrü boyunca
     * tekrar sunulabilir. Depo varsa ilk kullanım işaretlenir ve ikincisi
     * reddedilir.
     *
     * Depoya ulaşılamazsa **giriş engellenmez**, yüksek sesle loglanır.
     * ADR-0018 Karar 2'nin aynı tercihi: sayaç deposunun arızası, kullanıcının
     * uygulamayı kullanamamasına dönüşmemeli. Kalan koruma nonce'un iki
     * dakikalık ömrüdür.
     */
    private suspend fun consumeOnce(nonce: String) {
        val store = singleUseStore ?: return
        val digest = MessageDigest.getInstance("SHA-256").digest(nonce.toByteArray(Charsets.UTF_8))
        val claimKey = encoder.encodeToString(digest).take(CLAIM_KEY_LENGTH)

        val claimed = try {
            store.claim(claimKey, timeToLive)
        } catch (cause: Exception) {
            logger.warn(
                "Nonce tek kullanımlık deposu yanıt vermedi; tekrar koruması bu istek için " +
                    "yalnız süre sınırına indi: {}",
                cause::class.simpleName,
            )
            return
        }
        if (!claimed) throw invalid("Nonce has already been used.")
    }

    private fun hmac(withKey: SecretKeySpec, input: String): ByteArray =
        Mac.getInstance(HMAC_ALGORITHM).apply { init(withKey) }.doFinal(input.toByteArray(Charsets.UTF_8))

    private fun invalid(message: String) = ApiException(ApiErrorCode.GOOGLE_NONCE_INVALID, message)

    companion object {
        /** Kullanıcının hesap seçmesine yeter, tekrar penceresini dar tutar. */
        val DEFAULT_TTL: Duration = Duration.ofMinutes(2)

        private const val HMAC_ALGORITHM = "HmacSHA256"
        const val DOMAIN = "fw-nonce-v1"
        const val INTEGRITY_DOMAIN = "fw-integrity-nonce-v1"
        private const val RANDOM_BYTES = 16
        private const val EXPECTED_PART_COUNT = 3
        private const val CLAIM_KEY_LENGTH = 22
    }
}

/** Nonce ve istemcinin süreyi bilmesi için kalan ömür. */
data class IssuedNonce(val value: String, val expiresInSeconds: Long)

/**
 * Nonce'un bir kez kullanıldığını işaretleyen depo.
 *
 * Ayrı arayüz: kota deposuyla aynı Redis'i kullansa da semantiği farklıdır
 * (kayan pencere sayacı değil, bir defalık işaretleme).
 */
fun interface NonceSingleUseStore {
    /** İlk kullanımda `true`, tekrarında `false`. */
    suspend fun claim(key: String, ttl: Duration): Boolean
}

/**
 * Redis tabanlı tek kullanımlık işaretleme.
 *
 * `SET key 1 NX PX <ms>` tek turda atomiktir: iki örnek aynı nonce'u aynı anda
 * sunsa bile yalnız biri `OK` alır. Oku-karar ver-yaz üç turu olsaydı ikisi de
 * geçerdi ve tek kullanımlık olmanın anlamı kalmazdı.
 */
class RedisNonceStore(
    private val client: RedisClient,
    private val prefix: String = DEFAULT_PREFIX,
) : NonceSingleUseStore {

    override suspend fun claim(key: String, ttl: Duration): Boolean {
        val reply = client.command("SET", "$prefix$key", "1", "NX", "PX", ttl.toMillis().toString())
        // `NX` koşulu tutmazsa Redis null bulk string döner; `Text(null)` bu demektir.
        return reply is RedisReply.Text && reply.value != null
    }

    companion object {
        const val DEFAULT_PREFIX = "fw:nonce:"
    }
}

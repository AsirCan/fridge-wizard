package com.fridgewizard.backend.security

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Çağıran kimliğini paylaşılan depodaki anahtara çevirir (issue #82).
 *
 * **Neden ham kimlik yazılmıyor:** kota anahtarı `ip:88.x.y.z` ya da bir erişim
 * belirteci kimliğidir; ikisi de kişisel veridir (KVKK/Data Safety yüzeyi,
 * issue #9). Ham hâlde yazmak, uygulamanın hiçbir yerde saklamadığı bir veriyi
 * üçüncü taraf bir sayaç deposuna taşırdı. HMAC ile:
 *
 * - depo yalnızca opak bir dize görür,
 * - anahtar tüm örneklerde **aynı** üretilir (paylaşılan sayacın ön koşulu),
 * - anahtar uzunluğu sabittir, yani depo anahtar tablosu şişmez.
 *
 * Düz SHA-256 yetmez: IPv4 uzayı 2^32'dir, yani tuzsuz özet dakikalar içinde
 * geri çevrilir. Tuz tüm örneklerde ortak ve **sır** olmalıdır; bu yüzden
 * `QUOTA_KEY_SALT` paylaşılan sayaç açıkken zorunludur (bkz. `ServerConfig`).
 */
class QuotaKeyBuilder(
    private val prefix: String,
    salt: ByteArray,
) {
    private val key = SecretKeySpec(salt, HMAC_ALGORITHM)

    private val mac = ThreadLocal.withInitial {
        Mac.getInstance(HMAC_ALGORITHM).apply { init(key) }
    }

    init {
        require(salt.isNotEmpty()) { "Kota anahtarı tuzu boş olamaz." }
    }

    fun keyFor(clientId: String): String {
        val digest = mac.get().doFinal(clientId.toByteArray(Charsets.UTF_8))
        return buildString(prefix.length + KEY_HEX_LENGTH) {
            append(prefix)
            // 128 bit yeterli: çarpışma olasılığı, kota tablosunun ulaşabileceği
            // her büyüklükte ihmal edilebilir; tam özet anahtarı boşuna uzatır.
            for (index in 0 until KEY_HEX_LENGTH / 2) {
                append(HEX[(digest[index].toInt() shr 4) and 0xF])
                append(HEX[digest[index].toInt() and 0xF])
            }
        }
    }

    companion object {
        const val DEFAULT_PREFIX = "fw:quota:"
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val KEY_HEX_LENGTH = 32
        private val HEX = "0123456789abcdef".toCharArray()
    }
}

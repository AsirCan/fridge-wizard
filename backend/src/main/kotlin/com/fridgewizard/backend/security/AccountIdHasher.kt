package com.fridgewizard.backend.security

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Google `sub` değerini dahili hesap kimliğine çevirir (issue #103, ADR-0021).
 *
 * **Neden ham `sub` taşınmıyor:** ADR-0008 Karar 2 "belirteç kişisel veri
 * taşımaz" diyor. Google `sub`'ı hesaba özgü, kalıcı ve Google tarafında geri
 * çözülebilir bir tanımlayıcıdır; belirtece ham hâlde yazmak o cümleyi bozardı.
 * HMAC'li türev, belirteç ya da log sızsa bile hesabı geri vermez.
 *
 * **Neden tuz `AUTH_TOKEN_SECRET`'ten türetilmiyor** (nonce anahtarının aksine):
 * rotasyon semantikleri farklı. `AUTH_TOKEN_SECRET` istendiği zaman
 * döndürülebilir — belirteçler 15 dakika yaşıyor, en kötü ihtimalle kullanıcı
 * bir kez yeniden takas yapar. `ACCOUNT_ID_SALT` ise **kalıcı kimliği**
 * belirler: döndüğü an tüm hesap kimlikleri değişir. İkisini aynı sırra
 * bağlamak, rutin bir güvenlik işlemini sessiz bir veri kaybına çevirirdi.
 *
 * Bu yüzden ayrı ve **kalıcı** bir ortam değişkenidir; #104 (bulut senkronu)
 * sunucuda veri tutmaya başladığında rotasyonu bir migrasyon işi olur.
 */
class AccountIdHasher(salt: String) {

    private val key = SecretKeySpec(salt.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM)

    init {
        require(salt.length >= MIN_SALT_LENGTH) {
            "ACCOUNT_ID_SALT en az $MIN_SALT_LENGTH karakter olmalıdır; kısa tuz, " +
                "Google `sub` uzayının kaba kuvvetle taranmasına açık bırakır."
        }
    }

    /** Sonuç `AccessTokenService`'in güvenli talep desenine uyar: yalnız hex. */
    fun hash(googleSubject: String): String {
        val digest = Mac.getInstance(HMAC_ALGORITHM)
            .apply { init(key) }
            .doFinal(googleSubject.toByteArray(Charsets.UTF_8))
        return buildString(ID_HEX_LENGTH) {
            // 128 bit yeterli: hesap sayısının ulaşabileceği her büyüklükte
            // çarpışma olasılığı ihmal edilebilir. Tam özet kimliği boşuna
            // uzatır ve belirteci şişirir.
            for (index in 0 until ID_HEX_LENGTH / 2) {
                append(HEX[(digest[index].toInt() shr 4) and 0xF])
                append(HEX[digest[index].toInt() and 0xF])
            }
        }
    }

    companion object {
        const val MIN_SALT_LENGTH = 32
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val ID_HEX_LENGTH = 32
        private val HEX = "0123456789abcdef".toCharArray()
    }
}

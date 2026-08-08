package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException

/**
 * İstemci kimliği doğrulaması (ADR-0006 Karar 4).
 *
 * **Üretim modeli:** istemci Play Integrity belirtecini sunar, BFF doğrular ve
 * kısa ömürlü kendi token'ını döner. Bu entegrasyonun istemci ayağı issue #7,
 * sunucu ayağı ise gerçek dağıtım kararından sonra gelir.
 *
 * **Bu adımda:** paylaşılan anahtar doğrulaması, mock fikstürüyle birebir aynı
 * `X-API-Key` sözleşmesiyle. Anahtar **ortam değişkeninden** okunur; kaynak
 * kodda ve APK'da sabit anahtar yoktur. Statik anahtarın üretim için yetersiz
 * olduğu ADR-0006'da kayıt altındadır: APK'ya gömülen her sır çıkarılabilir,
 * asıl savunma kota ve rate limit'tir.
 */
fun interface ClientAuthenticator {
    /** Geçersizse [ApiException] fırlatır; geçerliyse çağıran kimliğini döner. */
    fun authenticate(apiKey: String?): ClientIdentity
}

/** Kota ve loglama için çağıran kimliği. Kişisel veri taşımaz. */
data class ClientIdentity(val id: String)

class SharedKeyAuthenticator(private val expectedKey: String) : ClientAuthenticator {

    init {
        require(expectedKey.isNotBlank()) {
            "API anahtarı boş olamaz; FRIDGE_WIZARD_API_KEY ortam değişkenini ayarlayın."
        }
    }

    override fun authenticate(apiKey: String?): ClientIdentity {
        if (apiKey.isNullOrEmpty()) {
            throw ApiException(ApiErrorCode.MISSING_API_KEY, "X-API-Key header is required.")
        }
        // Sabit süreli karşılaştırma: anahtar uzunluğu/önekini zamanlama
        // üzerinden sızdırmamak için.
        if (!constantTimeEquals(apiKey, expectedKey)) {
            throw ApiException(ApiErrorCode.INVALID_API_KEY, "The provided API key is not valid.")
        }
        return ClientIdentity(id = "shared-key")
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.encodeToByteArray()
        val bBytes = b.encodeToByteArray()
        var result = aBytes.size xor bBytes.size
        val max = maxOf(aBytes.size, bBytes.size)
        for (i in 0 until max) {
            val x = aBytes.getOrElse(i) { 0 }.toInt()
            val y = bBytes.getOrElse(i) { 0 }.toInt()
            result = result or (x xor y)
        }
        return result == 0
    }
}

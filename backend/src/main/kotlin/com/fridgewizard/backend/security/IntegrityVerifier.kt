package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import java.security.MessageDigest
import java.util.Base64

/**
 * İstemci bütünlük doğrulaması (ADR-0006 Karar 4).
 *
 * İstemci Play Integrity API'den aldığı belirteci sunar; doğrulanırsa BFF kendi
 * kısa ömürlü belirtecini üretir. Bu arayüz, doğrulamanın **nasıl** yapıldığını
 * rotalardan gizler: yerel geliştirme ve kontrat testleri izin veren uygulamayı,
 * üretim gerçek Play Integrity uygulamasını kullanır.
 */
fun interface IntegrityVerifier {
    /** Doğrularsa cihaz kimliğini döner; aksi halde [ApiException] fırlatır. */
    suspend fun verify(integrityToken: String): VerifiedDevice
}

/**
 * Doğrulanmış cihaz. [deviceId] opaktır ve kişisel veri taşımaz; yalnız kota
 * anahtarı olarak kullanılır.
 *
 * [requestNonce], Play Integrity kararındaki `requestDetails.nonce` değeridir;
 * yoksa `null` (denetim bulgusu K6). İstemci sunucu nonce'unun URL-güvenli
 * base64 karşılığını buraya yazar ve `TokenIssuer` bunu doğrular.
 */
data class VerifiedDevice(
    val deviceId: String,
    val requestNonce: String? = null,
)

/**
 * Yerel geliştirme ve kontrat testleri için doğrulayıcı.
 *
 * Bütünlüğü **doğrulamaz**; yalnız belirtecin boş olmadığına bakar ve ondan
 * kararlı bir cihaz kimliği türetir. Kimlik türetmesi kota davranışının gerçek
 * doğrulayıcıyla aynı şekilde test edilebilmesi içindir: aynı belirteç aynı
 * kotaya düşer.
 *
 * Üretimde kullanılması **bilinçli olarak engellenir** — `AUTH_MODE` üretim
 * profilinde `integrity-token` olmak zorundadır ve o modda gerçek doğrulayıcı
 * kurulur (bkz. `ServerConfig`).
 */
class PermissiveIntegrityVerifier : IntegrityVerifier {

    override suspend fun verify(integrityToken: String): VerifiedDevice {
        if (integrityToken.isBlank()) {
            throw ApiException(
                ApiErrorCode.INTEGRITY_VERIFICATION_FAILED,
                "Integrity token is required.",
            )
        }
        return VerifiedDevice(deviceId = stableDeviceId(integrityToken))
    }

    private fun stableDeviceId(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest).take(DEVICE_ID_LENGTH)
    }

    private companion object {
        /** Kota anahtarı olarak yeterli, log'da taşınabilir uzunluk. */
        const val DEVICE_ID_LENGTH = 22
    }
}

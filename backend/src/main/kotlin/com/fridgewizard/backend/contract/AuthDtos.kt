package com.fridgewizard.backend.contract

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.Serializable

/**
 * `POST /api/v1/auth/token` isteği (issue #1, ADR-0006 Karar 4).
 *
 * İstemci Play Integrity API'den aldığı belirteci sunar. Kişisel veri
 * taşınmaz; belirteç cihazın kendisini değil, isteğin gerçek uygulamadan
 * geldiğini kanıtlar.
 */
@Serializable
data class AuthTokenRequest(
    val integrityToken: String? = null,
    /**
     * Google ile giriş (issue #103). İsteğe bağlıdır: verilmezse belirteç
     * yalnız cihaza bağlanır ve bugünkü davranış aynen sürer.
     */
    val googleIdToken: String? = null,
    /** `POST /api/v1/auth/nonce`'tan alınan değer; [googleIdToken] varsa zorunludur. */
    val nonce: String? = null,
)

/**
 * `POST /api/v1/auth/nonce` yanıtı (issue #103, ADR-0021).
 *
 * Nonce, Google ID token'ının **bu isteğe** bağlanmasını sağlar: ele geçirilmiş
 * bir token'ın kalan ömrü boyunca tekrar tekrar sunulmasını engeller.
 */
@Serializable
data class AuthNonceResponse(val nonce: String, val expiresInSeconds: Long)

/**
 * Kısa ömürlü erişim belirteci yanıtı.
 *
 * [expiresInSeconds] istemcinin yenilemeyi zamanlaması içindir; süre dolduktan
 * sonra korumalı çağrılar `EXPIRED_AUTH_TOKEN` ile döner.
 */
@Serializable
data class AuthTokenResponse(
    val accessToken: String,
    val expiresInSeconds: Long,
    /**
     * `@EncodeDefault` şart: kotlinx.serialization varsayılan değerleri
     * atlar ve alan yanıttan tamamen düşerdi. Global `encodeDefaults`
     * açmak ise diğer DTO'ların tel biçimini değiştirip mock fikstürüyle
     * pariteyi bozardı.
     */
    @EncodeDefault val tokenType: String = "Bearer",
)

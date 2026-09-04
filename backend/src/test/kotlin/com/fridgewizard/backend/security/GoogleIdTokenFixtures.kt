package com.fridgewizard.backend.security

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64

/**
 * Google ID token testleri için fikstür.
 *
 * Google'a **gerçek çağrı yapılmaz**: burada üretilen RSA anahtar çifti hem
 * JWKS yanıtını hem token imzasını üretir, böylece doğrulama mantığının tamamı
 * (imza, talepler, anahtar rotasyonu) hesap gerektirmeden koşar.
 * `PlayIntegrityVerifierTest`'in izlediği yaklaşımın aynısıdır.
 */
object GoogleIdTokenFixtures {

    const val WEB_CLIENT_ID = "1001319714252-test.apps.googleusercontent.com"
    const val DEFAULT_KID = "test-kid-1"
    const val DEFAULT_SUBJECT = "112233445566778899000"

    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()

    fun generateKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    /**
     * Anahtarı Google'ın yayımladığı JWKS biçimine çevirir.
     *
     * `n`, **işaret baytı atılarak** yazılır — gerçek JWKS'te de öyledir. RSA
     * modülünün en anlamlı biti her zaman 1 olduğu için `BigInteger.toByteArray()`
     * başa bir `0x00` ekler; onu atmak, doğrulayıcının `BigInteger(1, ...)`
     * kullanmak zorunda olduğu durumu üretir. Yani bu fikstür, işaret
     * regresyonunu her testte sessizce kapıya bağlar.
     */
    fun jwksJson(
        publicKey: RSAPublicKey,
        kid: String = DEFAULT_KID,
        includeAlg: Boolean = true,
        extraKeysJson: String = "",
    ): String {
        val modulus = encoder.encodeToString(publicKey.modulus.toByteArray().dropSignByte())
        val exponent = encoder.encodeToString(publicKey.publicExponent.toByteArray().dropSignByte())
        val alg = if (includeAlg) ""","alg":"RS256"""" else ""
        return """{"keys":[{"kty":"RSA","use":"sig","kid":"$kid","n":"$modulus","e":"$exponent"$alg}$extraKeysJson]}"""
    }

    private fun ByteArray.dropSignByte(): ByteArray =
        if (size > 1 && this[0] == 0.toByte()) copyOfRange(1, size) else this

    /** Gerçek RS256 imzalı ID token üretir. */
    fun idToken(
        privateKey: RSAPrivateKey,
        kid: String = DEFAULT_KID,
        algorithm: String = "RS256",
        subject: String? = DEFAULT_SUBJECT,
        audience: String? = WEB_CLIENT_ID,
        issuer: String? = "https://accounts.google.com",
        nonce: String? = "test-nonce",
        issuedAt: Instant,
        expiresAt: Instant,
        signWith: RSAPrivateKey = privateKey,
    ): String {
        val header = encoder.encodeToString("""{"alg":"$algorithm","kid":"$kid","typ":"JWT"}""".toByteArray())
        val claims = buildString {
            append("{")
            val fields = buildList {
                issuer?.let { add(""""iss":"$it"""") }
                audience?.let { add(""""aud":"$it"""") }
                subject?.let { add(""""sub":"$it"""") }
                nonce?.let { add(""""nonce":"$it"""") }
                add(""""iat":${issuedAt.epochSecond}""")
                add(""""exp":${expiresAt.epochSecond}""")
                // Gerçek token'da bulunan ama doğrulayıcının **okumaması
                // gereken** alanlar; okunursa test kişisel veri sızdırdığımızı
                // gösterir.
                add(""""email":"kullanici@example.com"""")
                add(""""name":"Test Kullanıcı"""")
            }
            append(fields.joinToString(","))
            append("}")
        }
        val payload = encoder.encodeToString(claims.toByteArray(Charsets.UTF_8))
        val signingInput = "$header.$payload"
        val signature = Signature.getInstance("SHA256withRSA").apply {
            initSign(signWith)
            update(signingInput.toByteArray(Charsets.UTF_8))
        }.sign()
        return "$signingInput.${encoder.encodeToString(signature)}"
    }

    /** İmzasız (`alg: none`) token — beyaz listenin reddetmesi gereken biçim. */
    fun unsignedToken(issuedAt: Instant, expiresAt: Instant): String {
        val header = encoder.encodeToString("""{"alg":"none","kid":"$DEFAULT_KID","typ":"JWT"}""".toByteArray())
        val payload = encoder.encodeToString(
            (
                """{"iss":"https://accounts.google.com","aud":"$WEB_CLIENT_ID",""" +
                    """"sub":"$DEFAULT_SUBJECT","nonce":"test-nonce",""" +
                    """"iat":${issuedAt.epochSecond},"exp":${expiresAt.epochSecond}}"""
                ).toByteArray(Charsets.UTF_8),
        )
        return "$header.$payload."
    }
}

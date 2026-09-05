package com.fridgewizard.backend.security

import java.time.Duration

/**
 * Uzun pencereli kota — **yalnız hesap bağlı kimliğe** uygulanır
 * (issue #146, ADR-0022).
 *
 * ### Neden ayrı bir tip
 *
 * Kısa pencereli kota ([RateLimiter]) her çağırana uygulanır ve anahtarı 15
 * dakikada bir dönen cihaz kimliğidir. Bu, 1 dakikalık pencere için yeterlidir:
 * anahtar pencereden 15 kat uzun yaşar. Günlük/aylık bir pencere için ise
 * yeterli **değildir** — anahtar penceresinden kısa yaşarsa kota hiç dolmaz.
 *
 * Rotasyona dirençli tek kimlik Google'ın attest ettiği hesaptır
 * ([ClientIdentity.accountId], issue #103). Play Integrity bilinçli olarak
 * kalıcı bir cihaz tanımlayıcısı vermez (ADR-0008 Karar 5), istemcinin
 * ürettiği bir kurulum kimliği ise kötü niyetli istemcide her istekte
 * yenilenebilir.
 *
 * Bu yüzden kapı **tipin içindedir**: [retryAfterSecondsFor] bir
 * [ClientIdentity] alır ve hesap yoksa sayaca hiç dokunmadan `null` döner.
 * Çağıran tarafta unutulabilecek bir `if` bırakılmadı — anonim çağrıya uzun
 * pencereli kota uygulamak, kotanın çalıştığını sanmak olurdu.
 *
 * ### Anahtar neden kısa pencereli anahtardan ayrı
 *
 * Giriş yapmış kullanıcının kısa pencereli anahtarı zaten `account:<hmac>`
 * ([AccessTokenService.verify]). Aynı dize burada da kullanılsaydı iki katman
 * paylaşılan depoda **aynı** anahtara yazardı; iki farklı sınır ve iki farklı
 * pencere aynı sayacı taşıyamaz. [KEY_PREFIX] bu çakışmayı yapısal olarak
 * imkânsız kılar.
 */
class AccountQuota(
    private val limiter: RateLimiter,
    /** Pencere başına istek; yalnız belgeleme ve açılış logu için tutulur. */
    val limit: Int,
    val window: Duration,
) {
    init {
        require(limit >= 1) { "Hesap kotası en az 1 olmalı (gelen: $limit)." }
        require(!window.isZero && !window.isNegative) { "Hesap kotası penceresi pozitif olmalı." }
    }

    /**
     * Hesap kotası dolduysa kaç saniye sonra tekrar denenebileceğini döner.
     *
     * Giriş yapılmamışsa (`accountId == null`) **null** döner ve sayaca hiç
     * dokunulmaz: anonim çağıranın bugünkü kısa pencereli davranışı aynen
     * korunur.
     */
    suspend fun retryAfterSecondsFor(identity: ClientIdentity): Int? {
        val accountId = identity.accountId ?: return null
        return limiter.checkRetryAfterSeconds(keyFor(accountId))
    }

    /** Açılış logu ve `docs/backend-quota.md` için insan okunur özet. */
    fun describe(): String = "$limit istek / ${window.seconds} sn"

    companion object {
        /**
         * Uzun pencereli sayacın ad alanı. Kısa pencereli kimlik `account:` ile
         * başlar; bu önek onunla **çakışmamak** için farklıdır.
         */
        const val KEY_PREFIX = "account-window:"

        fun keyFor(accountId: String): String = "$KEY_PREFIX$accountId"
    }
}

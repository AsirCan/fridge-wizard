package com.fridgewizard.backend.security

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

/**
 * Kotanın paylaşılan sayaç üzerindeki uygulaması (issue #82).
 *
 * Bellek içi sayaç tek örnekte doğrudur; Cloud Run birden çok örnek
 * çalıştırdığında her örnek kendi sayacını tutar ve etkin kota örnek sayısıyla
 * **çarpılır**. Kota bir güvenlik önlemi değil maliyet kontrolü olduğu için
 * (ADR-0006 Karar 4) bu çarpma doğrudan faturaya yazılır. Sayaç bu sınıfla
 * ortak bir depoya taşınır (ADR-0018).
 *
 * ### Depoya ulaşılamazsa
 *
 * Ne fail-open (kota hiç uygulanmaz) ne fail-closed (istek reddedilir):
 * **kota örnek başına uygulanmaya devam eder** — yani bugünkü davranışa
 * düşülür. Gerekçe ADR-0018 Karar 2:
 *
 * - fail-open, sayaç deposunun arızasını sınırsız Gemini harcamasına çevirir;
 * - fail-closed, sayaç deposunun arızasını tam kesintiye çevirir — kota bir
 *   maliyet kontrolüdür, kullanılabilirliğin ön koşulu değil;
 * - degrade, en kötü durumda `kota × örnek sayısı` verir. Bu, düzeltmeye
 *   çalıştığımız hatanın kendisidir ama **süreli** ve **görünür** hâlidir.
 *
 * Görünürlük iki yerden gelir: `/health` alanı `quotaMode` ve log'daki
 * yüksek sesli hata satırı.
 *
 * ### Yedek sayaç neden sıcak tutuluyor
 *
 * Depo çalışırken de her **kabul edilen** istek yerel sayaca işlenir. Aksi
 * halde arıza anında yedek sayaç sıfırdan başlar ve her çağırana bir pencere
 * dolusu bedava istek hediye ederdi. Yerel sayaç paylaşılan sayacın alt
 * kümesini gördüğü için yerel kararı burada **kullanılmaz**, yalnız beslenir.
 */
class SharedCounterRateLimiter(
    private val store: QuotaStore,
    private val maxRequests: Int,
    private val window: Duration,
    private val keyBuilder: QuotaKeyBuilder,
    /** Depo erişilemezken devreye giren örnek içi sayaç. */
    private val fallback: RateLimiter,
    private val clock: () -> Instant = Instant::now,
    /**
     * Arıza sonrası depoya yeniden dokunmadan önce beklenen süre. Her istekte
     * yeniden denemek, ölü bir depoda her isteğe bağlantı zaman aşımı kadar
     * gecikme eklerdi.
     */
    private val retryAfterFailure: Duration = DEFAULT_RETRY_AFTER_FAILURE,
    private val logger: Logger = LoggerFactory.getLogger(SharedCounterRateLimiter::class.java),
) : RateLimiter {

    /** Degrade modun bitiş anı; null ise paylaşılan sayaç kullanılıyor. */
    private val degradedUntil = AtomicReference<Instant?>(null)

    init {
        require(maxRequests >= 1) { "Kota en az 1 olmalı." }
        require(!window.isZero && !window.isNegative) { "Kota penceresi pozitif olmalı." }
    }

    override fun mode(): QuotaMode =
        if (degradedUntil.get() != null) QuotaMode.SHARED_DEGRADED else QuotaMode.SHARED

    override suspend fun checkRetryAfterSeconds(clientId: String): Int? {
        val now = clock()
        if (isDegraded(now)) return fallback.checkRetryAfterSeconds(clientId)

        return try {
            val decision = store.tryAcquire(keyBuilder.keyFor(clientId), maxRequests, window, now)
            recoverIfDegraded()
            when (decision) {
                QuotaDecision.Allowed -> {
                    // Yalnız besleme: yerel karar bilinçli olarak yok sayılıyor.
                    fallback.checkRetryAfterSeconds(clientId)
                    null
                }

                is QuotaDecision.Rejected -> ceilToSeconds(decision.retryAfterMillis)
            }
        } catch (cause: QuotaStoreUnavailableException) {
            degrade(now, cause)
            fallback.checkRetryAfterSeconds(clientId)
        }
    }

    private fun isDegraded(now: Instant): Boolean {
        val until = degradedUntil.get() ?: return false
        if (now.isBefore(until)) return true
        // Süre doldu: bir sonraki istek depoyu yeniden dener. İşareti burada
        // silmiyoruz — deneme başarılı olursa `recoverIfDegraded()` siler,
        // başarısız olursa `degrade()` yeniden kurar.
        return false
    }

    private fun degrade(now: Instant, cause: QuotaStoreUnavailableException) {
        val previous = degradedUntil.getAndSet(now.plus(retryAfterFailure))
        if (previous == null) {
            logger.error(
                "Paylaşılan kota sayacına ulaşılamıyor; kota geçici olarak ÖRNEK BAŞINA " +
                    "uygulanıyor (etkin kota örnek sayısıyla çarpılabilir, issue #82). " +
                    "Neden: {}",
                cause.message,
                cause,
            )
        }
    }

    private fun recoverIfDegraded() {
        if (degradedUntil.getAndSet(null) != null) {
            logger.warn("Paylaşılan kota sayacı yeniden erişilebilir; kota tekrar örnekler arasında ortak.")
        }
    }

    private fun ceilToSeconds(millis: Long): Int =
        ((millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).coerceAtLeast(1L).toInt()

    companion object {
        val DEFAULT_RETRY_AFTER_FAILURE: Duration = Duration.ofSeconds(5)
        private const val MILLIS_PER_SECOND = 1_000L
    }
}

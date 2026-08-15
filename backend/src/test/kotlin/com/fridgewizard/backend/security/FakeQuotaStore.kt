package com.fridgewizard.backend.security

import java.time.Duration
import java.time.Instant

/**
 * Paylaşılan sayacın test ikizi: **tek** bir kayan pencere tablosu, birden çok
 * [SharedCounterRateLimiter] örneği tarafından paylaşılır.
 *
 * Redis'in yerine geçmez — script'in gerçek davranışını
 * `RedisQuotaStoreIntegrationTest` gerçek sunucuya karşı doğrular. Buradaki iş
 * şu: limiter'ın **depoyu doğru kullandığını** (ne zaman çağırdığı, kararı
 * nasıl yorumladığı, arızada ne yaptığı) gerçek bir sunucu olmadan ölçmek.
 */
class FakeQuotaStore : QuotaStore {

    private val lock = Any()
    private val hits = mutableMapOf<String, MutableList<Instant>>()

    /** Ayarlanırsa her çağrıda fırlatılır; arıza senaryoları için. */
    @Volatile
    var failWith: (() -> Throwable)? = null

    /** Depoya kaç kez gerçekten dokunulduğu; degrade modun ölçüsü. */
    @Volatile
    var callCount: Int = 0
        private set

    /** Depoya yazılan anahtarlar; ham çağıran kimliğinin sızmadığını denetler. */
    val observedKeys: Set<String> get() = synchronized(lock) { hits.keys.toSet() }

    override suspend fun tryAcquire(
        key: String,
        limit: Int,
        window: Duration,
        now: Instant,
    ): QuotaDecision {
        synchronized(lock) { callCount++ }
        failWith?.let { throw it() }

        return synchronized(lock) {
            val timestamps = hits.getOrPut(key) { mutableListOf() }
            val cutoff = now.minus(window)
            timestamps.removeAll { it < cutoff }
            if (timestamps.size >= limit) {
                val retryAfter = Duration.between(now, timestamps.first().plus(window)).toMillis()
                QuotaDecision.Rejected(retryAfter.coerceAtLeast(1))
            } else {
                timestamps.add(now)
                QuotaDecision.Allowed
            }
        }
    }
}

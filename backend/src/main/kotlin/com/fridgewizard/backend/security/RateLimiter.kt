package com.fridgewizard.backend.security

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Çağıran başına kayan pencere kotası (issue #1).
 *
 * ADR-0006 Karar 4'ün gerekçesi: bütünlük doğrulaması maliyeti sınırlar ama
 * sıfırlamaz — asıl savunma budur. Gemini çağrısı para harcadığı için kota
 * güvenlik değil **maliyet** kontrolüdür.
 *
 * **Sınır:** bellek içi ve tek örneğe özgüdür. Birden çok örnek çalıştırıldığında
 * (yatay ölçekleme) paylaşılan bir sayaca (Redis vb.) taşınmalıdır; bu karar
 * hosting kararıyla birlikte alınacaktır (ADR-0006 Karar 5, C adımı).
 */
class RateLimiter(
    private val maxRequests: Int,
    private val window: Duration,
    private val clock: () -> Instant = Instant::now,
) {
    private val hits = ConcurrentHashMap<String, ArrayDeque<Instant>>()

    /** Kota aşıldıysa kaç saniye sonra tekrar denenebileceğini döner; aksi halde null. */
    fun checkRetryAfterSeconds(clientId: String): Int? {
        val now = clock()
        val cutoff = now.minus(window)
        val timestamps = hits.computeIfAbsent(clientId) { ArrayDeque() }
        synchronized(timestamps) {
            while (timestamps.isNotEmpty() && timestamps.first() < cutoff) {
                timestamps.removeFirst()
            }
            if (timestamps.size >= maxRequests) {
                val oldest = timestamps.first()
                val retryAfter = Duration.between(now, oldest.plus(window)).seconds
                return retryAfter.coerceAtLeast(1).toInt()
            }
            timestamps.addLast(now)
            return null
        }
    }
}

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
    private val maxTrackedClients: Int = DEFAULT_MAX_TRACKED_CLIENTS,
    private val clock: () -> Instant = Instant::now,
) {
    constructor(
        maxRequests: Int,
        window: Duration,
        clock: () -> Instant,
    ) : this(maxRequests, window, DEFAULT_MAX_TRACKED_CLIENTS, clock)

    private val hits = ConcurrentHashMap<String, ArrayDeque<Instant>>()

    /** Kota aşıldıysa kaç saniye sonra tekrar denenebileceğini döner; aksi halde null. */
    fun checkRetryAfterSeconds(clientId: String): Int? {
        val now = clock()
        val cutoff = now.minus(window)
        // Çağıran kimliği (ör. istemci adresi) saldırgan kontrolündedir; sayaç
        // tablosu sınırsız büyürse kotanın kendisi bellek tükenme yüzeyine
        // dönüşür. Süresi geçen kayıtlar temizlenir, tablo yine dolarsa yeni
        // kimlik en dar kotayla (tek pencerede tek istek) karşılanır.
        if (hits.size >= maxTrackedClients && !hits.containsKey(clientId)) {
            evictExpired(cutoff)
            if (hits.size >= maxTrackedClients) {
                return window.seconds.coerceAtLeast(1).toInt()
            }
        }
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

    /** Penceresi tamamen geçmiş çağıranları tablodan düşürür. */
    private fun evictExpired(cutoff: Instant) {
        hits.entries.removeIf { (_, timestamps) ->
            synchronized(timestamps) {
                while (timestamps.isNotEmpty() && timestamps.first() < cutoff) {
                    timestamps.removeFirst()
                }
                timestamps.isEmpty()
            }
        }
    }

    companion object {
        /** Aynı anda izlenen çağıran sayısı üst sınırı (bellek koruması). */
        const val DEFAULT_MAX_TRACKED_CLIENTS = 10_000
    }
}

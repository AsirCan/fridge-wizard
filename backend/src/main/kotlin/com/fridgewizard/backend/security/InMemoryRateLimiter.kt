package com.fridgewizard.backend.security

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Kotanın süreç belleğindeki uygulaması (issue #1).
 *
 * **Sınır — bilinçli ve belgeli:** sayaç tek örneğe özgüdür. Birden çok örnek
 * çalıştığında her örnek kendi sayacını tutar, yani etkin kota örnek sayısıyla
 * çarpılır. Üretimde bu yüzden [SharedCounterRateLimiter] kullanılır; bu sınıf
 * üç yerde kalır:
 *
 * 1. yerel geliştirme ve kontrat testleri (paylaşılan depo istemez),
 * 2. `AUTH_MODE=shared-key` fikstürü,
 * 3. paylaşılan depoya ulaşılamadığında **degrade yedeği** — o an kota bugünkü
 *    davranışa düşer, yani "hiç yok" değil "örnek başına" (ADR-0018 Karar 2).
 */
class InMemoryRateLimiter(
    private val maxRequests: Int,
    private val window: Duration,
    private val maxTrackedClients: Int = DEFAULT_MAX_TRACKED_CLIENTS,
    private val clock: () -> Instant = Instant::now,
) : RateLimiter {
    constructor(
        maxRequests: Int,
        window: Duration,
        clock: () -> Instant,
    ) : this(maxRequests, window, DEFAULT_MAX_TRACKED_CLIENTS, clock)

    private val hits = ConcurrentHashMap<String, ArrayDeque<Instant>>()

    override fun mode(): QuotaMode = QuotaMode.IN_MEMORY

    override suspend fun checkRetryAfterSeconds(clientId: String): Int? {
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

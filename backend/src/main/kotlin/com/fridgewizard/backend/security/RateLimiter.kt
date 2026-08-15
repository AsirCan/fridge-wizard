package com.fridgewizard.backend.security

/**
 * Çağıran başına kayan pencere kotası (issue #1, issue #82).
 *
 * ADR-0006 Karar 4'ün gerekçesi: bütünlük doğrulaması maliyeti sınırlar ama
 * sıfırlamaz — asıl savunma budur. Gemini çağrısı para harcadığı için kota
 * güvenlik değil **maliyet** kontrolüdür.
 *
 * Arayüz olmasının nedeni tek bir soru: sayacın nerede tutulduğu. Bellek içi
 * sayaç tek örnekte doğrudur, yatay ölçeklemede etkin kotayı örnek sayısıyla
 * çarpar (ADR-0018). Uygulamalar:
 *
 * | Uygulama | Sayaç nerede | Nerede kullanılır |
 * |---|---|---|
 * | [InMemoryRateLimiter] | süreç belleği | yerel geliştirme, testler, degrade yedeği |
 * | [SharedCounterRateLimiter] | paylaşılan depo (Redis) | üretim, birden çok örnek |
 *
 * Çağrı **askıya alınabilir**: paylaşılan sayaç bir ağ turudur ve isteği
 * bloklayan bir I/O'nun `suspend` olmaması, Netty'nin olay döngüsünü kilitler.
 */
interface RateLimiter {

    /** Kota aşıldıysa kaç saniye sonra tekrar denenebileceğini döner; aksi halde null. */
    suspend fun checkRetryAfterSeconds(clientId: String): Int?

    /**
     * Kotanın o an hangi biçimde uygulandığı. `/health` üzerinden yayımlanır:
     * degrade moda düşmüş bir servis, dışarıdan bakınca sağlıklı görünür ve
     * fatura büyüyene kadar fark edilmezdi (ADR-0018 Karar 3).
     */
    fun mode(): QuotaMode
}

/** Kotanın uygulanma biçimi; `/health` alanı `quotaMode` olarak yayımlanır. */
enum class QuotaMode {
    /** Sayaç süreç belleğinde; tek örnek için doğru, yatay ölçeklemede değil. */
    IN_MEMORY,

    /** Sayaç paylaşılan depoda; etkin kota örnek sayısından bağımsız. */
    SHARED,

    /**
     * Paylaşılan depoya ulaşılamıyor; kota geçici olarak örnek başına
     * uygulanıyor. Servis ayakta ama kota garantisi zayıfladı.
     */
    SHARED_DEGRADED,
    ;

    /** Tel üzerindeki değer; ekrandan okunabilsin diye tire ayraçlı. */
    val wireValue: String get() = name.lowercase().replace('_', '-')
}

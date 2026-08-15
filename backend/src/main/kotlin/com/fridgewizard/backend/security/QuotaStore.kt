package com.fridgewizard.backend.security

import java.time.Duration
import java.time.Instant

/**
 * Paylaşılan kota sayacı (issue #82).
 *
 * Arayüzün tek işi **koşullu** vuruştur: pencere doluysa vuruş eklenmez. Bu
 * ayrıntı önemlidir — dolu pencereye de vuruş eklemek, ısrarla deneyen bir
 * çağıranın penceresini sürekli tazeler ve kota süresiz cezaya dönüşür.
 * Bellek içi uygulama ([InMemoryRateLimiter]) da böyle davranır; iki uygulama
 * arasındaki davranış farkı, kotanın nerede tutulduğuna göre değişmemeli.
 */
interface QuotaStore {

    /**
     * [key] için kayan pencereye bir vuruş eklemeyi dener.
     *
     * İşlem **atomik** olmalıdır: oku-karar ver-yaz üç ayrı tur olursa iki
     * örnek aynı anda son slotu alır ve kota sessizce aşılır.
     *
     * @throws QuotaStoreUnavailableException depoya ulaşılamadı
     */
    suspend fun tryAcquire(key: String, limit: Int, window: Duration, now: Instant): QuotaDecision

    /** Kaynakları serbest bırakır. */
    fun close() {}
}

/** [QuotaStore.tryAcquire] sonucu. */
sealed interface QuotaDecision {

    /** Vuruş kaydedildi; istek geçebilir. */
    data object Allowed : QuotaDecision

    /** Pencere dolu; vuruş kaydedilmedi. */
    data class Rejected(val retryAfterMillis: Long) : QuotaDecision
}

/**
 * Sayaç deposuna ulaşılamadı.
 *
 * Çağıran bunu **istek hatasına çevirmez**: davranış kararı ADR-0018 Karar 2 —
 * kota geçici olarak örnek başına uygulanır.
 */
class QuotaStoreUnavailableException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

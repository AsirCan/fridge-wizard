package com.fridgewizard.backend.security

import com.fridgewizard.backend.redis.RedisClient
import com.fridgewizard.backend.redis.RedisCommandException
import com.fridgewizard.backend.redis.RedisUnavailableException
import com.fridgewizard.backend.redis.asLongList
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

/**
 * Kayan pencerenin Redis üzerindeki dağıtık uygulaması (issue #82).
 *
 * Veri yapısı çağıran başına bir **sıralı küme** (ZSET): üye benzersiz bir
 * vuruş kimliği, skor vuruşun milisaniye zaman damgası. Pencere, skoru eskiyen
 * üyeleri düşürerek kayar.
 *
 * **Neden Lua:** "eskiyi temizle → say → doluysa reddet, değilse ekle" dizisi
 * tek bir atomik adım olmalıdır. Ayrı komutlar olarak gönderilirse iki örnek
 * aynı anda "dolu değil" görür ve kota sessizce aşılır — düzeltmeye çalıştığımız
 * hatanın aynısı, bu kez daha ince bir biçimde. `MULTI/EXEC` de yetmez: işlem
 * içinde okunan değere göre dallanılamaz.
 *
 * **Neden dolu pencereye vuruş eklenmez:** eklenseydi, ısrarla deneyen bir
 * çağıranın penceresi her denemede tazelenir ve kota süresiz bloka dönüşürdü.
 * Bellek içi uygulama da eklemez; iki uygulamanın davranışı aynı kalmalı.
 *
 * **Bellek:** anahtarlar her vuruşta `PEXPIRE` ile pencere kadar yaşar, yani
 * sessizleşen çağıranlar kendiliğinden düşer. Kimlik döndüren bir saldırı
 * karşısında son savunma Redis'in `maxmemory-policy` ayarıdır
 * (`docs/backend-quota.md`).
 */
class RedisQuotaStore(
    private val client: RedisClient,
    /** Vuruş üyelerini benzersizleştiren örnek kimliği. */
    private val instanceId: String = defaultInstanceId(),
) : QuotaStore {

    private val counter = AtomicLong()

    override suspend fun tryAcquire(
        key: String,
        limit: Int,
        window: Duration,
        now: Instant,
    ): QuotaDecision {
        require(limit >= 1) { "Kota en az 1 olmalı (gelen: $limit)." }
        val windowMillis = window.toMillis()
        require(windowMillis >= 1) { "Kota penceresi en az 1 ms olmalı." }

        val reply = evaluate(
            key = key,
            nowMillis = now.toEpochMilli(),
            windowMillis = windowMillis,
            limit = limit,
            member = "$instanceId-${counter.incrementAndGet()}",
        )

        val allowed = reply.getOrNull(0)
            ?: throw QuotaStoreUnavailableException("Kota script'i beklenen yanıtı vermedi: $reply")
        if (allowed == 1L) return QuotaDecision.Allowed

        val waitMillis = reply.getOrNull(1) ?: windowMillis
        return QuotaDecision.Rejected(waitMillis.coerceIn(1L, windowMillis))
    }

    override fun close() = client.close()

    /**
     * Script'i çalıştırır. Önce `EVALSHA`: script metnini her istekte tel
     * üzerinden göndermek, kota kontrolünün kendisinden büyük bir yük olurdu.
     * Sunucu yeniden başladıysa (`NOSCRIPT`) tam metinle bir kez gönderilir ve
     * yeniden önbelleğe girer.
     */
    private suspend fun evaluate(
        key: String,
        nowMillis: Long,
        windowMillis: Long,
        limit: Int,
        member: String,
    ): List<Long> {
        val args = arrayOf(
            "1",
            key,
            nowMillis.toString(),
            windowMillis.toString(),
            limit.toString(),
            member,
        )
        return try {
            try {
                client.command("EVALSHA", SCRIPT_SHA1, *args).asLongList()
            } catch (cause: RedisCommandException) {
                if (!cause.isNoScript) throw cause
                client.command("EVAL", SLIDING_WINDOW_SCRIPT, *args).asLongList()
            }
        } catch (cause: RedisUnavailableException) {
            throw QuotaStoreUnavailableException("Kota sayacına ulaşılamadı: ${cause.message}", cause)
        } catch (cause: RedisCommandException) {
            // Script hatası bir kusurdur, geçici bir arıza değil. Yine de istek
            // düşürülmez: çağıran degrade moda geçer ve neden log'a yüksek
            // sesle yazılır (ADR-0018 Karar 2).
            throw QuotaStoreUnavailableException("Kota script'i reddedildi: ${cause.message}", cause)
        }
    }

    companion object {
        /**
         * ARGV: [1] şimdi (ms), [2] pencere (ms), [3] sınır, [4] vuruş üyesi.
         * Dönüş: `{izinVerildi, beklemeMs}`.
         *
         * Zaman damgaları `%.0f` ile biçimlenir: Lua 5.1 sayıları çift
         * duyarlıklı kayan noktadır ve `tostring(1755252345678)` üstel biçime
         * düşerek hassasiyet kaybeder. Skorlar ise doğrudan ARGV dizesi olarak
         * verilir — hiç dönüşüme girmezler.
         */
        val SLIDING_WINDOW_SCRIPT = """
            local now = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', string.format('(%.0f', now - window))
            local used = redis.call('ZCARD', KEYS[1])
            if used >= limit then
              local oldest = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
              local wait = window
              if oldest[2] then
                wait = tonumber(oldest[2]) + window - now
              end
              if wait < 1 then wait = 1 end
              redis.call('PEXPIRE', KEYS[1], ARGV[2])
              return {0, math.ceil(wait)}
            end
            redis.call('ZADD', KEYS[1], ARGV[1], ARGV[4])
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            return {1, 0}
        """.trimIndent()

        val SCRIPT_SHA1: String = sha1Hex(SLIDING_WINDOW_SCRIPT)

        private fun sha1Hex(value: String): String =
            MessageDigest.getInstance("SHA-1")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        private fun defaultInstanceId(): String =
            java.util.UUID.randomUUID().toString().take(8)
    }
}

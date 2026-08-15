package com.fridgewizard.backend.redis

/**
 * Redis komut yüzeyi (issue #82).
 *
 * Bilinçli olarak dar: kota için gereken tek şey bir komut göndermek ve yanıtı
 * okumak. Tam bir Redis istemcisi (Lettuce, Jedis) bu iş için bir bağımlılık
 * ağacı, bir bağlantı yönetimi modeli ve bir yapılandırma yüzeyi getirirdi;
 * kullanılan komut sayısı üç.
 *
 * Arayüz ayrıca testin gerçek bir sunucu olmadan komut dizisini
 * doğrulayabilmesini sağlar — ama **gerçek Redis'e karşı koşan bir test de
 * vardır** (`RedisQuotaStoreIntegrationTest`): sahte istemciye karşı yeşil olan
 * bir tel biçimi, gerçek sunucuda yanlış olabilir.
 */
interface RedisClient {

    /**
     * Komutu gönderir ve yanıtı döner.
     *
     * @throws RedisUnavailableException bağlantı kurulamadı, koptu ya da zaman aşımına uğradı
     * @throws RedisCommandException sunucu `-ERR ...` yanıtı verdi
     */
    suspend fun command(vararg args: String): RedisReply

    /** Havuzdaki bağlantıları kapatır. */
    fun close()
}

/** RESP yanıt tipleri; kota için gereken alt küme. */
sealed interface RedisReply {

    /** Basit dize (`+OK`) veya bulk dize (`$3\r\nfoo`). Yokluk (`$-1`) için [value] null. */
    data class Text(val value: String?) : RedisReply

    /** Tamsayı (`:42`). */
    data class Number(val value: Long) : RedisReply

    /** Dizi (`*2`). */
    data class Items(val values: List<RedisReply>) : RedisReply
}

/** Yanıtı tamsayı listesine indirger; Lua script'i `{izin, bekleme}` döndürür. */
fun RedisReply.asLongList(): List<Long> = when (this) {
    is RedisReply.Items -> values.map { item ->
        when (item) {
            is RedisReply.Number -> item.value
            is RedisReply.Text -> item.value?.toLongOrNull()
                ?: throw RedisCommandException("Tamsayı beklenirken '${item.value}' geldi.")
            is RedisReply.Items -> throw RedisCommandException("Tamsayı beklenirken iç içe dizi geldi.")
        }
    }

    else -> throw RedisCommandException("Dizi yanıtı bekleniyordu, gelen: $this")
}

/**
 * Sunucuya ulaşılamadı: bağlantı, zaman aşımı ya da kopma.
 *
 * Kota açısından bu **geçici** bir durumdur; çağıran degrade moda düşer
 * (ADR-0018 Karar 2), isteği düşürmez.
 */
class RedisUnavailableException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/** Sunucu komutu reddetti (`-ERR`, `-NOSCRIPT`, `-WRONGTYPE` ...). */
class RedisCommandException(message: String) : RuntimeException(message) {

    /** Script önbellekte yok; çağıran `EVAL` ile tam metni göndermeli. */
    val isNoScript: Boolean get() = message.orEmpty().startsWith("NOSCRIPT")
}

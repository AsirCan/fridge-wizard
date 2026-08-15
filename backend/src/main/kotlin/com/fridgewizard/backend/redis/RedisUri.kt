package com.fridgewizard.backend.redis

import java.net.URI

/**
 * `REDIS_URL` ayrıştırması (issue #82).
 *
 * Sağlayıcılar (Memorystore, Upstash, Redis Cloud, yerel `redis-server`)
 * bağlantı bilgisini bu tek biçimde verir. Ortam değişkeni **tek bir dize**
 * olduğu için Cloud Run'da tek bir secret'a karşılık gelir; parolayı ayrı bir
 * değişkene bölmek sır sayısını ikiye çıkarırdı.
 *
 * ```
 * redis://host:6379            → TLS yok (yerel geliştirme)
 * rediss://:parola@host:6379   → TLS + parola (üretim)
 * rediss://kullanici:parola@host:6379/1
 * ```
 */
data class RedisUri(
    val host: String,
    val port: Int,
    val useTls: Boolean,
    val username: String?,
    val password: String?,
    val database: Int,
) {
    /**
     * Loglanabilir biçim: **parola asla görünmez.** Bağlantı sorunlarını
     * ayıklarken host/port loglamak gerekir; parolayı loglamak sırrı log
     * toplayıcısına taşır.
     */
    fun describe(): String = buildString {
        append(if (useTls) "rediss://" else "redis://")
        if (username != null || password != null) append("***@")
        append(host).append(':').append(port)
        if (database != 0) append('/').append(database)
    }

    override fun toString(): String = describe()

    companion object {
        const val DEFAULT_PORT = 6379

        /**
         * @throws IllegalArgumentException biçim tanınmıyorsa — servis yanlış
         *   yapılandırmayla ayağa kalkmaz (bkz. `ServerConfig`).
         */
        fun parse(raw: String): RedisUri {
            val uri = try {
                URI(raw.trim())
            } catch (cause: IllegalArgumentException) {
                throw IllegalArgumentException("REDIS_URL ayrıştırılamadı: ${cause.message}")
            }
            val useTls = when (uri.scheme?.lowercase()) {
                "redis" -> false
                "rediss" -> true
                else -> throw IllegalArgumentException(
                    "REDIS_URL şeması 'redis://' veya 'rediss://' olmalı (gelen: '${uri.scheme}').",
                )
            }
            val host = uri.host
                ?: throw IllegalArgumentException("REDIS_URL host içermiyor.")

            val userInfo = uri.userInfo?.split(':', limit = 2)
            val username = userInfo?.getOrNull(0)?.takeIf { it.isNotBlank() }
            val password = userInfo?.getOrNull(1)?.takeIf { it.isNotBlank() }

            val database = uri.path?.removePrefix("/")?.takeIf { it.isNotBlank() }?.let {
                it.toIntOrNull() ?: throw IllegalArgumentException("REDIS_URL veritabanı numarası sayı değil: '$it'.")
            } ?: 0

            return RedisUri(
                host = host,
                port = if (uri.port > 0) uri.port else DEFAULT_PORT,
                useTls = useTls,
                username = username,
                password = password,
                database = database,
            )
        }
    }
}

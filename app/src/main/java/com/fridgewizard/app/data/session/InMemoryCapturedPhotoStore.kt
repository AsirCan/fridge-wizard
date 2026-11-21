package com.fridgewizard.app.data.session

import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.domain.repository.CapturedPhotoStore
import java.util.UUID

/**
 * Süreç ömürlü, yalnızca bellek içi kamera fotoğrafı tutucusu (issue #234).
 *
 * Her fotoğraf benzersiz bir jetonla saklanır; [consume] ve [discard] yalnız
 * kendi jetonuna ait girişi etkiler. Kaçırılan el sıkışmalarda çok MB'lık
 * tamponların süreç boyunca bellekte kalmaması için yaşam süresi ([ttlMillis])
 * ve üst sınır ([maxEntries]) uygulanır.
 */
class InMemoryCapturedPhotoStore(
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val tokenGenerator: () -> String = { UUID.randomUUID().toString() },
) : CapturedPhotoStore {

    private data class Entry(
        val photo: CapturedPhoto,
        val createdAtMillis: Long,
    )

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()

    override fun put(photo: CapturedPhoto): String = synchronized(lock) {
        val now = nowMillis()
        evictExpiredLocked(now)
        val token = tokenGenerator()
        entries.put(token, Entry(photo = photo, createdAtMillis = now))?.photo?.wipe()
        while (entries.size > maxEntries) {
            val eldestKey = entries.entries.first().key
            entries.remove(eldestKey)?.photo?.wipe()
        }
        token
    }

    override fun consume(token: String): CapturedPhoto? = synchronized(lock) {
        if (token.isEmpty()) return null
        evictExpiredLocked(nowMillis())
        entries.remove(token)?.photo
    }

    override fun discard(token: String) = synchronized(lock) {
        if (token.isEmpty()) return
        entries.remove(token)?.photo?.wipe()
        evictExpiredLocked(nowMillis())
    }

    private fun evictExpiredLocked(now: Long) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            if (now - entry.createdAtMillis >= ttlMillis) {
                iterator.remove()
                entry.photo.wipe()
            }
        }
    }

    companion object {
        /** El sıkışması kaçırılan bir fotoğrafın bellekte kalabileceği azami süre: 5 dakika. */
        const val DEFAULT_TTL_MILLIS = 5L * 60L * 1000L

        /** Aynı anda tutucuda bekleyebilecek azami fotoğraf sayısı. */
        const val DEFAULT_MAX_ENTRIES = 2
    }
}

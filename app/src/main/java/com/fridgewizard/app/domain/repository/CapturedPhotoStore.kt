package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.CapturedPhoto

/**
 * Kamera çekimi ile tanıma ekranı arasındaki bellek içi fotoğraf tutucusu (issue #234).
 *
 * Fotoğraf diske, `SavedStateHandle`'a veya gezinme argümanına **hiç yazılmaz**;
 * yalnızca analiz başlayana kadar süreç belleğinde tutulur. Her çekim benzersiz
 * bir jetonla saklanır; [consume] ve [discard] yalnız kendi jetonuna ait
 * fotoğrafı etkiler.
 */
interface CapturedPhotoStore {
    /**
     * Yeni çekilen fotoğrafı bellekte beklemeye alır ve yalnızca bu çekime ait
     * benzersiz bir jeton döndürür.
     */
    fun put(photo: CapturedPhoto): String

    /** Yalnızca [token] ile eşleşen fotoğrafı döndürür ve dahili referansı anında bırakır. */
    fun consume(token: String): CapturedPhoto?

    /** Yalnızca [token] ile eşleşen tüketilmemiş fotoğrafı sıfırlayıp bırakır. */
    fun discard(token: String)

    /** Test veya varsayılan kurucu için hiçbir şey tutmayan boş tutucu. */
    companion object {
        val Empty: CapturedPhotoStore = object : CapturedPhotoStore {
            override fun put(photo: CapturedPhoto): String {
                photo.wipe()
                return ""
            }

            override fun consume(token: String): CapturedPhoto? = null

            override fun discard(token: String) = Unit
        }
    }
}

package com.fridgewizard.app.data.session

import com.fridgewizard.app.domain.model.CapturedPhoto
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InMemoryCapturedPhotoStore] için jeton sahipliği, süre sonu (TTL) ve
 * kapasite sınırı doğrulaması (issue #234).
 */
class InMemoryCapturedPhotoStoreTest {

    @Test
    fun `consume ve discard yalniz kendi jetonuna ait fotografi etkiler`() {
        val store = InMemoryCapturedPhotoStore()
        val firstBytes = byteArrayOf(1, 2, 3)
        val secondBytes = byteArrayOf(4, 5, 6)

        val firstToken = store.put(CapturedPhoto(firstBytes))
        val secondToken = store.put(CapturedPhoto(secondBytes))

        // Yanlış jetonla yapılan discard diğer fotoğraflara dokunmamalı.
        store.discard("olmayan-jeton")
        assertTrue(firstBytes.contentEquals(byteArrayOf(1, 2, 3)))
        assertTrue(secondBytes.contentEquals(byteArrayOf(4, 5, 6)))

        // Birinci jetonun discard'ı yalnız birinciyi sıfırlamalı.
        store.discard(firstToken)
        assertNull(store.consume(firstToken))
        assertTrue("silinen ilk fotoğraf sıfırlanmalı", firstBytes.all { it == 0.toByte() })

        val consumedSecond = store.consume(secondToken)
        assertNotNull("ikinci fotoğraf korunmalı", consumedSecond)
        assertTrue(consumedSecond!!.jpegBytes.contentEquals(byteArrayOf(4, 5, 6)))
        assertNull("ikinci kez tüketilememeli", store.consume(secondToken))
    }

    @Test
    fun `suresi dolan fotograflar otomatik sifirlanir ve tuketilemez`() {
        var now = 1_000L
        val store = InMemoryCapturedPhotoStore(
            nowMillis = { now },
            ttlMillis = 60_000L,
        )
        val staleBytes = byteArrayOf(7, 8, 9)
        val token = store.put(CapturedPhoto(staleBytes))

        now += 60_000L

        assertNull("TTL dolunca fotoğraf tüketilememeli", store.consume(token))
        assertTrue("TTL dolunca bayt tamponu sıfırlanmalı", staleBytes.all { it == 0.toByte() })
    }

    @Test
    fun `kapasite asildiginda en eski fotograf sifirlanarak dusurulur`() {
        val store = InMemoryCapturedPhotoStore(maxEntries = 2)
        val firstBytes = byteArrayOf(1, 1)
        val secondBytes = byteArrayOf(2, 2)
        val thirdBytes = byteArrayOf(3, 3)

        val firstToken = store.put(CapturedPhoto(firstBytes))
        val secondToken = store.put(CapturedPhoto(secondBytes))
        val thirdToken = store.put(CapturedPhoto(thirdBytes))

        assertNull("kapasite aşımında en eski düşmeli", store.consume(firstToken))
        assertTrue("düşürülen en eski fotoğraf sıfırlanmalı", firstBytes.all { it == 0.toByte() })
        assertNotNull(store.consume(secondToken))
        assertNotNull(store.consume(thirdToken))
    }
}

package com.fridgewizard.app.data.image

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * [AndroidImageEncoder.encodeDecodedBitmap] içinde sıkıştırma veya döndürme
 * hatasında (OOM dahil) bitmap'lerin `finally` ile `recycle()` edildiğini
 * doğrular (issue #234).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AndroidImageEncoderRecycleTest {

    private val encoder: AndroidImageEncoder
        get() = AndroidImageEncoder(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun `compress OOM firlattiginda kaynak ve dondurulmus bitmap recycle edilir`() {
        val source = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        var rotatedSeen: Bitmap? = null

        try {
            encoder.encodeDecodedBitmap(
                bitmap = source,
                resolveDegrees = { 90f },
                compressor = { rotated ->
                    rotatedSeen = rotated
                    throw OutOfMemoryError("simulated OOM")
                },
            )
            fail("OutOfMemoryError yukarı iletilmeli")
        } catch (_: OutOfMemoryError) {
            // Beklenen durum.
        }

        assertTrue("kaynak bitmap istisnada recycle edilmeli", source.isRecycled)
        assertTrue("döndürülmüş bitmap istisnada recycle edilmeli", rotatedSeen?.isRecycled == true)
    }

    @Test
    fun `sifir derece dondurmede compress hatasinda bitmap recycle edilir`() {
        val source = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)

        try {
            encoder.encodeDecodedBitmap(
                bitmap = source,
                resolveDegrees = { 0f },
                compressor = { throw IllegalStateException("compress failed") },
            )
            fail("istisna yukarı iletilmeli")
        } catch (_: IllegalStateException) {
            // Beklenen durum.
        }

        assertTrue("kaynak bitmap 0 derecede de recycle edilmeli", source.isRecycled)
    }

    @Test
    fun `EXIF okuma hatasinda kaynak bitmap recycle edilir`() {
        val source = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)

        try {
            encoder.encodeDecodedBitmap(
                bitmap = source,
                resolveDegrees = { throw RuntimeException("exif failed") },
            )
            fail("istisna yukarı iletilmeli")
        } catch (_: RuntimeException) {
            // Beklenen durum.
        }

        assertTrue("EXIF hatasında kaynak bitmap recycle edilmeli", source.isRecycled)
    }
}

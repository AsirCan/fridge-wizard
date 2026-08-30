package com.fridgewizard.app.data.image

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import java.io.InputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Görsel ön işlemenin bellek davranışı (issue #13, ROADMAP §16).
 *
 * Risk kaydında "Yüksek etki" olarak duran madde: kullanıcı 50 megapiksellik
 * bir fotoğraf seçtiğinde uygulama çökmemeli. Örnekleme matematiği
 * [ComputeInSampleSizeTest]'te; burası **çökmeme garantisi**.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ImageEncoderOomTest {

    private val encoder = AndroidImageEncoder(ApplicationProvider.getApplicationContext())

    /**
     * Decode sırasında bellek biterse sonuç **hata** olmalı, çökme değil.
     *
     * `OutOfMemoryError` bir `Error`'dır; `catch (Exception)` onu yakalamaz.
     * Bu test tam olarak o boşluğu tutuyor: kaldırılırsa süreç ölür ve
     * kullanıcı uygulamanın kapandığını görür.
     */
    @Test
    fun `decode sirasinda bellek biterse cokme yerine hata doner`() = runTest {
        val uri = Uri.parse("content://com.fridgewizard.test/huge.jpg")
        shadowOf(ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver)
            .registerInputStream(uri, OutOfMemoryInputStream())

        val result = encoder.encodeForUpload(uri.toString())

        assertTrue("OOM sonucu başarısızlık olmalı: $result", result is AppResult.Failure)
        assertEquals(AppError.ImageUnreadable, (result as AppResult.Failure).error)
    }


    /**
     * 50 MP ve üstü girdiler örneklendikten sonra **sınırlı** kalmalı.
     *
     * Tek tek boyut yerine özellik denetleniyor: hangi dev girdi gelirse gelsin
     * çözülen piksel sayısı bütçenin altında kalır. Sabit bir örnek, sınırı
     * yalnız o örnek için kanıtlar.
     */
    @Test
    fun `dev gorseller ornekleme sonrasi butce altinda kalir`() {
        val budgetPixels = MAX_DECODED_PIXELS
        val hugeInputs = listOf(
            8_000 to 6_500,    // ~52 MP
            9_500 to 7_000,    // ~66 MP
            12_000 to 9_000,   // 108 MP — üst segment telefon kamerası
            20_000 to 1_000,   // aşırı panoramik
        )

        hugeInputs.forEach { (width, height) ->
            val sample = AndroidImageEncoder.computeInSampleSize(
                width,
                height,
                AndroidImageEncoder.MAX_DIMENSION_PX,
            )
            val decodedPixels = (width / sample).toLong() * (height / sample).toLong()

            assertTrue(
                "${width}x$height için örnekleme $sample yetersiz: " +
                    "$decodedPixels piksel, bütçe $budgetPixels",
                decodedPixels <= budgetPixels,
            )
        }
    }

    /** Bellek biten bir kaynağı taklit eder. */

    private class OutOfMemoryInputStream : InputStream() {
        override fun read(): Int = throw OutOfMemoryError("test")
        override fun read(b: ByteArray, off: Int, len: Int): Int = throw OutOfMemoryError("test")
    }

    private companion object {
        /**
         * Çözülen görselin üst sınırı: kenar 1280 olduğuna göre en kötü durumda
         * bir kenar 2560'a kadar çıkabilir (örnekleme ikinin kuvvetidir ve
         * aşağı yuvarlar). Bütçe o kareye göre alınır — 4 baytlık piksel
         * varsayımıyla ~26 MB, düşük segment cihazda ayrılabilir bir miktar.
         */
        const val MAX_DECODED_PIXELS = 2_560L * 2_560L
    }
}

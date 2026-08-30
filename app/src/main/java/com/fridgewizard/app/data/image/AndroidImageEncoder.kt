package com.fridgewizard.app.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.domain.repository.ImageEncoder
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException

/**
 * Görsel ön işleme hattı (ROADMAP 9.3.2): EXIF rotasyonu düzeltilir,
 * görsel örneklemeli decode ile bellek kontrollü küçültülür, kontrollü
 * kaliteyle JPEG'e sıkıştırılır ve base64 olarak döndürülür. Görsel
 * kalıcı olarak saklanmaz; tüm işlem bellek içinde yapılır.
 */
class AndroidImageEncoder(
    private val context: Context,
) : ImageEncoder {

    override suspend fun encodeForUpload(uriString: String): AppResult<String> {
        return try {
            val uri = Uri.parse(uriString)
            val bounds = decodeBounds(uri) ?: return AppResult.failure(AppError.ImageUnreadable)
            val sampleSize = computeInSampleSize(bounds.first, bounds.second, MAX_DIMENSION_PX)
            val bitmap = decodeSampled(uri, sampleSize) ?: return AppResult.failure(AppError.ImageUnreadable)
            val rotated = applyExifRotation(uri, bitmap)
            val jpegBytes = compress(rotated)
            if (rotated !== bitmap) bitmap.recycle()
            AppResult.success(Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: OutOfMemoryError) {
            // `OutOfMemoryError` bir `Error`, `Exception` değil — aşağıdaki blok
            // onu **yakalamaz** ve süreç çökerdi (issue #13, ROADMAP §16 "görsel
            // işleme OOM riski").
            //
            // Örnekleme oranı tek başına yetmiyor: `inJustDecodeBounds` bozuk
            // bir başlıkta küçük boyut bildirebilir, ayrıca düşük bellekli bir
            // cihazda hesaplanmış oran bile ayrılamayabilir. Bitmap decode,
            // `Error` yakalamanın savunulabilir olduğu ender yerlerden biri:
            // ayrılamayan şey tek bir büyük tampon, kurtarma gerçekçi ve
            // kullanıcının gördüğü sonuç "fotoğraf okunamadı" — çökme değil.
            AppResult.failure(AppError.ImageUnreadable)
        } catch (_: Exception) {
            AppResult.failure(AppError.ImageUnreadable)
        }
    }

    private fun decodeBounds(uri: Uri): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return options.outWidth to options.outHeight
    }

    private fun decodeSampled(uri: Uri, sampleSize: Int): Bitmap? =
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(
                stream,
                null,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            )
        }

    private fun applyExifRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun compress(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            output.toByteArray()
        }

    companion object {
        /** Sunucu 4MB decode limiti; bu boyut + kalite tipik görselleri ~0,5MB altında tutar. */
        const val MAX_DIMENSION_PX = 1280
        const val JPEG_QUALITY = 85

        /**
         * Her iki kenarı da [maxDimension] altına indiren ikinin kuvveti örnekleme
         * oranını hesaplar (BitmapFactory inSampleSize sözleşmesi).
         */
        fun computeInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
            var sampleSize = 1
            while (width / sampleSize > maxDimension || height / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}

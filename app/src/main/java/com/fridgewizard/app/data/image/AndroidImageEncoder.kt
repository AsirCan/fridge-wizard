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
import java.io.ByteArrayInputStream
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
            val jpegBytes = encodeDecodedBitmap(
                bitmap = bitmap,
                resolveDegrees = { readExifRotationDegrees(uri) },
            )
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

    override suspend fun encodeBytesForUpload(
        jpegBytes: ByteArray,
        rotationDegrees: Int,
    ): AppResult<String> {
        if (jpegBytes.isEmpty()) return AppResult.failure(AppError.ImageUnreadable)
        return try {
            val bounds = decodeBounds(jpegBytes) ?: return AppResult.failure(AppError.ImageUnreadable)
            val sampleSize = computeInSampleSize(bounds.first, bounds.second, MAX_DIMENSION_PX)
            val bitmap = decodeSampled(jpegBytes, sampleSize)
                ?: return AppResult.failure(AppError.ImageUnreadable)
            val compressed = encodeDecodedBitmap(
                bitmap = bitmap,
                resolveDegrees = {
                    if (rotationDegrees != 0) {
                        rotationDegrees.toFloat()
                    } else {
                        readExifRotationDegrees(jpegBytes)
                    }
                },
            )
            AppResult.success(Base64.encodeToString(compressed, Base64.NO_WRAP))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: OutOfMemoryError) {
            AppResult.failure(AppError.ImageUnreadable)
        } catch (_: Exception) {
            AppResult.failure(AppError.ImageUnreadable)
        }
    }

    /**
     * Çözülmüş [bitmap]'i döndürüp sıkıştırır; istisna veya OOM durumunda dahi
     * hem kaynak hem döndürülmüş bitmap'in `recycle()` edilmesini `finally` ile
     * garanti eder (issue #234).
     */
    internal fun encodeDecodedBitmap(
        bitmap: Bitmap,
        resolveDegrees: () -> Float,
        compressor: (Bitmap) -> ByteArray = ::compress,
    ): ByteArray {
        var rotated: Bitmap? = null
        return try {
            val degrees = resolveDegrees()
            rotated = rotateBitmap(bitmap, degrees)
            compressor(rotated)
        } finally {
            if (rotated != null && rotated !== bitmap && !rotated.isRecycled) {
                rotated.recycle()
            }
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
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

    private fun decodeBounds(jpegBytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, options)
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

    private fun decodeSampled(jpegBytes: ByteArray, sampleSize: Int): Bitmap? =
        BitmapFactory.decodeByteArray(
            jpegBytes,
            0,
            jpegBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        )

    private fun readExifRotationDegrees(uri: Uri): Float {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        return orientationToDegrees(orientation)
    }

    private fun readExifRotationDegrees(jpegBytes: ByteArray): Float =
        runCatching {
            ByteArrayInputStream(jpegBytes).use { stream ->
                val orientation = ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
                orientationToDegrees(orientation)
            }
        }.getOrDefault(0f)

    private fun orientationToDegrees(orientation: Int): Float = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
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

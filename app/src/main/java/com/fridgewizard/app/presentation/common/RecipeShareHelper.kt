package com.fridgewizard.app.presentation.common

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Görsel tarif kartı ve dosya paylaşım yardımcı sınıfı (issue #30).
 * Bitmap üretimi ve disk yazımını [Dispatchers.IO]'da çalıştırarak
 * ana thread'de jank oluşmasını engeller. Başarısızlık durumunda
 * kullanıcıya Toast ile geri bildirim verir.
 */
object RecipeShareHelper {

    /**
     * Tarif kartı bitmap'i oluşturur, cache'e yazar ve paylaşım intent'i açar.
     * Canvas + disk I/O işlemleri IO dispatcher'da çalışır.
     */
    fun shareRecipeImage(context: Context, recipe: Recipe) {
        CoroutineScope(Dispatchers.Main).launch {
            val imageFile = withContext(Dispatchers.IO) {
                try {
                    val bitmap = RecipeCardBitmapGenerator.generateCardBitmap(context, recipe)
                    val file = saveBitmapToCache(context, recipe.id, bitmap)
                    bitmap.recycle()
                    file
                } catch (_: Exception) {
                    null
                }
            }

            if (imageFile != null && imageFile.exists()) {
                val authority = "${context.packageName}.fileprovider"
                val uri = FileProvider.getUriForFile(context, authority, imageFile)

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_SUBJECT, recipe.title)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                val chooserTitle = context.getString(R.string.share_sheet_title)
                context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.share_image_error),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    private fun saveBitmapToCache(context: Context, recipeId: String, bitmap: Bitmap): File? {
        return try {
            val shareFolder = File(context.cacheDir, StartupCacheCleaner.SHARE_IMAGES_DIR).apply { mkdirs() }
            val safeId = recipeId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val imageFile = File(shareFolder, "recipe_$safeId.jpg")
            FileOutputStream(imageFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            imageFile
        } catch (_: Exception) {
            null
        }
    }
}

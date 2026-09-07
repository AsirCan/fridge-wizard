package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.ImportedRecipe
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.dto.ImportRecipeRequestDto
import com.fridgewizard.app.data.remote.dto.ImportedRecipeDto
import com.fridgewizard.app.data.remote.toAppError
import com.fridgewizard.app.domain.repository.RecipeImportRepository
import com.fridgewizard.shared.contract.ValidationCode
import java.io.IOException
import kotlinx.serialization.SerializationException

/**
 * İçe aktarma uç noktasının istemcisi (issue #150, ADR-0023).
 *
 * **Adres istemcide de eleniyor** ve bu, sunucudaki `ImportUrlGuard`'ın
 * tekrarı değil. Sunucu kendini SSRF'ten koruyor; istemci **kotayı** koruyor.
 * Aradaki fark paylaşım menüsüyle (`ACTION_SEND`) görünür hâle geliyor: o
 * kaydedildiğinde herhangi bir uygulama bize metin gönderebilir ve gönderilen
 * her metin bir sunucu çağrısına dönüşseydi, üçüncü bir uygulama kullanıcının
 * kotasını istediği kadar harcatabilirdi.
 *
 * Eleme bilerek **dar**: yalnız biçimsel olarak adres olmayan girdiyi kesiyor.
 * Hangi sitenin tarif yayımladığına karar vermek istemcinin işi değil ve
 * denenseydi, çalışan bir bağlantıyı yanlışlıkla reddetmek — sunucuya boşuna
 * gitmekten daha kötü bir kullanıcı deneyimi olurdu.
 *
 * Reddin sebebi sunucununkiyle **aynı kodu** taşıyor
 * ([ValidationCode.INVALID_IMPORT_URL]): kullanıcı açısından "bu bağlantı
 * desteklenmiyor" cümlesi, reddin nerede verildiğine göre değişmemeli.
 */
class RemoteRecipeImportRepository(
    private val api: RecipeApiService,
    private val errorMapper: ApiErrorMapper,
) : RecipeImportRepository {

    override suspend fun import(url: String): AppResult<ImportedRecipe> {
        val trimmed = url.trim()
        if (!trimmed.isPlausibleWebUrl()) {
            return AppResult.failure(AppError.Validation(ValidationCode.INVALID_IMPORT_URL))
        }

        val response = try {
            api.importRecipe(ImportRecipeRequestDto(url = trimmed))
        } catch (e: IOException) {
            return AppResult.failure(e.toAppError())
        } catch (e: SerializationException) {
            return AppResult.failure(AppError.InvalidResponse)
        }

        if (!response.isSuccessful) {
            return AppResult.failure(errorMapper.map(response))
        }

        val body = response.body() ?: return AppResult.failure(AppError.InvalidResponse)
        return body.toResult()
    }

    /**
     * Başlıksız bir tarif kullanıcıya gösterilemez: önizleme ekranının
     * tamamı onun etrafında kurulu ve boş başlıklı bir kart, kaydedildikten
     * sonra listede adsız bir satır bırakırdı.
     *
     * Sunucu şeması başlığı zorunlu kılıyor; bu denetim şemaya değil, **boş
     * dizeye** karşı — `""` şemayı geçer.
     */
    private fun ImportedRecipeDto.toResult(): AppResult<ImportedRecipe> {
        if (title.isBlank()) return AppResult.failure(AppError.NoRecipeAtLink)

        return AppResult.success(
            ImportedRecipe(
                title = title.trim(),
                sourceUrl = sourceUrl,
                description = description?.takeIf { it.isNotBlank() },
                imageUrl = imageUrl?.takeIf { it.isNotBlank() },
                servings = servings?.takeIf { it > 0 },
                prepTimeMinutes = prepTimeMinutes?.takeIf { it >= 0 },
                cookTimeMinutes = cookTimeMinutes?.takeIf { it >= 0 },
                totalTimeMinutes = totalTimeMinutes?.takeIf { it >= 0 },
                // Boş satırlar sayfa ayrıştırmasının sık artığı: bir `<li>`
                // yalnız boşluk taşıyabiliyor. Önizlemede boş satır göstermek,
                // kullanıcıya silmesi gereken bir şey vermek olurdu.
                ingredients = ingredients.mapNotNull { it.trim().takeIf(String::isNotEmpty) },
                steps = steps.mapNotNull { it.trim().takeIf(String::isNotEmpty) },
            ),
        )
    }

    /**
     * Biçimsel adres denetimi: `http`/`https` şeması ve boş olmayan bir konak.
     *
     * `java.net.URI` kullanılıyor, `URL` değil: `URL`, tanımadığı şema için
     * `MalformedURLException` fırlatır ve bir denetim fonksiyonunun istisnaya
     * dayanması, `about:blank` gibi girdilerde denetimi kontrol akışına
     * çevirirdi.
     */
    private fun String.isPlausibleWebUrl(): Boolean {
        if (isEmpty()) return false
        val uri = try {
            java.net.URI(this)
        } catch (e: java.net.URISyntaxException) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        return !uri.host.isNullOrBlank()
    }
}

package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.domain.repository.RecipeRepository
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Dayanıklılık dekoratörü (ROADMAP 10.4): geçici hatalarda (ağ, timeout,
 * bozuk yanıt) en fazla BİR kontrollü yeniden deneme yapar. 429'da sunucunun
 * Retry-After değerine yalnızca kısa bekleme bütçesi içindeyse uyulur; uzun
 * beklemeler kullanıcıyı bloke etmek yerine hata olarak yüzeye çıkarılır.
 * Kalıcı hatalar (doğrulama, yetki) hiçbir zaman yeniden denenmez.
 */
class ResilientRecipeRepository(
    private val delegate: RecipeRepository,
    private val baseRetryDelayMillis: Long = 500L,
    private val maxRetryDelayMillis: Long = 2_000L,
    private val jitterMillis: () -> Long = { Random.nextLong(MAX_JITTER_MILLIS) },
) : RecipeRepository {

    override suspend fun generateRecipe(request: RecipeRequest): AppResult<Recipe> {
        val first = delegate.generateRecipe(request)
        if (first !is AppResult.Failure) return first
        val delayMillis = retryDelayMillis(first.error) ?: return first
        delay(delayMillis)
        return delegate.generateRecipe(request)
    }

    /**
     * Yeniden denenebilir hatalar için bekleme süresi; kalıcı hatalarda null.
     *
     * [AppError.InsecureConnection] bilinçli olarak listede **yok** (issue #37):
     * pin uyuşmazlığı geçici bir aksaklık değil deterministik bir rettir;
     * tekrar denemek yalnız araya giren tarafa ikinci bir el sıkışma sunar.
     *
     * [AppError.ServiceCapacityExhausted] da listede **yok** (issue #232):
     * servis genelindeki günlük model tavanı dolduğunda yeniden denemek yalnız
     * reddedilecek ikinci bir istek üretir.
     *
     * [AppError.UpdateRequired] ve [AppError.FeatureTemporarilyUnavailable] da
     * yeniden denenmez (issue #237): sürüm kapısı ve kill switch deterministik
     * sunucu kararlarıdır; tekrar denemek yalnız boşa trafik üretir.
     */
    private fun retryDelayMillis(error: AppError): Long? = when (error) {
        AppError.Network,
        AppError.Timeout,
        AppError.InvalidResponse,
        -> (baseRetryDelayMillis + jitterMillis()).coerceAtMost(maxRetryDelayMillis)

        is AppError.RateLimited ->
            error.retryAfterSeconds
                ?.let { it * MILLIS_PER_SECOND }
                ?.takeIf { it in 0..maxRetryDelayMillis }

        AppError.ServiceCapacityExhausted,
        AppError.UpdateRequired,
        AppError.FeatureTemporarilyUnavailable,
        -> null

        else -> null
    }

    companion object {
        private const val MAX_JITTER_MILLIS = 250L
        private const val MILLIS_PER_SECOND = 1_000L
    }
}

package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.repository.RecipeQuotaRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart

/**
 * Bellek içi kota deposu (issue #204).
 *
 * [subscriptionCount], [quota] akışına yapılan **koleksiyon** sayısıdır; bayrak
 * kapalıyken akışın hiç toplanmadığını kanıtlamak için kullanılır. Değeri
 * okumak sayacı artırmaz, yalnız abone olmak artırır.
 */
class FakeRecipeQuotaRepository(
    initialQuota: RecipeQuota? = null,
) : RecipeQuotaRepository {

    private val _quota = MutableStateFlow(initialQuota)

    var subscriptionCount: Int = 0
        private set

    override val quota: Flow<RecipeQuota?> = _quota.onStart { subscriptionCount++ }

    fun setQuota(quota: RecipeQuota?) {
        _quota.value = quota
    }
}

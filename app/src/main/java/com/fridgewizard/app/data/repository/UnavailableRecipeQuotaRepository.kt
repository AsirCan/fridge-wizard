package com.fridgewizard.app.data.repository

import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.repository.RecipeQuotaRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * #107 (sunucu tarafı kota) gelene kadar yer tutucu uygulama (issue #204).
 *
 * Her zaman `null` yayar; "kota bilgisi yok" demektir, dolayısıyla gösterge
 * gizlenir. Sahte bir kota üretmek kullanıcıya yanlış kalan hak gösterirdi.
 */
class UnavailableRecipeQuotaRepository : RecipeQuotaRepository {
    override val quota: Flow<RecipeQuota?> = flowOf(null)
}

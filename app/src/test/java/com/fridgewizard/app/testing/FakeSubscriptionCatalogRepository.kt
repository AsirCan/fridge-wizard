package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.repository.SubscriptionCatalogRepository
import com.fridgewizard.app.domain.repository.SubscriptionCatalogResult

/**
 * Bellek içi abonelik kataloğu (issue #204).
 *
 * [result] testten sürülür; [loadCount] kaç kez katalog istendiğini sayar.
 * Varsayılan [SubscriptionCatalogResult.BillingUnavailable], gerçek uygulamanın
 * #105 gelmeden önceki davranışıyla aynıdır.
 */
class FakeSubscriptionCatalogRepository(
    var result: SubscriptionCatalogResult = SubscriptionCatalogResult.BillingUnavailable,
) : SubscriptionCatalogRepository {

    var loadCount: Int = 0
        private set

    override suspend fun loadPlans(): SubscriptionCatalogResult {
        loadCount++
        return result
    }
}

package com.fridgewizard.app.data.repository

import com.fridgewizard.app.domain.repository.SubscriptionCatalogRepository
import com.fridgewizard.app.domain.repository.SubscriptionCatalogResult

/**
 * #105 (Play Billing kataloğu) gelene kadar yer tutucu uygulama (issue #204).
 *
 * Her çağrıda [SubscriptionCatalogResult.BillingUnavailable] döner. Fiyat
 * uydurmak yerine "mağaza yok" demek, yükseltme yüzeyinin gerçek olmayan bir
 * teklif göstermesini yapısal olarak engeller.
 */
class UnavailableSubscriptionCatalogRepository : SubscriptionCatalogRepository {
    override suspend fun loadPlans(): SubscriptionCatalogResult =
        SubscriptionCatalogResult.BillingUnavailable
}

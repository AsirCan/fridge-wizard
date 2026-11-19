package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.SubscriptionPlan

/**
 * Abonelik kataloğunun sözleşmesi (issue #204).
 *
 * Gerçek uygulama #105 (Play Billing) ile gelecek; o gelene kadar
 * [com.fridgewizard.app.data.repository.UnavailableSubscriptionCatalogRepository]
 * bağlanır ve teklif yüzeyi bayrak kapalı olduğu için hiç açılmaz.
 */
interface SubscriptionCatalogRepository {

    /**
     * Mağazadan güncel planları okur. Fiyat istemcide sabitlenmez; her çağrı
     * mağazanın güncel fiyatını yansıtır.
     */
    suspend fun loadPlans(): SubscriptionCatalogResult
}

/**
 * Katalog yükleme sonucu. Başarısızlık türleri arayüzde farklı mesaj ve
 * davranış gerektirdiği için tek bir `null` ile temsil edilmez:
 *
 * - [Offline]: ağ yok; yeniden denenebilir.
 * - [BillingUnavailable]: mağaza/hizmet kullanılamıyor; yeniden denemek
 *   sonucu değiştirmez, kullanıcıya farklı bir açıklama gerekir.
 * - [Error]: beklenmeyen hata.
 */
sealed interface SubscriptionCatalogResult {
    data class Success(val plans: List<SubscriptionPlan>) : SubscriptionCatalogResult

    data object Offline : SubscriptionCatalogResult

    data object BillingUnavailable : SubscriptionCatalogResult

    data object Error : SubscriptionCatalogResult
}

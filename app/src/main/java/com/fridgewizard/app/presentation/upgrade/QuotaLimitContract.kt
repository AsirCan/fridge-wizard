package com.fridgewizard.app.presentation.upgrade

import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.model.UpgradeOffer
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/** Katalog yüklenemediğinde gösterilecek neden (issue #204). */
enum class CatalogUnavailableReason {
    Offline,
    BillingUnavailable,
    Error,
}

/** Kota sınır ve yükseltme ekranının MVI durum modeli (issue #204). */
sealed interface QuotaLimitUiState : UiState {
    /** Bayrak kapalı veya kota henüz yok — ekran geri kapatılır, yüzey hiç çizilmez. */
    data object Hidden : QuotaLimitUiState

    /** Kota bilgisi veya abonelik kataloğu yükleniyor. */
    data class Loading(val quota: RecipeQuota? = null) : QuotaLimitUiState

    /** Teklif hesaplandı; yıllık ve aylık planlar karşılaştırmalı gösterilir. */
    data class Ready(
        val quota: RecipeQuota,
        val offer: UpgradeOffer,
        val selectedPeriod: BillingPeriod = BillingPeriod.YEARLY,
        val isSignedIn: Boolean = false,
    ) : QuotaLimitUiState {
        /** Seçili dönemin Play Billing ürün kimliği (#105 satın alma akışı için). */
        val selectedProductId: String
            get() = when (selectedPeriod) {
                BillingPeriod.YEARLY -> offer.yearly.productId
                BillingPeriod.MONTHLY -> offer.monthly.productId
            }
    }

    /** Katalog yüklenemedi veya teklif kurulamadı; fiyat gösterilmez. */
    data class Unavailable(
        val quota: RecipeQuota,
        val reason: CatalogUnavailableReason,
        val isSignedIn: Boolean = false,
    ) : QuotaLimitUiState
}

sealed interface QuotaLimitAction : UiAction {
    data class SelectPlan(val period: BillingPeriod) : QuotaLimitAction
    data object Retry : QuotaLimitAction
    data object Subscribe : QuotaLimitAction
}

sealed interface QuotaLimitEffect : UiEffect {
    /** Seçilen ürün için satın alma akışını başlatır (#105 bağlayacak). */
    data class StartPurchase(val productId: String) : QuotaLimitEffect
}

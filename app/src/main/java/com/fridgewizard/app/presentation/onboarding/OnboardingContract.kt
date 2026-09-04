package com.fridgewizard.app.presentation.onboarding

import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Tanıtım ekranının MVI sözleşmesi (issue #22).
 *
 * Sayfa numarası bilinçli olarak durumun parçası değildir: `PagerState`
 * `rememberSaveable` üzerinden süreç ölümünden de sağ çıkar, ViewModel'e
 * taşımak ikinci bir doğruluk kaynağı üretirdi.
 */
data class OnboardingUiState(
    /** Bayrak yazılırken düğmeler tekrar tetiklenmesin diye. */
    val isCompleting: Boolean = false,
    /**
     * Son sayfada Google ile giriş teklifi gösterilsin mi (issue #103).
     *
     * Teklif bir **kapı değildir**: ADR-0021 Karar 1 gereği giriş isteğe
     * bağlıdır ve "Başlayalım" her zaman görünür. Buradaki tek amaç
     * keşfedilebilirlik — giriş yalnız Ayarlar'a gömülüyken kullanıcı
     * varlığından haberdar olmuyordu.
     */
    val isSignInAvailable: Boolean = false,
) : UiState

sealed interface OnboardingAction : UiAction {
    /** "Atla" — tanıtım tamamlanmış sayılır, bir daha gösterilmez. */
    data object Skip : OnboardingAction

    /** Son sayfadaki "Başlayalım". */
    data object Finish : OnboardingAction

    /** Son sayfadaki "Google ile Giriş Yap": tanıtım biter ve hesap ekranı açılır. */
    data object FinishWithSignIn : OnboardingAction
}

sealed interface OnboardingEffect : UiEffect {
    /** Bayrak yazıldı (ya da yazılamadı); ekran kapatılabilir. */
    data object Completed : OnboardingEffect

    /**
     * Bayrak yazıldı **ve** kullanıcı giriş istedi; hesap ekranı açılır.
     *
     * Ayrı effect: tanıtım kendi başına giriş akışını yürütmüyor. Nonce alma,
     * Credential Manager ve belirteç takası zaten `AccountViewModel`'de ve
     * testleriyle birlikte duruyor; burada tekrarlamak güvenlik açısından
     * hassas bir akışı iki yerde bakmak olurdu.
     */
    data object CompletedWithSignIn : OnboardingEffect
}

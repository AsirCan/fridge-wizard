package com.fridgewizard.app.presentation.onboarding

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Tanıtımın 4. sayfasında sunulan başlangıç kiler adayları (issue #199).
 *
 * Sıra bilinçlidir: ilk altı aday en yaygın ev temelidir ve varsayılan olarak
 * seçili gelir; kullanıcı tek dokunuşla açıp kapatabilir.
 */
enum class PantryStaple(@StringRes val labelRes: Int) {
    SALT(R.string.onboarding_staple_salt),
    OIL(R.string.onboarding_staple_oil),
    FLOUR(R.string.onboarding_staple_flour),
    EGGS(R.string.onboarding_staple_eggs),
    ONION(R.string.onboarding_staple_onion),
    TOMATO_PASTE(R.string.onboarding_staple_tomato_paste),
    GARLIC(R.string.onboarding_staple_garlic),
    RICE(R.string.onboarding_staple_rice),
    PASTA(R.string.onboarding_staple_pasta),
    MILK(R.string.onboarding_staple_milk),
    SUGAR(R.string.onboarding_staple_sugar),
    BLACK_PEPPER(R.string.onboarding_staple_black_pepper),
    ;

    companion object {
        /** İlk altı malzeme varsayılan olarak seçili başlar. */
        val DEFAULT_SELECTED: Set<PantryStaple> = entries.take(6).toSet()
    }
}

/**
 * Tanıtım ekranının MVI sözleşmesi (issue #22, #199).
 *
 * Sayfa numarası bilinçli olarak durumun parçası değildir: `PagerState`
 * `rememberSaveable` üzerinden süreç ölümünden de sağ çıkar, ViewModel'e
 * taşımak ikinci bir doğruluk kaynağı üretirdi. Buna karşılık akıllı
 * varsayılan seçimleri kullanıcı dokunuşlarıyla değişir ve `SavedStateHandle`
 * üzerinden korunur.
 */
data class OnboardingUiState(
    /** Bayrak yazılırken düğmeler tekrar tetiklenmesin diye. */
    val isCompleting: Boolean = false,
    /**
     * Son sayfada Google ile giriş teklifi gösterilsin mi (issue #103).
     *
     * Teklif bir **kapı değildir**: ADR-0021 Karar 1 gereği giriş isteğe
     * bağlıdır ve devam düğmesi her zaman görünür. Buradaki tek amaç
     * keşfedilebilirlik — giriş yalnız Ayarlar'a gömülüyken kullanıcı
     * varlığından haberdar olmuyordu.
     */
    val isSignInAvailable: Boolean = false,
    /** Varsayılan porsiyon sayısı (1, 2, 4, 6; başlangıç 2). */
    val servings: Int = UserPreferencesRepository.DEFAULT_SERVINGS,
    /** Kilere tohumlanacak seçili temel malzemeler (başlangıçta ilk 6'sı). */
    val selectedStaples: Set<PantryStaple> = PantryStaple.DEFAULT_SELECTED,
    /** Varsayılan azami süre (15, 30, 45 veya `null` = 60 dk+; başlangıç 30). */
    val maxTimeMinutes: Int? = UserPreferencesRepository.DEFAULT_MAX_TIME_MINUTES,
) : UiState
// Seçenek listeleri burada tutulmaz: tanıtım ve Ayarlar aynı listeyi
// `KitchenDefaultsOptions` üzerinden okur (issue #199).

sealed interface OnboardingAction : UiAction {
    /**
     * "Atla" — tanıtım tamamlanmış sayılır, mevcut seçimler (dokunulmadıysa
     * varsayılanlar) ve [stapleNames] kilere yazılır ("atlamak boşluk üretmez").
     */
    data class Skip(val stapleNames: List<String> = emptyList()) : OnboardingAction

    /**
     * Son sayfadaki "Bunlarla devam et": seçimler ve [stapleNames] yazılır.
     *
     * Yerelleştirilmiş adlar ekran tarafından `stringResource` ile çözülüp
     * gönderilir; böylece ViewModel `Context`'e bağlanmaz ve uygulama içi dil
     * seçimi korunur.
     */
    data class Finish(val stapleNames: List<String> = emptyList()) : OnboardingAction

    /** Son sayfadaki "Google ile Giriş Yap": seçimler ve [stapleNames] yazılır, hesap ekranı açılır. */
    data class FinishWithSignIn(val stapleNames: List<String> = emptyList()) : OnboardingAction

    /** 4. sayfada porsiyon seçimi. */
    data class SelectServings(val servings: Int) : OnboardingAction

    /** 4. sayfada kiler adayını açıp kapatır. */
    data class ToggleStaple(val staple: PantryStaple) : OnboardingAction

    /** 4. sayfada azami süre seçimi (`null` = 60 dk+ / sınırsız). */
    data class SelectMaxTime(val minutes: Int?) : OnboardingAction

    /** "Kendim seçerim": porsiyon ve süreyi yazar, kilere tohum yazmaz. */
    data object ChooseMyself : OnboardingAction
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

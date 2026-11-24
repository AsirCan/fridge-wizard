package com.fridgewizard.app.presentation.update

import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Play In-App Updates (`AppUpdateType.IMMEDIATE`) çağrısının sadeleştirilmiş
 * sonucu (issue #237).
 *
 * ViewModel Play Core tiplerini veya Activity referansını görmez; bu sonuç
 * üzerinden mağaza fallback'ine ya da ekranda kalmaya karar verir.
 */
sealed interface InAppUpdateOutcome {
    /** Güncelleme akışı başarıyla tamamlandı. */
    data object Completed : InAppUpdateOutcome

    /**
     * Kullanıcı sistem güncelleme ekranını iptal etti (`Activity.RESULT_CANCELED`).
     * Otomatik yeniden başlatma yapılmaz (döngü yok); kullanıcı ekranda kalır.
     */
    data object Cancelled : InAppUpdateOutcome

    /**
     * Play In-App Updates kullanılamıyor, güncelleme bulunamadı
     * (`UPDATE_NOT_AVAILABLE`), IMMEDIATE izinli değil veya hata oluştu.
     * İstemci mağaza sayfasına (`market://` → `https://`) düşer.
     */
    data object FallbackToStore : InAppUpdateOutcome
}

/** Zorunlu güncelleme ekranının MVI durum modeli (issue #237). */
data class UpdateRequiredUiState(
    /** Play In-App Updates sorgusu/akışı sürerken çift dokunmayı engeller. */
    val isLaunchingUpdate: Boolean = false,
) : UiState

sealed interface UpdateRequiredAction : UiAction {
    /** Birincil "Güncelle" düğmesi: Play IMMEDIATE akışını dener. */
    data object UpdateClicked : UpdateRequiredAction

    /** Play In-App Updates çağrısı tamamlandığında ekran sonucu geri bildirir. */
    data class UpdateFlowFinished(val outcome: InAppUpdateOutcome) : UpdateRequiredAction

    /**
     * Ekran `ON_RESUME` yaşam döngüsüne döndüğünde tetiklenir.
     *
     * Yapılandırma değişikliği veya kaybolan bir sonuç yüzünden
     * [UpdateRequiredUiState.isLaunchingUpdate] kilitli kalmasın diye emniyet
     * ağı olarak bayrağı sıfırlar.
     */
    data object ScreenResumed : UpdateRequiredAction

    /** İkincil "Kayıtlı tariflerime git" düğmesi: çevrimdışı hedefe geçer. */
    data object BrowseSavedRecipesClicked : UpdateRequiredAction

    /**
     * Üçüncül "Tekrar dene" düğmesi: bellek içi bayrağı sıfırlar ve önceki
     * ekrana döner; bir sonraki ağ isteği sürüm kapısını yeniden denetler.
     */
    data object RetryClicked : UpdateRequiredAction
}

sealed interface UpdateRequiredEffect : UiEffect {
    /** Play In-App Updates `IMMEDIATE` akışını başlatır. */
    data object StartImmediateUpdate : UpdateRequiredEffect

    /** Play In-App Updates kullanılamadığında mağaza sayfasını açar. */
    data object OpenPlayStore : UpdateRequiredEffect

    /** Çevrimdışı kayıtlı tarifler sekmesine geçer. */
    data object NavigateToSavedRecipes : UpdateRequiredEffect

    /** Önceki ekrana geri döner. */
    data object NavigateBack : UpdateRequiredEffect
}

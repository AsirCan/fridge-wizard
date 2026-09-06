package com.fridgewizard.app.presentation.account

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Hesap ekranının MVI sözleşmesi (issue #103, ADR-0021).
 *
 * Giriş isteğe bağlıdır: [signedInEmail] null olması normal çalışma durumudur
 * ve hiçbir işlevi kilitlemez.
 */
data class AccountUiState(
    /** Oturum DataStore'dan okunuyor. */
    val isLoading: Boolean = true,
    val signedInEmail: String? = null,
    /** Nonce alma + Credential Manager + belirteç takası süren tek akış. */
    val isSigningIn: Boolean = false,
    val isSignOutDialogVisible: Boolean = false,
    /**
     * "Hesabımı sil" onay diyaloğu (issue #106). Play politikası hesap açan
     * uygulamalardan **kolayca bulunur** bir silme yolu istiyor; ayarlardaki
     * "tüm verilerimi sil" aynı işi yapıyordu ama kullanıcı hesabını silmeyi
     * hesap ekranında arar.
     */
    val isDeleteAccountDialogVisible: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val signInError: AccountSignInError? = null,
    /** Nonce/takas yolundaki hatalar; ortak [AppError] modeliyle gösterilir. */
    val exchangeError: AppError? = null,
    /**
     * Bu derlemede giriş kullanılabilir mi (`GOOGLE_WEB_CLIENT_ID` tanımlı mı).
     *
     * Debug derlemesinde `AUTH_MODE=shared-key` olduğu için sunucu `/auth/token` ve `/auth/nonce`
     * yayımlamıyor; mock'lanmış bir giriş, çalışmayan bir şeyi çalışıyor gibi
     * göstermek olurdu.
     */
    val isSignInAvailable: Boolean = true,
) : UiState {
    val isSignedIn: Boolean get() = signedInEmail != null
    val hasError: Boolean get() = signInError != null || exchangeError != null
}

/**
 * Credential Manager istisnalarının indirgenmiş hâli.
 *
 * Ham istisna mesajı UI'a **taşınmaz**: sağlayıcı metinleri yerelleştirilmemiş
 * ve kullanıcıya anlamsızdır.
 */
enum class AccountSignInError {
    /** Kullanıcı kendi vazgeçti — hata olarak gösterilmez. */
    CANCELLED,

    /** Cihazda kullanılabilir Google hesabı yok. */
    NO_ACCOUNT,

    /** Play Hizmetleri yok ya da güncel değil. */
    PROVIDER_UNAVAILABLE,

    /** Cihaz/sürüm Credential Manager'ı desteklemiyor. */
    UNSUPPORTED,

    /** Geçici kesinti; yeniden denenebilir. */
    TRANSIENT,

    UNKNOWN,
}

sealed interface AccountAction : UiAction {
    data object SignInClicked : AccountAction

    /** Credential Manager başarıyla ID token döndürdü. */
    data class CredentialReceived(
        val idToken: String,
        val email: String,
        val nonce: String,
    ) : AccountAction

    data class CredentialFailed(val reason: AccountSignInError) : AccountAction

    data object SignOutRequested : AccountAction
    data object ConfirmSignOut : AccountAction
    data object DismissSignOutDialog : AccountAction

    /** "Hesabımı sil" akışı (issue #106); geri alınamaz ve onay ister. */
    data object DeleteAccountRequested : AccountAction
    data object ConfirmDeleteAccount : AccountAction
    data object DismissDeleteAccountDialog : AccountAction
    data object DismissError : AccountAction
}

sealed interface AccountEffect : UiEffect {
    /**
     * Sistem diyaloğunu açar. ViewModel Context görmediği için akış buradan
     * ekrana çıkar ve sonuç bir aksiyonla geri döner.
     */
    data class LaunchGoogleSignIn(val nonce: String) : AccountEffect

    data object SignedIn : AccountEffect
    data object SignedOut : AccountEffect

    /** Hesap ve ilişkili cihaz verisi silindi (issue #106). */
    data object AccountDeleted : AccountEffect

    /** Silme kısmen başarısız oldu; kullanıcıya yeniden denemesi söylenir. */
    data object AccountDeleteFailed : AccountEffect
}

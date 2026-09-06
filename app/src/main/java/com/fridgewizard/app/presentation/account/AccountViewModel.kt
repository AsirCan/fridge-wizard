package com.fridgewizard.app.presentation.account

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.usecase.ClearAllUserDataUseCase
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Hesap ekranı (issue #103, ADR-0021).
 *
 * ViewModel Credential Manager'ı **hiç görmez**: giriş isteği bir effect ile
 * ekrana çıkar, sonuç bir aksiyonla geri döner (bkz. [GoogleSignInRequester]).
 * Bu sayede testler saf JVM'de, fake depoyla koşar.
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val dispatchers: DispatcherProvider,
    private val clearAllUserData: ClearAllUserDataUseCase,
    signInAvailability: GoogleSignInAvailability,
) : MviViewModel<AccountUiState, AccountAction, AccountEffect>(
    AccountUiState(isSignInAvailable = signInAvailability()),
) {

    init {
        viewModelScope.launch {
            accountRepository.session.collectLatest { session ->
                setState { copy(isLoading = false, signedInEmail = session?.email) }
            }
        }
    }

    override fun onAction(action: AccountAction) {
        when (action) {
            AccountAction.SignInClicked -> startSignIn()
            is AccountAction.CredentialReceived -> completeSignIn(action)
            is AccountAction.CredentialFailed -> handleCredentialFailure(action.reason)
            AccountAction.SignOutRequested -> setState { copy(isSignOutDialogVisible = true) }
            AccountAction.ConfirmSignOut -> signOut()
            AccountAction.DismissSignOutDialog -> setState { copy(isSignOutDialogVisible = false) }
            AccountAction.DeleteAccountRequested -> setState { copy(isDeleteAccountDialogVisible = true) }
            AccountAction.ConfirmDeleteAccount -> deleteAccount()
            AccountAction.DismissDeleteAccountDialog ->
                setState { copy(isDeleteAccountDialogVisible = false) }
            AccountAction.DismissError -> setState { copy(signInError = null, exchangeError = null) }
        }
    }

    /**
     * Nonce **düğmeye basıldığında** alınır, ekran açılırken değil.
     *
     * Ön yükleme bir gidiş-dönüşü gizlerdi ama iki bedeli var: hesap ekranını
     * yalnız e-postasını görmek ya da çıkış yapmak için açan kullanıcı bedavaya
     * bir ağ isteği ödeterdi ve nonce'un ömrü iki dakika olduğu için düğmeye
     * geç basan kullanıcıda zaten yeniden çekmek gerekirdi.
     */
    private fun startSignIn() {
        val current = state.value
        // Çift dokunma koruması: akış zaten sürüyorsa yeni bir nonce isteme.
        if (current.isSigningIn || !current.isSignInAvailable) return

        setState { copy(isSigningIn = true, signInError = null, exchangeError = null) }
        launchCatching(
            dispatchers.io,
            onError = { failExchange(AppError.Unknown(it)) },
        ) {
            when (val result = accountRepository.issueNonce()) {
                is AppResult.Success -> sendEffect(AccountEffect.LaunchGoogleSignIn(result.value))
                is AppResult.Failure -> failExchange(result.error)
            }
        }
    }

    private fun completeSignIn(action: AccountAction.CredentialReceived) {
        launchCatching(
            dispatchers.io,
            onError = { failExchange(AppError.Unknown(it)) },
        ) {
            val result = accountRepository.signIn(
                idToken = action.idToken,
                nonce = action.nonce,
                email = action.email,
            )
            when (result) {
                is AppResult.Success -> {
                    // Oturum akışı `signedInEmail`'i zaten güncelliyor; burada
                    // yalnız ilerleme durumu kapanır ve onay gösterilir.
                    setState { copy(isSigningIn = false) }
                    sendEffect(AccountEffect.SignedIn)
                }
                is AppResult.Failure -> failExchange(result.error)
            }
        }
    }

    /**
     * İptal **hata değildir**: kullanıcı kendi vazgeçti. Kırmızı bir mesaj onu
     * "bir şey bozuldu" sanmaya iter.
     */
    private fun handleCredentialFailure(reason: AccountSignInError) {
        setState {
            copy(
                isSigningIn = false,
                signInError = reason.takeIf { it != AccountSignInError.CANCELLED },
            )
        }
    }

    private fun signOut() {
        launchCatching(
            dispatchers.io,
            onError = { failExchange(AppError.Unknown(it)) },
        ) {
            accountRepository.clear()
            setState { copy(isSignOutDialogVisible = false) }
            sendEffect(AccountEffect.SignedOut)
        }
    }

    /**
     * Hesabı ve ilişkili **cihaz** verisini siler (issue #106).
     *
     * Ayarlardaki "tüm verilerimi sil" ile **aynı** use-case çağrılıyor; ikinci
     * bir silme yolu yazmak, `UserDataDeletionCoverageTest`'in koruduğu tek
     * noktayı ikiye bölerdi ve yeni bir depo eklendiğinde biri güncellenip
     * diğeri unutulurdu.
     *
     * Sunucuda silinecek bir hesap kaydı **yok**: backend'de kullanıcı tablosu
     * bulunmuyor, kota sayacı 60 saniyelik pencerede HMAC'lı bir anahtar ve
     * kendiliğinden düşüyor (ADR-0018). Kullanıcıya da bu söyleniyor —
     * "sunucudan da sildik" demek, olmayan bir işi yapmış gibi görünmek olurdu.
     */
    private fun deleteAccount() {
        if (state.value.isDeletingAccount) return
        setState { copy(isDeletingAccount = true) }
        launchCatching(
            dispatchers.io,
            onError = {
                setState { copy(isDeletingAccount = false, isDeleteAccountDialogVisible = false) }
                sendEffect(AccountEffect.AccountDeleteFailed)
            },
        ) {
            clearAllUserData()
            setState { copy(isDeletingAccount = false, isDeleteAccountDialogVisible = false) }
            sendEffect(AccountEffect.AccountDeleted)
        }
    }

    private fun failExchange(error: AppError) {
        setState { copy(isSigningIn = false, exchangeError = error) }
    }
}

package com.fridgewizard.app.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.common.toMessageRes

/**
 * Hesap ekranı (issue #103, ADR-0021).
 *
 * Giriş **isteğe bağlıdır** ve hiçbir işlevi kilitlemez; ekran bunu açıkça
 * yazar. Alt gezinme çubuğunda yeri yoktur (`topLevelDestinations`'a
 * eklenmemiştir), Ayarlar'dan açılan tam ekran bir akıştır.
 *
 * Ekran iki parçadır: burada yalnız ViewModel bağlantısı ve Credential Manager
 * köprüsü vardır; çizim durumsuz [AccountContent] içindedir — üç ekran kapısı
 * (görsel, erişilebilirlik, adaptif) onu Hilt ve Play Hizmetleri olmadan çizer.
 */
@Composable
fun AccountScreen(
    onNavigateBack: () -> Unit,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val signedInMessage = stringResource(R.string.account_signed_in_snackbar)
    val signedOutMessage = stringResource(R.string.account_signed_out_snackbar)
    val deletedMessage = stringResource(R.string.account_deleted_snackbar)
    val deleteFailedMessage = stringResource(R.string.account_delete_failed_snackbar)
    val requestIdToken = rememberGoogleIdTokenRequester()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AccountEffect.LaunchGoogleSignIn -> {
                    when (val result = requestIdToken(effect.nonce)) {
                        is GoogleSignInResult.Success -> viewModel.onAction(
                            AccountAction.CredentialReceived(
                                idToken = result.idToken,
                                email = result.email,
                                nonce = effect.nonce,
                            ),
                        )
                        is GoogleSignInResult.Failure -> viewModel.onAction(
                            AccountAction.CredentialFailed(result.reason),
                        )
                    }
                }
                AccountEffect.SignedIn -> snackbarHostState.showSnackbar(signedInMessage)
                AccountEffect.SignedOut -> snackbarHostState.showSnackbar(signedOutMessage)
                AccountEffect.AccountDeleted -> snackbarHostState.showSnackbar(deletedMessage)
                AccountEffect.AccountDeleteFailed -> snackbarHostState.showSnackbar(deleteFailedMessage)
            }
        }
    }

    AccountContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
    )
}

/** Ekranın durumsuz gövdesi (issue #14). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountContent(
    state: AccountUiState,
    onAction: (AccountAction) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    if (state.isSignOutDialogVisible) {
        SignOutConfirmationDialog(
            onConfirm = { onAction(AccountAction.ConfirmSignOut) },
            onDismiss = { onAction(AccountAction.DismissSignOutDialog) },
        )
    }

    if (state.isDeleteAccountDialogVisible) {
        DeleteAccountConfirmationDialog(
            isDeleting = state.isDeletingAccount,
            onConfirm = { onAction(AccountAction.ConfirmDeleteAccount) },
            onDismiss = { onAction(AccountAction.DismissDeleteAccountDialog) },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.account_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_content_desc),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Konumlandırma en üstte ve koşulsuz: kullanıcı bu ekranı bir kapı
            // sanmamalı. ADR-0006 Karar 4'ün "aç ve kullan" vaadi duruyor.
            Text(
                text = stringResource(R.string.account_optional_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("account_optional_note"),
            )

            when {
                state.isLoading -> Unit

                state.isSignedIn -> SignedInSection(
                    email = requireNotNull(state.signedInEmail),
                    onSignOut = { onAction(AccountAction.SignOutRequested) },
                    onDeleteAccount = { onAction(AccountAction.DeleteAccountRequested) },
                )

                else -> SignedOutSection(
                    isSigningIn = state.isSigningIn,
                    isSignInAvailable = state.isSignInAvailable,
                    onSignIn = { onAction(AccountAction.SignInClicked) },
                )
            }

            AccountErrorMessage(state = state, onDismiss = { onAction(AccountAction.DismissError) })
        }
    }
}

@Composable
private fun SignedInSection(
    email: String,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.account_signed_in_header),
                style = MaterialTheme.typography.titleMedium,
            )
            // E-posta ekranda gösterilir çünkü "giriş yapıldı" tek başına
            // yetersiz bilgidir: birden çok Google hesabı olan kullanıcı hangi
            // hesabı bağladığını göremezdi.
            Text(
                text = email,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("account_email_text"),
            )
        }
    }
    // Çıkış veriyi silmez; görsel ağırlığı yıkıcı eylemle karıştırmamak
    // için ikincil kenarlıklı düğme kullanılır.
    OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.testTag("sign_out_button"),
    ) {
        Text(text = stringResource(R.string.account_sign_out_button))
    }

    // Çıkışın ne olmadığını söyleyen not, çıkış düğmesinin **hemen altında**
    // ve yalnız giriş yapılmışken: çıkış yapamayan bir kullanıcıya çıkışın ne
    // yapmadığını anlatmak gürültü. Önceden ekranın en altında koşulsuz
    // duruyordu ve silme düğmesi eklenince ondan **sonra** kalıyordu — yani
    // kullanıcıyı, hemen yukarıda duran düğme için Ayarlar'a yolluyordu
    // (issue #106).
    Text(
        text = stringResource(R.string.account_deletion_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("account_deletion_note"),
    )

    // Hesap silme (issue #106). Play politikası hesap açan uygulamalardan
    // **kolayca bulunur** bir silme yolu istiyor. Ayarlardaki "tüm verilerimi
    // sil" teknik olarak aynı işi yapıyor ama kullanıcı hesabını silmeyi hesap
    // ekranında arar ve "bir ekran ötede" kolayca bulunur sayılmaz.
    Text(
        text = stringResource(R.string.account_delete_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
    Button(
        onClick = onDeleteAccount,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.testTag("delete_account_button"),
    ) {
        Text(text = stringResource(R.string.account_delete_button))
    }
}

@Composable
private fun SignedOutSection(
    isSigningIn: Boolean,
    isSignInAvailable: Boolean,
    onSignIn: () -> Unit,
) {
    Text(
        text = stringResource(R.string.account_benefit_note),
        style = MaterialTheme.typography.bodyMedium,
    )

    if (!isSignInAvailable) {
        // Debug derlemesinde sunucu belirteç uçlarını yayımlamıyor. Mock'lanmış
        // bir giriş, çalışmayan bir şeyi çalışıyor gibi göstermek olurdu.
        Text(
            text = stringResource(R.string.account_unavailable_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("account_unavailable_note"),
        )
        return
    }

    // Marka düğmesi kendi metnini taşır ve kılavuz gereği değiştirilemez;
    // "giriş yapılıyor" durumu bu yüzden düğmenin içinde değil, altında ayrı
    // bir satırda gösterilir ve düğme devre dışı bırakılır.
    GoogleSignInButton(
        onClick = onSignIn,
        enabled = !isSigningIn,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("google_sign_in_button"),
    )
    if (isSigningIn) {
        Text(
            text = stringResource(R.string.account_signing_in_button),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("account_signing_in_text"),
        )
    }
}

/**
 * Hata iki kaynaktan gelebilir ve ikisi de aynı yerde gösterilir; kullanıcı
 * için "giriş olmadı" tek bir olaydır.
 *
 * İptal burada **hiç görünmez** — ViewModel onu duruma yazmıyor.
 */
@Composable
private fun AccountErrorMessage(state: AccountUiState, onDismiss: () -> Unit) {
    val messageRes = state.signInError?.toMessageRes()
        ?: state.exchangeError?.toMessageRes()
        ?: return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("account_error_text"),
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("account_error_dismiss"),
            ) {
                Text(text = stringResource(R.string.account_error_dismiss))
            }
        }
    }
}

/**
 * Çıkış onayı. Metin, çıkışın cihazdaki veriyi **silmediğini** açıkça söyler:
 * kullanıcı "çıkış" ile "verilerimi sil" arasındaki farkı bilmeli, yoksa
 * ikisinden birini yanlış beklentiyle seçer.
 */
@Composable
private fun SignOutConfirmationDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.account_sign_out_dialog_title)) },
        text = { Text(text = stringResource(R.string.account_sign_out_dialog_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("sign_out_confirm"),
            ) {
                Text(text = stringResource(R.string.account_sign_out_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.account_sign_out_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("sign_out_dialog"),
    )
}

/**
 * Hesap silme onayı (issue #106).
 *
 * Metin **ne silindiğini ve ne silinmediğini** tek tek sayıyor: Play politikası
 * geri alınamaz bir silme istiyor ama kullanıcıya "Google hesabınızı da
 * sildik" izlenimi vermek yanlış olurdu — silinen şey bu cihazdaki oturum ve
 * veridir. Sunucuda silinecek bir hesap kaydı yok; backend'de kullanıcı tablosu
 * bulunmuyor (ADR-0018).
 */
@Composable
private fun DeleteAccountConfirmationDialog(
    isDeleting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        title = { Text(text = stringResource(R.string.account_delete_dialog_title)) },
        text = { Text(text = stringResource(R.string.account_delete_dialog_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isDeleting,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("delete_account_confirm"),
            ) {
                Text(text = stringResource(R.string.account_delete_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDeleting) {
                Text(text = stringResource(R.string.account_delete_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("delete_account_dialog"),
    )
}

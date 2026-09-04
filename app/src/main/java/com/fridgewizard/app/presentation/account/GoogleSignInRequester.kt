package com.fridgewizard.app.presentation.account

import android.content.Context
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.fridgewizard.app.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Credential Manager çağrısının **tek** bulunduğu yer (issue #103, ADR-0021).
 *
 * `androidx.credentials` importlarının tamamı bu dosyada tutulur. Sebebi
 * mimari değil, test edilebilirlik: `CredentialManager.getCredential()` sistem
 * diyaloğu açtığı için Activity context ister; `AccountViewModel` Context
 * tutsaydı hem `@HiltViewModel` ile enjekte edilemez hem de ViewModel testleri
 * Robolectric'e mahkûm olurdu. Bu sarmalayıcı sayesinde ViewModel yalnız
 * [GoogleSignInResult] görür ve testleri saf JVM'de koşar.
 *
 * Aynı gerekçe durumsuz `AccountContent` için de geçerli: üç ekran kapısı
 * (görsel, erişilebilirlik, adaptif) onu Credential Manager kurmadan çizer.
 */
sealed interface GoogleSignInResult {
    data class Success(val idToken: String, val email: String) : GoogleSignInResult
    data class Failure(val reason: AccountSignInError) : GoogleSignInResult
}

/**
 * `GetSignInWithGoogleOption` kullanılır, `GetGoogleIdOption` **değil**.
 *
 * İkincisi "bir hesapla sessizce devam et" akışı içindir ve
 * `filterByAuthorizedAccounts` / `setAutoSelectEnabled` sunar. Bu üründe giriş
 * isteğe bağlı ve nadir: kullanıcı bilinçli olarak düğmeye basıyor. Otomatik
 * seçim, kullanıcının hangi hesapla giriş yaptığını görmeden giriş yapması
 * demek olurdu ve "giriş isteğe bağlıdır" konumlandırmasıyla çelişirdi.
 *
 * [nonce] sunucudan gelir ve **birebir** geçilir; istemcide hash'lenmez.
 * Hash'lenseydi sunucunun karşılaştıracağı değerin de hash olması gerekirdi ve
 * iki taraflı, gereksiz bir sözleşme doğardı.
 */
@Composable
internal fun rememberGoogleIdTokenRequester(): suspend (String) -> GoogleSignInResult {
    // Sistem diyaloğu Activity context ister; uygulama context'iyle
    // gösterilemez. `LocalActivity` activity-compose 1.10'dan beri var
    // (bu depoda 1.13.0). Compose önizlemesi gibi Activity'siz bağlamlarda
    // null gelir; orada zaten diyalog açılamaz, çağrı sağlayıcı hatasına düşer.
    val activity = LocalActivity.current
    val context: Context = activity ?: LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val serverClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID

    return remember(credentialManager, serverClientId) {
        { nonce: String ->
            requestGoogleIdToken(credentialManager, context, serverClientId, nonce)
        }
    }
}

internal suspend fun requestGoogleIdToken(
    credentialManager: CredentialManager,
    context: Context,
    serverClientId: String,
    nonce: String,
): GoogleSignInResult = try {
    val option = GetSignInWithGoogleOption.Builder(serverClientId)
        .setNonce(nonce)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()

    val response = credentialManager.getCredential(context, request)
    val credential = response.credential
    if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        // `createFrom` **kendi istisnasını** fırlatır ve o
        // `GetCredentialException` hiyerarşisinde değildir; aşağıdaki dallar
        // onu yakalamaz. Genelde kütüphane sürümü ile sağlayıcının döndürdüğü
        // veri biçiminin ayrışmasında görülür (Google rehberi bunu ayrıca
        // ele almayı şart koşuyor).
        val googleCredential = try {
            GoogleIdTokenCredential.createFrom(credential.data)
        } catch (_: GoogleIdTokenParsingException) {
            return GoogleSignInResult.Failure(AccountSignInError.UNKNOWN)
        }
        GoogleSignInResult.Success(
            idToken = googleCredential.idToken,
            // `id` alanı hesabın e-postasıdır. ID token'ın yükünü istemcide
            // ayrıştırmıyoruz: JWT çözümlemesi istemcide bir güvenlik sınırı
            // değildir ve sunucu zaten `sub`'ı doğruluyor.
            email = googleCredential.id,
        )
    } else {
        GoogleSignInResult.Failure(AccountSignInError.UNKNOWN)
    }
} catch (_: GetCredentialCancellationException) {
    GoogleSignInResult.Failure(AccountSignInError.CANCELLED)
} catch (_: NoCredentialException) {
    GoogleSignInResult.Failure(AccountSignInError.NO_ACCOUNT)
} catch (_: GetCredentialProviderConfigurationException) {
    GoogleSignInResult.Failure(AccountSignInError.PROVIDER_UNAVAILABLE)
} catch (_: GetCredentialUnsupportedException) {
    GoogleSignInResult.Failure(AccountSignInError.UNSUPPORTED)
} catch (_: GetCredentialInterruptedException) {
    GoogleSignInResult.Failure(AccountSignInError.TRANSIENT)
} catch (_: GetCredentialException) {
    GoogleSignInResult.Failure(AccountSignInError.UNKNOWN)
}

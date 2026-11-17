package com.fridgewizard.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AuthNonceApi
import com.fridgewizard.app.data.remote.auth.CredentialStateCleaner
import com.fridgewizard.app.data.remote.auth.IntegrityUnavailableException
import com.fridgewizard.app.data.remote.auth.asTransportFailure
import com.fridgewizard.app.data.remote.toAppError
import com.fridgewizard.app.domain.repository.AccountRepository
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Hesap oturumu deposu (issue #103, ADR-0021).
 *
 * Adı `DataStore…` değil çünkü tek bir kaynağa yaslanmıyor: giriş doğası gereği
 * hem ağ (nonce alma, belirteç takası) hem kalıcılık (oturum kaydı) işidir ve
 * ikisini ayırmak, çağıranın sırayı elle kurmasını gerektirirdi.
 *
 * Kullandığı DataStore **`user_preferences` değildir**; ayrı bir dosyadır
 * (bkz. `DataModule`). Aynı dosyada olsaydı `UserPreferencesRepository.clear()`
 * — tüm anahtarları silen çağrı — oturumu da sahibinin haberi olmadan silerdi
 * ve silme akışının sahipliği belirsizleşirdi.
 */
class DefaultAccountRepository(
    private val dataStore: DataStore<Preferences>,
    private val tokenManager: AccessTokenManager,
    private val nonceApi: AuthNonceApi,
    private val credentialStateCleaner: CredentialStateCleaner,
) : AccountRepository {

    override val session: Flow<AccountSession?> = dataStore.data.map { preferences ->
        preferences[KEY_ACCOUNT_EMAIL]?.takeIf { it.isNotBlank() }?.let(::AccountSession)
    }

    override suspend fun issueNonce(): AppResult<String> = runRemote {
        AppResult.success(nonceApi.nonce().nonce)
    }

    override suspend fun signIn(idToken: String, nonce: String, email: String): AppResult<Unit> =
        runRemote {
            // Önce takas, sonra kayıt: sunucu token'ı reddederse cihazda "giriş
            // yapıldı" yazmamalı. Ters sırada, başarısız bir girişten sonra
            // uygulama kullanıcıya olmayan bir oturum gösterirdi.
            tokenManager.signIn(idToken, nonce)
            dataStore.edit { preferences -> preferences[KEY_ACCOUNT_EMAIL] = email }
            AppResult.success(Unit)
        }

    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.remove(KEY_ACCOUNT_EMAIL) }
        tokenManager.clear()
        // Sağlayıcı tarafındaki hatırlama da temizlenir; yoksa kullanıcı çıkış
        // yapıp tekrar girmek istediğinde hesap seçme ekranı hiç gelmez ve
        // hesap değiştiremez (Google Credential Manager rehberi, çıkış adımı).
        credentialStateCleaner.clear()
    }

    /**
     * Taşıma istisnalarını ortak modele çevirir; sınıflandırma
     * `TransportErrors` ile ortaktır, yani aynı ağ olayı hesap ekranında da
     * tarif ekranındaki gibi görünür.
     *
     * `IntegrityUnavailableException` ayrı ele alınır: Play Hizmetleri eksik
     * olması bir ağ hatası değil, cihaz eksikliğidir ve kullanıcıya "internet
     * yok" demek yanlış yönlendirme olurdu.
     *
     * İptal ilk sırada: `CancellationException` bir hata **değil**, çağıranın
     * "bu işi bırak" demesidir. `AppResult.failure`'a çevrilseydi ekran
     * kapanırken kullanıcıya hata gösterilir ve üst koroutinin iptali
     * yutulurdu (yapısal eşzamanlılık bozulur).
     *
     * Son dal da genel `Unknown` değil, `asTransportFailure` üzerinden gider:
     * `issueNonce`/`signIn` interceptor'sız gittiği için `HttpException` (403,
     * 429) ve `SerializationException` buraya ham geliyor. Tek tek ele almak
     * yerine aynı huniye verilir; sınıflandırma böylece tek yerde kalır.
     */
    private inline fun <T> runRemote(block: () -> AppResult<T>): AppResult<T> = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: IntegrityUnavailableException) {
        AppResult.failure(AppError.Unauthorized)
    } catch (error: IOException) {
        AppResult.failure(error.toAppError())
    } catch (error: Exception) {
        AppResult.failure(error.asTransportFailure().toAppError())
    }

    companion object {
        val KEY_ACCOUNT_EMAIL = stringPreferencesKey("account_email")
    }
}

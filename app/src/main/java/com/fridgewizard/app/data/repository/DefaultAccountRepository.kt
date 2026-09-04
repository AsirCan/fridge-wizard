package com.fridgewizard.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AuthNonceApi
import com.fridgewizard.app.domain.repository.AccountRepository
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
) : AccountRepository {

    override val session: Flow<AccountSession?> = dataStore.data.map { preferences ->
        preferences[KEY_ACCOUNT_EMAIL]?.takeIf { it.isNotBlank() }?.let(::AccountSession)
    }

    override suspend fun issueNonce(): String = nonceApi.nonce().nonce

    override suspend fun signIn(idToken: String, nonce: String, email: String) {
        // Önce takas, sonra kayıt: sunucu token'ı reddederse cihazda "giriş
        // yapıldı" yazmamalı. Ters sırada, başarısız bir girişten sonra
        // uygulama kullanıcıya olmayan bir oturum gösterirdi.
        tokenManager.signIn(idToken, nonce)
        dataStore.edit { preferences -> preferences[KEY_ACCOUNT_EMAIL] = email }
    }

    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.remove(KEY_ACCOUNT_EMAIL) }
        tokenManager.clear()
    }

    companion object {
        val KEY_ACCOUNT_EMAIL = stringPreferencesKey("account_email")
    }
}

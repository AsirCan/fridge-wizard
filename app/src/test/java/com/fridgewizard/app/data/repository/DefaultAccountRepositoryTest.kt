package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AuthNonceApi
import com.fridgewizard.app.data.remote.auth.AuthNonceResponseDto
import com.fridgewizard.app.data.remote.auth.AuthTokenResponseDto
import com.fridgewizard.app.testing.InMemoryPreferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hesap oturumu deposu (issue #103, ADR-0021).
 *
 * En kritik davranış sıralamadır: sunucu token'ı reddederse cihazda "giriş
 * yapıldı" yazmamalı.
 */
class DefaultAccountRepositoryTest {

    private val dataStore = InMemoryPreferencesDataStore()

    private fun repository(
        exchangeFails: Boolean = false,
        nonceFails: Boolean = false,
    ): Pair<DefaultAccountRepository, AccessTokenManager> {
        val tokenManager = AccessTokenManager(
            integrityTokenProvider = { "butunluk-belirteci" },
            authApi = { request ->
                if (exchangeFails) throw IOException("takas reddedildi")
                lastExchangedGoogleToken = request.googleIdToken
                lastExchangedNonce = request.nonce
                AuthTokenResponseDto(accessToken = "erisim-belirteci", expiresInSeconds = 900)
            },
        )
        val nonceApi = AuthNonceApi {
            if (nonceFails) throw IOException("nonce alınamadı")
            AuthNonceResponseDto(nonce = "sunucudan-gelen-nonce", expiresInSeconds = 120)
        }
        return DefaultAccountRepository(
            dataStore,
            tokenManager,
            nonceApi,
            credentialStateCleaner = { credentialStateCleared++ },
        ) to tokenManager
    }

    /** Çıkışta sağlayıcı durumunun temizlendiğini sabitler (issue #103). */
    private var credentialStateCleared = 0

    private var lastExchangedGoogleToken: String? = null
    private var lastExchangedNonce: String? = null

    @Test
    fun `baslangicta oturum yoktur`() = runTest {
        val (repository, _) = repository()
        assertNull(repository.session.first())
    }

    @Test
    fun `giris oturumu kalici hale getirir`() = runTest {
        val (repository, _) = repository()

        repository.signIn("id-token", "nonce-1", "ornek@gmail.com")

        assertEquals(AccountSession("ornek@gmail.com"), repository.session.first())
    }

    @Test
    fun `giris ID token ve nonce'u takasa gecirir`() = runTest {
        val (repository, _) = repository()

        repository.signIn("id-token", "nonce-1", "ornek@gmail.com")

        assertEquals("id-token", lastExchangedGoogleToken)
        assertEquals("nonce-1", lastExchangedNonce)
    }




    @Test
    fun `nonce sunucudan alinir`() = runTest {
        val (repository, _) = repository()

        val result = repository.issueNonce()

        assertTrue(result is AppResult.Success)
        assertEquals("sunucudan-gelen-nonce", (result as AppResult.Success).value)
    }

    @Test
    fun `nonce ag hatasi AppError olarak doner`() = runTest {
        // Ham istisna `presentation` katmanına çıkmaz; diğer uzak depolarla
        // aynı sözleşme (AppResult + AppError).
        val (repository, _) = repository(nonceFails = true)

        val result = repository.issueNonce()

        assertEquals(AppResult.failure(AppError.Network), result)
    }

    @Test
    fun `takas basarisizsa oturum yazilmaz`() = runTest {
        // Ters sırada yazılsaydı, başarısız bir girişten sonra uygulama
        // kullanıcıya olmayan bir oturum gösterirdi.
        val (repository, _) = repository(exchangeFails = true)

        val result = repository.signIn("id-token", "nonce-1", "ornek@gmail.com")

        assertEquals(AppResult.failure(AppError.Network), result)
        assertNull("başarısız giriş oturum bırakmamalı", repository.session.first())
    }

    @Test
    fun `cikis oturumu ve belirteci temizler`() = runTest {
        val (repository, tokenManager) = repository()
        repository.signIn("id-token", "nonce-1", "ornek@gmail.com")
        // Ön koşul: takas sonrası belirteç bellekte.
        assertEquals("erisim-belirteci", tokenManager.accessToken())

        repository.clear()

        assertNull("oturum silinmeli", repository.session.first())
        // Belirteç de düşmeli; düşmeseydi uygulama 15 dakika daha "o hesap"
        // olarak konuşurdu. Yeni çağrı yeniden takas yapar ve bu kez
        // googleIdToken taşımaz.
        lastExchangedGoogleToken = null
        tokenManager.accessToken()
        assertNull("çıkıştan sonra takas hesapsız olmalı", lastExchangedGoogleToken)
    }

    /**
     * Çıkış sağlayıcıdaki hatırlamayı da temizlemeli.
     *
     * Temizlenmezse kullanıcı çıkış yapıp tekrar girmek istediğinde hesap
     * seçme ekranı gelmez ve **hesap değiştiremez** — birden çok Google hesabı
     * olan kullanıcı için akış kilitlenir (Google Credential Manager rehberi).
     */
    @Test
    fun `cikis saglayici durumunu da temizler`() = runTest {
        val (repository, _) = repository()
        repository.signIn("id-token", "nonce-1", "ornek@gmail.com")

        repository.clear()

        assertEquals("clearCredentialState bir kez çağrılmalı", 1, credentialStateCleared)
    }
}

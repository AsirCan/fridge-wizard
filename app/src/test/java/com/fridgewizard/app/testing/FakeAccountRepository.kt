package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.domain.repository.AccountRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi hesap oturumu deposu (issue #103). */
class FakeAccountRepository(
    initialSession: AccountSession? = null,
    /** Ağ hatası senaryosu: nonce çağrısı patlar. */
    private val failOnNonce: Boolean = false,
    /** Sunucu token'ı reddetti senaryosu. */
    private val failOnSignIn: Boolean = false,
    private val nonce: String = "test-nonce",
) : AccountRepository {

    private val _session = MutableStateFlow(initialSession)

    override val session: Flow<AccountSession?> = _session

    val currentSession: AccountSession? get() = _session.value

    /** Kaç kez nonce istendiğini sayar; ön yükleme davranışı testlerde ölçülür. */
    var nonceRequestCount: Int = 0
        private set

    var lastSignInArgs: Triple<String, String, String>? = null
        private set

    var clearCount: Int = 0
        private set

    override suspend fun issueNonce(): String {
        nonceRequestCount++
        if (failOnNonce) throw IOException("nonce alınamadı")
        return nonce
    }

    override suspend fun signIn(idToken: String, nonce: String, email: String) {
        lastSignInArgs = Triple(idToken, nonce, email)
        if (failOnSignIn) throw IOException("takas reddedildi")
        _session.value = AccountSession(email)
    }

    override suspend fun clear() {
        clearCount++
        _session.value = null
    }
}

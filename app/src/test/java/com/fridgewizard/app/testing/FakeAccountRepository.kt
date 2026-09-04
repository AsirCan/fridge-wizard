package com.fridgewizard.app.testing

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi hesap oturumu deposu (issue #103). */
class FakeAccountRepository(
    initialSession: AccountSession? = null,
    /** Nonce çağrısı hata döndürür. */
    private val nonceError: AppError? = null,
    /** Sunucu token'ı reddetti senaryosu. */
    private val signInError: AppError? = null,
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

    override suspend fun issueNonce(): AppResult<String> {
        nonceRequestCount++
        return nonceError?.let { AppResult.failure(it) } ?: AppResult.success(nonce)
    }

    override suspend fun signIn(idToken: String, nonce: String, email: String): AppResult<Unit> {
        lastSignInArgs = Triple(idToken, nonce, email)
        signInError?.let { return AppResult.failure(it) }
        _session.value = AccountSession(email)
        return AppResult.success(Unit)
    }

    override suspend fun clear() {
        clearCount++
        _session.value = null
    }
}

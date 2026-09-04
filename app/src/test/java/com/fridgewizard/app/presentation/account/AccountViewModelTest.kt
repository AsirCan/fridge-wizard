package com.fridgewizard.app.presentation.account

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.testing.FakeAccountRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Hesap ekranı ViewModel'i (issue #103, ADR-0021).
 *
 * Credential Manager hiç kurulmaz: ViewModel onu görmüyor, akış effect/action
 * üzerinden yürüyor. Bu yüzden testler saf JVM'de koşar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repository: FakeAccountRepository = FakeAccountRepository(),
        available: Boolean = true,
    ) = AccountViewModel(
        accountRepository = repository,
        dispatchers = TestDispatcherProvider(testDispatcher),
        signInAvailability = { available },
    )

    @Test
    fun `oturum akisi duruma yansir`() = runTest {
        val repository = FakeAccountRepository(AccountSession("ornek@gmail.com"))
        val viewModel = createViewModel(repository)

        advanceUntilIdle()

        assertEquals("ornek@gmail.com", viewModel.state.value.signedInEmail)
        assertTrue(viewModel.state.value.isSignedIn)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `giris nonce alip effect yayar`() = runTest {
        val repository = FakeAccountRepository(nonce = "n-1")
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<AccountEffect>()
        val job = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(AccountAction.SignInClicked)
        advanceUntilIdle()

        assertEquals(listOf(AccountEffect.LaunchGoogleSignIn("n-1")), effects)
        assertTrue(viewModel.state.value.isSigningIn)
        job.cancel()
    }

    @Test
    fun `cift dokunma ikinci nonce istemez`() = runTest {
        val repository = FakeAccountRepository()
        val viewModel = createViewModel(repository)

        viewModel.onAction(AccountAction.SignInClicked)
        viewModel.onAction(AccountAction.SignInClicked)
        advanceUntilIdle()

        assertEquals("ikinci dokunma yok sayılmalı", 1, repository.nonceRequestCount)
    }

    @Test
    fun `giris kullanilamazken nonce istenmez`() = runTest {
        // GOOGLE_WEB_CLIENT_ID tanımsız derleme: özellik kapalı, ağa çıkılmaz.
        val repository = FakeAccountRepository()
        val viewModel = createViewModel(repository, available = false)

        viewModel.onAction(AccountAction.SignInClicked)
        advanceUntilIdle()

        assertEquals(0, repository.nonceRequestCount)
        assertFalse(viewModel.state.value.isSigningIn)
    }

    @Test
    fun `nonce hatasi durumu hataya cevirir`() = runTest {
        val repository = FakeAccountRepository(nonceError = AppError.Network)
        val viewModel = createViewModel(repository)

        viewModel.onAction(AccountAction.SignInClicked)
        advanceUntilIdle()

        assertEquals(AppError.Network, viewModel.state.value.exchangeError)
        assertFalse("ilerleme kapanmalı", viewModel.state.value.isSigningIn)
    }

    @Test
    fun `basarili kimlik bilgisi oturumu acar`() = runTest {
        val repository = FakeAccountRepository()
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<AccountEffect>()
        val job = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(
            AccountAction.CredentialReceived("id-token", "ornek@gmail.com", "n-1"),
        )
        advanceUntilIdle()

        assertEquals(Triple("id-token", "n-1", "ornek@gmail.com"), repository.lastSignInArgs)
        assertEquals("ornek@gmail.com", viewModel.state.value.signedInEmail)
        assertTrue(effects.contains(AccountEffect.SignedIn))
        job.cancel()
    }

    @Test
    fun `takas hatasi oturum acmaz`() = runTest {
        val repository = FakeAccountRepository(signInError = AppError.Unauthorized)
        val viewModel = createViewModel(repository)

        viewModel.onAction(
            AccountAction.CredentialReceived("id-token", "ornek@gmail.com", "n-1"),
        )
        advanceUntilIdle()

        assertEquals(AppError.Unauthorized, viewModel.state.value.exchangeError)
        assertNull(viewModel.state.value.signedInEmail)
    }

    /**
     * İptal **hata değildir**: kullanıcı kendi vazgeçti. Kırmızı bir mesaj onu
     * "bir şey bozuldu" sanmaya iter.
     */
    @Test
    fun `iptal hata gostermez`() = runTest {
        val viewModel = createViewModel()

        viewModel.onAction(AccountAction.SignInClicked)
        advanceUntilIdle()
        viewModel.onAction(AccountAction.CredentialFailed(AccountSignInError.CANCELLED))
        advanceUntilIdle()

        assertNull("iptal hata olarak gösterilmemeli", viewModel.state.value.signInError)
        assertFalse(viewModel.state.value.isSigningIn)
    }

    @Test
    fun `hesap yok hatasi gosterilir`() = runTest {
        val viewModel = createViewModel()

        viewModel.onAction(AccountAction.CredentialFailed(AccountSignInError.NO_ACCOUNT))
        advanceUntilIdle()

        assertEquals(AccountSignInError.NO_ACCOUNT, viewModel.state.value.signInError)
    }

    @Test
    fun `cikis onay diyalogundan sonra yapilir`() = runTest {
        val repository = FakeAccountRepository(AccountSession("ornek@gmail.com"))
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<AccountEffect>()
        val job = launch { viewModel.effects.toList(effects) }
        advanceUntilIdle()

        viewModel.onAction(AccountAction.SignOutRequested)
        assertTrue(viewModel.state.value.isSignOutDialogVisible)

        viewModel.onAction(AccountAction.ConfirmSignOut)
        advanceUntilIdle()

        assertEquals(1, repository.clearCount)
        assertNull(viewModel.state.value.signedInEmail)
        assertFalse(viewModel.state.value.isSignOutDialogVisible)
        assertTrue(effects.contains(AccountEffect.SignedOut))
        job.cancel()
    }

    @Test
    fun `diyalog vazgecince cikis yapilmaz`() = runTest {
        val repository = FakeAccountRepository(AccountSession("ornek@gmail.com"))
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(AccountAction.SignOutRequested)
        viewModel.onAction(AccountAction.DismissSignOutDialog)
        advanceUntilIdle()

        assertEquals(0, repository.clearCount)
        assertEquals("ornek@gmail.com", viewModel.state.value.signedInEmail)
    }

    @Test
    fun `hata kapatilabilir`() = runTest {
        val repository = FakeAccountRepository(nonceError = AppError.Network)
        val viewModel = createViewModel(repository)
        viewModel.onAction(AccountAction.SignInClicked)
        advanceUntilIdle()

        viewModel.onAction(AccountAction.DismissError)

        assertNull(viewModel.state.value.exchangeError)
        assertNull(viewModel.state.value.signInError)
    }
}

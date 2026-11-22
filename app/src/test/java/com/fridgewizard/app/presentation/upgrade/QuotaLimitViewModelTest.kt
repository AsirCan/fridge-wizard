package com.fridgewizard.app.presentation.upgrade

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.model.SubscriptionPlan
import com.fridgewizard.app.domain.repository.SubscriptionCatalogResult
import com.fridgewizard.app.domain.usecase.CalculateUpgradeOfferUseCase
import com.fridgewizard.app.testing.FakeAccountRepository
import com.fridgewizard.app.testing.FakeFeatureFlagRepository
import com.fridgewizard.app.testing.FakeRecipeQuotaRepository
import com.fridgewizard.app.testing.FakeSubscriptionCatalogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [QuotaLimitViewModel] testleri (issue #204).
 *
 * İki iddia özellikle korunuyor: bayrak kapalıyken kota akışına **hiç** abone
 * olunmaması (gereksiz veri erişimi ve gizli yüzey doğurmaması için) ve
 * katalog hatasının fiyat göstermeyen "kullanılamaz" hâline dönüşmesi.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuotaLimitViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    /** Varsayılan: iki planlı, hesaplanabilir bir katalog. */
    private val catalog = FakeSubscriptionCatalogRepository(
        result = SubscriptionCatalogResult.Success(plans()),
    )

    private fun quota(used: Int = 30, limit: Int = 30) = RecipeQuota(
        used = used,
        limit = limit,
        resetsAtEpochMillis = 0L,
    )

    private fun plans() = listOf(
        SubscriptionPlan(
            productId = "quota_yearly",
            period = BillingPeriod.YEARLY,
            priceAmountMicros = 299_990_000L,
            currencyCode = "TRY",
        ),
        SubscriptionPlan(
            productId = "quota_monthly",
            period = BillingPeriod.MONTHLY,
            priceAmountMicros = 41_990_000L,
            currencyCode = "TRY",
        ),
    )

    private fun enabledFlags() = FakeFeatureFlagRepository(initialQuotaUpgradeEnabled = true)

    private fun createViewModel(
        flagRepository: FakeFeatureFlagRepository = enabledFlags(),
        quotaSource: FakeRecipeQuotaRepository = FakeRecipeQuotaRepository(initialQuota = quota()),
        catalogSource: FakeSubscriptionCatalogRepository = catalog,
        accountSource: FakeAccountRepository = FakeAccountRepository(),
        savedState: SavedStateHandle = SavedStateHandle(),
        signInAvailable: Boolean = true,
    ) = QuotaLimitViewModel(
        featureFlags = flagRepository,
        quotaRepository = quotaSource,
        catalogRepository = catalogSource,
        calculateUpgradeOffer = CalculateUpgradeOfferUseCase(),
        accountRepository = accountSource,
        savedState = savedState,
        signInAvailability = { signInAvailable },
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `bayrak kapaliyken kota olsa da gizli kalir ve kaynaklara dokunulmaz`() =
        runTest(testDispatcher) {
            val quotaSource = FakeRecipeQuotaRepository(initialQuota = quota())
            val viewModel = createViewModel(
                flagRepository = FakeFeatureFlagRepository(),
                quotaSource = quotaSource,
            )
            advanceUntilIdle()

            assertEquals(QuotaLimitUiState.Hidden, viewModel.state.value)
            assertEquals(0, catalog.loadCount)
            assertEquals(0, quotaSource.subscriptionCount)
        }

    @Test
    fun `bayrak acikken kota yoksa gizli kalir ve katalog yuklenmez`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel(
                quotaSource = FakeRecipeQuotaRepository(initialQuota = null),
            )
            advanceUntilIdle()

            assertEquals(QuotaLimitUiState.Hidden, viewModel.state.value)
            assertEquals(0, catalog.loadCount)
        }

    @Test
    fun `bayrak acikken kota dolu degilse gizli kalir ve katalog yuklenmez`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel(
                quotaSource = FakeRecipeQuotaRepository(initialQuota = quota(used = 23, limit = 30)),
            )
            advanceUntilIdle()

            assertEquals(QuotaLimitUiState.Hidden, viewModel.state.value)
            assertEquals(0, catalog.loadCount)
        }

    @Test
    fun `kota sonradan doluluktan cikarsa yuzey gizlenir`() = runTest(testDispatcher) {
        val quotaSource = FakeRecipeQuotaRepository(initialQuota = quota(used = 30, limit = 30))
        val viewModel = createViewModel(quotaSource = quotaSource)
        advanceUntilIdle()
        assertTrue(viewModel.state.value is QuotaLimitUiState.Ready)

        quotaSource.setQuota(quota(used = 0, limit = 30))
        advanceUntilIdle()

        assertEquals(QuotaLimitUiState.Hidden, viewModel.state.value)
    }

    @Test
    fun `kota sonradan dolarsa teklif yuklenir`() = runTest(testDispatcher) {
        val quotaSource = FakeRecipeQuotaRepository(initialQuota = quota(used = 29, limit = 30))
        val viewModel = createViewModel(quotaSource = quotaSource)
        advanceUntilIdle()
        assertEquals(QuotaLimitUiState.Hidden, viewModel.state.value)
        assertEquals(0, catalog.loadCount)

        quotaSource.setQuota(quota(used = 30, limit = 30))
        advanceUntilIdle()

        assertEquals(1, catalog.loadCount)
        assertTrue(viewModel.state.value is QuotaLimitUiState.Ready)
    }

    @Test
    fun `bayrak acik ve kota doluyken yillik teklif hazir olur`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value as QuotaLimitUiState.Ready
        assertEquals(quota(), state.quota)
        assertEquals(40, state.offer.savingsPercent)
        assertEquals(BillingPeriod.YEARLY, state.selectedPeriod)
        assertEquals("quota_yearly", state.selectedProductId)
    }

    @Test
    fun `cevrimdisi katalog cevrimdisi nedeni gosterir`() = runTest(testDispatcher) {
        val viewModel = createViewModel(
            catalogSource = FakeSubscriptionCatalogRepository(result = SubscriptionCatalogResult.Offline),
        )
        advanceUntilIdle()

        val state = viewModel.state.value as QuotaLimitUiState.Unavailable
        assertEquals(CatalogUnavailableReason.Offline, state.reason)
        assertEquals(quota(), state.quota)
    }

    @Test
    fun `magaza kullanilamazsa ilgili neden gosterilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel(
            catalogSource = FakeSubscriptionCatalogRepository(
                result = SubscriptionCatalogResult.BillingUnavailable,
            ),
        )
        advanceUntilIdle()

        val state = viewModel.state.value as QuotaLimitUiState.Unavailable
        assertEquals(CatalogUnavailableReason.BillingUnavailable, state.reason)
    }

    @Test
    fun `beklenmeyen katalog hatasi hata nedeni gosterir`() = runTest(testDispatcher) {
        val viewModel = createViewModel(
            catalogSource = FakeSubscriptionCatalogRepository(result = SubscriptionCatalogResult.Error),
        )
        advanceUntilIdle()

        val state = viewModel.state.value as QuotaLimitUiState.Unavailable
        assertEquals(CatalogUnavailableReason.Error, state.reason)
    }

    /**
     * Teklif iki planı karşılaştırır; yalnız aylık plan geldiğinde
     * "yıllık indirim" uydurmak yerine fiyat hiç gösterilmez.
     */
    @Test
    fun `yalniz aylik plan varsa teklif kurulamaz`() = runTest(testDispatcher) {
        val viewModel = createViewModel(
            catalogSource = FakeSubscriptionCatalogRepository(
                result = SubscriptionCatalogResult.Success(
                    plans().filter { it.period == BillingPeriod.MONTHLY },
                ),
            ),
        )
        advanceUntilIdle()

        val state = viewModel.state.value as QuotaLimitUiState.Unavailable
        assertEquals(CatalogUnavailableReason.Error, state.reason)
    }

    @Test
    fun `aylik plan secimi duruma ve urun kimligine yansir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(QuotaLimitAction.SelectPlan(BillingPeriod.MONTHLY))

        val state = viewModel.state.value as QuotaLimitUiState.Ready
        assertEquals(BillingPeriod.MONTHLY, state.selectedPeriod)
        assertEquals("quota_monthly", state.selectedProductId)
    }

    @Test
    fun `abone ol secili urun icin satin alma effecti yayinlar`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val effects = mutableListOf<QuotaLimitEffect>()
        val job = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(QuotaLimitAction.Subscribe)
        advanceUntilIdle()

        assertEquals(
            listOf<QuotaLimitEffect>(QuotaLimitEffect.StartPurchase("quota_yearly")),
            effects,
        )
        job.cancel()
    }

    @Test
    fun `cevrimdisi sonrasi yeniden deneme teklifi getirir`() = runTest(testDispatcher) {
        val catalogSource = FakeSubscriptionCatalogRepository(result = SubscriptionCatalogResult.Offline)
        val viewModel = createViewModel(catalogSource = catalogSource)
        advanceUntilIdle()
        assertTrue(viewModel.state.value is QuotaLimitUiState.Unavailable)

        catalogSource.result = SubscriptionCatalogResult.Success(plans())
        viewModel.onAction(QuotaLimitAction.Retry)
        advanceUntilIdle()

        assertEquals(2, catalogSource.loadCount)
        assertEquals(BillingPeriod.YEARLY, (viewModel.state.value as QuotaLimitUiState.Ready).selectedPeriod)
    }

    @Test
    fun `oturum yoksa oturum durumu false olur`() = runTest(testDispatcher) {
        val viewModel = createViewModel(accountSource = FakeAccountRepository(initialSession = null))
        advanceUntilIdle()

        assertFalse((viewModel.state.value as QuotaLimitUiState.Ready).isSignedIn)
    }

    @Test
    fun `oturum varsa oturum durumu true olur`() = runTest(testDispatcher) {
        val viewModel = createViewModel(
            accountSource = FakeAccountRepository(initialSession = AccountSession("ornek@gmail.com")),
        )
        advanceUntilIdle()

        assertTrue((viewModel.state.value as QuotaLimitUiState.Ready).isSignedIn)
    }

    // ── Giriş kullanılabilirliği (issue #239) ──────────────────────────────

    @Test
    fun `giris kapaliyken durum bunu yansitir`() = runTest(testDispatcher) {
        val viewModel = createViewModel(signInAvailable = false)
        advanceUntilIdle()

        assertFalse((viewModel.state.value as QuotaLimitUiState.Ready).isSignInAvailable)
    }

    @Test
    fun `giris kapaliyken kota guncellenince de kapali kalir`() = runTest(testDispatcher) {
        val quotaSource = FakeRecipeQuotaRepository(initialQuota = quota(used = 30, limit = 30))
        val viewModel = createViewModel(quotaSource = quotaSource, signInAvailable = false)
        advanceUntilIdle()
        assertFalse((viewModel.state.value as QuotaLimitUiState.Ready).isSignInAvailable)

        // Limit aynı kaldığında hazır durum kopyalanır; alan kopyada kaybolmamalı.
        quotaSource.setQuota(quota(used = 35, limit = 30))
        advanceUntilIdle()

        assertFalse((viewModel.state.value as QuotaLimitUiState.Ready).isSignInAvailable)
    }

    @Test
    fun `bayrak sonradan kapatilirsa yuzey gizlenir`() = runTest(testDispatcher) {
        val flags = enabledFlags()
        val viewModel = createViewModel(flagRepository = flags)
        advanceUntilIdle()
        assertTrue(viewModel.state.value is QuotaLimitUiState.Ready)

        flags.setQuotaUpgradeEnabled(false)
        advanceUntilIdle()

        assertEquals(QuotaLimitUiState.Hidden, viewModel.state.value)
    }

    /**
     * Süreç ölümünden sonra kullanıcının seçtiği dönem korunur; aksi hâlde
     * ekran her dönüşte sessizce yıllık plana sıçrardı.
     */
    @Test
    fun `saved state teki donem secimi hazir durumda korunur`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle(
            mapOf("quota_limit_selected_period" to BillingPeriod.MONTHLY.name),
        )
        val viewModel = createViewModel(savedState = savedState)
        advanceUntilIdle()

        val state = viewModel.state.value as QuotaLimitUiState.Ready
        assertEquals(BillingPeriod.MONTHLY, state.selectedPeriod)
        assertEquals("quota_monthly", state.selectedProductId)
    }
}

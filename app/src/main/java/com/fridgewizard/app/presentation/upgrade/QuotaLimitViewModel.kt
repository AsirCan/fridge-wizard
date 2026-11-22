package com.fridgewizard.app.presentation.upgrade

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import com.fridgewizard.app.domain.repository.RecipeQuotaRepository
import com.fridgewizard.app.domain.repository.SubscriptionCatalogRepository
import com.fridgewizard.app.domain.repository.SubscriptionCatalogResult
import com.fridgewizard.app.domain.usecase.CalculateUpgradeOfferUseCase
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Kota sınır ve yükseltme ekranının durum yönetimi (issue #204).
 *
 * Bayrak kapalıyken kota akışına hiç abone olunmaz ve abonelik kataloğu
 * sorgulanmaz; bayrak kapalıysa, kota `null` ise ya da kota dolu değilse
 * (`!quota.isExhausted`) durum [QuotaLimitUiState.Hidden] olur ve ekran
 * kendini kapatır.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuotaLimitViewModel @Inject constructor(
    private val featureFlags: FeatureFlagRepository,
    private val quotaRepository: RecipeQuotaRepository,
    private val catalogRepository: SubscriptionCatalogRepository,
    private val calculateUpgradeOffer: CalculateUpgradeOfferUseCase,
    private val accountRepository: AccountRepository,
    private val savedState: SavedStateHandle,
    signInAvailability: GoogleSignInAvailability,
) : MviViewModel<QuotaLimitUiState, QuotaLimitAction, QuotaLimitEffect>(
    QuotaLimitUiState.Loading(),
) {

    /**
     * Derleme zamanı giriş uygunluğu (issue #239). Durum yalnız [QuotaLimitUiState.Ready]
     * içinde taşınır; hazır durum kurulurken ve kopyalanırken korunur.
     */
    private val isSignInAvailable: Boolean = signInAvailability()

    /**
     * Süreç ölümünden sonra korunan dönem seçimi; ilk `setState` öncesinde okunur
     * ki `onStateChanged` kaydı varsayılanla ezmesin (bkz. `RecipesViewModel`).
     */
    private var selectedPeriod: BillingPeriod = savedState.restoredSelectedPeriod()
    private var latestQuota: RecipeQuota? = null
    private var latestIsSignedIn: Boolean = false
    private var catalogJob: Job? = null

    init {
        val quotaFlow = featureFlags.isQuotaUpgradeEnabled
            .catch { emit(false) }
            .flatMapLatest { enabled ->
                if (enabled) {
                    quotaRepository.quota.catch { emit(null) }
                } else {
                    flowOf(null)
                }
            }
        val isSignedInFlow = accountRepository.session
            .map { it != null }
            .catch { emit(false) }
            .distinctUntilChanged()

        viewModelScope.launch {
            combine(quotaFlow, isSignedInFlow) { quota, signedIn ->
                quota to signedIn
            }.collect { (quota, signedIn) ->
                onInputsUpdated(quota = quota, signedIn = signedIn)
            }
        }
    }

    override fun onStateChanged(state: QuotaLimitUiState) {
        if (state is QuotaLimitUiState.Ready) {
            savedState[KEY_SELECTED_PERIOD] = state.selectedPeriod.name
        }
    }

    override fun onAction(action: QuotaLimitAction) {
        when (action) {
            is QuotaLimitAction.SelectPlan -> {
                selectedPeriod = action.period
                setState {
                    if (this is QuotaLimitUiState.Ready) {
                        copy(selectedPeriod = action.period)
                    } else {
                        this
                    }
                }
            }
            QuotaLimitAction.Retry -> {
                val quota = latestQuota?.takeIf { it.isExhausted } ?: return
                if (catalogJob?.isActive == true) return
                loadCatalog(quota)
            }
            QuotaLimitAction.Subscribe -> {
                val current = state.value
                if (current is QuotaLimitUiState.Ready) {
                    sendEffect(QuotaLimitEffect.StartPurchase(current.selectedProductId))
                }
            }
        }
    }

    private fun onInputsUpdated(quota: RecipeQuota?, signedIn: Boolean) {
        val previousQuota = latestQuota
        latestQuota = quota
        latestIsSignedIn = signedIn

        if (quota == null || !quota.isExhausted) {
            catalogJob?.cancel()
            catalogJob = null
            setState { QuotaLimitUiState.Hidden }
            return
        }

        val currentState = state.value
        val limitUnchanged = previousQuota?.limit == quota.limit
        when {
            currentState is QuotaLimitUiState.Ready && limitUnchanged -> {
                setState {
                    if (this is QuotaLimitUiState.Ready) {
                        copy(quota = quota, isSignedIn = signedIn)
                    } else {
                        this
                    }
                }
            }
            currentState is QuotaLimitUiState.Unavailable && limitUnchanged -> {
                setState {
                    if (this is QuotaLimitUiState.Unavailable) {
                        copy(quota = quota)
                    } else {
                        this
                    }
                }
            }
            catalogJob?.isActive == true && limitUnchanged -> {
                setState {
                    if (this is QuotaLimitUiState.Loading) copy(quota = quota) else this
                }
            }
            else -> loadCatalog(quota)
        }
    }

    private fun loadCatalog(initialQuota: RecipeQuota) {
        catalogJob?.cancel()
        setState { QuotaLimitUiState.Loading(quota = initialQuota) }
        catalogJob = viewModelScope.launch {
            val result = try {
                catalogRepository.loadPlans()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                SubscriptionCatalogResult.Error
            }
            val currentQuota = latestQuota?.takeIf { it.isExhausted } ?: return@launch
            val nextState = when (result) {
                is SubscriptionCatalogResult.Success -> {
                    val offer = calculateUpgradeOffer(
                        plans = result.plans,
                        monthlyRecipeLimit = currentQuota.limit,
                    )
                    if (offer != null) {
                        QuotaLimitUiState.Ready(
                            quota = currentQuota,
                            offer = offer,
                            selectedPeriod = selectedPeriod,
                            isSignedIn = latestIsSignedIn,
                            isSignInAvailable = isSignInAvailable,
                        )
                    } else {
                        QuotaLimitUiState.Unavailable(
                            quota = currentQuota,
                            reason = CatalogUnavailableReason.Error,
                        )
                    }
                }
                SubscriptionCatalogResult.Offline -> QuotaLimitUiState.Unavailable(
                    quota = currentQuota,
                    reason = CatalogUnavailableReason.Offline,
                )
                SubscriptionCatalogResult.BillingUnavailable -> QuotaLimitUiState.Unavailable(
                    quota = currentQuota,
                    reason = CatalogUnavailableReason.BillingUnavailable,
                )
                SubscriptionCatalogResult.Error -> QuotaLimitUiState.Unavailable(
                    quota = currentQuota,
                    reason = CatalogUnavailableReason.Error,
                )
            }
            setState { nextState }
        }
    }
}

private const val KEY_SELECTED_PERIOD = "quota_limit_selected_period"

private fun SavedStateHandle.restoredSelectedPeriod(): BillingPeriod =
    get<String>(KEY_SELECTED_PERIOD)
        ?.let { saved -> BillingPeriod.entries.firstOrNull { it.name == saved } }
        ?: BillingPeriod.YEARLY

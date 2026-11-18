package com.fridgewizard.app.presentation.onboarding

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.shared.contract.RecipeRequestLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/**
 * Tanıtım akışı ve akıllı varsayılan seçimi (issue #22, #199).
 *
 * Seçimler (porsiyon, başlangıç kiler kalemleri, azami süre) süreç ölümünde
 * `SavedStateHandle` ile korunur (ADR-0014). Atlama dahil her tamamlama yolu
 * kullanıcıyı boşlukla bırakmamak için porsiyon ve süreyi yazar; "Kendim
 * seçerim" dışında kalan yollar seçili kiler kalemlerini idempotent biçimde
 * kilere tohumlar.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val pantryRepository: PantryRepository,
    private val dispatchers: DispatcherProvider,
    private val clock: EpochClock,
    private val savedState: SavedStateHandle,
    signInAvailability: GoogleSignInAvailability,
) : MviViewModel<OnboardingUiState, OnboardingAction, OnboardingEffect>(
    savedState.restoredOnboardingState(signInAvailability()),
) {

    /**
     * Süreç ölümünde yalnız kullanıcının seçtiği üç varsayılan korunur
     * (bkz. [MviViewModel.onStateChanged], ADR-0014).
     *
     * Bilinçli olarak **korunmayanlar**:
     * - [OnboardingUiState.isCompleting]: süreçle birlikte devam eden yazma
     *   işi de öldü; `true` geri yüklenseydi kullanıcı çıkış düğmelerine
     *   dokunamazdı (ADR-0014 Karar 2).
     * - [OnboardingUiState.isSignInAvailable]: yapılandırmadan türer, açılışta
     *   yeniden okunur.
     */
    override fun onStateChanged(state: OnboardingUiState) {
        savedState[KEY_SERVINGS] = state.servings
        savedState[KEY_SELECTED_STAPLES] = SavedStateCodec.encodeStrings(
            state.selectedStaples.map { it.name },
        )
        if (state.maxTimeMinutes == null) {
            savedState[KEY_MAX_TIME_UNLIMITED] = true
            savedState.remove<Int>(KEY_MAX_TIME_MINUTES)
        } else {
            savedState[KEY_MAX_TIME_UNLIMITED] = false
            savedState[KEY_MAX_TIME_MINUTES] = state.maxTimeMinutes
        }
    }

    override fun onAction(action: OnboardingAction) {
        when (action) {
            is OnboardingAction.SelectServings -> setState {
                copy(servings = action.servings.coerceIn(RecipeRequestLimits.SERVINGS_RANGE))
            }

            is OnboardingAction.ToggleStaple -> setState {
                val updated = if (action.staple in selectedStaples) {
                    selectedStaples - action.staple
                } else {
                    selectedStaples + action.staple
                }
                copy(selectedStaples = updated)
            }

            is OnboardingAction.SelectMaxTime -> setState {
                copy(maxTimeMinutes = action.minutes)
            }

            is OnboardingAction.Skip -> complete(
                stapleNames = action.stapleNames,
                seedPantry = true,
                toAccount = false,
            )

            is OnboardingAction.Finish -> complete(
                stapleNames = action.stapleNames,
                seedPantry = true,
                toAccount = false,
            )

            is OnboardingAction.FinishWithSignIn -> complete(
                stapleNames = action.stapleNames,
                seedPantry = true,
                toAccount = true,
            )

            OnboardingAction.ChooseMyself -> complete(
                stapleNames = emptyList(),
                seedPantry = false,
                toAccount = false,
            )
        }
    }

    private fun complete(
        stapleNames: List<String>,
        seedPantry: Boolean,
        toAccount: Boolean,
    ) {
        val current = state.value
        if (current.isCompleting) return
        setState { copy(isCompleting = true) }
        val effect = if (toAccount) {
            OnboardingEffect.CompletedWithSignIn
        } else {
            OnboardingEffect.Completed
        }
        // Disk hatasında kullanıcıyı tanıtım ekranında hapsetmeyiz: her iki
        // yolda da ekran kapanır, en kötü ihtimalle tanıtım sonraki açılışta
        // yeniden görünür. Giriş isteği de korunur — bayrağın yazılamaması
        // kullanıcının niyetini geçersiz kılmaz.
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(effect) },
        ) {
            userPreferencesRepository.setDefaultServings(current.servings)
            userPreferencesRepository.setDefaultMaxTimeMinutes(current.maxTimeMinutes)
            if (seedPantry) {
                seedPantry(stapleNames)
            }
            onboardingRepository.setCompleted(true)
            sendEffect(effect)
        }
    }

    private suspend fun seedPantry(stapleNames: List<String>) {
        if (stapleNames.isEmpty()) return
        val existingKeys = pantryRepository.getItems()
            .mapTo(mutableSetOf()) { normalizeStapleKey(it.name) }
        val addedAt = clock.nowMillis()
        var wroteAny = false
        stapleNames.forEach { rawName ->
            val trimmedName = rawName.trim()
            if (trimmedName.isEmpty()) return@forEach
            val key = normalizeStapleKey(trimmedName)
            if (existingKeys.add(key)) {
                pantryRepository.upsert(
                    PantryItem(
                        id = UUID.randomUUID().toString(),
                        name = trimmedName,
                        addedAtEpochMillis = addedAt,
                    ),
                )
                wroteAny = true
            }
        }
        if (wroteAny) {
            userPreferencesRepository.setPantrySeedNoticePending(true)
        }
    }

    /**
     * Kiler adlarını kullanıcının yerel ayarındaki küçük harfe indirger.
     * `Locale.ROOT` Türkçe `I`/`İ` eşleşmesini bozduğu için bilinçli olarak
     * kullanılmaz.
     */
    private fun normalizeStapleKey(name: String): String =
        name.trim().lowercase(Locale.getDefault())
}

private const val KEY_SERVINGS = "onboarding_servings"
private const val KEY_SELECTED_STAPLES = "onboarding_selected_staples"
private const val KEY_MAX_TIME_MINUTES = "onboarding_max_time_minutes"
private const val KEY_MAX_TIME_UNLIMITED = "onboarding_max_time_unlimited"

/**
 * Kayıtlı durumdan başlangıç durumunu kurar; kayıt yoksa varsayılanlara düşer.
 * Süre sınırı `null` ("60 dk+") ile "henüz kaydedilmedi" ayrımı ayrı anahtarla
 * tutulur; kiler seçiminde boş küme (`"[]"`) ile kayıt yokluğu (`null`) ayrılır.
 */
private fun SavedStateHandle.restoredOnboardingState(
    isSignInAvailable: Boolean,
): OnboardingUiState {
    val rawStaples = get<String>(KEY_SELECTED_STAPLES)
    val selectedStaples = if (rawStaples == null) {
        PantryStaple.DEFAULT_SELECTED
    } else {
        SavedStateCodec.decodeStringSet(rawStaples)
            .mapNotNullTo(linkedSetOf()) { name ->
                PantryStaple.entries.firstOrNull { it.name == name }
            }
    }
    val maxTimeMinutes = if (get<Boolean>(KEY_MAX_TIME_UNLIMITED) == true) {
        null
    } else {
        get<Int>(KEY_MAX_TIME_MINUTES) ?: UserPreferencesRepository.DEFAULT_MAX_TIME_MINUTES
    }
    val servings = (get<Int>(KEY_SERVINGS) ?: UserPreferencesRepository.DEFAULT_SERVINGS)
        .coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
    return OnboardingUiState(
        isSignInAvailable = isSignInAvailable,
        servings = servings,
        selectedStaples = selectedStaples,
        maxTimeMinutes = maxTimeMinutes,
    )
}

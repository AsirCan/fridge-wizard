package com.fridgewizard.app.presentation.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.shared.contract.RecipeRequestLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tanıtım akışı ve akıllı varsayılan seçimi (issue #22, #199).
 *
 * Seçimler (porsiyon, başlangıç kiler kalemleri, azami süre) süreç ölümünde
 * `SavedStateHandle` ile korunur (ADR-0014). Atlama dahil her tamamlama yolu
 * kullanıcıyı boşlukla bırakmamak için porsiyon ve süreyi yazar; "Kendim
 * seçerim" dışında kalan yollar seçili kiler kalemlerini idempotent biçimde
 * kilere tohumlar.
 *
 * Ayarlar'dan yeniden açıldığında ([OnboardingRepository.hasCompletedOnboarding]
 * `true`) akış farklı davranır: "Atla" hiçbir tercihi ezmez ve kiler yeniden
 * tohumlanmaz; 4. sayfa sabit varsayılanlar yerine kullanıcının kayıtlı
 * porsiyon/süre tercihleriyle açılır (issue #199).
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val pantryRepository: PantryRepository,
    private val dispatchers: DispatcherProvider,
    private val clock: EpochClock,
    private val savedState: SavedStateHandle,
) : MviViewModel<OnboardingUiState, OnboardingAction, OnboardingEffect>(
    savedState.restoredOnboardingState(),
) {

    @Volatile
    private var userModifiedServings = false

    @Volatile
    private var userModifiedMaxTime = false

    /**
     * Süreç ölümünden geri yüklenen seçim var mı?
     *
     * Yalnız oluşturma anında okunur; aksi halde yükleme tamamlanmadan önce
     * kullanıcının yaptığı bir seçim [onStateChanged] üzerinden
     * [SavedStateHandle]'a yazıldığında süreç ölümü sanılıp kayıtlı tercih
     * okuması tamamen atlanır.
     */
    private val hasRestoredSelections: Boolean = savedState.hasRestoredSelections()

    /**
     * Tanıtım daha önce tamamlandı mı (Ayarlar'dan yeniden açma)?
     *
     * Tek okuma hem 4. sayfanın başlangıç değerlerini hem de tamamlama
     * davranışını besler. `async` bilinçli: yükleme bitmeden "Atla"ya
     * basılsa bile [complete] bu değeri bekler ve kayıtlı tercihleri
     * yanlışlıkla ezmez.
     */
    private val hasCompletedBefore: Deferred<Boolean> =
        viewModelScope.async(dispatchers.io) {
            try {
                onboardingRepository.hasCompletedOnboarding.first()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // Bayrak okunamazsa yıkıcı olmayan yeniden açılış davranışına
                // (`true`) düşülür: "Atla" mevcut tercihleri ezmez ve kiler
                // tohumlanmaz; ilk açılışta zaten depo varsayılanları geçerlidir.
                true
            }
        }

    init {
        // Ayarlar'dan yeniden açılışta 4. sayfa sabit varsayılanlarla değil,
        // kullanıcının kayıtlı tercihleriyle açılır. Süreç ölümünden geri
        // gelen veya yükleme sırasında kullanıcının dokunduğu seçim korunur.
        viewModelScope.launch {
            if (!hasCompletedBefore.await() || hasRestoredSelections) {
                return@launch
            }
            val (storedServings, storedMaxTime) = try {
                withContext(dispatchers.io) {
                    userPreferencesRepository.defaultServings.first() to
                        userPreferencesRepository.defaultMaxTimeMinutes.first()
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                return@launch
            }
            setState {
                copy(
                    servings = if (userModifiedServings) {
                        servings
                    } else {
                        storedServings.coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
                    },
                    maxTimeMinutes = if (userModifiedMaxTime) {
                        maxTimeMinutes
                    } else {
                        storedMaxTime
                    },
                )
            }
        }
    }

    /**
     * Süreç ölümünde yalnız kullanıcının seçtiği üç varsayılan korunur
     * (bkz. [MviViewModel.onStateChanged], ADR-0014).
     *
     * Bilinçli olarak **korunmayanlar**:
     * - [OnboardingUiState.isCompleting]: süreçle birlikte devam eden yazma
     *   işi de öldü; `true` geri yüklenseydi kullanıcı çıkış düğmelerine
     *   dokunamazdı (ADR-0014 Karar 2).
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
            is OnboardingAction.SelectServings -> {
                userModifiedServings = true
                setState {
                    copy(servings = action.servings.coerceIn(RecipeRequestLimits.SERVINGS_RANGE))
                }
            }

            is OnboardingAction.ToggleStaple -> setState {
                val updated = if (action.staple in selectedStaples) {
                    selectedStaples - action.staple
                } else {
                    selectedStaples + action.staple
                }
                copy(selectedStaples = updated)
            }

            is OnboardingAction.SelectMaxTime -> {
                userModifiedMaxTime = true
                setState {
                    copy(maxTimeMinutes = action.minutes)
                }
            }

            is OnboardingAction.Skip -> complete(
                stapleNames = action.stapleNames,
                seedPantry = true,
                writeSelectionsOnReentry = false,
            )

            is OnboardingAction.Finish -> complete(
                stapleNames = action.stapleNames,
                seedPantry = true,
                writeSelectionsOnReentry = true,
            )

            OnboardingAction.ChooseMyself -> complete(
                stapleNames = emptyList(),
                seedPantry = false,
                writeSelectionsOnReentry = true,
            )
        }
    }

    private fun complete(
        stapleNames: List<String>,
        seedPantry: Boolean,
        writeSelectionsOnReentry: Boolean,
    ) {
        val current = state.value
        if (current.isCompleting) return
        setState { copy(isCompleting = true) }
        // Disk hatasında kullanıcıyı tanıtım ekranında hapsetmeyiz: her iki
        // yolda da ekran kapanır, en kötü ihtimalle tanıtım sonraki açılışta
        // yeniden görünür.
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(OnboardingEffect.Completed) },
        ) {
            if (hasCompletedBefore.await()) {
                // Ayarlar'dan yeniden açılış: "Atla" hiçbir tercihi ezmez,
                // diğer yollar yalnız bu turda seçilenleri yazar; kiler
                // tohumlanmaz (issue #199).
                if (writeSelectionsOnReentry) {
                    writeSelections(current)
                }
            } else {
                writeSelections(current)
                if (seedPantry) {
                    seedPantry(stapleNames)
                }
            }
            onboardingRepository.setCompleted(true)
            sendEffect(OnboardingEffect.Completed)
        }
    }

    private suspend fun writeSelections(current: OnboardingUiState) {
        userPreferencesRepository.setDefaultServings(current.servings)
        userPreferencesRepository.setDefaultMaxTimeMinutes(current.maxTimeMinutes)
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
 * Süreç ölümünden geri gelen bir kullanıcı seçimi var mı?
 *
 * Varsa kayıtlı tercihlerin üzerine yazılmaz: geri yüklenen değer, aynı
 * oturumda kullanıcının dokunduğu en son değerdir.
 */
private fun SavedStateHandle.hasRestoredSelections(): Boolean =
    get<Int>(KEY_SERVINGS) != null ||
        get<Boolean>(KEY_MAX_TIME_UNLIMITED) != null ||
        get<Int>(KEY_MAX_TIME_MINUTES) != null

/**
 * Kayıtlı durumdan başlangıç durumunu kurar; kayıt yoksa varsayılanlara düşer.
 * Süre sınırı `null` ("60 dk+") ile "henüz kaydedilmedi" ayrımı ayrı anahtarla
 * tutulur; kiler seçiminde boş küme (`"[]"`) ile kayıt yokluğu (`null`) ayrılır.
 */
private fun SavedStateHandle.restoredOnboardingState(): OnboardingUiState {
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
        servings = servings,
        selectedStaples = selectedStaples,
        maxTimeMinutes = maxTimeMinutes,
    )
}

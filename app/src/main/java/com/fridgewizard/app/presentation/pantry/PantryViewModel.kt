package com.fridgewizard.app.presentation.pantry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.ingredientNameKey
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Kalıcı kiler (issue #21).
 *
 * [clock] enjekte edilir: "bugün" cihaz saatine sabitlenirse SKT vurgusu test
 * edilemez ve gece yarısı sınırında kırılgan olur.
 *
 * SKT karşılaştırması **yerel** güne göre yapılır: kullanıcı için "bugün"
 * cihazının takvim günüdür, UTC günü değil.
 *
 * Yarım kalan form süreç ölümünden sağ çıkar (issue #16, ADR-0014). Bu ekran
 * kileri #16'dan **sonra** eklendi (issue #21) ve o işin düzelttiği kusuru
 * aynen tekrarlıyordu: kullanıcı ad, miktar, birim ve son kullanma tarihini
 * yazarken süreç ölürse hepsi sessizce kayboluyordu. `ProcessDeathCoverageTest`
 * aynı şeyin bir sonraki ekranda tekrarlanmasını engelliyor.
 */
@HiltViewModel
class PantryViewModel @Inject constructor(
    private val pantryRepository: PantryRepository,
    private val userPreferences: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    private val clock: EpochClock,
    private val savedState: SavedStateHandle,
) : MviViewModel<PantryUiState, PantryAction, PantryEffect>(
    savedState.restoredPantryState(),
) {

    init {
        setState { copy(todayEpochDay = todayEpochDay()) }
        viewModelScope.launch(dispatchers.io) {
            pantryRepository.observeItems().collect { items ->
                setState { copy(isLoading = false, items = items) }
            }
        }
        viewModelScope.launch(dispatchers.io) {
            userPreferences.isPantrySeedNoticePending
                .catch { emit(false) }
                .collect { pending ->
                    setState { copy(isSeedNoticePending = pending) }
                }
        }
    }

    override fun onAction(action: PantryAction) {
        when (action) {
            is PantryAction.NameChanged -> setState {
                copy(nameDraft = action.value, inputError = validateName(action.value))
            }

            is PantryAction.QuantityChanged -> setState {
                copy(quantityDraft = action.value, inputError = validateQuantity(action.value))
            }

            is PantryAction.UnitChanged -> setState {
                copy(unitDraft = action.value, inputError = validateUnit(action.value))
            }

            is PantryAction.ExpiryChanged -> setState { copy(expiryDraft = action.epochDay) }

            PantryAction.Submit -> submit()

            is PantryAction.StartEditing -> startEditing(action.itemId)

            PantryAction.CancelEditing -> setState { clearedDraft() }

            is PantryAction.Delete -> delete(action.itemId)

            PantryAction.DismissSeedNotice -> dismissSeedNotice()
        }
    }

    private fun submit() {
        val current = state.value
        val name = current.nameDraft.trim()
        val error = validateName(name)
            ?: validateQuantity(current.quantityDraft)
            ?: validateUnit(current.unitDraft)
            ?: duplicateError(name, current)
        if (error != null) {
            setState { copy(inputError = error) }
            return
        }

        val item = PantryItem(
            // Düzenlemede kimlik korunur; upsert aynı satırı günceller.
            id = current.editingItemId ?: UUID.randomUUID().toString(),
            name = name,
            quantity = current.quantityDraft.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
            unit = current.unitDraft.trim().takeIf { it.isNotEmpty() }?.let(MeasurementUnit::fromRaw),
            expiryEpochDay = current.expiryDraft,
            addedAtEpochMillis = current.items.firstOrNull { it.id == current.editingItemId }
                ?.addedAtEpochMillis
                ?: clock.nowMillis(),
        )

        write({ pantryRepository.upsert(item) }) {
            setState { clearedDraft() }
            sendEffect(PantryEffect.ItemSaved)
        }
    }

    private fun startEditing(itemId: String) {
        val item = state.value.items.firstOrNull { it.id == itemId } ?: return
        setState {
            copy(
                editingItemId = item.id,
                nameDraft = item.name,
                quantityDraft = item.quantity?.let { formatQuantity(it) } ?: "",
                unitDraft = item.unit?.canonical ?: "",
                expiryDraft = item.expiryEpochDay,
                inputError = null,
            )
        }
    }

    private fun delete(itemId: String) {
        val name = state.value.items.firstOrNull { it.id == itemId }?.name ?: return
        write({ pantryRepository.delete(itemId) }) {
            // Silinen kalem düzenleniyorsa taslak da temizlenir.
            if (state.value.editingItemId == itemId) setState { clearedDraft() }
            // Kullanıcı kilerden bir öğe sildiğinde başlangıç bilgi satırı
            // bir daha gösterilmez: artık kilerini kendi düzenlemiştir (issue #199).
            if (state.value.isSeedNoticePending) {
                launchCatching(dispatchers.io) {
                    userPreferences.setPantrySeedNoticePending(false)
                }
            }
            sendEffect(PantryEffect.ItemDeleted(name))
        }
    }

    private fun dismissSeedNotice() {
        write({ userPreferences.setPantrySeedNoticePending(false) }) {}
    }

    private fun validateName(value: String): PantryInputError? = when {
        value.isBlank() -> PantryInputError.NAME_BLANK
        value.length > RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH -> PantryInputError.NAME_TOO_LONG
        else -> null
    }

    private fun validateQuantity(value: String): PantryInputError? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val parsed = trimmed.toDoubleOrNull()
        return if (parsed == null || parsed <= 0.0) PantryInputError.QUANTITY_INVALID else null
    }

    /** Bilinmeyen birim tahmin edilmez; kullanıcıya bırakılır (kontrat kuralı). */
    private fun validateUnit(value: String): PantryInputError? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        return if (MeasurementUnit.fromRaw(trimmed) == null) PantryInputError.UNIT_UNKNOWN else null
    }

    private fun duplicateError(name: String, current: PantryUiState): PantryInputError? {
        val key = ingredientNameKey(name)
        val clashes = current.items.any {
            ingredientNameKey(it.name) == key && it.id != current.editingItemId
        }
        return if (clashes) PantryInputError.DUPLICATE_NAME else null
    }

    private fun PantryUiState.clearedDraft(): PantryUiState = copy(
        nameDraft = "",
        quantityDraft = "",
        unitDraft = "",
        expiryDraft = null,
        inputError = null,
        editingItemId = null,
    )

    /** Tam sayı miktarlar "2" olarak gösterilir, "2.0" olarak değil. */
    private fun formatQuantity(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    /**
     * Yerel takvim gününü epoch gün sayısına çevirir.
     *
     * `java.time` bilerek kullanılmıyor: `Instant.atZone` API 26 ister, uygulama
     * `minSdk = 24`. Desugaring açmak yerine aritmetik tercih edildi — tek bir
     * çağrı için toolchain bağımlılığı eklemek orantısız.
     *
     * [TimeZone.getOffset] o andaki yaz saati farkını da içerir; [Math.floorDiv]
     * 1970 öncesi tarihlerde doğru yuvarlar (`/` sıfıra doğru kırpardı).
     */
    private fun todayEpochDay(): Long {
        val nowMillis = clock.nowMillis()
        val offsetMillis = TimeZone.getDefault().getOffset(nowMillis).toLong()
        return Math.floorDiv(nowMillis + offsetMillis, MILLIS_PER_DAY)
    }

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }

    private fun write(operation: suspend () -> Unit, onSuccess: () -> Unit) {
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(PantryEffect.OperationFailed) },
        ) {
            operation()
            onSuccess()
        }
    }

    /**
     * Korunan alanlar tek noktadan yazılır (bkz. [MviViewModel.onStateChanged]).
     *
     * Korunanlar yalnız kullanıcının **yazdığı** şeyler: yarım kalan form ve
     * hangi kalemin düzenlendiği. Hepsi Bundle'a sığan ilkel tipler; vekil
     * modele gerek yok (ADR-0014 Karar 3).
     *
     * Bilinçli olarak **korunmayanlar**:
     * - [PantryUiState.items]: Room'dan gelir, açılışta yeniden akar.
     * - [PantryUiState.isLoading]: süreçle birlikte o akış da öldü; `true` geri
     *   yüklenseydi ekran hiç bitmeyecek bir iskeletle açılırdı (Karar 2).
     * - [PantryUiState.inputError]: anlık geri bildirim. Kullanıcı geri
     *   döndüğünde yapmadığı bir hatanın kalıntısını görmemeli (Karar 2).
     * - [PantryUiState.todayEpochDay]: saatten türer, `init` yeniden hesaplar —
     *   üstelik ertesi gün dönülürse eski değer **yanlış** olurdu.
     * - [PantryUiState.isSeedNoticePending]: DataStore'da kalıcı ve `init`
     *   akışından yeniden okunur; Bundle'da ikinci kopya iki doğruluk kaynağı
     *   üretirdi (ADR-0014 Karar 2).
     */
    override fun onStateChanged(state: PantryUiState) {
        savedState[KEY_NAME_DRAFT] = state.nameDraft
        savedState[KEY_QUANTITY_DRAFT] = state.quantityDraft
        savedState[KEY_UNIT_DRAFT] = state.unitDraft
        savedState[KEY_EXPIRY_DRAFT] = state.expiryDraft
        savedState[KEY_EDITING_ITEM_ID] = state.editingItemId
    }
}

private const val KEY_NAME_DRAFT = "pantry_name_draft"
private const val KEY_QUANTITY_DRAFT = "pantry_quantity_draft"
private const val KEY_UNIT_DRAFT = "pantry_unit_draft"
private const val KEY_EXPIRY_DRAFT = "pantry_expiry_draft"
private const val KEY_EDITING_ITEM_ID = "pantry_editing_item_id"

/**
 * Süreç ölümünden sonra formu geri yükler.
 *
 * `items` ve `isLoading` bilinçli olarak varsayılanda bırakılır: liste Room'dan
 * yeniden akar ve o akış gelene kadar ekran yüklenme hâlinde olmalıdır.
 */
private fun SavedStateHandle.restoredPantryState(): PantryUiState = PantryUiState(
    nameDraft = get<String>(KEY_NAME_DRAFT).orEmpty(),
    quantityDraft = get<String>(KEY_QUANTITY_DRAFT).orEmpty(),
    unitDraft = get<String>(KEY_UNIT_DRAFT).orEmpty(),
    expiryDraft = get<Long>(KEY_EXPIRY_DRAFT),
    editingItemId = get<String>(KEY_EDITING_ITEM_ID),
)

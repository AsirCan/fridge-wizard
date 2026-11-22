package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.core.model.AisleOrderLearner
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.core.model.ShoppingTrip
import com.fridgewizard.app.core.model.resolveAisleId
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Room destekli çevrimdışı alışveriş listesi. Yazma hatalarında liste
 * bozulmaz; kullanıcı tek seferlik etkiyle bilgilendirilir.
 *
 * Reyon gruplaması (issue #151) iki ayrı yerde saklanır ve bu bilinçlidir:
 *
 * - **Gruplama açık mı** — DataStore. Bu kullanıcının ürüne dair tercihidir,
 *   uygulama yeniden kurulana kadar yaşamalı.
 * - **Hangi reyon daraltıldı ve açık ekleme/düzenleme taslağı** —
 *   `SavedStateHandle`. Bunlar görünüm/taslak hâlidir: ekran döndürmede ve
 *   süreç ölümünde kullanıcının yarım bıraktığı kalem girişi veya kapattığı
 *   reyonlar kaybolmaz (issue #16, #239, ADR-0014).
 */
@HiltViewModel
class ShoppingListViewModel @Inject constructor(
    private val shoppingListRepository: ShoppingListRepository,
    private val shoppingAisleRepository: ShoppingAisleRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val aisleOrderLearningRepository: AisleOrderLearningRepository,
    private val dispatchers: DispatcherProvider,
    private val clock: EpochClock,
    private val idGenerator: IdGenerator,
    private val savedState: SavedStateHandle,
) : MviViewModel<ShoppingListUiState, ShoppingListAction, ShoppingListEffect>(
    savedState.restoredShoppingListState(),
) {

    init {
        viewModelScope.launch(dispatchers.io) {
            shoppingListRepository.observeItems().collect { items ->
                setState { copy(isLoading = false, items = items) }
            }
        }
        viewModelScope.launch(dispatchers.io) {
            userPreferencesRepository.isShoppingGroupedByAisle.collect { grouped ->
                setState { copy(isGroupedByAisle = grouped) }
            }
        }
        // Öğrenilen sıra (issue #155): reyonlar, tercih ve turlar birlikte
        // değerlendirilir. Öğrenme kapalıysa ya da veri azsa
        // `AisleOrderLearner` listeyi olduğu gibi döndürür — yani bu akış
        // varsayılan durumda hiçbir şeyi değiştirmez.
        viewModelScope.launch(dispatchers.io) {
            combine(
                shoppingAisleRepository.observeAisles(),
                userPreferencesRepository.isAisleOrderLearningEnabled,
                aisleOrderLearningRepository.observeTrips(),
            ) { aisles, learningEnabled, trips ->
                Triple(aisles, learningEnabled, trips)
            }.collect { (aisles, learningEnabled, trips) ->
                setState {
                    copy(
                        aisles = if (learningEnabled) aisles.inLearnedOrder(trips) else aisles,
                        isAisleOrderLearningEnabled = learningEnabled,
                    )
                }
            }
        }
    }

    override fun onAction(action: ShoppingListAction) {
        when (action) {
            is ShoppingListAction.SetChecked -> {
                // İşaretleme sırası öğrenmenin **tek** girdisi (issue #155).
                // Yalnız işaretleme sayılır, işaretin kaldırılması değil:
                // kaldırma bir düzeltmedir, markette yürünen sıraya dair bilgi
                // taşımaz. Kayıt, öğrenme kapalıyken de tutuluyor — kullanıcı
                // özelliği açtığında elinde veri olsun; veri zaten cihazdan
                // çıkmıyor.
                if (action.checked) recordCheckForLearning(action.itemId)
                write { shoppingListRepository.setChecked(action.itemId, action.checked) }
            }
            is ShoppingListAction.Delete -> write { shoppingListRepository.delete(action.itemId) }
            ShoppingListAction.ClearChecked -> write { shoppingListRepository.clearChecked() }
            is ShoppingListAction.SetAisle -> write {
                shoppingListRepository.setAisleOverride(action.itemId, action.aisleId)
            }

            // Durum tercihten **akışla** döner, burada elle yazılmaz: tek
            // doğruluk kaynağı DataStore kalsın. Yazma düşerse ekran da
            // değişmez, yani kullanıcı kaydedilmemiş bir görünüme bakmaz.
            ShoppingListAction.ToggleGrouping -> {
                val next = !state.value.isGroupedByAisle
                write { userPreferencesRepository.setShoppingGroupedByAisle(next) }
            }

            is ShoppingListAction.ToggleAisleCollapsed -> setState {
                val collapsed = if (action.aisleId in collapsedAisleIds) {
                    collapsedAisleIds - action.aisleId
                } else {
                    collapsedAisleIds + action.aisleId
                }
                copy(collapsedAisleIds = collapsed)
            }

            ShoppingListAction.OpenAddDialog -> setState {
                copy(editor = ShoppingItemEditorState())
            }

            is ShoppingListAction.OpenEditDialog -> openEditDialog(action.itemId)

            is ShoppingListAction.EditorNameChanged -> setState {
                val currentEditor = editor ?: return@setState this
                copy(
                    editor = currentEditor.copy(
                        nameDraft = action.value,
                        nameError = validateShoppingItemName(action.value),
                    ),
                )
            }

            is ShoppingListAction.EditorQuantityChanged -> setState {
                val currentEditor = editor ?: return@setState this
                copy(
                    editor = currentEditor.copy(
                        quantityDraft = action.value,
                        quantityError = validateShoppingItemQuantity(action.value),
                    ),
                )
            }

            is ShoppingListAction.EditorUnitChanged -> setState {
                val currentEditor = editor ?: return@setState this
                copy(editor = currentEditor.copy(unit = action.unit))
            }

            ShoppingListAction.SaveEditor -> saveEditor()

            ShoppingListAction.DismissEditor -> setState {
                if (editor?.isSaving == true) this else copy(editor = null)
            }
        }
    }

    private fun openEditDialog(itemId: String) {
        val item = state.value.items.firstOrNull { it.id == itemId } ?: return
        val nameDraft = item.name
        val quantityDraft = item.quantity?.let { formatQuantityForDraft(it) }.orEmpty()
        setState {
            copy(
                editor = ShoppingItemEditorState(
                    editingItemId = item.id,
                    nameDraft = nameDraft,
                    quantityDraft = quantityDraft,
                    unit = item.unit,
                    nameError = validateShoppingItemName(nameDraft),
                    quantityError = validateShoppingItemQuantity(quantityDraft),
                ),
            )
        }
    }

    private fun saveEditor() {
        val currentEditor = state.value.editor ?: return
        if (currentEditor.isSaving) return

        // Kaydetme hiçbir zaman ham veya önceden hesaplanmış hata alanlarına
        // güvenmez; taslaklar her kaydetme isteğinde yeniden doğrulanır.
        val nameError = validateShoppingItemName(currentEditor.nameDraft)
        val quantityResult = evaluateShoppingQuantity(currentEditor.quantityDraft)
        val quantityError = (quantityResult as? QuantityParseResult.Invalid)?.error
        if (nameError != null || quantityError != null) {
            setState {
                copy(
                    editor = currentEditor.copy(
                        nameError = nameError,
                        quantityError = quantityError,
                    ),
                )
            }
            return
        }

        val trimmedName = currentEditor.nameDraft.trim()
        val parsedQuantity = when (quantityResult) {
            QuantityParseResult.Empty -> null
            is QuantityParseResult.Valid -> quantityResult.value
            is QuantityParseResult.Invalid -> return
        }
        val selectedUnit = currentEditor.unit
        val editingId = currentEditor.editingItemId

        setState { copy(editor = currentEditor.copy(isSaving = true)) }

        launchCatching(
            dispatchers.io,
            onError = {
                // Yazma başarısızsa kullanıcının yazdığı taslak kaybolmaz.
                setState { copy(editor = editor?.copy(isSaving = false)) }
                sendEffect(ShoppingListEffect.OperationFailed)
            },
        ) {
            if (editingId == null) {
                // Elle eklenen kalem mevcut `addItemsMerging` kuralından geçer:
                // `sourceRecipeTitle = null`, reyon otomatik sınıflandırıcıya
                // bırakılır (`aisleOverrideId = null`).
                val newItem = ShoppingListItem(
                    id = idGenerator.newId(),
                    name = trimmedName,
                    quantity = parsedQuantity,
                    unit = selectedUnit,
                    isChecked = false,
                    sourceRecipeTitle = null,
                    addedAtEpochMillis = clock.nowMillis(),
                    aisleOverrideId = null,
                )
                shoppingListRepository.addItemsMerging(listOf(newItem))
            } else {
                shoppingListRepository.updateItem(
                    itemId = editingId,
                    name = trimmedName,
                    quantity = parsedQuantity,
                    unit = selectedUnit,
                )
            }
            setState { copy(editor = null) }
        }
    }

    /**
     * Kalemin **çözülmüş** reyonunu açık tura ekler.
     *
     * Ham kimlik değil çözülmüş kimlik: silinmiş bir reyona bağlı kalan kalem
     * sözlüğe geri düşer ve öğrenme de o kaleme ekranda göründüğü reyondan
     * bakar. Aksi hâlde artık var olmayan bir kimlik için kanıt biriktirilirdi.
     *
     * Öğrenme kaydı **sessiz** başarısız olur: kullanıcı bir kalemi
     * işaretlerken arka planda bir istatistik yazılamadı diye hata görmemeli.
     * Asıl işlem (işaretleme) kendi hata yolunu zaten taşıyor.
     */
    private fun recordCheckForLearning(itemId: String) {
        val current = state.value
        val item = current.items.firstOrNull { it.id == itemId } ?: return
        val aisleId = item.resolveAisleId(current.aisles.map { it.id }.toSet())
        launchCatching(dispatchers.io) {
            aisleOrderLearningRepository.recordCheck(aisleId, clock.nowMillis())
        }
    }

    private fun write(operation: suspend () -> Unit) {
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(ShoppingListEffect.OperationFailed) },
            block = operation,
        )
    }

    /**
     * Korunan alanlar: daraltılmış reyon kümesi ve açık ekleme/düzenleme
     * diyaloğunun kullanıcı girdileri (ADR-0014 Karar 3 — yalnız Bundle'a
     * sığan ilkel tipler).
     *
     * Bilinçli olarak **korunmayanlar**:
     * - [ShoppingListUiState.items]: Room'dan gelir, açılışta yeniden akar.
     * - [ShoppingListUiState.isLoading]: o akış süreçle birlikte öldü; `true`
     *   geri yüklenseydi ekran hiç bitmeyen bir iskeletle açılırdı.
     * - [ShoppingListUiState.isGroupedByAisle]: DataStore'da kalıcı ve `init`
     *   onu yeniden okur; Bundle'a ikinci bir kopya yazmak iki doğruluk
     *   kaynağı üretirdi (ADR-0014 Karar 2).
     * - [ShoppingItemEditorState.nameError] / [ShoppingItemEditorState.quantityError]:
     *   Bundle'a yazılmaz; geri yüklemede [restoredShoppingListState] taslakları
     *   aynı doğrulama fonksiyonundan geçirerek deterministik olarak yeniden üretir.
     * - [ShoppingItemEditorState.isSaving]: uçucu işlem bayrağı (ADR-0014 Karar 2).
     */
    override fun onStateChanged(state: ShoppingListUiState) {
        savedState[KEY_COLLAPSED_AISLES] = SavedStateCodec.encodeStrings(state.collapsedAisleIds)
        val editor = state.editor
        savedState[KEY_EDITOR_OPEN] = editor != null
        savedState[KEY_EDITOR_ITEM_ID] = editor?.editingItemId
        savedState[KEY_EDITOR_NAME] = editor?.nameDraft
        savedState[KEY_EDITOR_QUANTITY] = editor?.quantityDraft
        savedState[KEY_EDITOR_UNIT] = editor?.unit?.name
    }
}

private const val KEY_COLLAPSED_AISLES = "shopping_collapsed_aisles"
internal const val KEY_EDITOR_OPEN = "shopping_editor_open"
internal const val KEY_EDITOR_ITEM_ID = "shopping_editor_item_id"
internal const val KEY_EDITOR_NAME = "shopping_editor_name"
internal const val KEY_EDITOR_QUANTITY = "shopping_editor_quantity"
internal const val KEY_EDITOR_UNIT = "shopping_editor_unit"

private const val QUANTITY_MAX_FRACTION_DIGITS = 3
private val MIN_SHOPPING_QUANTITY = BigDecimal("0.001")
private val MAX_SHOPPING_QUANTITY = BigDecimal("100000")
private val QUANTITY_PATTERN = Regex("""^(\d+([.,]\d+)?|[.,]\d+)$""")

private sealed interface QuantityParseResult {
    data object Empty : QuantityParseResult
    data class Valid(val value: Double) : QuantityParseResult
    data class Invalid(val error: ShoppingQuantityError) : QuantityParseResult
}

private fun validateShoppingItemName(raw: String): ShoppingNameError? {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> ShoppingNameError.REQUIRED
        trimmed.length > RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH -> ShoppingNameError.TOO_LONG
        else -> null
    }
}

private fun validateShoppingItemQuantity(raw: String): ShoppingQuantityError? =
    (evaluateShoppingQuantity(raw) as? QuantityParseResult.Invalid)?.error

/**
 * Miktar taslağını tek yerde doğrular ve [QUANTITY_MAX_FRACTION_DIGITS]
 * hassasiyetine yuvarlar (issue #239).
 *
 * Hem Türkçe virgül (`"1,5"`) hem İngilizce nokta (`"1.5"`) ondalık ayracını
 * kabul eder. En küçük kabul edilen değer `0,001`, üst sınır `100000`'dir;
 * 3 ondalık basamağa yuvarlandığında 0'a düşecek çok küçük sayılar veya üst
 * sınırı aşan değerler reddedilir, böylece ayrıştırma ile [formatQuantityForDraft]
 * her zaman aynı hassasiyeti paylaşır.
 */
private fun evaluateShoppingQuantity(raw: String): QuantityParseResult {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return QuantityParseResult.Empty
    if (!QUANTITY_PATTERN.matches(trimmed)) {
        return QuantityParseResult.Invalid(ShoppingQuantityError.INVALID)
    }
    val decimal = trimmed.replace(',', '.').toBigDecimalOrNull()
        ?: return QuantityParseResult.Invalid(ShoppingQuantityError.INVALID)
    if (decimal <= BigDecimal.ZERO) {
        return QuantityParseResult.Invalid(ShoppingQuantityError.INVALID)
    }
    if (decimal < MIN_SHOPPING_QUANTITY || decimal > MAX_SHOPPING_QUANTITY) {
        return QuantityParseResult.Invalid(ShoppingQuantityError.OUT_OF_RANGE)
    }
    val rounded = decimal.setScale(QUANTITY_MAX_FRACTION_DIGITS, RoundingMode.HALF_UP)
    if (rounded < MIN_SHOPPING_QUANTITY || rounded > MAX_SHOPPING_QUANTITY) {
        return QuantityParseResult.Invalid(ShoppingQuantityError.OUT_OF_RANGE)
    }
    val asDouble = rounded.toDouble()
    if (!asDouble.isFinite()) {
        return QuantityParseResult.Invalid(ShoppingQuantityError.OUT_OF_RANGE)
    }
    return QuantityParseResult.Valid(asDouble)
}

/**
 * Kullanıcı girdisinden geçerli ondalık miktar ayrıştırır (issue #239).
 *
 * Boş girdi, geçersiz biçim, sıfır ve altı değerler veya `0,001..100000`
 * aralığı dışındaki sayılar `null` döner.
 */
internal fun parseShoppingQuantity(raw: String): Double? =
    (evaluateShoppingQuantity(raw) as? QuantityParseResult.Valid)?.value

/**
 * Düzenleme alanına doldurulacak miktar metnini [parseShoppingQuantity] ile
 * aynı [QUANTITY_MAX_FRACTION_DIGITS] hassasiyetinde ve binlik ayraç olmadan
 * yerel ayara uygun biçimler: tam sayılar `"2"`, ondalıklar TR'de `"1,5"` /
 * `"0,001"`, EN'de `"1.5"` / `"0.001"`.
 */
internal fun formatQuantityForDraft(quantity: Double, locale: Locale = Locale.getDefault()): String {
    if (!quantity.isFinite()) return ""
    val rounded = BigDecimal.valueOf(quantity)
        .setScale(QUANTITY_MAX_FRACTION_DIGITS, RoundingMode.HALF_UP)
        .stripTrailingZeros()
    if (rounded.compareTo(BigDecimal.ZERO) == 0) return "0"
    return if (rounded.scale() <= 0) {
        rounded.toPlainString()
    } else {
        NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            roundingMode = RoundingMode.HALF_UP
            maximumFractionDigits = QUANTITY_MAX_FRACTION_DIGITS
        }.format(rounded)
    }
}

/**
 * Süreç ölümünden sonra daraltılmış reyonları ve açık kalem taslağını geri
 * yükler.
 *
 * Reyon kimlikleri doğrulanmadan geri yüklenir: silinmiş bir reyonun kimliği
 * kümede kalsa bile zararsızdır — o kimlikle eşleşen grup zaten çizilmez.
 * Birim adı bilinmiyorsa (sürüm farkı) `null`'a düşer, çökmez. Taslak alanları
 * geri yüklemede aynı doğrulama fonksiyonlarından geçirilir ki süreç ölümünde
 * geçersiz bir taslakla "Kaydet" etkinleşmesin.
 */
private fun SavedStateHandle.restoredShoppingListState(): ShoppingListUiState {
    val editor = if (get<Boolean>(KEY_EDITOR_OPEN) == true) {
        val savedUnit = get<String>(KEY_EDITOR_UNIT)
        val nameDraft = get<String>(KEY_EDITOR_NAME).orEmpty()
        val quantityDraft = get<String>(KEY_EDITOR_QUANTITY).orEmpty()
        ShoppingItemEditorState(
            editingItemId = get<String>(KEY_EDITOR_ITEM_ID),
            nameDraft = nameDraft,
            quantityDraft = quantityDraft,
            unit = savedUnit?.let { name -> MeasurementUnit.entries.firstOrNull { it.name == name } },
            nameError = validateShoppingItemName(nameDraft),
            quantityError = validateShoppingItemQuantity(quantityDraft),
        )
    } else {
        null
    }
    return ShoppingListUiState(
        collapsedAisleIds = SavedStateCodec.decodeStringSet(get<String>(KEY_COLLAPSED_AISLES)),
        editor = editor,
    )
}

/**
 * Reyonları öğrenilen sıraya dizer; "Diğer" sonda kalır (issue #155).
 *
 * Sıralanabilir olanlar (`isMovable`) öğrenilen sıraya girer, kovaya düşenler
 * her koşulda sona alınır — #151'den beri geçerli olan kural burada da
 * korunuyor. Öğrenme kapalıysa bu fonksiyon hiç çağrılmaz; veri azsa
 * [AisleOrderLearner] listeyi zaten olduğu gibi döndürür.
 */
private fun List<ShoppingAisle>.inLearnedOrder(trips: List<ShoppingTrip>): List<ShoppingAisle> {
    val movable = filter { it.isMovable }
    val learnedIds = AisleOrderLearner.learnedOrder(trips, movable.map { it.id })
    val byId = associateBy { it.id }
    return learnedIds.mapNotNull(byId::get) + filterNot { it.isMovable }
}

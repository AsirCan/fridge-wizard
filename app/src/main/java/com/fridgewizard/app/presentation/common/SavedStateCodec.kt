package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.IngredientSource
import com.fridgewizard.app.domain.model.PendingRecipeInput
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Süreç ölümünde korunan karmaşık durumun tel biçimi (issue #16, ADR-0014).
 *
 * `SavedStateHandle`'a yalnız Bundle'a sığan ilkel tipler yazılır; liste ve
 * nesne taşıyan alanlar buradaki **vekil** (surrogate) modellere serileştirilip
 * tek bir `String` olarak saklanır.
 *
 * Neden domain modeline `@Serializable` konmadı:
 * - Domain katmanı serileştirme biçiminden habersiz kalır (ADR-0001 katman
 *   sınırı); tel biçimi zaten `data/remote/dto` altında ayrı tutuluyor.
 * - Saklanan alanlar **bilinçli seçilmiş** olur. Domain modeline yarın bir alan
 *   eklenirse Bundle sessizce büyümez; buraya da eklemek gerekir ve bu görünür
 *   bir karardır. Bundle'ın süreç sınırındaki bütçesi paylaşımlıdır ve aşılırsa
 *   uygulama `TransactionTooLargeException` ile çöker.
 *
 * Çözme (decode) hiçbir koşulda istisna fırlatmaz: kayıtlı durum, sürüm
 * yükseltmesinden veya bozuk bir Bundle'dan gelebilen **güvenilmez** girdidir;
 * okunamayan durum, kullanıcıyı açılışta çöken bir uygulamaya değil boş forma
 * düşürmelidir.
 */
internal object SavedStateCodec {

    private val json = Json {
        // Eski sürümden gelen fazladan alan, yeni sürümü çökertmemeli.
        ignoreUnknownKeys = true
    }

    fun encodeIngredients(ingredients: List<Ingredient>): String =
        json.encodeToString(ingredients.map { it.toSaved() })

    fun decodeIngredients(raw: String?): List<Ingredient> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedIngredient>>(raw).map { it.toDomain() }
        }.getOrDefault(emptyList())
    }

    fun encodeStrings(values: Collection<String>): String = json.encodeToString(values.toList())

    fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching { json.decodeFromString<List<String>>(raw).toSet() }
            .getOrDefault(emptySet())
    }

    fun encodePendingInput(input: PendingRecipeInput): String = json.encodeToString(
        SavedPendingInput(
            ingredients = input.ingredients.map { it.toSaved() },
            servings = input.servings,
            maxTimeMinutes = input.maxTimeMinutes,
        ),
    )

    fun decodePendingInput(raw: String?): PendingRecipeInput? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val saved = json.decodeFromString<SavedPendingInput>(raw)
            PendingRecipeInput(
                ingredients = saved.ingredients.map { it.toDomain() },
                servings = saved.servings,
                maxTimeMinutes = saved.maxTimeMinutes,
            )
        }.getOrNull()
    }
}

/**
 * [Ingredient]'ın saklanan biçimi.
 *
 * Enum'lar adlarıyla (`name`) taşınır ve çözülürken tolere edilir: bir enum
 * sabiti yeniden adlandırılırsa eski Bundle'ı okuyan sürüm çökmek yerine
 * varsayılana düşer.
 */
@Serializable
internal data class SavedIngredient(
    val id: String,
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
    val source: String = IngredientSource.USER.name,
    val confidence: Double? = null,
    val userVerified: Boolean = true,
)

@Serializable
internal data class SavedPendingInput(
    val ingredients: List<SavedIngredient>,
    val servings: Int,
    val maxTimeMinutes: Int? = null,
)

private fun Ingredient.toSaved(): SavedIngredient = SavedIngredient(
    id = id,
    name = name,
    quantity = quantity,
    unit = unit?.name,
    source = source.name,
    confidence = confidence,
    userVerified = userVerified,
)

private fun SavedIngredient.toDomain(): Ingredient {
    val restoredSource = IngredientSource.entries.firstOrNull { it.name == source }
        ?: IngredientSource.USER
    return Ingredient(
        id = id,
        name = name,
        quantity = quantity,
        unit = unit?.let { saved -> MeasurementUnit.entries.firstOrNull { it.name == saved } },
        source = restoredSource,
        confidence = confidence,
        userVerified = userVerified,
    )
}

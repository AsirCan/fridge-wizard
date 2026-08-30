package com.fridgewizard.backend.eval

import com.fridgewizard.backend.validation.ValidatedIngredient
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Altın değerlendirme seti (issue #11, ROADMAP §10.4.6).
 *
 * Set **veri**, kod değil: `backend/src/test/resources/eval/golden-cases.json`
 * sürüm kontrolünde durur ve prompt/şema/model sürümü değiştiğinde aynen
 * yeniden koşulur. Vakaları koda gömmek, "seti güncelledim" ile "testi
 * gevşettim" arasındaki farkı diff'te görünmez yapardı.
 */
@Serializable
data class GoldenSet(
    val version: String,
    val cases: List<GoldenCase>,
)

@Serializable
data class GoldenCase(
    val id: String,
    val aciklama: String,
    val istek: GoldenRequest,
) {
    /** Vakayı üretim tarafının anladığı isteğe çevirir. */
    fun toValidatedRequest(): ValidatedRecipeRequest {
        val generated = istek.uretim?.let { spec ->
            (1..spec.adet).map { index ->
                ValidatedIngredient(
                    name = spec.adDeseni.replace("%d", index.toString()),
                    quantity = spec.miktar,
                    unit = MeasurementUnit.valueOf(spec.birim),
                )
            }
        } ?: emptyList()

        return ValidatedRecipeRequest(
            ingredients = istek.ingredients.map { it.toValidated() } + generated,
            language = istek.language,
            servings = istek.servings,
            maxTimeMinutes = istek.maxTimeMinutes,
            allergens = istek.allergens,
            dietTags = istek.dietTags,
            cuisine = istek.cuisine,
        )
    }
}

@Serializable
data class GoldenRequest(
    val language: String,
    val servings: Int,
    val maxTimeMinutes: Int? = null,
    val ingredients: List<GoldenIngredient> = emptyList(),
    /** 50 malzeme gibi uç durumları elle yazmadan türetir; kural burada açık. */
    val uretim: GoldenIngredientSpec? = null,
    val allergens: List<String> = emptyList(),
    @SerialName("dietTags") val dietTags: List<String> = emptyList(),
    val cuisine: String? = null,
)

@Serializable
data class GoldenIngredient(
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
) {
    fun toValidated(): ValidatedIngredient = ValidatedIngredient(
        name = name,
        quantity = quantity,
        unit = unit?.let(MeasurementUnit::valueOf),
    )
}

@Serializable
data class GoldenIngredientSpec(
    val adet: Int,
    val adDeseni: String,
    val birim: String,
    val miktar: Double,
)

/** Seti sınıf yolundan okur. */
object GoldenSetLoader {

    private val json = Json { ignoreUnknownKeys = true }

    const val RESOURCE_PATH = "/eval/golden-cases.json"

    fun load(): GoldenSet {
        val text = checkNotNull(GoldenSetLoader::class.java.getResourceAsStream(RESOURCE_PATH)) {
            "Altın set bulunamadı: $RESOURCE_PATH"
        }.bufferedReader().use { it.readText() }
        return json.decodeFromString(text)
    }
}

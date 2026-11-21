package com.fridgewizard.app.presentation.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.RecipeLanguage
import java.util.Locale

/**
 * Kayıtlı tarif kartları ve ana ekran kahraman alanında gösterilen tabak
 * illüstrasyonları (issue #241, Faz 5).
 */
enum class RecipePlate(@param:DrawableRes val drawable: Int) {
    STEW(R.drawable.ic_plate_stew),
    SOUP(R.drawable.ic_plate_soup),
    EGG(R.drawable.ic_plate_egg),
    VEGETABLE(R.drawable.ic_plate_vegetable),
    SALAD(R.drawable.ic_plate_salad),
    PASTA(R.drawable.ic_plate_pasta),
    RICE(R.drawable.ic_plate_rice),
    DESSERT(R.drawable.ic_plate_dessert),
}

private val TURKISH_LOCALE: Locale = Locale.forLanguageTag("tr")

private val KEK_PATTERN = Regex("kek(?!ik)")
private val EGG_PATTERN = Regex("(?<!v)egg(?!plant)")

private val SOUP_KEYWORDS = listOf("çorba", "soup")
private val DESSERT_COMMON_KEYWORDS = listOf(
    "tatlı",
    "kek",
    "sütlaç",
    "muhallebi",
    "kurabiye",
    "dessert",
    "cake",
    "cookie",
    "pudding",
)
private val DESSERT_TURKISH_KEYWORDS = DESSERT_COMMON_KEYWORDS + "pasta"
private val SALAD_KEYWORDS = listOf("salata", "salad")
private val PASTA_COMMON_KEYWORDS = listOf("makarna", "erişte", "mantı", "spaghetti", "noodle")
private val PASTA_ENGLISH_KEYWORDS = PASTA_COMMON_KEYWORDS + "pasta"
private val RICE_KEYWORDS = listOf("pilav", "risotto", "rice", "bulgur")
private val EGG_KEYWORDS = listOf(
    "menemen",
    "omlet",
    "yumurta",
    "egg",
    "omelet",
    "frittata",
    "shakshuka",
)
private val VEGETABLE_KEYWORDS = listOf(
    "zeytinyağlı",
    "fasulye",
    "bamya",
    "dolma",
    "sarma",
    "vegetable",
    "beans",
)
private val STEW_KEYWORDS = listOf(
    "güveç",
    "yahni",
    "kavurma",
    "tencere",
    "stew",
    "casserole",
    "curry",
)

private val FALLBACK_PLATES = listOf(RecipePlate.STEW, RecipePlate.VEGETABLE)

/**
 * Tarifin orijinal başlığı ve diline göre uygun tabak illüstrasyonunu seçer.
 *
 * Türkçe ekleri tolere etmek için anahtar kelimeler kelime parçası olarak
 * aranır; belirsizlikte `SOUP > DESSERT > SALAD > PASTA > RICE > EGG >
 * VEGETABLE > STEW` önceliği uygulanır. Eşleşme yoksa [stableKey] üzerinden
 * [RecipePlate.STEW] ve [RecipePlate.VEGETABLE] arasından deterministik seçim
 * yapılır.
 */
fun recipePlateFor(
    title: String,
    language: RecipeLanguage,
    stableKey: String,
): RecipePlate {
    val locale = when (language) {
        RecipeLanguage.TURKISH -> TURKISH_LOCALE
        RecipeLanguage.ENGLISH -> Locale.ENGLISH
    }
    val normalized = title.lowercase(locale)

    val dessertKeywords = if (language == RecipeLanguage.TURKISH) {
        DESSERT_TURKISH_KEYWORDS
    } else {
        DESSERT_COMMON_KEYWORDS
    }
    val pastaKeywords = if (language == RecipeLanguage.ENGLISH) {
        PASTA_ENGLISH_KEYWORDS
    } else {
        PASTA_COMMON_KEYWORDS
    }

    val rules = listOf(
        RecipePlate.SOUP to SOUP_KEYWORDS,
        RecipePlate.DESSERT to dessertKeywords,
        RecipePlate.SALAD to SALAD_KEYWORDS,
        RecipePlate.PASTA to pastaKeywords,
        RecipePlate.RICE to RICE_KEYWORDS,
        RecipePlate.EGG to EGG_KEYWORDS,
        RecipePlate.VEGETABLE to VEGETABLE_KEYWORDS,
        RecipePlate.STEW to STEW_KEYWORDS,
    )

    rules.firstOrNull { (_, keywords) -> normalized.containsAnyKeyword(keywords) }
        ?.let { (plate, _) -> return plate }

    val fallbackIndex = Math.floorMod(stableKey.hashCode(), FALLBACK_PLATES.size)
    return FALLBACK_PLATES[fallbackIndex]
}

private fun String.containsAnyKeyword(keywords: List<String>): Boolean =
    keywords.any { keyword ->
        when (keyword) {
            // "kekikli güveç" tatlı değildir; "eggplant"/"veggie" yumurta değildir.
            "kek" -> KEK_PATTERN.containsMatchIn(this)
            "egg" -> EGG_PATTERN.containsMatchIn(this)
            else -> contains(keyword)
        }
    }

/**
 * Dekoratif tabak illüstrasyonu. Tarif adı zaten kartta okunduğu için
 * `contentDescription` bilinçli olarak `null` tutulur.
 */
@Composable
fun RecipePlateImage(
    plate: RecipePlate,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(plate.drawable),
        contentDescription = null,
        modifier = modifier,
    )
}

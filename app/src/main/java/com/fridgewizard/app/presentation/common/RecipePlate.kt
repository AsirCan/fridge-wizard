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

private fun trPrefix(pattern: String): Regex =
    Regex("""(?<![\p{L}\p{N}])$pattern""")

private fun enWord(pattern: String): Regex =
    Regex("""(?<![\p{L}\p{N}])$pattern(?![\p{L}\p{N}])""")

private val SOUP_PATTERNS = listOf(
    trPrefix("çorba"),
    enWord("soups?"),
)
private val DESSERT_COMMON_PATTERNS = listOf(
    // "tatlı patates", "acı tatlı soslu", "tatlı ekşi" gibi sıfat tamlamalarını dışla;
    // yalnız başlık sonundaki "tatlı" ile isimleşmiş "tatlısı"/"tatlılar(ı)" eşleşir.
    Regex("""(?<![\p{L}\p{N}])tatlı(?:(?:sı|lar[ıi]?)(?![\p{L}\p{N}])|[^\p{L}\p{N}]*$)"""),
    // "kekik", "kekikli", "kekiği" ve "keklik" tatlı değildir; "keşkek" kelime başından elenir.
    Regex("""(?<![\p{L}\p{N}])kek(?!i[kğ]|lik)"""),
    trPrefix("sütla[çc]"),
    trPrefix("muhallebi"),
    trPrefix("kurabiye"),
    trPrefix("revani"),
    trPrefix("baklava"),
    trPrefix("helva"),
    trPrefix("puding"),
    trPrefix("künefe"),
    trPrefix("kadayıf"),
    trPrefix("gülla[çc]"),
    trPrefix("kazandibi"),
    trPrefix("aşure"),
    trPrefix("trileçe"),
    trPrefix("keşkül"),
    trPrefix("profiterol"),
    trPrefix("sufle"),
    trPrefix("tiramisu"),
    enWord("desserts?"),
    enWord("(?:cheese|cup)?cakes?"),
    enWord("cookies?"),
    enWord("puddings?"),
    enWord("brownies?"),
)
private val DESSERT_TURKISH_PATTERNS = DESSERT_COMMON_PATTERNS + trPrefix("pasta")
private val SALAD_PATTERNS = listOf(
    // "salatalık" ("salatalığı", "salatalıklı"...) salata değildir.
    Regex("""(?<![\p{L}\p{N}])salata(?!lık|lığ)"""),
    enWord("salads?"),
)
private val PASTA_COMMON_PATTERNS = listOf(
    trPrefix("makarna"),
    trPrefix("erişte"),
    Regex("""(?<![\p{L}\p{N}])mantı(?!k)"""),
    enWord("spaghetti"),
    enWord("noodles?"),
)
private val PASTA_ENGLISH_PATTERNS = PASTA_COMMON_PATTERNS + enWord("pasta")
private val RICE_PATTERNS = listOf(
    trPrefix("pilav"),
    trPrefix("bulgur"),
    enWord("risottos?"),
    enWord("rice"),
)
private val EGG_PATTERNS = listOf(
    trPrefix("menemen"),
    trPrefix("omlet"),
    trPrefix("yumurta"),
    enWord("eggs?"),
    enWord("omelettes?"),
    enWord("omelets?"),
    enWord("frittatas?"),
    enWord("shakshuka"),
)
private val VEGETABLE_PATTERNS = listOf(
    trPrefix("zeytinyağlı"),
    trPrefix("fasulye"),
    trPrefix("bamya"),
    trPrefix("dolma"),
    trPrefix("sarma"),
    enWord("vegetables?"),
    enWord("beans?"),
)
private val STEW_PATTERNS = listOf(
    trPrefix("güve[çc]"),
    trPrefix("yahni"),
    trPrefix("kavurma"),
    trPrefix("tencere"),
    enWord("stews?"),
    enWord("casseroles?"),
    enWord("curr(?:y|ies)"),
)

private val FALLBACK_PLATES = listOf(RecipePlate.STEW, RecipePlate.VEGETABLE)

/**
 * Tarifin orijinal başlığı ve diline göre uygun tabak illüstrasyonunu seçer.
 *
 * Türkçe ekleri tolere etmek için Türkçe anahtar kelimeler kelime başı
 * sınırıyla (yanlış pozitif veren tamlamalar hariç), İngilizce anahtar
 * kelimeler tam kelime sınırıyla aranır; belirsizlikte `SOUP > DESSERT >
 * SALAD > PASTA > RICE > EGG > VEGETABLE > STEW` önceliği uygulanır. Eşleşme
 * yoksa [stableKey] üzerinden [RecipePlate.STEW] ve [RecipePlate.VEGETABLE]
 * arasından deterministik seçim yapılır.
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

    val dessertPatterns = if (language == RecipeLanguage.TURKISH) {
        DESSERT_TURKISH_PATTERNS
    } else {
        DESSERT_COMMON_PATTERNS
    }
    val pastaPatterns = if (language == RecipeLanguage.ENGLISH) {
        PASTA_ENGLISH_PATTERNS
    } else {
        PASTA_COMMON_PATTERNS
    }

    val rules = listOf(
        RecipePlate.SOUP to SOUP_PATTERNS,
        RecipePlate.DESSERT to dessertPatterns,
        RecipePlate.SALAD to SALAD_PATTERNS,
        RecipePlate.PASTA to pastaPatterns,
        RecipePlate.RICE to RICE_PATTERNS,
        RecipePlate.EGG to EGG_PATTERNS,
        RecipePlate.VEGETABLE to VEGETABLE_PATTERNS,
        RecipePlate.STEW to STEW_PATTERNS,
    )

    rules.firstOrNull { (_, patterns) -> patterns.any { it.containsMatchIn(normalized) } }
        ?.let { (plate, _) -> return plate }

    val fallbackIndex = Math.floorMod(stableKey.hashCode(), FALLBACK_PLATES.size)
    return FALLBACK_PLATES[fallbackIndex]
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

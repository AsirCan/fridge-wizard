package com.fridgewizard.app.store

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.presentation.ingredients.IngredientsContent
import com.fridgewizard.app.presentation.ingredients.IngredientsUiState
import com.fridgewizard.app.presentation.navigation.AppNavigationScaffold
import com.fridgewizard.app.presentation.navigation.topLevelDestinations
import com.fridgewizard.app.presentation.recipes.RecipesContent
import com.fridgewizard.app.presentation.recipes.RecipesUiState
import com.fridgewizard.app.presentation.saved.SavedRecipesContent
import com.fridgewizard.app.presentation.saved.SavedRecipesUiState
import com.fridgewizard.app.presentation.shopping.ShoppingListContent
import com.fridgewizard.app.presentation.shopping.ShoppingListUiState
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.screenshot.pagingItemsOf
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Mağaza için tablet ekran görüntüsü üreticisi (issue #26 kabul ölçütü,
 * issue #8 girdisi).
 *
 * **Bu bir test değil, bir üreticidir.** Hiçbir şeyi doğrulamaz; kapı değildir.
 * Play konsolu 7" ve 10" tablet görüntüsü istiyor ve bunlar bugüne kadar elle,
 * emülatör açılarak alınıyordu. Üretim tek komuta indi:
 *
 * ```
 * gradlew.bat :app:recordRoborazziDebug --tests "com.fridgewizard.app.store.*"
 * ```
 *
 * Çıktı `app/build/outputs/store-screenshots/` altına yazılır — bilinçli olarak
 * `build/` içine, yani **sürüm kontrolü dışına**: bunlar altın görüntü değil,
 * ihtiyaç oldukça yeniden üretilen mağaza varlıklarıdır. Altın görüntülerin
 * yanına konsaydı görsel kapı bunları da doğrulamaya çalışırdı.
 *
 * Roborazzi bayrağı olmadan `captureRoboImage` hiçbir şey yapmaz
 * (CONTRIBUTING.md § "Bilinmesi gereken tuzak"); o durumda testler boşuna
 * çizim yapmasın diye [assumeTrue] ile atlanır. Atlanmaları bir eksiklik
 * değildir: `testDebugUnitTest` koşusunda üretilecek bir şey yoktur.
 *
 * Görüntüler uygulamanın **gerçek kabuğuyla** çizilir: 10" tablette gezinme
 * rayı ve ortalanmış içerik panosu görünür, yani mağazadaki görüntü kullanıcının
 * göreceği şeydir.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StoreScreenshotGenerator {

    @Test
    fun ingredients() = capture("malzemeler") {
        IngredientsContent(
            state = IngredientsUiState(
                ingredients = ScreenshotFixtures.ingredients,
                servings = 4,
                maxTimeText = "45",
            ),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    @Test
    fun recipe() = capture("tarif", topLevel = false) {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }

    @Test
    fun saved() = capture("kayitli") {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 2),
            recipes = pagingItemsOf(ScreenshotFixtures.savedRecipes),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }

    @Test
    fun shoppingList() = capture("alisveris") {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = ScreenshotFixtures.shoppingItems),
            onAction = {},
        )
    }
}

/**
 * Play'in istediği cihaz sınıfları ve ürettikleri piksel boyutları.
 *
 * Boyut **hesaplanır, seçilmez**: Robolectric içeriği `dp × yoğunluk`
 * çözünürlüğünde çizer, yani niteleyici doğrudan mağazaya gidecek dosyanın
 * boyutunu belirler. Play'in sınırları [StoreAssetSpec]'te yazılı ve
 * `StoreAssetSpecTest` bu matrisi onlara karşı denetliyor.
 *
 * | Profil | dp | Yoğunluk | Piksel |
 * |---|---|---|---|
 * | `phone` | 360×640 | xxhdpi (×3) | 1080×1920 — tam 9:16 |
 * | `tablet7` | 600×960 | xhdpi (×2) | 1200×1920 |
 * | `tablet10` | 1280×800 | xhdpi (×2) | 2560×1600 |
 *
 * **`phone` eksikti.** Play yayın için "farklı cihaz türlerinden en az iki
 * ekran görüntüsü" istiyor ve öneri listelerinde görünmek için dört telefon
 * görüntüsünü 1080×1920'de şart koşuyor; üretici yalnız tablet çiziyordu.
 *
 * **`tablet7` yoğunluğu hdpi'ydi ve ürettiği görüntü kurallara uymuyordu:**
 * 600dp × 1,5 = **900 piksel**, Play'in tablet alt sınırı olan 1080'in altında.
 * Dosya üretiliyor, yükleme reddediliyordu — üretici bunu göremezdi çünkü
 * hiçbir şeyi doğrulamıyor.
 */
internal data class StoreDevice(
    val tag: String,
    val qualifiers: String,
    val widthPx: Int,
    val heightPx: Int,
)

internal val STORE_DEVICES = listOf(
    StoreDevice("phone", "w360dp-h640dp-xxhdpi", widthPx = 1080, heightPx = 1920),
    StoreDevice("tablet7", "w600dp-h960dp-xhdpi", widthPx = 1200, heightPx = 1920),
    StoreDevice("tablet10", "w1280dp-h800dp-xhdpi", widthPx = 2560, heightPx = 1600),
)

/** Mağaza kaydı iki dilde açılıyor (issue #27). */
private data class StoreLanguage(val tag: String, val qualifier: String, val locale: Locale)

private val STORE_LANGUAGES = listOf(
    StoreLanguage("tr", "tr-rTR", Locale.forLanguageTag("tr-TR")),
    StoreLanguage("en", "en-rUS", Locale.US),
)

private const val OUTPUT_DIR = "build/outputs/store-screenshots"

private fun capture(
    name: String,
    topLevel: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Bayrak yoksa çizmenin bir karşılığı yok; sessizce atlanır.
    assumeTrue(System.getProperty("roborazzi.test.record") == "true")

    val originalLocale = Locale.getDefault()
    try {
        STORE_DEVICES.forEach { device ->
            STORE_LANGUAGES.forEach { language ->
                // Platform biçimlendiricileri (DateUtils gibi) varsayılan yereli
                // okur; kaynak niteleyicisi tek başına yetmez (ADR-0012 Karar 7).
                Locale.setDefault(language.locale)
                // Niteleyici sırası Android'in sırasıdır (dil, ölçüler, yoğunluk)
                // ve zorunludur; `+` yalnız bu eksenleri değiştirir.
                RuntimeEnvironment.setQualifiers("+${language.qualifier}-${device.qualifiers}")

                captureRoboImage("$OUTPUT_DIR/${name}_${device.tag}_${language.tag}.png") {
                    FridgeWizardTheme(darkTheme = false) {
                        CompositionLocalProvider(LocalReduceMotion provides true) {
                            AppNavigationScaffold(
                                selected = topLevelDestinations.first().takeIf { topLevel },
                                onSelect = {},
                                content = content,
                            )
                        }
                    }
                }
            }
        }
    } finally {
        Locale.setDefault(originalLocale)
    }
}

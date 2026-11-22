package com.fridgewizard.app.accessibility

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.adaptive.AdaptiveMatrix
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.ingredients.IngredientsContent
import com.fridgewizard.app.presentation.ingredients.IngredientsUiState
import com.fridgewizard.app.presentation.navigation.AppNavigationScaffold
import com.fridgewizard.app.presentation.navigation.topLevelDestinations
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Gezinme sırası kapısı — geniş pencerede ray ile içerik (issue #15, ADR-0013).
 *
 * ## Neden ayrı bir kapı
 *
 * Erişilebilirlik kapısı ([ScreenA11yTest]) düğümlere **tek tek** bakar: adı
 * var mı, hedefi 48dp mi, durumu duyuruluyor mu. Odak **sırası** oradan
 * görünmez, çünkü kusur hiçbir düğümün içinde değildir.
 *
 * ## Ölçülen şey neden ağaç sırası değil
 *
 * İlk yazılan hâli semantik ağaç sırasını okuma sırası sanıyordu ve beş ekranı
 * kırmızıya boyadı: "Geri dön" düğmesi ekranın en üstünde duruyor ama ağaçta en
 * sonda geliyordu. Kod kusursuzdu — `Scaffold(topBar = { TopAppBar(...) })`.
 *
 * Sebep Compose'un kendi kaynağında: `SemanticsSort.kt`
 * (`subtreeSortedByGeometryGrouping` → `sortByGeometryGroupings`) düğümleri
 * erişilebilirlik hizmetine vermeden önce **coğrafi olarak** sıralar. Dikey
 * örtüşen düğümler bir "satır bandına" toplanır, bantlar yukarıdan aşağı,
 * bant içi soldan sağa dizilir. Yani ağaç sırası TalkBack'in gezme sırası
 * **değildir** ve tek sütunlu bir telefon düzeninde denetlenecek bir şey de
 * yoktur: sırayı Compose zaten garanti eder.
 *
 * Ölçüldü, uydurulmadı: kapı ağaç sırasına bakan hâliyle 14 ekranın 5'inde
 * ihlal bildiriyordu ve ihlallerin **tamamı** yanlış pozitifti.
 *
 * ## Geriye kalan gerçek risk
 *
 * Coğrafi sıralamanın bozulduğu tek yer **yan yana sütunlardır**. Bantlama
 * dikey örtüşmeye baktığı için, solda bir gezinme rayı ve sağda içerik varken
 * ray ögeleriyle içerik satırları aynı banda düşer ve soldan sağa dizilir:
 * kullanıcı "Malzemeler sekmesi → içerik satırı → Tarifler sekmesi → içerik
 * satırı" diye zikzak gezer. Rayın bir bütün olduğu duyulmaz.
 *
 * `isTraversalGroup` tam olarak bunun için var: kap olarak işaretlenen bir alt
 * ağaç kendi içinde sıralanır ve **blok hâlinde** yerleştirilir.
 *
 * [AppNavigationScaffold] geniş pencerede `Row(NavigationRail, içerik)` kuruyor
 * ve deponun **kendi** kodunda hiçbir yerde `isTraversalGroup` geçmiyor. Buna
 * rağmen kapı yeşil: işareti Material3 koyuyor — `NavigationRail.kt`, rayın
 * kökünde `.semantics { isTraversalGroup = true }`. Yani ölçüt bugün sağlanıyor
 * ama **bizim bir kararımız sayesinde değil**, kullandığımız bileşenin
 * içindeki bir ayrıntı sayesinde.
 *
 * Kapının varlık sebebi tam olarak bu: ray elle yazılmış bir `Column`'la
 * değiştirilirse, içerik başka bir kapsayıcıya sarılırsa ya da Material3 bu
 * işareti bırakırsa hiçbir şey kırmızıya dönmezdi — ekran görüntüsü aynı, her
 * düğümün adı yerinde, yalnız ray okuma sırasında içeriğe karışırdı.
 * Doğrulandı: [accessibilityTraversalOrder] içindeki kap tanıma kapatıldığında
 * kapı beş pencerenin beşinde de kırmızıya dönüyor.
 *
 * ## Kapsamadığı
 *
 * Yalnız bestelenmiş ve yerleştirilmiş düğümler sıraya girer; görüş alanı
 * dışındaki liste kalemleri hiç oluşmadığı için buradan görünmez. Sıranın
 * **anlamlı** olup olmadığını da bilemez — yalnız rayın bölünmediğini bilir.
 * TalkBack ile elle yürüme hâlâ gerekli (TEST_LOG, issue #15).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TraversalOrderTest {

    @Test
    fun navigationRailIsTraversedAsOneBlock() {
        val railTags = topLevelDestinations.map { it.testTag }.toSet()
        val failures = mutableListOf<String>()

        AdaptiveMatrix.PROFILES
            // Ray yalnız Compact olmayan genişlikte çizilir; dar telefonda
            // gezinme alt çubuktadır ve yan yana sütun hiç oluşmaz.
            .filter { it.widthDp >= RAIL_MIN_WIDTH_DP }
            .forEach { profile ->
                RuntimeEnvironment.setQualifiers(profile.qualifiers)
                val order = traversalOrderOfShell(profile.fontScale)
                val positions = order.withIndex()
                    .filter { (_, node) -> node.testTag() in railTags }
                    .map { (index, _) -> index }

                if (positions.size != railTags.size) {
                    failures += "${profile.label}: rayın ${railTags.size} hedefinden " +
                        "${positions.size} tanesi sırada bulundu"
                    return@forEach
                }

                val contiguous = positions.last() - positions.first() + 1 == positions.size
                if (!contiguous) {
                    val intruders = order
                        .subList(positions.first(), positions.last() + 1)
                        .filter { it.testTag() !in railTags }
                        .joinToString(", ") { "\"${it.accessibleName().take(30)}\"" }
                    failures += "${profile.label}: ray ögeleri ${positions.first()}–" +
                        "${positions.last()} aralığına dağılmış; aralarına şunlar " +
                        "giriyor: $intruders"
                }
            }

        assertTrue(
            buildString {
                appendLine(
                    "Gezinme rayı okuma sırasında bölünüyor (issue #15, ADR-0013). " +
                        "Ray ve içerik `Modifier.semantics { isTraversalGroup = true }` " +
                        "ile kap olarak işaretlenmeli:",
                )
                failures.forEach { appendLine("  $it") }
            },
            failures.isEmpty(),
        )
    }

    /**
     * Giriş kartında "Ekle" ad alanının sağında durur; buna rağmen sıra
     * ad → miktar → birim → ekle → fotoğraftan tanı olmalıdır. Düzeltme
     * geri alınırsa coğrafi sıralama "ekle"yi ikinci yapar ve kap kırılır.
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h1000dp-xhdpi")
    fun malzemeGirisKartiOkumaSirasiFormAkisiniIzler() {
        var order: List<SemanticsNode> = emptyList()
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        IngredientsContent(
                            state = IngredientsUiState(),
                            onAction = {},
                            onNavigateToRecognition = {},
                            onNavigateToPantry = {},
                        )
                    }
                }
            }
            order = onRoot().fetchSemanticsNode().accessibilityTraversalOrder()
        }

        val tags = order.mapNotNull { it.testTag() }
        val expected = listOf(
            "ingredient_name_input",
            "ingredient_quantity_input",
            "ingredient_unit_input",
            "add_ingredient_button",
            "scan_button",
        )
        val positions = expected.map(tags::indexOf)
        assertTrue(
            "Giriş kartındaki beş hedefin tamamı okuma sırasında bulunmalı: $tags",
            positions.all { it >= 0 },
        )
        assertTrue(
            "Beklenen sıra: $expected; ölçülen: ${positions.mapNotNull { tags.getOrNull(it) }}",
            positions == positions.sorted(),
        )
    }

    /**
     * WCAG 2.1.2 odak tuzağı koruması (issue #241): `DraftCard` içindeki
     * `focusProperties` yalnız kart içi sırayı kurar; uçlarda odak kart dışına
     * çıkabilmelidir. `scan_button` -> Next malzeme adına sarmadan kart dışına
     * geçmeli, `ingredient_name_input` -> Previous da `scan_button`'a sarmamalı.
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h1200dp-xhdpi")
    fun malzemeGirisKartiOdakTuzagiKurmazVeKartDisinaCikar() = runComposeUiTest {
        lateinit var focusManager: FocusManager
        lateinit var inputModeManager: InputModeManager
        setContent {
            focusManager = LocalFocusManager.current
            inputModeManager = LocalInputModeManager.current
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    IngredientsContent(
                        state = IngredientsUiState(),
                        onAction = {},
                        onNavigateToRecognition = {},
                        onNavigateToPantry = {},
                    )
                }
            }
        }

        // Klavye/D-pad moduna geç ki düğmeler dokunma modunda odak reddetmesin.
        runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }

        // İleri yönde kart sonundan ("Fotoğraftan tanı") kart dışına çıkış.
        onNodeWithTag("scan_button").requestFocus()
        onNodeWithTag("scan_button").assertIsFocused()

        runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
        onNodeWithTag("ingredient_name_input").assertIsNotFocused()
        onNodeWithTag("scan_button").assertIsNotFocused()
        onNodeWithTag("servings_decrease_button").assertIsFocused()

        // Ters yönde kart başından ("Malzeme adı") kart dışına çıkış.
        onNodeWithTag("ingredient_name_input").requestFocus()
        onNodeWithTag("ingredient_name_input").assertIsFocused()

        runOnIdle { focusManager.moveFocus(FocusDirection.Previous) }
        onNodeWithTag("scan_button").assertIsNotFocused()
        onNodeWithTag("ingredient_name_input").assertIsNotFocused()
        onNodeWithTag("pantry_entry_card").assertIsFocused()

        // Kart içi odak sırası korunur: ad → miktar → birim → ekle → fotoğraftan tanı.
        onNodeWithTag("ingredient_name_input").requestFocus()
        onNodeWithTag("ingredient_name_input").assertIsFocused()
        runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
        onNodeWithTag("ingredient_quantity_input").assertIsFocused()
        runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
        onNodeWithTag("ingredient_unit_input").assertIsFocused()
        runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
        onNodeWithTag("add_ingredient_button").assertIsFocused()
        runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
        onNodeWithTag("scan_button").assertIsFocused()
    }

    /**
     * Tarif ekranında mutfak ve diyet çipleri görsel olarak başlığın üstünde
     * dursa da TalkBack okuma sırasında tarif başlığı çiplerden önce okunur
     * (issue #241 Faz 4b).
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h1200dp-xhdpi")
    fun tarifEkraniBasligiCiplerdenOnceOkunur() {
        var order: List<SemanticsNode> = emptyList()
        val recipe = ScreenshotFixtures.recipe
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        RecipeContent(recipe = recipe)
                    }
                }
            }
            order = onRoot().fetchSemanticsNode().accessibilityTraversalOrder()
        }

        val names = order.map { it.accessibleName() }.filter { it.isNotBlank() }
        val titleIndex = names.indexOf(recipe.title)
        val cuisineIndex = names.indexOf(recipe.cuisine)
        val dietIndex = names.indexOf("Vejetaryen")
        val descriptionIndex = names.indexOf(recipe.description)

        assertTrue(
            "Başlık, mutfak/diyet çipleri ve açıklama okuma sırasında bulunmalı: $names",
            titleIndex >= 0 && cuisineIndex >= 0 && dietIndex >= 0 && descriptionIndex >= 0,
        )
        assertTrue(
            "Tarif başlığı ($titleIndex) mutfak çipinden ($cuisineIndex) ve diyet çipinden ($dietIndex) önce okunmalı: $names",
            titleIndex < cuisineIndex && titleIndex < dietIndex && dietIndex < descriptionIndex,
        )
    }

    /**
     * Kabuğu verilen pencerede çizer ve Compose'un erişilebilirlik sırasını
     * döndürür. İçerik bilinçli olarak yapaydır: kusur ekranda değil kabukta,
     * gerçek bir ekranın fikstürü burada yalnız gürültü olurdu. İçeriğin tek
     * şartı **rayın dikey açıklığını kaplaması** — örtüşme olmazsa bantlar
     * zaten karışmaz ve kapı hiçbir şey ölçmemiş olurdu.
     */
    @OptIn(ExperimentalTestApi::class)
    private fun traversalOrderOfShell(fontScale: Float): List<SemanticsNode> {
        var order: List<SemanticsNode> = emptyList()
        runComposeUiTest {
            setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, fontScale),
                ) {
                    FridgeWizardTheme {
                        CompositionLocalProvider(LocalReduceMotion provides true) {
                            AppNavigationScaffold(
                                selected = topLevelDestinations.first(),
                                onSelect = {},
                                content = { TallContent() },
                            )
                        }
                    }
                }
            }
            order = onRoot().fetchSemanticsNode().accessibilityTraversalOrder()
        }
        return order
    }

    private companion object {
        /** `WindowWidthSizeClass.Compact` sınırı; bkz. `usesNavigationRail`. */
        const val RAIL_MIN_WIDTH_DP = 600
    }
}

@Composable
private fun TallContent() {
    Column(modifier = Modifier.fillMaxSize()) {
        repeat(CONTENT_ROWS) { index ->
            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CONTENT_ROW_HEIGHT)
                    .testTag("icerik_$index"),
            ) {
                Text(text = "İçerik satırı ${index + 1}")
            }
        }
    }
}

private const val CONTENT_ROWS = 6
private val CONTENT_ROW_HEIGHT = 96.dp

/**
 * Compose'un erişilebilirlik gezme sırasını yeniden üretir.
 *
 * Uyarlanan kaynak `androidx.compose.ui.semantics.SemanticsSort.kt`
 * (`sortByGeometryGroupings` + `placedEntryRowOverlaps`): düğümler dikey
 * örtüşmeye göre satır bantlarına toplanır, bant dikdörtgeni her eklemede
 * **kesişimle** daraltılır, bantlar yukarıdan aşağı ve bant içi soldan sağa
 * sıralanır. `isTraversalGroup` taşıyan düğüm bir **kap**tır: kendi içinde
 * sıralanır ve çocukları kabın hemen ardına blok hâlinde eklenir.
 *
 * Yeniden üretmenin sebebi: Compose bu sırayı dışarıya açmıyor, test API'si de
 * vermiyor. Sırayı ölçmenin başka yolu gerçek bir TalkBack oturumu.
 */
internal fun SemanticsNode.accessibilityTraversalOrder(): List<SemanticsNode> =
    computeTraversalOrder().also(::freezeMergedConfigs)

private fun SemanticsNode.computeTraversalOrder(): List<SemanticsNode> {
    val flat = mutableListOf<SemanticsNode>()
    val groupChildren = mutableMapOf<Int, List<SemanticsNode>>()

    fun visit(node: SemanticsNode) {
        node.children.forEach { child ->
            when {
                child.isTraversalGroup() -> {
                    flat += child
                    groupChildren[child.id] = child.computeTraversalOrder()
                }

                child.isFocusStop() -> flat += child
                else -> visit(child)
            }
        }
    }
    visit(this)

    val bands = mutableListOf<RowBand>()
    flat.forEach { node ->
        val bounds = node.boundsInRoot
        if (bounds.top >= bounds.bottom) return@forEach
        val band = bands.firstOrNull { band ->
            band.bounds.top < band.bounds.bottom &&
                max(bounds.top, band.bounds.top) < min(bounds.bottom, band.bounds.bottom)
        }
        if (band == null) {
            bands += RowBand(bounds, mutableListOf(node))
        } else {
            band.bounds = Rect(
                left = band.bounds.left,
                top = max(band.bounds.top, bounds.top),
                right = band.bounds.right,
                bottom = min(band.bounds.bottom, bounds.bottom),
            )
            band.nodes += node
        }
    }

    bands.sortWith(compareBy({ it.bounds.top }, { it.bounds.bottom }))

    return bands
        .flatMap { band ->
            band.nodes.sortWith(compareBy({ it.boundsInRoot.left }, { it.boundsInRoot.right }))
            band.nodes
        }
        // Compose coğrafi sıralamadan sonra traversalIndex'e göre kararlı
        // sıralar (SemanticsSort.kt, UnmergedConfigComparator); eşit değerler
        // coğrafi yerini korur. Bu satır olmadan kap yalnız yerleşimi ölçer.
        .sortedBy { node ->
            node.config.getOrNull(SemanticsProperties.TraversalIndex) ?: 0f
        }
        .flatMap { node ->
            listOf(node) + groupChildren[node.id].orEmpty()
        }
}

private val unmergedConfigField = SemanticsNode::class.java
    .getDeclaredField("unmergedConfig")
    .apply { isAccessible = true }

/**
 * `SemanticsNode.config`, `mergeDescendants = true` düğümlerde alt ağacı her
 * erişimde `LayoutNode` üzerinden yeniden birleştirir; `runComposeUiTest`
 * bloğu kapandıktan sonra ağaç ayrıldığı için birleşik metin boş döner.
 * Önce tüm birleşik yapılandırmalar bayraklara dokunulmadan örneklenir (aksi
 * halde iç düğmenin bayrağı erken kapanırsa dış kart onun açıklamasını yutar),
 * ardından düğümlerin kendi yapılandırmalarına sabitlenir.
 */
@Suppress("UNCHECKED_CAST")
private fun freezeMergedConfigs(nodes: List<SemanticsNode>) {
    val snapshots = nodes.mapNotNull { node ->
        val unmerged = unmergedConfigField.get(node) as SemanticsConfiguration
        if (unmerged.isMergingSemanticsOfDescendants) {
            Triple(unmerged, node.config, Unit)
        } else {
            null
        }
    }
    snapshots.forEach { (unmerged, merged, _) ->
        unmerged.isMergingSemanticsOfDescendants = false
        for ((key, value) in merged) {
            unmerged[key as SemanticsPropertyKey<Any?>] = value
        }
    }
}

private class RowBand(var bounds: Rect, val nodes: MutableList<SemanticsNode>)

/**
 * TalkBack'in gerçekten **durduğu** düğümler: adlandırma hiyerarşisinin
 * yaprakları. Adı olup içinde yine adı olan düğüm barındıran kapsayıcılar
 * sıraya girmez — sınırları çocuklarını kapsadığı için her bantla örtüşür ve
 * bantlamayı anlamsızlaştırırlardı.
 */
private fun SemanticsNode.isFocusStop(): Boolean {
    if (accessibleName().isBlank()) return false
    val bounds = boundsInRoot
    if (bounds.width <= 0f || bounds.height <= 0f) return false
    return children.none { it.accessibleName().isNotBlank() }
}

private fun SemanticsNode.isTraversalGroup(): Boolean =
    config.getOrNull(SemanticsProperties.IsTraversalGroup) == true

private fun SemanticsNode.testTag(): String? =
    config.getOrNull(SemanticsProperties.TestTag)

private fun SemanticsNode.accessibleName(): String {
    val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    return (descriptions + texts).joinToString(" ").trim()
}

package com.fridgewizard.app.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import com.fridgewizard.app.presentation.adaptive.AdaptiveLayout
import com.fridgewizard.app.presentation.navigation.AppNavigationScaffold
import com.fridgewizard.app.presentation.navigation.topLevelDestinations
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import kotlin.math.abs
import org.robolectric.RuntimeEnvironment

/**
 * Adaptif düzen kapısı (issue #26, ADR-0015).
 *
 * Görsel kapının (issue #14) ve erişilebilirlik kapısının (issue #15) üçüncü
 * kardeşi. Aynı ekranları aynı fikstürlerle çizer ama bu kez **tek bir
 * telefonda değil, bir pencere matrisinde**: 320dp'lik dar telefondan 10"
 * tablete kadar (bkz. [AdaptiveMatrix]).
 *
 * Ölçüt issue #26'nın kabul ölçütünün birebir karşılığıdır: *hiçbir boyutta
 * içerik kesilmez, etkileşim kaybolmaz.*
 *
 * | Kural | Ne arar |
 * |---|---|
 * | [AdaptiveRule.WINDOW] | Kapının kendi ölçüm zemini doğru mu (kök gerçekten pencere boyutunda mı) |
 * | [AdaptiveRule.HORIZONTAL_CLIP] | Bir düğümün ölçülen genişliği görünen genişliğinden büyük mü |
 * | [AdaptiveRule.CONTENT_TOO_WIDE] | Metin taşıyan bir düğüm okunabilir genişliği aşıyor mu |
 * | [AdaptiveRule.MISSING_ACTION] | Bu pencerede kaybolan bir eylem var mı |
 *
 * Neden yatay ölçülüyor da dikey ölçülmüyor: ekranların tamamı dikey
 * kaydırılabilir, yani dikeyde "sığmamak" normaldir. Yatayda kaydırma yok —
 * sağa taşan bir şey kullanıcı için kalıcı olarak **yok**.
 *
 * Kırpılma "sınırı aştı mı" diye ölçülemez, çünkü `boundsInRoot` ebeveynler
 * tarafından **zaten kırpılmıştır** — bir düğümün sınırı hiçbir zaman pencereyi
 * aşmış görünmez. İlk yazılan kural tam olarak bu yüzden hiçbir kurguda
 * kırmızıya dönmedi (bkz. `AdaptiveAuditSelfTest`). Gözlenebilir işaret
 * tersidir: düğümün **ölçülen** boyutu ile **görünen** sınırı arasındaki fark.
 *
 * **Dokunma hedefi burada ölçülmez.** Ölçülmeye çalışıldı ve kural hiçbir
 * kurgu ile kırmızıya döndürülemedi: Compose işaretçi girdisi olan her düğümün
 * dokunma sınırını zaten 48dp'ye genişletiyor (ADR-0013 Karar 3'ün dayandığı
 * davranış). Kırmızıya dönmeyeceği gösterilmiş bir kural, yeşil olduğunda
 * hiçbir şey söylemez — erişilebilirlik kapısındaki karşılığı yerinde bırakıldı.
 *
 * Ekranlar üretimdeki kabuğun (`AppNavigationScaffold`) içinde çizilir. Çıplak
 * çizilseydi kapı ne gezinme rayının yediği genişliği, ne içerik panosunun
 * sınırını görürdü — yani düzenin asıl bozulduğu yeri.
 */
internal object AdaptiveAudit {

    /**
     * Yuvarlama payı. Yoğunluk dönüşümü tam sayı piksele oturur; pay olmadan
     * kapı kendi ölçüm gürültüsüyle kırmızıya dönerdi.
     */
    const val TOLERANCE_DP = 0.5f
}

/**
 * Denetlenen pencereler.
 *
 * Liste "gerçekte var olan cihazlar" ilkesiyle seçildi; her satır bir kırılma
 * noktasını ya da bir uç durumu temsil eder. Yoğunluk de eksene dahil: aynı dp
 * genişliği farklı yoğunlukta farklı piksel yuvarlamaları üretir ve dokunma
 * hedefi ölçümü orada kayabilir.
 */
internal data class WindowProfile(
    val label: String,
    val widthDp: Int,
    val heightDp: Int,
    val density: String,
    val fontScale: Float,
) {
    /**
     * `+` öneki yalnız verilen eksenleri değiştirir; dil gibi geri kalan
     * yapılandırma `@Config`'ten gelir. Sıra Android'in niteleyici sırasıdır
     * (ölçüler, yoğunluk) ve zorunludur.
     */
    val qualifiers: String = "+w${widthDp}dp-h${heightDp}dp-$density"

    override fun toString(): String = label
}

internal object AdaptiveMatrix {
    val PROFILES: List<WindowProfile> = listOf(
        // Referans telefon — görsel ve erişilebilirlik kapılarıyla aynı yüzey.
        WindowProfile("telefon-portre", 411, 891, "xhdpi", 1f),
        // Desteklenen en dar ekran. minSdk 24 cihazlarında hâlâ yaygın; bir
        // şey kesilecekse önce burada kesilir.
        WindowProfile("telefon-dar-mdpi", 320, 640, "mdpi", 1f),
        // Yatay telefon: genişlik sınıfı Expanded'a çıkar, ray devreye girer.
        WindowProfile("telefon-yatay", 891, 411, "xhdpi", 1f),
        // En sıkışık kombinasyon: yatay + %200 yazı ölçeği. Dikey alan 411dp'ye
        // düşerken yazı iki katına çıkıyor.
        WindowProfile("telefon-yatay-buyuk-yazi", 891, 411, "xhdpi", 2f),
        // 7" tablet portre — Medium genişlik sınıfının tek temsilcisi.
        WindowProfile("tablet-7-portre", 600, 960, "hdpi", 1f),
        // Katlanabilir, açık (Pixel Fold iç ekran sınıfı).
        WindowProfile("katlanabilir-acik", 841, 701, "xhdpi", 1f),
        // 10" tablet yatay — içerik panosunun sınırladığı asıl durum.
        WindowProfile("tablet-10-yatay", 1280, 800, "xhdpi", 1f),
    )
}

internal enum class AdaptiveRule(val label: String) {
    WINDOW("pencere ölçülemedi"),
    HORIZONTAL_CLIP("yatay kırpılma"),
    CONTENT_TOO_WIDE("okunmayacak kadar geniş"),
    MISSING_ACTION("eylem kayboldu"),
}

internal data class AdaptiveViolation(
    val rule: AdaptiveRule,
    val profile: String,
    val node: String,
    val detail: String,
)

/**
 * [content]'i matrisin her penceresinde çizer ve **tüm** ihlalleri döndürür.
 *
 * @param requiredTags bu ekranda her pencerede bulunması gereken etiketler.
 *   Yalnız kaydırmadan bağımsız (lazy olmayan) öğeler verilir: bir `LazyColumn`
 *   kalemi kısa pencerede hiç bestelenmez ve yokluğu bir kusur değildir.
 * @param topLevel ekran alt gezinmeli üst düzey bir hedef mi. Akış ekranlarında
 *   (tarif, tanıma, kiler) gezinme gizlidir; kabuk o hâliyle çizilir.
 */
@OptIn(ExperimentalTestApi::class)
internal fun auditAdaptive(
    requiredTags: List<String> = emptyList(),
    topLevel: Boolean = true,
    content: @Composable () -> Unit,
): List<AdaptiveViolation> = AdaptiveMatrix.PROFILES.flatMap { profile ->
    val found = mutableListOf<AdaptiveViolation>()
    RuntimeEnvironment.setQualifiers(profile.qualifiers)

    runComposeUiTest {
        var densityPx = 1f
        setContent {
            val base = LocalDensity.current
            densityPx = base.density
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, profile.fontScale),
            ) {
                FridgeWizardTheme {
                    // Hareket kapatılır: animasyon ortasında ölçülen bir düğümün
                    // sınırları geçici değerdedir (bkz. ScreenshotMatrix).
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        AppNavigationScaffold(
                            selected = if (topLevel) topLevelDestinations.first() else null,
                            onSelect = {},
                            content = content,
                        )
                    }
                }
            }
        }

        val root = onRoot().fetchSemanticsNode()
        val rootWidthDp = root.size.width / densityPx

        // Kapının kendi zeminini doğrula. Kök pencere kadar geniş değilse
        // "kırpılma yok" sonucu hiçbir şey ifade etmez: ölçüm çerçevesi içeriğe
        // göre büyümüş demektir ve kapı sessizce yeşil kalırdı.
        if (abs(rootWidthDp - profile.widthDp) > 1f) {
            found += AdaptiveViolation(
                rule = AdaptiveRule.WINDOW,
                profile = profile.label,
                node = "<kök>",
                detail = "kök genişliği ${rootWidthDp.toDpText()}dp, beklenen ${profile.widthDp}dp",
            )
        }

        val nodes = mutableListOf<SemanticsNode>()
        collectNodes(root, nodes)
        nodes.forEach { node ->
            found += node.violations(profile, root.size.width.toFloat(), densityPx)
        }

        // Material 3 `OutlinedTextField` gibi birleştirici kapsayıcılar alt
        // düğümlerin (`supportingText` vb.) `TestTag`'ini üst düğüme taşımaz;
        // bu nedenle etiketin pencerede bestelenip bestelenmediği ayrık ağaçta
        // da kontrol edilir.
        requiredTags.forEach { tag ->
            val composed = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() ||
                onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            if (!composed) {
                found += AdaptiveViolation(
                    rule = AdaptiveRule.MISSING_ACTION,
                    profile = profile.label,
                    node = tag,
                    detail = "bu pencerede hiç bestelenmedi",
                )
            }
        }

        // Üst düzey ekranlarda dört hedefin tamamı — çubukta da rayda da —
        // erişilebilir kalmalı. Ray dikeyde sıkışırsa kaydırılabilir olduğu
        // için kaybolmaz; kaybolursa burada görülür.
        if (topLevel) {
            topLevelDestinations.forEach { destination ->
                if (onAllNodesWithTag(destination.testTag).fetchSemanticsNodes().isEmpty()) {
                    found += AdaptiveViolation(
                        rule = AdaptiveRule.MISSING_ACTION,
                        profile = profile.label,
                        node = destination.testTag,
                        detail = "gezinme hedefi bu pencerede yok",
                    )
                }
            }
        }
    }
    found
}

private fun collectNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
    out += node
    node.children.forEach { collectNodes(it, out) }
}

private fun SemanticsNode.violations(
    profile: WindowProfile,
    windowWidthPx: Float,
    densityPx: Float,
): List<AdaptiveViolation> {
    val violations = mutableListOf<AdaptiveViolation>()
    val tolerancePx = AdaptiveAudit.TOLERANCE_DP * densityPx
    val label = describe()

    // `boundsInRoot` kırpılmış sınırdır, `size` ölçülen boyut. İkisi arasındaki
    // yatay fark, kullanıcının göremediği içeriktir.
    //
    // Tamamen görünmeyen düğümler (genişliği ya da yüksekliği sıfıra düşenler)
    // dışarıda: dikey kaydırmada görüş alanının altında kalan bir kart normaldir
    // ve "kırpıldı" diye bildirilmesi kapıyı gürültüye boğardı.
    val bounds = boundsInRoot
    if (bounds.width > 0f && bounds.height > 0f) {
        val hiddenPx = size.width - bounds.width
        if (hiddenPx > tolerancePx) {
            violations += AdaptiveViolation(
                rule = AdaptiveRule.HORIZONTAL_CLIP,
                profile = profile.label,
                node = label,
                detail = "ölçülen ${size.width.toFloat().toDp(densityPx)}dp, " +
                    "görünen ${bounds.width.toDp(densityPx)}dp " +
                    "(pencere ${windowWidthPx.toDp(densityPx)}dp)",
            )
        }
    }

    // Okunabilir genişlik: içerik panosunun (AdaptiveContentPane) bekçisi.
    // Pano kaldırılırsa ya da bir ekran onun dışına çıkarsa 10" tablette metin
    // 1280dp'ye yayılır — teknik olarak "kesilmemiş", pratikte okunmaz.
    // Yalnız metin taşıyan düğümler ölçülür: arka plan yüzeylerinin kenardan
    // kenara uzaması bir kusur değil, bilinçli bir tasarım aracıdır.
    val carriesText = config.getOrNull(SemanticsProperties.Text).orEmpty().isNotEmpty() ||
        config.getOrNull(SemanticsProperties.EditableText) != null
    if (carriesText && bounds.width > 0f) {
        val widthDp = bounds.width / densityPx
        val maximum = AdaptiveLayout.MAX_CONTENT_WIDTH.value
        if (widthDp > maximum + AdaptiveAudit.TOLERANCE_DP) {
            violations += AdaptiveViolation(
                rule = AdaptiveRule.CONTENT_TOO_WIDE,
                profile = profile.label,
                node = label,
                detail = "${widthDp.toDpText()}dp > ${maximum.toDpText()}dp",
            )
        }
    }

    return violations
}

private fun SemanticsNode.describe(): String {
    config.getOrNull(SemanticsProperties.TestTag)?.let { return it }
    val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val name = (descriptions + texts).joinToString(" ").trim()
    return name.ifBlank { "<etiketsiz düğüm #$id>" }
}

private fun Float.toDp(densityPx: Float): String = (this / densityPx).toDpText()

private fun Float.toDpText(): String = "%.0f".format(this)

/** İhlal listesini okunabilir bir hata mesajına çevirir; boşsa test geçer. */
internal fun List<AdaptiveViolation>.assertNoViolations(screen: String) {
    if (isEmpty()) return
    val report = buildString {
        appendLine("$screen: ${this@assertNoViolations.size} adaptif düzen ihlali (issue #26, ADR-0015)")
        this@assertNoViolations
            .sortedWith(compareBy({ it.rule.ordinal }, { it.profile }, { it.node }))
            .forEach { violation ->
                appendLine(
                    "  [%-22s] %-24s %s — %s".format(
                        violation.rule.label,
                        violation.profile,
                        violation.node,
                        violation.detail,
                    ),
                )
            }
    }
    throw AssertionError(report)
}

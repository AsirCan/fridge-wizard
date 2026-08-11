package com.fridgewizard.app.accessibility

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion

/**
 * Erişilebilirlik kapısı (issue #15, ADR-0013).
 *
 * Ekranı çizer ve **birleştirilmiş** semantik ağacı yürür. Birleştirilmiş olması
 * önemli: TalkBack'in gördüğü ağaç budur. Ayrık ağaçta "onay kutusu" ve "Domates"
 * iki ayrı düğümdür ve her ikisi de kendi başına kusursuz görünür; kullanıcının
 * duyduğu şeyin eksik olduğu ancak birleştirilmiş ağaçta ortaya çıkar.
 *
 * Kapı üç kural uygular; hepsi de elle denetimle yakalanması pahalı, regresyona
 * ise fazlasıyla açık şeyler:
 *
 * | Kural | Ne arar |
 * |---|---|
 * | [Rule.NAME] | Etkileşimli her düğümün boş olmayan bir erişilebilir adı var mı |
 * | [Rule.TOUCH_TARGET] | Dokunma sınırı en az [MIN_TOUCH_TARGET_DP] dp mi |
 * | [Rule.STATE] | Açılır/seçilir düğüm durumunu duyuruyor mu |
 *
 * Kapsamadığı şey de açıkça yazılmalı: bu kapı **anlamı** denetleyemez.
 * "Düğme 7" geçerli bir addır ama işe yaramaz; odak sırasının mantıklı olup
 * olmadığını da bilemez. TalkBack ile elle yürüme bu yüzden hâlâ gerekli
 * (TEST_LOG, issue #15).
 */
internal object A11yAudit {

    /**
     * Material'ın dokunma hedefi alt sınırı. Bunun altındaki hedefler motor
     * becerisi kısıtlı kullanıcılar için ıskalanır; ayrıca %200 yazı ölçeğinde
     * yerleşim sıkıştıkça ilk bozulan şey budur.
     */
    const val MIN_TOUCH_TARGET_DP = 48

    /**
     * Kapı iki yazı ölçeğinde de koşar. %100 yeterli olsaydı issue #14'ün ilk
     * kullanımında çıkan ezilme hiç görünmezdi: yerleşim yalnız büyük ölçekte
     * sıkışır ve hedefler orada küçülür.
     */
    val FONT_SCALES = listOf(1f, 2f)
}

internal enum class Rule(val label: String) {
    NAME("etiketsiz"),
    TOUCH_TARGET("küçük dokunma hedefi"),
    STATE("durum duyurulmuyor"),
}

internal data class A11yViolation(
    val rule: Rule,
    val fontScale: Float,
    val node: String,
    val detail: String,
)

/**
 * [content]'i denetler ve **tüm** ihlalleri döndürür.
 *
 * Bilinçli olarak ilk ihlalde durmaz: kırk düğümlük bir ekranda tek tek kırmızıya
 * dönmek, her koşuda tek bir bulgu görmek demektir. Liste hâlinde rapor, düzeltmeyi
 * tek oturuma sığdırır.
 */
@OptIn(ExperimentalTestApi::class)
internal fun auditScreen(content: @Composable () -> Unit): List<A11yViolation> =
    A11yAudit.FONT_SCALES.flatMap { fontScale ->
        val found = mutableListOf<A11yViolation>()
        var densityPx = 1f

        runComposeUiTest {
            setContent {
                val base = LocalDensity.current
                densityPx = base.density
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, fontScale),
                ) {
                    FridgeWizardTheme {
                        // Hareket kapatılır: animasyon ortasında ölçülen bir
                        // düğümün sınırları geçici değerdedir (bkz. ScreenshotMatrix).
                        CompositionLocalProvider(LocalReduceMotion provides true) {
                            content()
                        }
                    }
                }
            }

            val nodes = mutableListOf<SemanticsNode>()
            collectNodes(onRoot().fetchSemanticsNode(), nodes)
            nodes.forEach { node ->
                found += node.violations(fontScale, densityPx)
            }
        }
        found
    }

private fun collectNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
    out += node
    node.children.forEach { collectNodes(it, out) }
}

private fun SemanticsNode.violations(fontScale: Float, densityPx: Float): List<A11yViolation> {
    val config = config
    val toggleState = config.getOrNull(SemanticsProperties.ToggleableState)
    val selected = config.getOrNull(SemanticsProperties.Selected)
    val isClickable = config.contains(SemanticsActions.OnClick)

    if (!isClickable && toggleState == null && selected == null) return emptyList()

    // Bestelenmiş ama yerleştirilmemiş düğüm (ör. görünüm dışı liste kalemi)
    // ölçülemez; hedef boyutu üzerinden yargılamak yanıltıcı olurdu.
    val bounds = touchBoundsInRoot
    if (bounds.width <= 0f || bounds.height <= 0f) return emptyList()

    val name = accessibleName()
    val label = name.ifBlank { "<adsız ${role()}>" }
    val violations = mutableListOf<A11yViolation>()

    if (name.isBlank()) {
        violations += A11yViolation(
            rule = Rule.NAME,
            fontScale = fontScale,
            node = label,
            detail = "rol=${role()}, konum=${bounds.left.toDp(densityPx)}×${bounds.top.toDp(densityPx)}dp",
        )
    }

    val widthDp = bounds.width / densityPx
    val heightDp = bounds.height / densityPx
    val minimum = A11yAudit.MIN_TOUCH_TARGET_DP
    if (widthDp + TOLERANCE_DP < minimum || heightDp + TOLERANCE_DP < minimum) {
        violations += A11yViolation(
            rule = Rule.TOUCH_TARGET,
            fontScale = fontScale,
            node = label,
            detail = "${widthDp.toDpText()}×${heightDp.toDpText()}dp < ${minimum}dp",
        )
    }

    // Açılır/seçilir bir düğüm rolünü taşımıyorsa TalkBack onu düz bir düğme
    // gibi okur: kullanıcı işaretin kalkıp kalkmadığını duyamaz.
    val statefulWithoutRole = (toggleState != null || selected != null) &&
        config.getOrNull(SemanticsProperties.Role) == null
    if (statefulWithoutRole) {
        violations += A11yViolation(
            rule = Rule.STATE,
            fontScale = fontScale,
            node = label,
            detail = "durum var (${toggleState ?: "selected=$selected"}) ama rol yok",
        )
    }

    return violations
}

/**
 * Yuvarlama payı. Yoğunluk dönüşümü tam sayı piksele oturur; 48dp xhdpi'de
 * 96px'tir ama ara yoğunluklarda 47,996dp gibi değerler çıkabiliyor. Pay
 * olmadan kapı kendi ölçüm gürültüsüyle kırmızıya dönerdi.
 */
private const val TOLERANCE_DP = 0.5f

private fun SemanticsNode.accessibleName(): String {
    val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val editable = config.getOrNull(SemanticsProperties.EditableText)?.text
    return (descriptions + texts + listOfNotNull(editable)).joinToString(" ").trim()
}

private fun SemanticsNode.role(): String =
    config.getOrNull(SemanticsProperties.Role)?.toString() ?: "rolsüz"

private fun Float.toDp(densityPx: Float): String = (this / densityPx).toDpText()

private fun Float.toDpText(): String = "%.0f".format(this)

/**
 * İhlal listesini okunabilir bir hata mesajına çevirir; boşsa test geçer.
 */
internal fun List<A11yViolation>.assertNoViolations(screen: String) {
    if (isEmpty()) return
    val report = buildString {
        appendLine("$screen: ${this@assertNoViolations.size} erişilebilirlik ihlali (issue #15, ADR-0013)")
        this@assertNoViolations
            .sortedWith(compareBy({ it.rule.ordinal }, { it.fontScale }, { it.node }))
            .forEach { violation ->
                appendLine(
                    "  [%-22s] font×%.0f  %s — %s".format(
                        violation.rule.label,
                        violation.fontScale,
                        violation.node,
                        violation.detail,
                    ),
                )
            }
    }
    throw AssertionError(report)
}

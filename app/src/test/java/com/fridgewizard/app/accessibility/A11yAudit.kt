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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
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
 * Kapı altı kural uygular; hepsi de elle denetimle yakalanması pahalı, regresyona
 * ise fazlasıyla açık şeyler:
 *
 * | Kural | Ne arar | Hangi ağaç |
 * |---|---|---|
 * | [Rule.NAME] | Etkileşimli her düğümün boş olmayan bir erişilebilir adı var mı | birleştirilmiş |
 * | [Rule.TOUCH_TARGET] | Dokunma sınırı en az [A11yAudit.MIN_TOUCH_TARGET_DP] dp mi | birleştirilmiş |
 * | [Rule.STATE] | Açılır/seçilir düğüm durumunu duyuruyor mu | birleştirilmiş |
 * | [Rule.DUPLICATE_NAME] | Aynı ad birden çok etkileşimli düğümde tekrarlıyor mu | birleştirilmiş |
 * | [Rule.FIELD_NAMED_BY_CONTENT] | Giriş alanının adı yalnız kendi içeriğinden mi geliyor | birleştirilmiş |
 * | [Rule.TEXT_TRUNCATED] | Metin kullanıcıya hiçbir işaret vermeden kırpılıyor mu | ayrık |
 * | [Rule.TEXT_MID_WORD_WRAP] | Satır sonu bir kelimenin **ortasına** düşüyor mu | ayrık |
 *
 * [Rule.DUPLICATE_NAME] diğerlerinden farklı olarak **ekranın tamamına** bakar;
 * kusur tek bir düğümde değil, ikisinin arasındadır.
 *
 * Son iki kural neden **ayrık** ağaçta koşuyor: metin yerleşimi
 * `SemanticsActions.GetTextLayoutResult` ile okunur ve bu eylem birleştirmede
 * çoğaltılmaz — birleştirilmiş bir kartta yalnız tek bir yerleşim görünür.
 * Tanıma kartında aday adının yerleşimini gören tek ağaç ayrık olandır.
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

    /**
     * Bir metin sütununun taşıması beklenen en az karakter sayısı.
     *
     * [Rule.TEXT_MID_WORD_WRAP] kuralının eşiği. Kelime ortasından kırılmanın
     * kendisi bir kusur değildir: yeterince uzun bir kelime — bileşik bir ad ya
     * da bir URL — her sütunda kırılır ve yerleşimin yapabileceği bir şey yoktur.
     * Kusur, sütunun **kelimeye yer bırakmayacak kadar** daralmasıdır.
     *
     * Sekiz karakter, sütunun bir kelimeyi taşıma iddiasını koruduğu alt sınır
     * olarak seçildi: bu ölçünün altında satır artık kelime değil hece, çoğu
     * zaman harf taşır. Tanıma kartında bulunan kusurda sütun ×2 ölçekte tek
     * karakter genişliğine düşüyordu.
     */
    const val MIN_CHARS_PER_LINE = 8
}

internal enum class Rule(val label: String) {
    NAME("etiketsiz"),
    TOUCH_TARGET("küçük dokunma hedefi"),
    STATE("durum duyurulmuyor"),
    TEXT_TRUNCATED("metin sessizce kırpıldı"),
    TEXT_MID_WORD_WRAP("kelime ortasından sarılıyor"),
    DUPLICATE_NAME("aynı ad birden çok yerde"),
    FIELD_NAMED_BY_CONTENT("giriş alanının adı yalnız kendi içeriği"),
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

            val merged = mutableListOf<SemanticsNode>()
            collectNodes(onRoot().fetchSemanticsNode(), merged)
            merged.forEach { node ->
                found += node.violations(fontScale, densityPx)
            }
            found += duplicateNameViolations(merged, fontScale)

            val unmerged = mutableListOf<SemanticsNode>()
            collectNodes(onRoot(useUnmergedTree = true).fetchSemanticsNode(), unmerged)
            unmerged.forEach { node ->
                found += node.textViolations(fontScale)
            }
        }
        found
    }

private fun collectNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
    out += node
    node.children.forEach { collectNodes(it, out) }
}

/**
 * Aynı ekranda aynı adı taşıyan etkileşimli düğümleri bildirir (issue #15).
 *
 * Diğer kurallar tek bir düğüme bakar; bu kural **ekranın tamamına** bakmak
 * zorunda, çünkü kusur düğümün kendisinde değil ikisinin arasında: "Sil" tek
 * başına kusursuz bir addır, ekranda üç tane varsa TalkBack kullanıcısı hangi
 * satırı sildiğini duyamaz.
 *
 * Deponun bunu doğru yaptığı yerler var — `SavedRecipesScreen`'deki silme
 * düğmesi adını tarif başlığıyla üretiyor. Kural o alışkanlığı denetime
 * çeviriyor: bir sonraki liste ekranı aynı özeni göstermezse kapı görür.
 *
 * **Sayfalama sınırı:** yalnız gerçekten bestelenmiş düğümler denetlenir.
 * Görüş alanı dışındaki liste kalemleri hiç oluşmaz, dolayısıyla bir listenin
 * "kaçıncı kalemden sonra tekrar başladığı" bu kapıdan görünmez.
 */
private fun duplicateNameViolations(
    nodes: List<SemanticsNode>,
    fontScale: Float,
): List<A11yViolation> = nodes
    .filter { it.isInteractive() && it.isPlaced() }
    .groupBy { it.accessibleName().trim() }
    .filter { (name, group) -> name.isNotBlank() && group.size > 1 }
    .map { (name, group) ->
        A11yViolation(
            rule = Rule.DUPLICATE_NAME,
            fontScale = fontScale,
            node = name,
            detail = "${group.size} etkileşimli düğüm aynı adı taşıyor; " +
                "TalkBack'te ayırt edilemezler",
        )
    }

private fun SemanticsNode.isInteractive(): Boolean =
    config.contains(SemanticsActions.OnClick) ||
        config.getOrNull(SemanticsProperties.ToggleableState) != null ||
        config.getOrNull(SemanticsProperties.Selected) != null

private fun SemanticsNode.isPlaced(): Boolean =
    touchBoundsInRoot.width > 0f && touchBoundsInRoot.height > 0f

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

    violations += fieldNamedByContentViolation(fontScale, label)

    return violations
}

/**
 * Adı **yalnız kendi içeriğinden** gelen giriş alanını bildirir (issue #15).
 *
 * [Rule.NAME] bu kusuru göremez ve sebebi [accessibleName]'in kendisi: ad
 * hesabına `EditableText` de giriyor. Yani etiketsiz bir metin alanı, içine
 * kullanıcı bir şey yazdığı **anda** adlı sayılıyor.
 *
 * Boş hâlde kapı zaten ötüyor (ad boş). Dolu hâlde susuyor — oysa TalkBack
 * kullanıcısının durumu tam tersi: alanın ne işe yaradığını en çok içi
 * doluyken bilmesi gerekir, çünkü düzeltme yapacaksa o an yapar.
 *
 * Ölçüldü (8 Eyl 2026): içe aktarma önizlemesindeki malzeme satırı alanı
 * `label` taşımıyordu. TalkBack *"3 adet kabak, düzenleme kutusu"* diyordu —
 * metnin bir **malzeme satırı** olduğunu ve düzeltilebileceğini hiç
 * söylemeden. Kapı 24 ekranı yeşil geçmişti.
 *
 * Kural, adın kaynağına bakıyor: `ContentDescription` ya da (etiketten gelen)
 * `Text` varsa alan adlıdır; ikisi de yoksa ad yalnız içeriktir ve bu bir
 * etiket değildir.
 */
private fun SemanticsNode.fieldNamedByContentViolation(
    fontScale: Float,
    label: String,
): List<A11yViolation> {
    val editable = config.getOrNull(SemanticsProperties.EditableText)?.text
    if (editable.isNullOrBlank()) return emptyList()

    val hasDescription = config.getOrNull(SemanticsProperties.ContentDescription)
        .orEmpty()
        .any { it.isNotBlank() }
    val hasLabelText = config.getOrNull(SemanticsProperties.Text)
        .orEmpty()
        .any { it.text.isNotBlank() }
    if (hasDescription || hasLabelText) return emptyList()

    return listOf(
        A11yViolation(
            rule = Rule.FIELD_NAMED_BY_CONTENT,
            fontScale = fontScale,
            node = label,
            detail = "alanın adı yalnız içeriği (\"${editable.singleLine()}\"); " +
                "TalkBack alanın ne işe yaradığını söyleyemez. label ya da " +
                "contentDescription eklenmeli",
        ),
    )
}

/**
 * Metin yerleşimi kuralları — %200 yazı ölçeği bulguları (issue #15).
 *
 * Bu iki kusur ne görsel kapıya ne adaptif kapıya görünür:
 *
 * - **Sessiz kırpılma** düğümün ölçülen boyutunu değiştirmez; `Modifier.height`
 *   ile sabitlenmiş bir düğmenin ikinci satırı çizim sırasında düşer. Adaptif
 *   kapının aradığı "ölçülen > görünen" farkı oluşmaz.
 * - **Kelime ortasından sarılma** hiçbir şeyi kırpmaz; metin tamamen oradadır,
 *   yalnız harf harf dizilir. Ölçülen genişlik ile görünen genişlik eşit kalır.
 *
 * İkisi de yalnız metnin kendi yerleşim sonucuna bakılarak görülebilir.
 *
 * `boundsInRoot` bilinçli olarak **kullanılmaz**. Kaydırılabilir bir ekranda
 * görüş alanının altında kalan düğümün sınırı sıfırdır; sütunu sıfır genişliğe
 * ezilmiş bir metnin sınırı da sıfırdır. İkisi sınırdan ayırt edilemez, oysa
 * biri normal, diğeri tam olarak aranan kusurdur. Yargı bu yüzden yalnız
 * yerleşim sonucuna dayanır — o, düğüm nerede olursa olsun doğrudur.
 */
private fun SemanticsNode.textViolations(fontScale: Float): List<A11yViolation> {
    val violations = mutableListOf<A11yViolation>()
    textLayouts().forEach { layout ->
        val text = layout.layoutInput.text.text
        if (layout.lineCount == 0 || text.isEmpty()) return@forEach
        val label = text.singleLine()

        // Yalnız **sessiz** kırpılma bildirilir. `TextOverflow.Ellipsis` ile
        // kısaltılan metin bilinçli bir tasarım kararıdır ve kullanıcı üç nokta
        // ile eksiğin farkına varır; `Clip` hiçbir işaret bırakmaz.
        //
        // Yalnız dikey eksen ölçülür. `didOverflowWidth` denendi ve kullanılamaz
        // çıktı: `size.width < multiParagraph.width` karşılaştırması tek satırlık
        // hemen her metin için doğru dönüyor (kapının ilk koşusunda 14 ekranın
        // 14'ünde, ×1 ölçekte bile). Her zaman doğru olan bir işaret hiçbir şey
        // söylemez. Bulunan gerçek kusur zaten dikey eksende: yüksekliği
        // `Modifier.height` ile sabitlenmiş bir düğmede etiket ikinci satıra
        // sarılır ve o satır çizimde düşer.
        val silentlyClipped = layout.layoutInput.overflow == TextOverflow.Clip &&
            layout.didOverflowHeight
        if (silentlyClipped) {
            violations += A11yViolation(
                rule = Rule.TEXT_TRUNCATED,
                fontScale = fontScale,
                node = label,
                detail = "dikey taşma, ${layout.lineCount} satır çizildi, " +
                    "işaret yok (overflow=Clip)",
            )
        }

        midWordBreak(layout, text)?.let { detail ->
            violations += A11yViolation(
                rule = Rule.TEXT_MID_WORD_WRAP,
                fontScale = fontScale,
                node = label,
                detail = detail,
            )
        }
    }
    return violations
}

/**
 * Satır sonlarını dolaşır ve bir kelimenin ortasına düşen ilk kırılmayı döndürür.
 *
 * Kırılmanın kendisi yeterli işaret değildir; ölçülen şey **sütunun darlığı**.
 * İlk yazılan hâli "kelime satıra sığıyor mu" diye soruyordu ve tam da yakalaması
 * gereken kusuru eliyordu: sütun tek karakter genişliğine düştüğünde hiçbir kelime
 * sığmaz, yani kırılma "zorunlu" görünür. Doğru soru tersidir — sütun bir kelime
 * taşıyabilecek genişlikte mi (bkz. [A11yAudit.MIN_CHARS_PER_LINE]).
 */
private fun midWordBreak(layout: TextLayoutResult, text: String): String? {
    for (line in 1 until layout.lineCount) {
        val start = layout.getLineStart(line)
        if (start <= 0 || start >= text.length) continue
        if (!text[start - 1].isWordChar() || !text[start].isWordChar()) continue

        val wordStart = text.wordStartAt(start)
        val wordEnd = text.wordEndAt(start)
        val word = text.substring(wordStart, wordEnd)
        val charWidth = layout.widthOf(wordStart, wordEnd) / (wordEnd - wordStart)
        val lineWidth = layout.multiParagraph.width
        val capacity = if (charWidth > 0f) lineWidth / charWidth else Float.MAX_VALUE
        if (capacity < A11yAudit.MIN_CHARS_PER_LINE) {
            return "\"%s\" %d. satırda bölündü; sütun ≈%.1f karakter genişliğinde".format(
                word,
                line + 1,
                capacity,
            )
        }
    }
    return null
}

/**
 * Kelimenin genişliği yerleşimin **kendi** ölçümünden toplanır: aynı yazı tipi,
 * aynı ölçek. Yeniden ölçmek başka bir tipografiyle karşılaştırmak olurdu.
 */
private fun TextLayoutResult.widthOf(startIndex: Int, endIndex: Int): Float {
    var width = 0f
    for (index in startIndex until endIndex) {
        width += getBoundingBox(index).width
    }
    return width
}

private fun Char.isWordChar(): Boolean = isLetterOrDigit()

private fun String.wordStartAt(offset: Int): Int {
    var index = offset
    while (index > 0 && this[index - 1].isWordChar()) index--
    return index
}

private fun String.wordEndAt(offset: Int): Int {
    var index = offset
    while (index < length && this[index].isWordChar()) index++
    return index
}

private fun SemanticsNode.textLayouts(): List<TextLayoutResult> {
    val action = config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: return emptyList()
    val results = mutableListOf<TextLayoutResult>()
    val invoked = action.action?.invoke(results) ?: false
    return if (invoked) results else emptyList()
}

private fun String.singleLine(): String {
    val flat = replace('\n', ' ').trim()
    return if (flat.length <= 40) flat else flat.take(39) + "…"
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

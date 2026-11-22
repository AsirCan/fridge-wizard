package com.fridgewizard.app.architecture

import com.fridgewizard.shared.contract.ReportRequestLimits
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Google Play'in web üzerinden hesap/veri silme sayfası (`docs/hesap-silme.md`
 * ve `docs/account-deletion.md`) ile gizlilik politikası ve kod arasındaki
 * tutarlılığı denetler (issue #106).
 *
 * Kapı altı somut iddiayı doğrular:
 * 1. İki dilde de bağımsız silme sayfası vardır ve uygulama adını (`strings.xml`)
 *    taşır.
 * 2. Uygulama içi silme düğmesi metni `values-tr`/`values` `strings.xml`'deki
 *    gerçek `settings_data_delete_button` dizesiyle birebir eşleşir.
 * 3. AI içerik bildirimi saklama süresi [ReportRequestLimits.RETENTION_DAYS]
 *    ile, hız sınırı/kota pencereleri `Application.kt` sabitleriyle tutarlıdır.
 * 4. TR ve EN gizlilik politikaları § 7 içinden kendi dilindeki silme sayfasına
 *    markdown bağlantısı verir.
 * 5. Silme sayfaları, gizlilik politikası § 1'de tanımlı aynı veri sorumlusu ve
 *    iletişim yer tutucularını kullanır.
 * 6. v1.0'da Google ile giriş kapalı olduğu için (#236, PR #247) silme
 *    sayfaları ve gizlilik politikası § 7, "Hesabımı sil" / "Delete my account"
 *    yolunu bugün mevcutmuş gibi koşulsuz anmaz.
 */
class AccountDeletionPageTest {

    private val repoRoot = File("..")

    private val deletionTr: String by lazy { read("docs/hesap-silme.md") }
    private val deletionEn: String by lazy { read("docs/account-deletion.md") }
    private val policyTr: String by lazy { read("docs/gizlilik-politikasi.md") }
    private val policyEn: String by lazy { read("docs/privacy-policy.md") }

    @Test
    fun `tarayici bozulmadi`() {
        assertEquals("Buzdolabı Sihirbazı", stringResource(STRINGS_TR, "app_name"))
        assertEquals("Fridge Wizard", stringResource(STRINGS_EN, "app_name"))
        assertTrue(
            "TR silme düğmesi dizesi okunamadı",
            stringResource(STRINGS_TR, "settings_data_delete_button").isNotBlank(),
        )
        assertTrue(
            "EN silme düğmesi dizesi okunamadı",
            stringResource(STRINGS_EN, "settings_data_delete_button").isNotBlank(),
        )

        val trPlaceholders = policySectionOnePlaceholders(policyTr, "## 1. Veri sorumlusu", "## 2.")
        assertTrue("TR § 1 yer tutucuları okunamadı: $trPlaceholders", trPlaceholders.size >= 2)
        val enPlaceholders = policySectionOnePlaceholders(policyEn, "## 1. Data controller", "## 2.")
        assertTrue("EN § 1 yer tutucuları okunamadı: $enPlaceholders", enPlaceholders.size >= 2)

        assertTrue(
            "TR § 7 bölümü okunamadı",
            sectionBetween(policyTr, "## 7. Verilerinizi silme", "## 8.").length > 200,
        )
        assertTrue(
            "EN § 7 bölümü okunamadı",
            sectionBetween(policyEn, "## 7. Deleting your data", "## 8.").length > 200,
        )
    }

    @Test
    fun `iki dilde de silme sayfasi var bos degil ve uygulama adini iceriyor`() {
        val trAppName = stringResource(STRINGS_TR, "app_name")
        val enAppName = stringResource(STRINGS_EN, "app_name")

        listOf(
            Triple("docs/hesap-silme.md", deletionTr, trAppName),
            Triple("docs/account-deletion.md", deletionEn, enAppName),
        ).forEach { (path, text, appName) ->
            assertTrue("$path çok kısa; bağımsız silme sayfası içeriği eksik olabilir.", text.length > 1_000)
            assertTrue(
                "$path uygulama adını ('$appName') içermeli (Play hesap silme URL'si gereksinimi).",
                text.contains(appName),
            )
        }
    }

    @Test
    fun `silme sayfalarindaki uygulama ici dugme metni strings xml ile birebir eslesiyor`() {
        val trDeleteButton = stringResource(STRINGS_TR, "settings_data_delete_button")
        val enDeleteButton = stringResource(STRINGS_EN, "settings_data_delete_button")
        val trSettingsTitle = stringResource(STRINGS_TR, "title_settings")
        val enSettingsTitle = stringResource(STRINGS_EN, "title_settings")

        assertTrue(
            "docs/hesap-silme.md içindeki silme düğmesi metni values-tr/strings.xml'deki " +
                "'$trDeleteButton' dizesiyle birebir eşleşmeli.",
            deletionTr.contains("\"$trDeleteButton\""),
        )
        assertTrue(
            "docs/hesap-silme.md ekran adını ('$trSettingsTitle') içermeli.",
            deletionTr.contains(trSettingsTitle),
        )

        assertTrue(
            "docs/account-deletion.md içindeki silme düğmesi metni values/strings.xml'deki " +
                "'$enDeleteButton' dizesiyle birebir eşleşmeli.",
            deletionEn.contains("\"$enDeleteButton\""),
        )
        assertTrue(
            "docs/account-deletion.md ekran adını ('$enSettingsTitle') içermeli.",
            deletionEn.contains(enSettingsTitle),
        )
    }

    @Test
    fun `saklama ve kota sureleri kod sabitleriyle tutarli`() {
        val retentionDays = ReportRequestLimits.RETENTION_DAYS
        val trNormalized = normalizeWhitespace(deletionTr)
        val enNormalized = normalizeWhitespace(deletionEn)

        assertTrue(
            "docs/hesap-silme.md içinde AI bildirim saklama süresi '$retentionDays gün' geçmeli " +
                "(ReportRequestLimits.RETENTION_DAYS).",
            trNormalized.contains("$retentionDays gün"),
        )
        assertTrue(
            "docs/account-deletion.md içinde AI bildirim saklama süresi '$retentionDays days' geçmeli " +
                "(ReportRequestLimits.RETENTION_DAYS).",
            enNormalized.contains("$retentionDays days"),
        )

        val shortWindowSeconds = backendLongConstant("DEFAULT_RATE_LIMIT_WINDOW_SECONDS")
        val accountWindowHours = backendLongConstant("DEFAULT_ACCOUNT_QUOTA_WINDOW_SECONDS") / 3_600L

        assertTrue(
            "docs/hesap-silme.md genel hız sınırı penceresini ('$shortWindowSeconds saniye') içermeli.",
            trNormalized.contains("$shortWindowSeconds saniye"),
        )
        assertTrue(
            "docs/account-deletion.md genel hız sınırı penceresini ('$shortWindowSeconds seconds') içermeli.",
            enNormalized.contains("$shortWindowSeconds seconds"),
        )
        assertTrue(
            "docs/hesap-silme.md uzun pencereli hesap kotası varsayılanını ('$accountWindowHours saat') içermeli (ADR-0022).",
            trNormalized.contains("$accountWindowHours saat"),
        )
        assertTrue(
            "docs/account-deletion.md uzun pencereli hesap kotası varsayılanını ('$accountWindowHours hours') içermeli (ADR-0022).",
            enNormalized.contains("$accountWindowHours hours"),
        )

        val policyTrSection7 = normalizeWhitespace(sectionBetween(policyTr, "## 7. Verilerinizi silme", "## 8."))
        val policyEnSection7 = normalizeWhitespace(sectionBetween(policyEn, "## 7. Deleting your data", "## 8."))
        assertTrue(
            "docs/gizlilik-politikasi.md § 7 uzun pencereli hesap kotasını ('$accountWindowHours saat') yansıtmalı (ADR-0022).",
            policyTrSection7.contains("$accountWindowHours saat"),
        )
        assertTrue(
            "docs/privacy-policy.md § 7 uzun pencereli hesap kotasını ('$accountWindowHours hours') yansıtmalı (ADR-0022).",
            policyEnSection7.contains("$accountWindowHours hours"),
        )
    }

    @Test
    fun `gizlilik politikalari bolum 7 icinden silme sayfasina baglanti veriyor`() {
        val policyTrSection7 = sectionBetween(policyTr, "## 7. Verilerinizi silme", "## 8.")
        val policyEnSection7 = sectionBetween(policyEn, "## 7. Deleting your data", "## 8.")

        assertTrue(
            "docs/gizlilik-politikasi.md § 7 içinde markdown bağlantısı olarak " +
                "'[...](hesap-silme.md)' bulunmalı (issue #106).",
            MARKDOWN_LINK_TO_TR_DELETION.containsMatchIn(policyTrSection7),
        )
        assertTrue(
            "docs/privacy-policy.md § 7 içinde markdown bağlantısı olarak " +
                "'[...](account-deletion.md)' bulunmalı (issue #106).",
            MARKDOWN_LINK_TO_EN_DELETION.containsMatchIn(policyEnSection7),
        )
    }

    @Test
    fun `silme sayfalari ile gizlilik politikalari ayni gelistirici ve iletisim yer tutucularini kullaniyor`() {
        val trPlaceholders = policySectionOnePlaceholders(policyTr, "## 1. Veri sorumlusu", "## 2.")
        val trController = trPlaceholders["Veri sorumlusu"]
            ?: error("docs/gizlilik-politikasi.md § 1'de 'Veri sorumlusu' yer tutucusu bulunamadı.")
        val trEmail = trPlaceholders["İletişim"]
            ?: error("docs/gizlilik-politikasi.md § 1'de 'İletişim' yer tutucusu bulunamadı.")

        assertTrue(
            "docs/hesap-silme.md gizlilik politikası § 1'deki geliştirici yer tutucusunu ('$trController') kullanmalı.",
            deletionTr.contains(trController),
        )
        assertTrue(
            "docs/hesap-silme.md gizlilik politikası § 1'deki iletişim yer tutucusunu ('$trEmail') kullanmalı.",
            deletionTr.contains(trEmail),
        )

        val enPlaceholders = policySectionOnePlaceholders(policyEn, "## 1. Data controller", "## 2.")
        val enController = enPlaceholders["Controller"]
            ?: error("docs/privacy-policy.md § 1'de 'Controller' yer tutucusu bulunamadı.")
        val enEmail = enPlaceholders["Contact"]
            ?: error("docs/privacy-policy.md § 1'de 'Contact' yer tutucusu bulunamadı.")

        assertTrue(
            "docs/account-deletion.md gizlilik politikası § 1'deki geliştirici yer tutucusunu ('$enController') kullanmalı.",
            deletionEn.contains(enController),
        )
        assertTrue(
            "docs/account-deletion.md gizlilik politikası § 1'deki iletişim yer tutucusunu ('$enEmail') kullanmalı.",
            deletionEn.contains(enEmail),
        )
    }

    @Test
    fun `silme sayfalari ve gizlilik politikalari hesabimi sil yolunu kosulsuz mevcut gibi anmiyor`() {
        val trAccountDeleteLabel = stringResource(STRINGS_TR, "account_delete_button")
        val enAccountDeleteLabel = stringResource(STRINGS_EN, "account_delete_button")

        val trPageViolations = findUnconditionalAccountDeletionViolations(
            markdown = deletionTr,
            accountDeleteLabel = trAccountDeleteLabel,
            unconditionalPathPattern = UNCONDITIONAL_PATH_TR,
            conditionalMarkers = CONDITIONAL_MARKERS_TR,
        )
        assertEquals(
            "docs/hesap-silme.md '$trAccountDeleteLabel' yolunu v1.0'da mevcutmuş gibi koşulsuz " +
                "anmamalı (Google girişi kapalı; #236, PR #247).",
            emptyList<String>(),
            trPageViolations,
        )

        val enPageViolations = findUnconditionalAccountDeletionViolations(
            markdown = deletionEn,
            accountDeleteLabel = enAccountDeleteLabel,
            unconditionalPathPattern = UNCONDITIONAL_PATH_EN,
            conditionalMarkers = CONDITIONAL_MARKERS_EN,
        )
        assertEquals(
            "docs/account-deletion.md '$enAccountDeleteLabel' yolunu v1.0'da mevcutmuş gibi koşulsuz " +
                "anmamalı (Google sign-in disabled; #236, PR #247).",
            emptyList<String>(),
            enPageViolations,
        )

        val policyTrSection7 = sectionBetween(policyTr, "## 7. Verilerinizi silme", "## 8.")
        val policyTrViolations = findUnconditionalAccountDeletionViolations(
            markdown = policyTrSection7,
            accountDeleteLabel = trAccountDeleteLabel,
            unconditionalPathPattern = UNCONDITIONAL_PATH_TR,
            conditionalMarkers = CONDITIONAL_MARKERS_TR,
        )
        assertEquals(
            "docs/gizlilik-politikasi.md § 7 '$trAccountDeleteLabel' yolunu yalnız Google girişi " +
                "etkinken geçerli olacak şekilde koşullu yazmalı.",
            emptyList<String>(),
            policyTrViolations,
        )

        val policyEnSection7 = sectionBetween(policyEn, "## 7. Deleting your data", "## 8.")
        val policyEnViolations = findUnconditionalAccountDeletionViolations(
            markdown = policyEnSection7,
            accountDeleteLabel = enAccountDeleteLabel,
            unconditionalPathPattern = UNCONDITIONAL_PATH_EN,
            conditionalMarkers = CONDITIONAL_MARKERS_EN,
        )
        assertEquals(
            "docs/privacy-policy.md § 7 '$enAccountDeleteLabel' yolunu yalnız Google girişi " +
                "etkinken geçerli olacak şekilde koşullu yazmalı.",
            emptyList<String>(),
            policyEnViolations,
        )
    }

    /**
     * Koşulsuz menü yolu denetiminin öz-denetimi: kapı gerçekten kırılabilir
     * olmalı, yani v1.0'da olmayan "Hesabımı sil" yolunu mevcutmuş gibi yazan
     * bir metni yakalamalı ve yalnızca koşullu v1.1 ifadesini geçirmelidir.
     */
    @Test
    fun `kosulsuz hesap silme denetimi gercek ihlalleri yakalar`() {
        val badTrPath = """
            **Hesabınızı silerek:** Hesap → **"Hesabımı sil"**. Bu işlem tüm verileri siler.
        """.trimIndent()
        assertTrue(
            "Koşulsuz TR menü yolu yakalanmalı",
            findUnconditionalAccountDeletionViolations(
                markdown = badTrPath,
                accountDeleteLabel = "Hesabımı sil",
                unconditionalPathPattern = UNCONDITIONAL_PATH_TR,
                conditionalMarkers = CONDITIONAL_MARKERS_TR,
            ).isNotEmpty(),
        )

        val badTrDirectStep = """
            Uygulamada "Hesabımı sil" düğmesine dokunarak hesabınızı kaldırabilirsiniz.
        """.trimIndent()
        assertTrue(
            "Koşulsuz TR silme adımı yakalanmalı",
            findUnconditionalAccountDeletionViolations(
                markdown = badTrDirectStep,
                accountDeleteLabel = "Hesabımı sil",
                unconditionalPathPattern = UNCONDITIONAL_PATH_TR,
                conditionalMarkers = CONDITIONAL_MARKERS_TR,
            ).isNotEmpty(),
        )

        val badEnPath = """
            **By deleting your account:** Account → **"Delete my account"**. This deletes everything.
        """.trimIndent()
        assertTrue(
            "Koşulsuz EN menü yolu yakalanmalı",
            findUnconditionalAccountDeletionViolations(
                markdown = badEnPath,
                accountDeleteLabel = "Delete my account",
                unconditionalPathPattern = UNCONDITIONAL_PATH_EN,
                conditionalMarkers = CONDITIONAL_MARKERS_EN,
            ).isNotEmpty(),
        )

        val badEnDirectStep = """
            Tap "Delete my account" in the app to remove your account.
        """.trimIndent()
        assertTrue(
            "Koşulsuz EN silme adımı yakalanmalı",
            findUnconditionalAccountDeletionViolations(
                markdown = badEnDirectStep,
                accountDeleteLabel = "Delete my account",
                unconditionalPathPattern = UNCONDITIONAL_PATH_EN,
                conditionalMarkers = CONDITIONAL_MARKERS_EN,
            ).isNotEmpty(),
        )

        val goodTrConditional = """
            İsteğe bağlı Google ile giriş ileride (v1.1) etkinleştirildiğinde "Hesabımı sil" seçeneği eklenecektir.
        """.trimIndent()
        assertEquals(
            "Koşullu TR gelecek sürüm ifadesi kabul edilmeli",
            emptyList<String>(),
            findUnconditionalAccountDeletionViolations(
                markdown = goodTrConditional,
                accountDeleteLabel = "Hesabımı sil",
                unconditionalPathPattern = UNCONDITIONAL_PATH_TR,
                conditionalMarkers = CONDITIONAL_MARKERS_TR,
            ),
        )

        val goodEnConditional = """
            When optional Google sign-in is enabled in a future release (v1.1), "Delete my account" will be added.
        """.trimIndent()
        assertEquals(
            "Koşullu EN gelecek sürüm ifadesi kabul edilmeli",
            emptyList<String>(),
            findUnconditionalAccountDeletionViolations(
                markdown = goodEnConditional,
                accountDeleteLabel = "Delete my account",
                unconditionalPathPattern = UNCONDITIONAL_PATH_EN,
                conditionalMarkers = CONDITIONAL_MARKERS_EN,
            ),
        )
    }

    private fun findUnconditionalAccountDeletionViolations(
        markdown: String,
        accountDeleteLabel: String,
        unconditionalPathPattern: Regex,
        conditionalMarkers: List<String>,
    ): List<String> {
        val paragraphs = markdown
            .replace("\r\n", "\n")
            .split(BLANK_LINE_SPLIT)
            .map { normalizeWhitespace(it).trim() }
            .filter { it.isNotEmpty() }

        val violations = mutableListOf<String>()
        paragraphs.forEach { paragraph ->
            if (!paragraph.contains(accountDeleteLabel, ignoreCase = true)) return@forEach

            if (unconditionalPathPattern.containsMatchIn(paragraph)) {
                violations += "Koşulsuz menü yolu kalıbı: $paragraph"
                return@forEach
            }
            val hasConditionalMarker = conditionalMarkers.any { marker ->
                paragraph.contains(marker, ignoreCase = true)
            }
            if (!hasConditionalMarker) {
                violations += "Koşul/gelecek sürüm belirteci eksik: $paragraph"
            }
        }
        return violations
    }

    private fun policySectionOnePlaceholders(
        markdown: String,
        heading: String,
        nextHeading: String,
    ): Map<String, String> {
        val section = sectionBetween(markdown, heading, nextHeading)
        return section.lines()
            .map { it.trim() }
            .filter { it.startsWith("|") && it.endsWith("|") }
            .map { line -> line.trim('|').split("|").map { it.trim() } }
            .filter { it.size >= 2 }
            .mapNotNull { cells ->
                val placeholder = PLACEHOLDER_TOKEN.find(cells[1])?.value ?: return@mapNotNull null
                cells[0] to placeholder
            }
            .toMap()
    }

    private fun sectionBetween(markdown: String, startHeading: String, endHeading: String): String {
        val normalized = markdown.replace("\r\n", "\n")
        assertTrue("'$startHeading' başlığı bulunamadı.", normalized.contains(startHeading))
        val afterStart = normalized.substringAfter(startHeading)
        assertTrue("'$endHeading' bitiş başlığı bulunamadı.", afterStart.contains("\n$endHeading"))
        return afterStart.substringBefore("\n$endHeading")
    }

    private fun stringResource(relativePath: String, name: String): String {
        val file = repoRoot.resolve(relativePath)
        assertTrue("strings.xml bulunamadı: ${file.absolutePath}", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue
            if (element.getAttribute("name") == name) {
                return element.textContent
            }
        }
        error("'$name' dizesi $relativePath içinde bulunamadı.")
    }

    private fun backendLongConstant(name: String): Long {
        val file = repoRoot.resolve(BACKEND_APPLICATION)
        assertTrue("Application.kt bulunamadı: ${file.absolutePath}", file.isFile)
        val match = Regex("""const val $name = ([\d_]+)L""").find(file.readText())
        assertTrue("$name sabiti $BACKEND_APPLICATION içinde bulunamadı.", match != null)
        return match!!.groupValues[1].replace("_", "").toLong()
    }

    private fun read(relativePath: String): String {
        val file = repoRoot.resolve(relativePath)
        assertTrue("belge bulunamadı: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private fun normalizeWhitespace(text: String): String =
        text.replace(WHITESPACE_RUN, " ")

    private companion object {
        const val STRINGS_TR = "app/src/main/res/values-tr/strings.xml"
        const val STRINGS_EN = "app/src/main/res/values/strings.xml"
        const val BACKEND_APPLICATION = "backend/src/main/kotlin/com/fridgewizard/backend/Application.kt"

        val WHITESPACE_RUN = Regex("""\s+""")
        val BLANK_LINE_SPLIT = Regex("""\n\s*\n""")
        val PLACEHOLDER_TOKEN = Regex("""\[[^\[\]]+]""")

        val MARKDOWN_LINK_TO_TR_DELETION = Regex("""\[[^]]+]\(hesap-silme\.md\)""")
        val MARKDOWN_LINK_TO_EN_DELETION = Regex("""\[[^]]+]\(account-deletion\.md\)""")

        val UNCONDITIONAL_PATH_TR = Regex(
            """Hesap\s*(?:→|->)\s*[\*"]*Hesabımı sil""",
            RegexOption.IGNORE_CASE,
        )
        val UNCONDITIONAL_PATH_EN = Regex(
            """Account\s*(?:→|->)\s*[\*"]*Delete my account""",
            RegexOption.IGNORE_CASE,
        )

        val CONDITIONAL_MARKERS_TR = listOf(
            "v1.1",
            "etkinleştirildiğinde",
            "etkin olduğu sürümlerde",
            "açıldığında",
            "ileride",
            "eklenecek",
            "sunulacak",
        )
        val CONDITIONAL_MARKERS_EN = listOf(
            "v1.1",
            "future release",
            "when optional google sign-in is enabled",
            "when google sign-in is enabled",
            "only in builds where google sign-in is enabled",
            "will be added",
            "will sign you out",
        )
    }
}

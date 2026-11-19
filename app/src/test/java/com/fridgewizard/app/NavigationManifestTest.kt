package com.fridgewizard.app

import java.io.File
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Attr
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource

/**
 * Geri davranışı ve niyet filtresi yüzeyi için manifest kapısı (issue #16, issue #195,
 * ADR-0014 Karar 5, 6 ve 7).
 *
 * - **ADR-0014 Karar 5 (predictive back)**: `enableOnBackInvokedCallback="true"` tek satırlık
 *   bir onaydır ve kaybolduğunda hiçbir işlev testi kırılmaz; geri davranışının tamamı
 *   `OnBackPressedDispatcher` üzerinden akmalı, `onBackPressed()` ezmesi bulunmamalıdır.
 * - **ADR-0014 Karar 6 (deep link ertelemesi)**: Gelen deep link yüzeyi (`ACTION_VIEW`,
 *   `CATEGORY_BROWSABLE`, `android:autoVerify`, `<data>` içinde `scheme`/`host`/`port`/`path*`)
 *   hâlâ kapalı ve yasaktır.
 * - **ADR-0014 Karar 7 (issue #195 — Paylaş menüsünden tarif içe aktarma)**: `MainActivity`
 *   `android:launchMode="singleTask"` ile çalışır ve yalnızca `ACTION_SEND` + `CATEGORY_DEFAULT`
 *   + tek `<data android:mimeType="text/plain" />` filtresini kabul eder.
 *
 * **Neden "sayı" değil "ad" ile sayıyoruz?**
 * Eski kapı `filterCount == 1` sayıyordu. İzin verilen filtre sayısını `2`'ye çıkarmak kapıyı
 * sessizce gevşetir: biri `SHARE_TEXT`'i silip yerine `VIEW` filtresi koyabilir ya da `LAUNCHER`'ı
 * kopyalayabilir ve çıplak sayı yine tutar. Bunun yerine izin verilen filtreler **adıyla**
 * (`LAUNCHER`, `SHARE_TEXT`) tam çok-küme olarak tanımlanır; bir
 * sonraki yeni filtre ya da mevcut `SHARE_TEXT` filtresinin izinsiz genişletilmesi (text/ joker MIME,
 * `scheme`/`host`, `SEND_MULTIPLE`, `autoVerify` vb.) kapıya doğrudan çarpar ve yeni bir ADR
 * kararı olmadan geçemez.
 *
 * Ayrıştırma düzenli ifade + yorum ayıklama yerine ad alanı farkındalıklı (namespace-aware)
 * JDK DOM ile yapılır; XML yorumları doğal olarak yok sayılır (issue #164'teki sahte alarm
 * sınıfı kapatılır), bileşen ve öznitelik denetimleri yapısal olarak yürütülür.
 */
class NavigationManifestTest {

    private val manifest: String by lazy {
        val file = File("src/main/AndroidManifest.xml")
        assertTrue("manifest bulunamadı: ${file.absolutePath}", file.exists())
        file.readText()
    }

    @Test
    fun `predictive back opt-in manifestte acik`() {
        val parsed = parseManifest(manifest)
        assertEquals(
            "Uygulama predictive back'e katılmalı (ADR-0014 Karar 5).",
            "true",
            parsed.enableOnBackInvokedCallback,
        )
    }

    /**
     * Opt-in'in ön koşulu: geri davranışının tamamı `OnBackPressedDispatcher`
     * üzerinden akmalı. `onBackPressed()` ezmesi bayrakla birlikte **hiç
     * çağrılmaz** hâle gelir; ezme geri gelirse davranış sessizce ölür.
     */
    @Test
    fun `onBackPressed ezmesi yok`() {
        val overrides = File("src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("override fun onBackPressed(") }
            .map { it.name }
            .toList()

        assertTrue(
            "onBackPressed() ezmesi bulundu: $overrides. enableOnBackInvokedCallback " +
                "açıkken bu metot çağrılmaz; geri davranışı OnBackPressedCallback'e taşınmalı.",
            overrides.isEmpty(),
        )
    }

    @Test
    fun `gercek manifest tum kurallardan gecer`() {
        val violations = validateManifest(manifest)
        assertTrue(
            "Gerçek AndroidManifest.xml kapı ihlali üretti:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    /**
     * Ayrıştırıcının kendi kör noktası: DOM ayrıştırıcısı bozulur ya da elemanları
     * hiç görmezse kapı sessizce yeşil kalabilir. Gerçek manifestte MainActivity,
     * receiver, service, provider ve iki filtrenin gerçekten okunduğunu; ayrıca
     * XML yorumlarının beyan sayılmadığını ve sentetik taban şablonunun temiz
     * geçtiğini doğrular.
     */
    @Test
    fun `ayristirici gercek manifestteki bilesenleri ve yorumlari goruyor`() {
        assertTrue(
            "Gerçek manifestte XML yorumu yok; yorum yok sayma davranışı ölçülemiyor.",
            manifest.contains("<!--"),
        )

        val parsed = parseManifest(manifest)
        val activityNames = parsed.activities.map { it.androidAttr("name") }
        val receiverNames = parsed.receivers.map { it.androidAttr("name") }

        assertTrue(
            "Ayrıştırıcı MainActivity'yi göremedi; bulunan activity'ler: $activityNames",
            activityNames.any(::isMainActivityName),
        )
        assertTrue(
            "Ayrıştırıcı gerçek manifestteki receiver'ları göremedi; bulunanlar: $receiverNames",
            ".presentation.cooking.notification.CookingTimerReceiver" in receiverNames,
        )
        assertTrue(
            "Ayrıştırıcı gerçek manifestteki service tanımlarını göremedi.",
            parsed.services.isNotEmpty(),
        )
        assertTrue(
            "Ayrıştırıcı gerçek manifestteki provider tanımlarını göremedi.",
            parsed.providers.isNotEmpty(),
        )
        assertTrue(
            "Gerçek manifestte activity-alias tanımı beklenmiyor.",
            parsed.activityAliases.isEmpty(),
        )
        assertEquals(
            "Gerçek manifestte MainActivity üzerinde tam olarak iki izinli filtre görülmeli.",
            AllowedFilter.entries.size,
            parsed.intentFilters.size,
        )

        val baselineViolations = validateManifest(syntheticManifest())
        assertTrue(
            "Sentetik taban manifest temiz olmalı ki negatif testler yalnız enjekte edilen ihlalle düşsün: $baselineViolations",
            baselineViolations.isEmpty(),
        )

        val commentedFilterManifest = syntheticManifest(
            extraComponents = """
                <!--
                <receiver android:name=".FakeReceiver" android:exported="false">
                    <intent-filter>
                        <action android:name="android.intent.action.VIEW" />
                        <category android:name="android.intent.category.BROWSABLE" />
                        <data android:scheme="https" android:host="example.com" />
                    </intent-filter>
                </receiver>
                -->
                $DEFAULT_RECEIVER_XML
            """.trimIndent(),
        )
        val commentedViolations = validateManifest(commentedFilterManifest)
        assertTrue(
            "XML yorumundaki intent-filter ihlal üretmemeli (issue #164): $commentedViolations",
            commentedViolations.isEmpty(),
        )
    }

    // -------------------------------------------------------------------------
    // Negatif sentetik manifest testleri — her biri ayrı bir kaçış yolunu kapatır
    // -------------------------------------------------------------------------

    @Test
    fun `sentetik - ikinci LAUNCHER kopyasi ihlal uretir`() {
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$LAUNCHER_FILTER_XML\n$SHARE_TEXT_FILTER_XML",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "İkinci LAUNCHER kopyası ihlal üretmeliydi.",
            violations.any { it.contains("LAUNCHER") && it.contains("birden fazla") },
        )
    }

    @Test
    fun `sentetik - ucuncu filtre PROCESS_TEXT ihlal uretir`() {
        val processTextFilter = """
            <intent-filter>
                <action android:name="android.intent.action.PROCESS_TEXT" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$SHARE_TEXT_FILTER_XML\n$processTextFilter",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "PROCESS_TEXT üçüncü filtresi ihlal üretmeliydi.",
            violations.any { it.contains("PROCESS_TEXT") },
        )
    }

    @Test
    fun `sentetik - VIEW ve BROWSABLE scheme filtresi ihlal uretir`() {
        val deepLinkFilter = """
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="https" android:host="fridgewizard.app" android:pathPrefix="/recipe" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$SHARE_TEXT_FILTER_XML\n$deepLinkFilter",
        )
        val violations = validateManifest(xml)
        assertTrue("ACTION_VIEW ihlali raporlanmalıydı: $violations", violations.any { it.contains("ACTION_VIEW") })
        assertTrue(
            "CATEGORY_BROWSABLE ihlali raporlanmalıydı: $violations",
            violations.any { it.contains("CATEGORY_BROWSABLE") },
        )
        assertTrue("scheme/host/path ihlali raporlanmalıydı: $violations", violations.any { it.contains("scheme=") })
    }

    @Test
    fun `sentetik - SEND filtresinde scheme ve host iceren data ihlal uretir`() {
        val sendWithUriData = """
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" android:scheme="https" android:host="example.com" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$sendWithUriData",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "SEND filtresindeki scheme/host özniteliği ihlal üretmeliydi: $violations",
            violations.any { it.contains("scheme=") } && violations.any { it.contains("host=") },
        )
    }

    @Test
    fun `sentetik - SEND filtresinde text yildiz mimeType ihlal uretir`() {
        val wildcardTextFilter = """
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/*" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$wildcardTextFilter",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "mimeType=\"text/*\" ihlal üretmeliydi: $violations",
            violations.any { it.contains("text/*") },
        )
    }

    @Test
    fun `sentetik - SEND filtresinde tum turler mimeType ihlal uretir`() {
        val wildcardAllFilter = """
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="*/*" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$wildcardAllFilter",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "mimeType=\"*/*\" ihlal üretmeliydi: $violations",
            violations.any { it.contains("*/*") },
        )
    }

    @Test
    fun `sentetik - SEND_MULTIPLE eylemi ihlal uretir`() {
        val sendMultipleFilter = """
            <intent-filter>
                <action android:name="android.intent.action.SEND_MULTIPLE" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$sendMultipleFilter",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "ACTION_SEND_MULTIPLE ihlal üretmeliydi: $violations",
            violations.any { it.contains("SEND_MULTIPLE") },
        )
    }

    @Test
    fun `sentetik - DEFAULT kategorisi eksik SEND filtresi ihlal uretir`() {
        val sendWithoutDefault = """
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$sendWithoutDefault",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "DEFAULT kategorisi eksik SEND filtresi ihlal üretmeliydi: $violations",
            violations.any { it.contains("SHARE_TEXT") },
        )
    }

    @Test
    fun `sentetik - SEND filtresinde ikinci data ogesi ihlal uretir`() {
        val sendWithTwoData = """
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
                <data android:mimeType="text/html" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$sendWithTwoData",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "SEND filtresindeki ikinci <data> öğesi ihlal üretmeliydi: $violations",
            violations.any { it.contains("text/html") } && violations.any { it.contains("SHARE_TEXT") },
        )
    }

    @Test
    fun `sentetik - autoVerify true ihlal uretir`() {
        val autoVerifyFilter = """
            <intent-filter android:autoVerify="true">
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        """
        val xml = syntheticManifest(
            mainActivityFilters = "$LAUNCHER_FILTER_XML\n$autoVerifyFilter",
        )
        val violations = validateManifest(xml)
        assertTrue(
            "android:autoVerify=\"true\" ihlal üretmeliydi: $violations",
            violations.any { it.contains("autoVerify") },
        )
    }

    @Test
    fun `sentetik - receiver uzerinde intent filter ihlal uretir`() {
        val receiverWithFilter = """
            <receiver
                android:name=".presentation.cooking.notification.CookingTimerReceiver"
                android:exported="true">
                <intent-filter>
                    <action android:name="com.fridgewizard.app.ACTION_TIMER" />
                </intent-filter>
            </receiver>
        """
        val xml = syntheticManifest(extraComponents = receiverWithFilter)
        val violations = validateManifest(xml)
        assertTrue(
            "receiver üzerindeki intent-filter ihlal üretmeliydi: $violations",
            violations.any { it.contains("<receiver>") },
        )
    }

    @Test
    fun `sentetik - activity-alias uzerinde intent filter ihlal uretir`() {
        val aliasWithFilter = """
            <activity-alias
                android:name=".ShareAlias"
                android:exported="true"
                android:targetActivity=".MainActivity">
                <intent-filter>
                    <action android:name="android.intent.action.SEND" />
                    <category android:name="android.intent.category.DEFAULT" />
                    <data android:mimeType="text/plain" />
                </intent-filter>
            </activity-alias>
            $DEFAULT_RECEIVER_XML
        """
        val xml = syntheticManifest(extraComponents = aliasWithFilter)
        val violations = validateManifest(xml)
        assertTrue(
            "activity-alias üzerindeki intent-filter ihlal üretmeliydi: $violations",
            violations.any { it.contains("<activity-alias>") },
        )
    }

    @Test
    fun `sentetik - launchMode standard ihlal uretir`() {
        val xml = syntheticManifest(launchModeAttr = "standard")
        val violations = validateManifest(xml)
        assertTrue(
            "launchMode=\"standard\" ihlal üretmeliydi: $violations",
            violations.any { it.contains("launchMode") && it.contains("standard") },
        )
    }

    @Test
    fun `sentetik - launchMode eksik ihlal uretir`() {
        val xml = syntheticManifest(launchModeAttr = null)
        val violations = validateManifest(xml)
        assertTrue(
            "Eksik launchMode ihlal üretmeliydi: $violations",
            violations.any { it.contains("launchMode") && it.contains("<tanımsız>") },
        )
    }

    @Test
    fun `sentetik - SEND filtresi eksik yalniz LAUNCHER ihlal uretir`() {
        val xml = syntheticManifest(mainActivityFilters = LAUNCHER_FILTER_XML)
        val violations = validateManifest(xml)
        assertTrue(
            "Eksik SHARE_TEXT filtresi de ihlal üretmeliydi: $violations",
            violations.any { it.contains("SHARE_TEXT") && it.contains("eksik") },
        )
    }

    // -------------------------------------------------------------------------
    // Saf doğrulama ve JDK DOM ayrıştırma mantığı
    // -------------------------------------------------------------------------

    /**
     * Verilen manifest XML metnini ADR-0014 Karar 6 ve 7 kurallarına göre
     * doğrular ve tespit edilen ihlallerin listesini döner; boş liste temiz
     * manifest anlamına gelir.
     */
    internal fun validateManifest(xml: String): List<String> {
        val parsed = parseManifest(xml)
        val violations = mutableListOf<String>()

        val mainActivities = parsed.activities.filter { isMainActivityName(it.androidAttr("name")) }
        when (mainActivities.size) {
            0 -> violations += "Manifestte MainActivity tanımı bulunamadı."
            1 -> {
                val launchMode = mainActivities.single().androidAttr("launchMode")
                if (launchMode != EXPECTED_LAUNCH_MODE) {
                    violations += "MainActivity android:launchMode='$EXPECTED_LAUNCH_MODE' olmalı; " +
                        "bulunan: '${launchMode.ifEmpty { "<tanımsız>" }}' (ADR-0014 Karar 7, #195)."
                }
            }
            else -> violations += "Manifestte birden fazla MainActivity tanımı var (${mainActivities.size})."
        }

        val mainActivityAllowedCounts = mutableMapOf<AllowedFilter, Int>()

        parsed.intentFilters.forEach { filter ->
            if (filter.autoVerifyAttr != null) {
                violations += "intent-filter üzerinde autoVerify yasak " +
                    "(${filter.autoVerifyAttr.localName}=${filter.autoVerifyAttr.value}, ADR-0014 Karar 6): " +
                    filter.summary()
            }
            if (ACTION_VIEW in filter.actions) {
                violations += "ACTION_VIEW niyet filtresi yasak (ADR-0014 Karar 6: deep link kapalı): " +
                    filter.summary()
            }
            if (CATEGORY_BROWSABLE in filter.categories) {
                violations += "CATEGORY_BROWSABLE kategorisi yasak (ADR-0014 Karar 6: deep link kapalı): " +
                    filter.summary()
            }
            filter.dataElements.forEach { attrs ->
                attrs.filter { isForbiddenDataAttribute(it.localName) }.forEach { attr ->
                    violations += "<data> içinde yasak URI özniteliği (${attr.localName}=${attr.value}, " +
                        "ADR-0014 Karar 6): ${filter.summary()}"
                }
            }
            if (filter.unexpectedChildren.isNotEmpty()) {
                violations += "intent-filter içinde beklenmeyen alt öğeler (${filter.unexpectedChildren}): " +
                    filter.summary()
            }

            val isOnMainActivity = filter.parentTag == "activity" && isMainActivityName(filter.parentName)
            if (!isOnMainActivity) {
                violations += "MainActivity dışındaki bileşende (<${filter.parentTag}> name='${filter.parentName}') " +
                    "intent-filter yasak: ${filter.summary()}"
            } else {
                val matched = filter.matchAllowed()
                if (matched == null) {
                    violations += "MainActivity altında izin verilen kümeye uymayan intent-filter: " +
                        filter.summary()
                } else {
                    mainActivityAllowedCounts[matched] = (mainActivityAllowedCounts[matched] ?: 0) + 1
                }
            }
        }

        AllowedFilter.entries.forEach { allowed ->
            val count = mainActivityAllowedCounts[allowed] ?: 0
            when {
                count == 0 -> violations += "MainActivity altında zorunlu izinli filtre eksik: ${allowed.name}."
                count > 1 -> violations += "MainActivity altında izinli filtre birden fazla tanımlanmış: " +
                    "${allowed.name} ($count kez)."
            }
        }

        return violations
    }

    private fun parseManifest(xml: String): ParsedManifest {
        val document = parseDocument(xml)
        val application = document.elementsByTag("application").firstOrNull()
        val enableOnBackInvoked = application?.androidAttr("enableOnBackInvokedCallback").orEmpty()

        val filters = document.elementsByTag("intent-filter").map { filterEl ->
            val parent = filterEl.parentNode as? Element
            val parentTag = parent?.localName ?: parent?.nodeName ?: "<kök>"
            val parentName = parent?.androidAttr("name").orEmpty()

            val actions = mutableListOf<String>()
            val categories = mutableListOf<String>()
            val dataElements = mutableListOf<List<XmlAttr>>()
            val unexpectedChildren = mutableListOf<String>()

            filterEl.childElements().forEach { child ->
                when (child.localName ?: child.nodeName) {
                    "action" -> actions += child.androidAttr("name")
                    "category" -> categories += child.androidAttr("name")
                    "data" -> dataElements += child.nonXmlnsAttributes()
                    else -> unexpectedChildren += (child.localName ?: child.nodeName)
                }
            }

            val autoVerifyAttr = filterEl.nonXmlnsAttributes()
                .firstOrNull { it.localName == "autoVerify" }

            ParsedIntentFilter(
                parentTag = parentTag,
                parentName = parentName,
                actions = actions,
                categories = categories,
                dataElements = dataElements,
                unexpectedChildren = unexpectedChildren,
                autoVerifyAttr = autoVerifyAttr,
            )
        }

        return ParsedManifest(
            enableOnBackInvokedCallback = enableOnBackInvoked,
            activities = document.elementsByTag("activity"),
            activityAliases = document.elementsByTag("activity-alias"),
            receivers = document.elementsByTag("receiver"),
            services = document.elementsByTag("service"),
            providers = document.elementsByTag("provider"),
            intentFilters = filters,
        )
    }

    private fun parseDocument(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        }
        return factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    }

    private fun Document.elementsByTag(tagName: String): List<Element> {
        val nodes = getElementsByTagName(tagName)
        return buildList(nodes.length) {
            for (i in 0 until nodes.length) {
                add(nodes.item(i) as Element)
            }
        }
    }

    private fun Element.childElements(): List<Element> {
        val nodes = childNodes
        return buildList {
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element) {
                    add(node)
                }
            }
        }
    }

    private fun Element.androidAttr(localName: String): String =
        getAttributeNS(ANDROID_NS, localName)

    private fun Element.nonXmlnsAttributes(): List<XmlAttr> {
        val map = attributes
        return buildList {
            for (i in 0 until map.length) {
                val attr = map.item(i) as Attr
                if (attr.namespaceURI == XMLConstants.XMLNS_ATTRIBUTE_NS_URI || attr.nodeName == "xmlns") {
                    continue
                }
                add(
                    XmlAttr(
                        namespaceUri = attr.namespaceURI,
                        localName = attr.localName ?: attr.nodeName,
                        value = attr.value,
                    ),
                )
            }
        }
    }

    private fun isMainActivityName(name: String): Boolean =
        name == ".MainActivity" || name == "$APP_PACKAGE.MainActivity"

    private fun isForbiddenDataAttribute(localName: String): Boolean =
        localName in FORBIDDEN_DATA_ATTRIBUTES ||
            localName.startsWith("path") ||
            localName.startsWith("ssp")

    private fun syntheticManifest(
        launchModeAttr: String? = EXPECTED_LAUNCH_MODE,
        mainActivityFilters: String = "$LAUNCHER_FILTER_XML\n$SHARE_TEXT_FILTER_XML",
        extraComponents: String = DEFAULT_RECEIVER_XML,
    ): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">""")
        appendLine("""    <application android:enableOnBackInvokedCallback="true">""")
        append("        <activity android:name=\".MainActivity\" android:exported=\"true\"")
        if (launchModeAttr != null) {
            append(" android:launchMode=\"$launchModeAttr\"")
        }
        appendLine(">")
        if (mainActivityFilters.isNotBlank()) {
            appendLine(mainActivityFilters)
        }
        appendLine("        </activity>")
        if (extraComponents.isNotBlank()) {
            appendLine(extraComponents)
        }
        appendLine("    </application>")
        appendLine("</manifest>")
    }

    private enum class AllowedFilter {
        LAUNCHER,
        SHARE_TEXT,
    }

    private data class XmlAttr(
        val namespaceUri: String?,
        val localName: String,
        val value: String,
    )

    private data class ParsedIntentFilter(
        val parentTag: String,
        val parentName: String,
        val actions: List<String>,
        val categories: List<String>,
        val dataElements: List<List<XmlAttr>>,
        val unexpectedChildren: List<String>,
        val autoVerifyAttr: XmlAttr?,
    ) {
        fun matchAllowed(): AllowedFilter? {
            if (autoVerifyAttr != null || unexpectedChildren.isNotEmpty()) return null
            return when {
                actions == listOf(ACTION_MAIN) &&
                    categories == listOf(CATEGORY_LAUNCHER) &&
                    dataElements.isEmpty() -> AllowedFilter.LAUNCHER

                actions == listOf(ACTION_SEND) &&
                    categories == listOf(CATEGORY_DEFAULT) &&
                    dataElements == listOf(
                        listOf(
                            XmlAttr(
                                namespaceUri = ANDROID_NS,
                                localName = "mimeType",
                                value = MIME_TEXT_PLAIN,
                            ),
                        ),
                    ) -> AllowedFilter.SHARE_TEXT

                else -> null
            }
        }

        fun summary(): String {
            val dataSummary = dataElements.joinToString("; ") { attrs ->
                attrs.joinToString(", ") { "${it.localName}=${it.value}" }
            }
            return "parent=$parentTag($parentName), actions=$actions, categories=$categories, data=[$dataSummary]"
        }
    }

    private data class ParsedManifest(
        val enableOnBackInvokedCallback: String,
        val activities: List<Element>,
        val activityAliases: List<Element>,
        val receivers: List<Element>,
        val services: List<Element>,
        val providers: List<Element>,
        val intentFilters: List<ParsedIntentFilter>,
    )

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        const val APP_PACKAGE = "com.fridgewizard.app"
        const val EXPECTED_LAUNCH_MODE = "singleTask"

        const val ACTION_MAIN = "android.intent.action.MAIN"
        const val ACTION_SEND = "android.intent.action.SEND"
        const val ACTION_VIEW = "android.intent.action.VIEW"

        const val CATEGORY_LAUNCHER = "android.intent.category.LAUNCHER"
        const val CATEGORY_DEFAULT = "android.intent.category.DEFAULT"
        const val CATEGORY_BROWSABLE = "android.intent.category.BROWSABLE"

        const val MIME_TEXT_PLAIN = "text/plain"

        val FORBIDDEN_DATA_ATTRIBUTES = setOf(
            "scheme",
            "host",
            "port",
            "path",
            "pathPrefix",
            "pathPattern",
            "pathSuffix",
            "pathAdvancedPattern",
            "ssp",
            "sspPrefix",
            "sspPattern",
            "sspSuffix",
        )

        const val LAUNCHER_FILTER_XML = """
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>"""

        const val SHARE_TEXT_FILTER_XML = """
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>"""

        const val DEFAULT_RECEIVER_XML = """
        <receiver
            android:name=".presentation.cooking.notification.CookingTimerReceiver"
            android:exported="false" />"""
    }
}

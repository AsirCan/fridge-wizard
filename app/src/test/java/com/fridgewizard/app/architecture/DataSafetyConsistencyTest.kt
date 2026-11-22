package com.fridgewizard.app.architecture

import com.fridgewizard.app.data.image.AndroidImageEncoder
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Veri Güvenliği beyanı ile gizlilik politikasının **aynı şeyi söylediğini**
 * denetler (issue #9 kapsam maddesi: *"Data Safety formu ile çapraz tutarlılık
 * kontrolü"*).
 *
 * `PrivacyPolicyClaimsTest` politikayı **koda** bağlar. Bu test üçüncü belgeyi
 * zincire ekler: `docs/data-safety.md`, Play formuna girilecek cevapları tutuyor
 * ve politikayla aynı olguları tekrar ediyor. Üç belge aynı gerçeği anlatıyorsa
 * biri değişip diğerleri kaldığında **hangisinin doğru olduğu belli olmaz** —
 * ve Play açısından form ile uygulamanın davranışı arasındaki her fark politika
 * ihlalidir.
 *
 * Zincir şöyle: kod → gizlilik politikası (TR + EN) → Veri Güvenliği cevapları.
 * Bir sabit değişirse `PrivacyPolicyClaimsTest`, bir cümle ayrışırsa bu test
 * kırmızıya döner.
 *
 * **Kapsamadığı şey:** formun Play Console'a doğru girildiğini doğrulayamaz.
 * Belge ile konsol arasındaki adım insanda; test yalnız belgenin doğru olmasını
 * garanti eder.
 */
class DataSafetyConsistencyTest {

    private val repoRoot = File("..")

    private val dataSafety: String by lazy { read("docs/data-safety.md") }
    private val policyTr: String by lazy { read("docs/gizlilik-politikasi.md") }
    private val policyEn: String by lazy { read("docs/privacy-policy.md") }
    private val storeListing: String by lazy { read("docs/store-listing.md") }

    @Test
    fun `veri guvenligi belgesi var ve bos degil`() {
        assertTrue(
            "docs/data-safety.md çok kısa; form cevapları eksik olabilir.",
            dataSafety.length > 2_000,
        )
    }

    /**
     * Görselin küçültüldüğü kenar üç belgede de aynı olmalı ve koddaki sabitle
     * eşleşmeli. Bu sayı Play formunda "fotoğraf toplanmıyor, işleniyor"
     * ayrımının dayanağı; belgeler ayrışırsa beyanın gerekçesi de ayrışır.
     */
    @Test
    fun `gorsel boyutu uc belgede de kodla ayni`() {
        val dimension = AndroidImageEncoder.MAX_DIMENSION_PX.toString()
        listOf(
            "docs/data-safety.md" to dataSafety,
            "docs/gizlilik-politikasi.md" to policyTr,
            "docs/privacy-policy.md" to policyEn,
        ).forEach { (path, text) ->
            assertTrue(
                "$path içinde görsel kenarı ($dimension px) geçmiyor. " +
                    "Kod sabiti değiştiyse üç belge birlikte güncellenmeli (issue #9, #8).",
                text.contains(dimension),
            )
        }
    }

    /**
     * "Tek izin CAMERA" cümlesi hem politikada hem formda var. Manifest'e yeni
     * bir izin eklendiğinde `PrivacyPolicyClaimsTest` zaten kırmızıya döner;
     * bu test o cümlenin **form belgesinden de** düşmediğini garanti eder.
     */
    @Test
    fun `kamera izni beyani her iki belgede de geciyor`() {
        assertTrue(
            "docs/data-safety.md CAMERA iznine değinmiyor; hassas izin beyanının " +
                "dayanağı belgesiz kalır.",
            dataSafety.contains("CAMERA"),
        )
        // Politika metni kullanıcıya yazılmış: izni sabit adıyla değil, çekimli
        // hâliyle anıyor ("tek izin **kameradır**"). Manifest sabitini arayan bir
        // denetim burada yanlış yere kırmızıya döner — kapının aradığı şey
        // cümlenin varlığı, yazım biçimi değil.
        assertTrue(
            "docs/gizlilik-politikasi.md kamera iznine değinmiyor.",
            policyTr.contains("kamera", ignoreCase = true),
        )
        assertTrue(
            "docs/privacy-policy.md kamera iznine değinmiyor.",
            policyEn.contains("camera", ignoreCase = true),
        )
    }

    /**
     * Özet cevap, toplanan tek isteğe bağlı veri türünü (AI içerik bildirimi)
     * ve paylaşım yapılmadığını açıkça beyan etmeli; eski "hiç veri toplamıyor"
     * iddiası geri dönememeli (issue #8, #9, #235).
     */
    @Test
    fun `ozet cevap tek istege bagli toplama ve paylasimsizlik beyanini tasiyor`() {
        val summary = section(dataSafety, SUMMARY_HEADING)
        val normalized = normalizeWhitespace(summary)

        assertTrue(
            "docs/data-safety.md § Özet cevap '$EXPECTED_COLLECTED_DATA_TYPE' " +
                "veri türünü açıkça beyan etmeli (issue #235).",
            normalized.contains(EXPECTED_COLLECTED_DATA_TYPE),
        )
        assertTrue(
            "docs/data-safety.md § Özet cevap isteğe bağlı toplamayı belirtmeli.",
            normalized.contains("isteğe bağlı", ignoreCase = true),
        )
        assertTrue(
            "docs/data-safety.md § Özet cevap verinin üçüncü taraflarla " +
                "paylaşılmadığını belirtmeli.",
            normalized.contains("paylaşılmaz", ignoreCase = true),
        )
        assertFalse(
            "docs/data-safety.md § Özet cevap hâlâ 'kullanıcı verisi toplamıyor' " +
                "diyor; 90 gün saklanan AI içerik bildirimi toplanan veridir (issue #235).",
            normalized.contains("kullanıcı verisi toplamıyor", ignoreCase = true),
        )
    }

    /**
     * Belgenin en kolay çürüyen kısmı, bugünkü cevabın **ne zaman
     * geçersizleşeceğini** söyleyen bölüm. O bölüm silinirse form ilk sürüm için
     * doğru kalır ama hesap/senkron/abonelik yayına girdiğinde kimse yeniden
     * doldurulması gerektiğini hatırlamaz — issue #8'e 15 Ağustos'ta düşülen
     * uyarının tamamı buydu.
     */
    @Test
    fun `gelecek degisiklik uyarisi belgede duruyor`() {
        listOf("#103", "#104", "#105", "#106").forEach { issue ->
            assertTrue(
                "docs/data-safety.md $issue'e değinmiyor. Bugünkü beyanın hangi işle " +
                    "geçersizleşeceği yazılı kalmalı.",
                dataSafety.contains(issue),
            )
        }
    }

    /**
     * § Veri türü tablosunun satırları: *(Play veri türü, "Toplanıyor?" cevabı)*.
     *
     * Ayrıştırma **yalnız o bölüme** kapalı ve bu bir zorunluluk: belgede başka
     * tablolar da var ve ikisi bu kuralı kasten çiğniyor gibi görünür —
     * § Güvenlik uygulamaları bölümünde cevaplar "**Evet**", § Hesap, senkron
     * ve abonelik geldiğinde ne değişir tablosunda ise hücreler "**toplanır**"
     * diyor. Belge geneline bakan bir denetim, doğru yazılmış iki tablo
     * yüzünden kırmızıya dönerdi.
     */
    private val dataTypeRows: List<Pair<String, String>> by lazy {
        parseTableRows(section(dataSafety, DATA_TYPE_HEADING))
            .filterNot { it[0].startsWith("Play veri türü") }
            .map { it[0] to it[1] }
    }

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki kural boş listeyle yeşil kalırdı.
        assertTrue(
            "§ Veri türü tablosundan hiç satır okunamadı; tablo biçimi değişmiş olabilir.",
            dataTypeRows.size >= 9,
        )
        assertTrue(
            "Beklenen bir satır okunamadı: ${dataTypeRows.map { it.first }}",
            dataTypeRows.any { it.first.startsWith("E-posta") },
        )
        assertTrue(
            "AI içerik bildirimi satırı § Veri türü tablosunda bulunamadı: ${dataTypeRows.map { it.first }}",
            dataTypeRows.any { it.first == EXPECTED_COLLECTED_DATA_TYPE },
        )
        // Kapsamın gerçekten dar olduğunun kanıtı: başka tabloların satırları
        // buraya sızmamalı.
        listOf("Veri aktarımda", "Kişisel bilgi", "İzin").forEach { foreign ->
            assertTrue(
                "'$foreign' ile başlayan bir satır § Veri türü tablosu dışından " +
                    "sızmış: ${dataTypeRows.map { it.first }}",
                dataTypeRows.none { it.first.startsWith(foreign) },
            )
        }
    }

    /**
     * Özet cevap ile tablo **aynı şeyi söylemeli**: toplanan **tek** veri türü
     * isteğe bağlı AI içerik bildirimidir ([EXPECTED_COLLECTED_DATA_TYPE]);
     * diğer tüm satırlar olumsuzlukla başlamalıdır (issue #8, #9, #235).
     *
     * Bu test kuralı gevşetmez, aksine tam listeyi sabitler: başka bir satır
     * sessizce "Evet"e dönerse veya AI içerik bildirimi satırı yanlışlıkla
     * "Hayır"a çevrilirse kapı kırmızıya döner.
     */
    @Test
    fun `veri turu tablosunda toplanan tek veri turu ai icerik bildirimidir`() {
        val collecting = dataTypeRows.filterNot { (_, answer) -> answer.isNegativeAnswer() }

        assertEquals(
            "§ Veri türü tablosunda toplanan tek veri türü '$EXPECTED_COLLECTED_DATA_TYPE' " +
                "olmalıdır. Başka bir veri türü gerçekten toplanmaya başladıysa sırasıyla: " +
                "özet cevap, gizlilik politikası (TR+EN), mağaza metni ve Play formu " +
                "güncellenir (issue #8, #9, #235).",
            listOf(EXPECTED_COLLECTED_DATA_TYPE),
            collecting.map { it.first },
        )

        val collectedAnswer = collecting.single().second.replace("*", "").trim().lowercase()
        assertTrue(
            "'$EXPECTED_COLLECTED_DATA_TYPE' satırı 'Evet' ile başlamalı: $collectedAnswer",
            collectedAnswer.startsWith("evet"),
        )
        assertTrue(
            "'$EXPECTED_COLLECTED_DATA_TYPE' satırı isteğe bağlı olduğunu belirtmeli: $collectedAnswer",
            collectedAnswer.contains("isteğe bağlı"),
        )
        assertTrue(
            "'$EXPECTED_COLLECTED_DATA_TYPE' satırı paylaşılmadığını belirtmeli: $collectedAnswer",
            collectedAnswer.contains("paylaşılmıyor"),
        )
    }

    /**
     * § 5 ve Play Console adımları (§ 3, § 5), AI içerik bildiriminin toplama
     * koşullarını ve tekil silme sınırını dürüstçe beyan etmelidir (issue #235).
     */
    @Test
    fun `ai icerik bildirimi beyani ve console adimlari tutarli`() {
        val section5 = normalizeWhitespace(subsection(dataSafety, AI_REPORT_SUBHEADING)).replace("*", "")
        listOf(
            EXPECTED_COLLECTED_DATA_TYPE,
            "Toplanıyor: Evet",
            "Paylaşılıyor: Hayır",
            "İsteğe bağlı: Evet",
            "Geçici işleme: Hayır",
            "Uygulama işlevi",
            "Dolandırıcılık önleme, güvenlik ve uyumluluk",
            "tekil silme yapılamaz",
            "90 gün",
        ).forEach { expected ->
            assertTrue(
                "docs/data-safety.md § 5 içinde '$expected' eksik (issue #235).",
                section5.contains(expected),
            )
        }

        val consoleStep3Rows = parseTableRows(subsection(dataSafety, CONSOLE_STEP_3_HEADING))
        val collectionRow = consoleStep3Rows.firstOrNull {
            it[0].contains("topluyor veya paylaşıyor mu", ignoreCase = true)
        }
        assertTrue(
            "docs/data-safety.md § 3 Console tablosunda toplama sorusu bulunamadı.",
            collectionRow != null,
        )
        assertTrue(
            "Console § 3 toplama sorusu 'Evet' olmalı (AI içerik bildirimi toplanıyor): " +
                collectionRow!![1],
            collectionRow[1].replace("*", "").trim().lowercase().startsWith("evet"),
        )

        val consoleStep5 = normalizeWhitespace(subsection(dataSafety, CONSOLE_STEP_5_HEADING))
        assertTrue(
            "Console § 5 (Data usage and handling) AI içerik bildirimi için doldurulmalı.",
            consoleStep5.contains(EXPECTED_COLLECTED_DATA_TYPE) &&
                consoleStep5.contains("Dolandırıcılık önleme, güvenlik ve uyumluluk"),
        )
    }

    /**
     * Mağaza kaydı beyanları ile TR/EN gizlilik politikaları, Data Safety'nin
     * AI içerik bildirimi beyanıyla (toplanır, paylaşılmaz, tekil silme yok,
     * 90 günde otomatik silinir) aynı şeyi söylemelidir (issue #235).
     */
    @Test
    fun `magaza kaydi ve gizlilik politikalari data safety beyaniyla tutarli`() {
        val storeNormalized = normalizeWhitespace(storeListing)
        assertTrue(
            "docs/store-listing.md Veri Güvenliği özeti '$EXPECTED_COLLECTED_DATA_TYPE' " +
                "beyanını içermeli (issue #235).",
            storeNormalized.contains(EXPECTED_COLLECTED_DATA_TYPE),
        )
        assertTrue(
            "docs/store-listing.md Veri Güvenliği özeti üçüncü taraflarla paylaşım " +
                "yapılmadığını belirtmeli.",
            storeNormalized.contains("paylaşılmaz", ignoreCase = true),
        )

        val policyTrNormalized = normalizeWhitespace(policyTr)
        assertTrue(
            "docs/gizlilik-politikasi.md AI içerik bildirimlerinde tekil silme " +
                "yapılamadığını ve 90 günde otomatik silindiğini açıkça yazmalı (issue #235).",
            policyTrNormalized.contains("tekil silme", ignoreCase = true) &&
                policyTrNormalized.contains("90 gün"),
        )

        val policyEnNormalized = normalizeWhitespace(policyEn)
        assertTrue(
            "docs/privacy-policy.md AI içerik bildirimlerinde tekil silme " +
                "yapılamadığını ve 90 günde otomatik silindiğini açıkça yazmalı (issue #235).",
            (policyEnNormalized.contains("cannot be deleted individually", ignoreCase = true) ||
                policyEnNormalized.contains("individual deletion", ignoreCase = true)) &&
                policyEnNormalized.contains("90 days"),
        )
    }

    /** Markdown vurgusundan arındırılmış cevap olumsuzlukla mı başlıyor. */
    private fun String.isNegativeAnswer(): Boolean {
        val plain = replace("*", "").trim().lowercase()
        return NEGATIVE_PREFIXES.any { plain.startsWith(it) }
    }

    /** `## ` başlığıyla başlayan bölümü bir sonraki `## ` başlığına kadar ayırır. */
    private fun section(markdown: String, heading: String): String {
        assertTrue(
            "docs/data-safety.md içinde '$heading' başlığı yok. Başlık değiştiyse " +
                "bu kapıdaki çapa da güncellenmeli; yoksa kapı yanlış bölümü tarar.",
            markdown.contains(heading),
        )
        return markdown.substringAfter(heading).substringBefore("\n## ")
    }

    /** `### ` alt başlığıyla başlayan bölümü bir sonraki `## ` veya `### ` başlığına kadar ayırır. */
    private fun subsection(markdown: String, heading: String): String {
        assertTrue(
            "docs/data-safety.md içinde '$heading' alt başlığı yok.",
            markdown.contains(heading),
        )
        val after = markdown.substringAfter(heading)
        val nextH2 = after.indexOf("\n## ")
        val nextH3 = after.indexOf("\n### ")
        val end = listOf(nextH2, nextH3).filter { it >= 0 }.minOrNull() ?: after.length
        return after.substring(0, end)
    }

    private fun parseTableRows(markdownSection: String): List<List<String>> =
        markdownSection
            .lines()
            .map { it.trim() }
            .filter { it.startsWith("|") && it.endsWith("|") }
            .map { line -> line.trim('|').split("|").map { it.trim() } }
            .filter { it.size >= 2 }
            .filterNot { cells -> cells.all { cell -> cell.all { it == '-' || it == ':' } } }

    private fun normalizeWhitespace(text: String): String =
        text.replace(WHITESPACE_RUN, " ")

    private fun read(path: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("belge bulunamadı: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private companion object {
        const val SUMMARY_HEADING = "## Özet cevap"
        const val DATA_TYPE_HEADING = "## Veri türü tablosu"
        const val AI_REPORT_SUBHEADING = "### 5. AI içerik bildirimi"
        const val CONSOLE_STEP_3_HEADING = "### 3. Data collection and security"
        const val CONSOLE_STEP_5_HEADING = "### 5. Data usage and handling"

        const val EXPECTED_COLLECTED_DATA_TYPE =
            "Uygulama etkinliği → Diğer kullanıcı tarafından oluşturulan içerik"

        val WHITESPACE_RUN = Regex("""\s+""")

        /**
         * Kabul edilen olumsuz cevap başlangıçları. Liste **dar** tutuluyor:
         * genişledikçe kapı, "Evet"i olumsuz sayacak bir yazımı da kabul etme
         * riskine yaklaşır.
         */
        val NEGATIVE_PREFIXES = listOf("hayır", "toplanmıyor")
    }
}
